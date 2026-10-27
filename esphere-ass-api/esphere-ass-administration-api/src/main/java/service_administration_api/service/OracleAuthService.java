/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package service_administration_api.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import service_administration_api.DTO.ApiResponse;
import service_administration_api.DTO.RoleDTO;
import service_administration_api.DTO.UserDTO;
import service_administration_api.DTO.UserSessionDTO;
import service_administration_api.JwtTokenProvider;
import service_administration_api.mapper.MapperDtoImpl;
import service_administration_api.utils.JwtExpiration;
import java.util.Date;
import service_administration_api.entite.Intermediaire;
import service_administration_api.entite.PosteTravail;
import service_administration_api.entite.ZenUser;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.exception.UserNotFoundException;
import service_administration_api.repository.IntermediaireRepository;
import service_administration_api.repository.PosteTravailRepository;
import service_administration_api.repository.ZenUserRepository;
import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;

/**
 *
 * @author USER01
 */
/**
 * Service d'authentification Oracle avec support JWT ✅ Compatible avec le
 * frontend Angular
 */
@Service
public class OracleAuthService {

    private static final Logger logger = LoggerFactory.getLogger(OracleAuthService.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private MapperDtoImpl mapper;

    //@Value("${oracle.jdbc.url:jdbc:oracle:thin:@77.68.94.193:1521:ZINSDB}")
    @Value("${ORACLE_URL}")
    private String oracleJdbcUrl;

    @Value("${api.compagny.name}")
    private String compagny_name;
    @Autowired
    private PosteTravailRepository posteTravailRepository;
    @Autowired
    private IntermediaireRepository intermediaireRepository;
    @Autowired
    private Infos_AdministrateurAgencePayLoadRepository administrateurAgencePayLoadRepository;
    @Autowired
    private ZenUserRepository zenUserRepository;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);

    // Stockage en mémoire des refresh tokens actifs
    // En production, utiliser Redis ou une base de données
    private final Map<String, String> activeRefreshTokens = new ConcurrentHashMap<>();

    /**
     * Obtenir le statut du compte Oracle
     */
    private String getAccountStatus(String username) {
        String sql = "SELECT ACCOUNT_STATUS FROM DBA_USERS WHERE USERNAME = ?";
        try {
            return jdbcTemplate.queryForObject(sql, new Object[]{username.toUpperCase()}, String.class);
        } catch (Exception e) {
            logger.error("Error getting account status for user: {}", username, e);
            return null;
        }
    }

    /**
     * Tenter une connexion Oracle pour valider les credentials
     */
    private boolean tryOracleLogin(String username, String password) {
        try (Connection conn = DriverManager.getConnection(oracleJdbcUrl, username, password)) {
            logger.info("Oracle authentication successful for user: {}", username);
            return true;
        } catch (SQLException e) {
            logger.warn("Oracle authentication failed for user: {}", username);
            return false;
        }
    }

    /**
     * Authentification hybride :
     *   - Si l'utilisateur est migré (BCrypt en base) → vérifie le hash, Oracle non sollicité
     *   - Sinon → vérifie via Oracle JDBC, puis persiste le hash BCrypt (migration transparente)
     */
    public ApiResponse<UserSessionDTO> authenticate(String username, String password) {
        logger.info("Tentative de connexion : {}", username);
        final String userUpper = username.toUpperCase();
        // Oracle 11g : mots de passe insensibles à la casse (SEC_CASE_SENSITIVE_LOGON=FALSE)
        final String passUpper = password != null ? password.toUpperCase() : "";
        final Date now = new Date();

        // ── Étape 1 : chercher l'utilisateur dans ZEN_USERS ──────────────────
        ZenUser zenUser = zenUserRepository.findByUsername(userUpper).orElse(null);

        if (zenUser != null && !zenUser.isActive()) {
            logger.warn("Compte désactivé : {}", userUpper);
            return ApiResponse.error("Compte désactivé. Contactez votre administrateur.", "ACCOUNT_DISABLED");
        }

        // ── Étape 2 : utilisateur déjà migré → vérification BCrypt ───────────
        if (zenUser != null && zenUser.isOracleMigrated() && zenUser.hasPasswordHash()) {
            logger.info("Utilisateur migré — vérification BCrypt : {}", userUpper);

            if (passwordEncoder.matches(passUpper, zenUser.getPasswordHash())) {
                zenUserRepository.updateLastLogin(userUpper, now);
                logger.info("Connexion BCrypt réussie : {}", userUpper);
                return buildSession(userUpper, false);
            }

            // BCrypt échoue → fallback Oracle (ex: mot de passe changé côté Oracle depuis la migration)
            logger.warn("BCrypt KO pour {} — tentative fallback Oracle", userUpper);
            if (tryOracleLogin(userUpper, passUpper)) {
                // Resynchroniser le hash BCrypt avec le nouveau mot de passe Oracle
                String newHash = passwordEncoder.encode(passUpper);
                zenUserRepository.migrateUser(userUpper, newHash, now);
                logger.info("Hash BCrypt resynchronisé via Oracle pour : {}", userUpper);
                return buildSession(userUpper, false);
            }

            logger.warn("Mot de passe incorrect (BCrypt + Oracle) pour : {}", userUpper);
            return ApiResponse.error("Identifiants incorrects.", "INVALID_PASSWORD");
        }

        // ── Étape 3 : non migré → vérification Oracle ────────────────────────
        logger.info("Utilisateur non migré — vérification Oracle : {}", userUpper);

        String accountStatus = getAccountStatus(userUpper);
        if (accountStatus == null) {
            logger.warn("Compte Oracle introuvable : {}", userUpper);
            return ApiResponse.error("Utilisateur introuvable.", "USER_NOT_FOUND");
        }

        switch (accountStatus) {
            case "LOCKED", "LOCKED(TIMED)" -> {
                return ApiResponse.error("Compte Oracle verrouillé.", "ACCOUNT_LOCKED");
            }
            case "EXPIRED", "EXPIRED & LOCKED" -> {
                return ApiResponse.error("Mot de passe Oracle expiré.", "PASSWORD_EXPIRED");
            }
            case "EXPIRED(GRACE)" -> {
                return ApiResponse.error("Mot de passe Oracle expiré (période de grâce).", "PASSWORD_GRACE");
            }
            case "OPEN" -> {
                if (!tryOracleLogin(userUpper, passUpper)) {
                    logger.warn("Mot de passe Oracle incorrect : {}", userUpper);
                    return ApiResponse.error("Identifiants incorrects.", "INVALID_PASSWORD");
                }
            }
            default -> {
                logger.warn("Statut Oracle inconnu pour {} : {}", userUpper, accountStatus);
                return ApiResponse.error("État du compte inconnu : " + accountStatus, "UNKNOWN_STATUS");
            }
        }

        // ── Étape 4 : Oracle OK → persister le hash BCrypt (migration) ────────
        String hash = passwordEncoder.encode(passUpper);
        if (zenUser != null) {
            zenUserRepository.migrateUser(userUpper, hash, now);
            logger.info("Utilisateur migré vers BCrypt : {}", userUpper);
        } else {
            // Cas exceptionnel : utilisateur absent de ZEN_USERS (créé après V18)
            PosteTravail p = posteTravailRepository.posteTravailByUsername(userUpper);
            ZenUser nouveau = ZenUser.builder()
                    .username(userUpper)
                    .passwordHash(hash)
                    .nomComplet(p != null ? p.getNomimpat() : null)
                    .email(p != null ? p.getMailuser() : null)
                    .gsm(p != null && p.getGsmUser() != null ? p.getGsmUser().toString() : null)
                    .codeAgence(p != null ? p.getCodeinte() : null)
                    .codeProfil(p != null && p.getCodpropr() != null ? p.getCodpropr().getCodeprof() : null)
                    .langue(p != null && p.getCodelang() != null ? p.getCodelang() : "FR")
                    .isActive(1)
                    .isOracleMigrated(1)
                    .firstLoginAt(now)
                    .lastLoginAt(now)
                    .build();
            zenUserRepository.save(nouveau);
            logger.info("Nouveau ZenUser créé et migré : {}", userUpper);
        }

        return buildSession(userUpper, false);
    }

    /**
     * Authentification directe via Oracle — utilisée exclusivement pour le portail Payload.
     * Aucune vérification dans ZEN_USERS, aucune migration BCrypt.
     * Le compte doit exister dans POSTE_TRAVAIL (NOM_UTIL) et avoir un statut OPEN dans Oracle.
     */
    public ApiResponse<UserSessionDTO> authenticateViaOracle(String username, String password) {
        final String userUpper = username.toUpperCase();
        logger.info("Authentification Oracle directe (portail Payload) : {}", userUpper);

        String accountStatus = getAccountStatus(userUpper);
        if (accountStatus == null) {
            logger.warn("Compte Oracle introuvable : {}", userUpper);
            return ApiResponse.error("Utilisateur introuvable.", "USER_NOT_FOUND");
        }

        switch (accountStatus) {
            case "LOCKED", "LOCKED(TIMED)" ->
                    { return ApiResponse.error("Compte Oracle verrouillé.", "ACCOUNT_LOCKED"); }
            case "EXPIRED", "EXPIRED & LOCKED" ->
                    { return ApiResponse.error("Mot de passe Oracle expiré.", "PASSWORD_EXPIRED"); }
            case "EXPIRED(GRACE)" ->
                    { return ApiResponse.error("Mot de passe Oracle expiré (période de grâce).", "PASSWORD_GRACE"); }
            case "OPEN" -> {
                if (!tryOracleLogin(userUpper, password)) {
                    logger.warn("Mot de passe Oracle incorrect (Payload) : {}", userUpper);
                    return ApiResponse.error("Identifiants incorrects.", "INVALID_PASSWORD");
                }
            }
            default -> {
                logger.warn("Statut Oracle inconnu pour {} : {}", userUpper, accountStatus);
                return ApiResponse.error("État du compte inconnu : " + accountStatus, "UNKNOWN_STATUS");
            }
        }

        logger.info("Authentification Oracle Payload réussie : {}", userUpper);
        return buildSession(userUpper, true);
    }

    /**
     * Construit la UserSessionDTO + JWT après authentification réussie.
     *
     * @param requireAgenceInfos ZEN_INFOS_ADMIN_AGENCE (Infos_AdministrateurAgencePayLoad) n'est
     *        utile qu'au portail PAYLOAD (digitalisation attestations) ; le portail ESPHERE ne
     *        traite pas cette table et ne doit pas être bloqué par son absence.
     */
    private ApiResponse<UserSessionDTO> buildSession(String username, boolean requireAgenceInfos) {
        try {
            String token        = jwtTokenProvider.generateToken(username);
            String refreshToken = jwtTokenProvider.generateRefreshToken(username);
            Date   expiresAt    = new Date(jwtTokenProvider.calculateExpirationTimestamp());

            if (expiresAt.before(new Date())) {
                expiresAt = new Date(System.currentTimeMillis() + 86_400_000L);
            }

            activeRefreshTokens.put(username, refreshToken);

            UserDTO userDTO = mapper.mapUserSessionDTOByuserDTO(username);
            if (userDTO == null) userDTO = createDefaultUserDTO(username);

            PosteTravail p = posteTravailRepository.posteTravailByUsername(username);
            if (p == null) throw new UserNotFoundException("POSTE_TRAVAIL introuvable : " + username);

            Intermediaire intermediaire = intermediaireRepository
                    .findByCodeInte(p.getCodeinte())
                    .orElseThrow(() -> new UserNotFoundException("Intermédiaire introuvable pour : " + username));

            String userapiasac = null;
            String officeCode = null;
            if (requireAgenceInfos) {
                Infos_AdministrateurAgencePayLoad infos = administrateurAgencePayLoadRepository
                        .findByLogin(username)
                        .orElseThrow(() -> new RuntimeException(
                                "Login introuvable dans ZEN_INFOS_ADMIN_AGENCE — contactez l'administrateur."));
                userapiasac = infos.getUsername();
                officeCode = infos.getOffice_code();
            }

            UserSessionDTO session = new UserSessionDTO(userDTO, token, refreshToken, expiresAt, userapiasac);
            session.setAgencyName(intermediaire.getRaiSocIn());
            session.setAgencyCode(officeCode);
            session.setCompanyName(compagny_name);

            logger.info("Session créée avec succès pour : {}", username);
            return ApiResponse.success("Connexion réussie", session);

        } catch (Exception e) {
            logger.error("Erreur lors de la création de session pour {} : {}", username, e.getMessage(), e);
            return ApiResponse.error("Erreur lors de la génération des tokens.", "TOKEN_GENERATION_ERROR");
        }
    }

    /**
     * 🔄 Rafraîchir le token JWT
     */
    /**
     * 🔄 Rafraîchir le token JWT
     */
    public ApiResponse<UserSessionDTO> refreshToken(String refreshToken) {
        try {
            if (!jwtTokenProvider.validateToken(refreshToken)) {
                logger.warn("Invalid refresh token");
                return ApiResponse.error("Refresh token invalide", "INVALID_REFRESH_TOKEN");
            }

            String username = jwtTokenProvider.getUsernameFromToken(refreshToken);
            String storedToken = activeRefreshTokens.get(username);

            if (storedToken == null || !storedToken.equals(refreshToken)) {
                logger.warn("Refresh token not found or expired for user: {}", username);
                return ApiResponse.error("Refresh token expiré ou invalide", "REFRESH_TOKEN_EXPIRED");
            }

            String newToken = jwtTokenProvider.generateToken(username);
            String newRefreshToken = jwtTokenProvider.generateRefreshToken(username);

            // ⭐ Date au lieu de LocalDateTime
            long expiresAtTimestamp = jwtTokenProvider.calculateExpirationTimestamp();
            Date expiresAt = new Date(expiresAtTimestamp);

            activeRefreshTokens.put(username, newRefreshToken);

            UserDTO userDTO = mapper.mapUserSessionDTOByuserDTO(username);
            if (userDTO == null) {
                userDTO = createDefaultUserDTO(username);
            }
              Infos_AdministrateurAgencePayLoad infos = administrateurAgencePayLoadRepository
                            .findByLogin(username)
                            .orElseThrow(() -> new RuntimeException(
                            "Login introuvable, veuillez contacter votre administrateur"));

            UserSessionDTO session = new UserSessionDTO(
                    userDTO,
                    newToken,
                    newRefreshToken,
                    expiresAt,
                    infos.getUsername()
            );

            logger.info("Token refreshed successfully for user: {}", username);
            return ApiResponse.success("Token rafraîchi avec succès", session);

        } catch (Exception e) {
            logger.error("Error refreshing token", e);
            return ApiResponse.error("Erreur lors du rafraîchissement du token", "REFRESH_ERROR");
        }
    }

    /**
     * 🚪 Déconnexion
     */
    public ApiResponse<Void> logout(String token) {
        try {
            // Extraire le username du token
            String username = jwtTokenProvider.getUsernameFromToken(token);

            // Supprimer le refresh token actif
            activeRefreshTokens.remove(username);

            logger.info("User logged out successfully: {}", username);
            return ApiResponse.success("Déconnexion réussie", null);

        } catch (Exception e) {
            logger.error("Error during logout", e);
            return ApiResponse.error("Erreur lors de la déconnexion", "LOGOUT_ERROR");
        }
    }

    /**
     * ✅ Vérifier la validité d'un token
     */
    public ApiResponse<Map<String, Object>> verifyToken(String token) {
        try {
            if (jwtTokenProvider.validateToken(token)) {
                String username = jwtTokenProvider.getUsernameFromToken(token);
                boolean isExpired = jwtTokenProvider.isTokenExpired(token);

                Map<String, Object> result = Map.of(
                        "valid", true,
                        "username", username,
                        "expired", isExpired
                );

                logger.info("Token verified for user: {}", username);
                return ApiResponse.success("Token valide", result);
            } else {
                logger.warn("Invalid token");
                return ApiResponse.error("Token invalide", "INVALID_TOKEN");
            }
        } catch (Exception e) {
            logger.error("Error verifying token", e);
            return ApiResponse.error("Erreur lors de la vérification du token", "VERIFY_ERROR");
        }
    }

    /**
     * Créer un UserDTO par défaut si le mapper ne retourne rien
     */
    private UserDTO createDefaultUserDTO(String username) {
        UserDTO userDTO = UserDTO.builder()
                .username(username)
                .email(username + "@zenithe.com").build();

        // Extraire le nom/prénom depuis le username Oracle si possible
        String[] parts = username.split("_");
        if (parts.length >= 2) {
            userDTO.setFirstName(parts[0]);
            userDTO.setLastName(parts[1]);
        } else {
            userDTO.setFirstName(username);
            userDTO.setLastName("");
        }

        // Rôle par défaut
        RoleDTO role = new RoleDTO("USER", "Utilisateur standard");
        userDTO.setRole(role);

        return userDTO;
    }

    /**
     * Vérifier si un utilisateur est connecté
     */
    public boolean isUserLoggedIn(String username) {
        return activeRefreshTokens.containsKey(username);
    }

    /**
     * Obtenir tous les utilisateurs connectés (pour admin/monitoring)
     */
    public int getActiveUsersCount() {
        return activeRefreshTokens.size();
    }

}
