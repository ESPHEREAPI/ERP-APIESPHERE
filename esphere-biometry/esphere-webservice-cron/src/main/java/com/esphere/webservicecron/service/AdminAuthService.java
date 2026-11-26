package com.esphere.webservicecron.service;

import com.esphere.webservicecron.entity.auth.UtilisateurAuth;
import com.esphere.webservicecron.repository.UtilisateurAuthRepository;
import com.esphere.webservicecron.security.CryptoLegacy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminAuthService {

    private static final Set<String> PROFILS_AUTORISES = Set.of("SUP_ADMIN", "ADMIN");

    private final UtilisateurAuthRepository utilisateurRepository;

    /**
     * Vérifie les credentials et retourne le profilCode si autorisé.
     * Retourne un Optional vide si login/mdp incorrect ou profil insuffisant.
     */
    @Transactional(readOnly = true)
    public Optional<ResultatAuth> authentifier(String login, String motDePasse) {
        return utilisateurRepository.findActifByLogin(login)
                .filter(u -> CryptoLegacy.matches(motDePasse, u.getMotPasse()))
                .filter(u -> u.getEmploye() != null)
                .filter(u -> PROFILS_AUTORISES.contains(u.getEmploye().getProfil().getCode()))
                .map(u -> new ResultatAuth(
                        u.getLogin(),
                        u.getNom() + " " + (u.getPrenom() != null ? u.getPrenom() : ""),
                        u.getEmploye().getProfil().getCode(),
                        u.getEmploye().getProfil().getTypeProfil()
                ));
    }

    public record ResultatAuth(String login, String nomComplet, String profilCode, String profilLibelle) {}
}
