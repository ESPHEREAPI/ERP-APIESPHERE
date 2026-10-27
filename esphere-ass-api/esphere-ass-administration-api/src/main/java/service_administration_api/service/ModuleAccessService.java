package service_administration_api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;
import service_administration_api.DTO.MenuTreeItemDTO;
import service_administration_api.DTO.SubMenuItemDTO;

/**
 * Résolution des droits modules d'un utilisateur depuis Oracle.
 *
 * Priorité :
 *   1. MENU_POSTE_TRAVAIL  — droits spécifiques à l'utilisateur (overrides)
 *   2. MENU_PROFIL_USER    — droits hérités du profil (POSTE_TRAVAIL.CODPROPR)
 *
 * Le résultat est une liste de codes modules Angular (ex : "auto_insurance").
 */
@Service
public class ModuleAccessService {

    private static final Logger log = LoggerFactory.getLogger(ModuleAccessService.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ── Mapping CODEMENU Oracle → codes modules Angular ────────────────────────
    //
    // Confirmé sur données réelles ORASSADM :
    //   01 → auto (PRODUCTION, SINISTRES, EDITIONS, Règlements TIRD)
    //   02 → A_TIRD (PRODUCTION FLOTTE, SINISTRES, EDITIONS, Encaissements)
    //   03 → admin
    //   30 → ird_insurance (PRODUCTION, SINISTRES, EDITIONS)
    //   80 → reporting (Editions stat., Editions Sinistres, Consultations)
    //
    // ── Mapping inverse : code module Angular → CODEMENUs Oracle ──────────────
    private static final Map<String, List<String>> MODULE_TO_CODEMENUS;
    static {
        Map<String, List<String>> r = new LinkedHashMap<>();
        r.put("auto_insurance",     List.of("01"));
        r.put("ref_auto_insurance", List.of("01"));
        r.put("A_TIRD",             List.of("02"));
        r.put("ref_A_TIRD",         List.of("02"));
        r.put("admin",              List.of("03", "99"));
        r.put("insured_management", List.of("04", "20"));
        r.put("adp_insurance",      List.of("05", "06"));
        r.put("ref_adp_insurance",  List.of("05"));
        r.put("general_accounting", List.of("07"));
        r.put("transport",          List.of("08"));
        r.put("reporting",          List.of("09", "80"));
        r.put("agency_accounting",  List.of("10"));
        r.put("ird_insurance",      List.of("30"));
        r.put("credit_caution",     List.of("40"));
        r.put("agriculture",        List.of("40"));
        r.put("settings",           List.of("90", "91", "92", "93"));
        MODULE_TO_CODEMENUS = Collections.unmodifiableMap(r);
    }

    private static final Map<String, List<String>> CODEMENU_TO_MODULES;
    static {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("00", List.of());                                            // Généralités / transversal — pas de module Angular
        m.put("01", List.of("auto_insurance",     "ref_auto_insurance")); // Automobile / Motor
        m.put("02", List.of("A_TIRD",             "ref_A_TIRD"));         // Flotte / TIRD
        m.put("03", List.of("admin"));                                     // Administration
        m.put("04", List.of("insured_management"));                        // Gestion Assurés
        m.put("05", List.of("adp_insurance",      "ref_adp_insurance"));  // ADP / Autres Risques Directs
        m.put("06", List.of("adp_insurance"));                             // Incendie & Autres Dommages
        m.put("07", List.of("general_accounting"));                        // Comptabilité Générale / Données Comptables
        m.put("08", List.of("transport"));                                 // Transports
        m.put("09", List.of("reporting"));                                 // Comptes Techniques / États
        m.put("10", List.of("agency_accounting"));                         // Comptabilité Agence
        m.put("20", List.of("insured_management"));                        // Gestion Documents / Assurés
        m.put("30", List.of("ird_insurance"));                             // IRD (PRODUCTION, SINISTRES, EDITIONS)
        m.put("40", List.of("credit_caution",     "agriculture"));         // Autres branches
        m.put("80", List.of("reporting"));                                 // États / Rapports CIMA
        m.put("90", List.of("settings"));                                  // Paramétrage Générale
        m.put("91", List.of("settings"));
        m.put("92", List.of("settings"));
        m.put("93", List.of("settings"));
        m.put("99", List.of("admin"));                                     // Outils ORASS
        CODEMENU_TO_MODULES = Collections.unmodifiableMap(m);
    }

    /**
     * Retourne la liste dédupliquée des codes modules Angular accessibles
     * pour un utilisateur donné.
     */
    public List<String> getModulesForUser(String username) {
        final String userUpper = username.toUpperCase();
        log.info("Résolution des modules pour : {}", userUpper);

        Set<String> codeMenus = new LinkedHashSet<>();

        // ── 1. Droits hérités du profil ───────────────────────────────────────
        try {
            String sqlProfil = """
                SELECT DISTINCT mpu.CODEMENU
                FROM ORASSADM.MENU_PROFIL_USER mpu
                JOIN ORASSADM.POSTE_TRAVAIL pt ON pt.CODPROPR = mpu.CODEPROF
                WHERE pt.NOM_UTIL = ?
                AND mpu.CODEMODU IS NOT NULL
                """;
            List<String> fromProfil = jdbcTemplate.queryForList(sqlProfil, String.class, userUpper);
            codeMenus.addAll(fromProfil);
            log.debug("Menus via profil pour {} : {}", userUpper, fromProfil);
        } catch (Exception e) {
            log.warn("Erreur lecture MENU_PROFIL_USER pour {} : {}", userUpper, e.getMessage());
        }

        // ── 2. Droits spécifiques à l'utilisateur (overrides / accès global menu) ──
        // CODEMODU peut être NULL → accès global à tout le CODEMENU
        try {
            String sqlUser = """
                SELECT DISTINCT mpt.CODEMENU
                FROM ORASSADM.MENU_POSTE_TRAVAIL mpt
                WHERE mpt.NOM_UTIL = ?
                """;
            List<String> fromUser = jdbcTemplate.queryForList(sqlUser, String.class, userUpper);
            codeMenus.addAll(fromUser);
            log.debug("Menus via poste_travail pour {} : {}", userUpper, fromUser);
        } catch (Exception e) {
            log.warn("Erreur lecture MENU_POSTE_TRAVAIL pour {} : {}", userUpper, e.getMessage());
        }

        // ── 3. Conversion CODEMENU → modules Angular ──────────────────────────
        Set<String> result = new LinkedHashSet<>();
        for (String codeMenu : codeMenus) {
            List<String> modules = CODEMENU_TO_MODULES.get(codeMenu);
            if (modules != null) {
                result.addAll(modules);
            } else {
                log.debug("CODEMENU '{}' non mappé — ignoré", codeMenu);
            }
        }

        log.info("Modules résolus pour {} : {}", userUpper, result);
        return new ArrayList<>(result);
    }

    /**
     * Retourne les sous-menus Oracle accessibles pour un utilisateur et un module Angular donné.
     * - Si l'utilisateur a CODEMODU=NULL dans MENU_POSTE_TRAVAIL → accès global (tous les sous-menus)
     * - Sinon → uniquement les CODEMODUs affectés via profil ou poste_travail
     */
    public List<SubMenuItemDTO> getSubMenusForUser(String username, String moduleCode, String lang) {
        final String userUpper = username.toUpperCase();

        List<String> codeMenus = MODULE_TO_CODEMENUS.getOrDefault(moduleCode, List.of());
        if (codeMenus.isEmpty()) {
            log.debug("Aucun CODEMENU trouvé pour le module : {}", moduleCode);
            return List.of();
        }

        List<SubMenuItemDTO> result = new ArrayList<>();

        // SQL sans filtre CODELANG — les libellés (DESIMODU) seront traduits côté frontend
        final String SQL_MENUS = """
            SELECT DISTINCT mmo.CODEMODU,
                            mmo.DESIMODU,
                            mmo.FORMAPPL,
                            NVL(mmo.ORDRAFFI, 999) AS ORDRAFFI
            FROM ORASSADM.MODULE_MENU_ORASS mmo
            WHERE mmo.CODEMENU = ?
            ORDER BY NVL(mmo.ORDRAFFI, 999)
            """;

        for (String codemenu : codeMenus) {
            try {
                // Étape 1 : sous-menus filtrés par droits utilisateur (sans filtre langue)
                String sqlFiltered = """
                    SELECT DISTINCT mmo.CODEMODU,
                                    mmo.DESIMODU,
                                    mmo.FORMAPPL,
                                    NVL(mmo.ORDRAFFI, 999) AS ORDRAFFI
                    FROM ORASSADM.MODULE_MENU_ORASS mmo
                    WHERE mmo.CODEMENU = ?
                    AND (
                        EXISTS (
                            SELECT 1 FROM ORASSADM.MENU_POSTE_TRAVAIL mpt
                            WHERE mpt.NOM_UTIL = ? AND mpt.CODEMENU = ? AND mpt.CODEMODU IS NULL
                        )
                        OR EXISTS (
                            SELECT 1
                            FROM ORASSADM.MENU_PROFIL_USER mpuFull
                            JOIN ORASSADM.POSTE_TRAVAIL ptFull ON ptFull.CODPROPR = mpuFull.CODEPROF
                            WHERE ptFull.NOM_UTIL = ? AND mpuFull.CODEMENU = ? AND mpuFull.CODEMODU IS NULL
                        )
                        OR mmo.CODEMODU IN (
                            SELECT mpu.CODEMODU
                            FROM ORASSADM.MENU_PROFIL_USER mpu
                            JOIN ORASSADM.POSTE_TRAVAIL pt ON pt.CODPROPR = mpu.CODEPROF
                            WHERE pt.NOM_UTIL = ? AND mpu.CODEMENU = ? AND mpu.CODEMODU IS NOT NULL
                        )
                        OR mmo.CODEMODU IN (
                            SELECT mpt2.CODEMODU
                            FROM ORASSADM.MENU_POSTE_TRAVAIL mpt2
                            WHERE mpt2.NOM_UTIL = ? AND mpt2.CODEMENU = ? AND mpt2.CODEMODU IS NOT NULL
                        )
                    )
                    ORDER BY NVL(mmo.ORDRAFFI, 999)
                    """;

                List<SubMenuItemDTO> rows = jdbcTemplate.query(
                    sqlFiltered,
                    new Object[]{ codemenu, userUpper, codemenu, userUpper, codemenu, userUpper, codemenu, userUpper, codemenu },
                    (rs, rowNum) -> new SubMenuItemDTO(
                        rs.getString("CODEMODU"),
                        rs.getString("DESIMODU"),
                        rs.getString("FORMAPPL"),
                        rs.getInt("ORDRAFFI")
                    )
                );

                // Étape 2 : fallback — tous les menus du module sans restriction
                if (rows.isEmpty()) {
                    rows = jdbcTemplate.query(SQL_MENUS, new Object[]{ codemenu },
                        (rs, rowNum) -> new SubMenuItemDTO(
                            rs.getString("CODEMODU"), rs.getString("DESIMODU"),
                            rs.getString("FORMAPPL"), rs.getInt("ORDRAFFI")));
                    log.debug("Fallback tous menus CODEMENU={} : {} items", codemenu, rows.size());
                }

                result.addAll(rows);
                log.debug("Sous-menus CODEMENU={} pour {} : {} items", codemenu, userUpper, rows.size());

            } catch (Exception e) {
                log.warn("Erreur lecture sous-menus CODEMENU={} pour {} : {}", codemenu, userUpper, e.getMessage());
            }
        }

        // Dédoublonnage par CODEMODU (plusieurs CODEMENUs peuvent donner le même CODEMODU)
        return result.stream()
                .collect(Collectors.collectingAndThen(
                    Collectors.toCollection(() -> new TreeSet<>(Comparator.comparing(SubMenuItemDTO::getCodeModu))),
                    ArrayList::new
                ));
    }

    /**
     * Retourne la structure arborescente des menus pour un module Angular donné.
     * Utilise MENUASSO pour lier les sous-menus à leurs parents.
     * - Nœuds avec MENUASSO IS NULL = menus de premier niveau
     * - Nœuds avec MENUASSO = X     = enfants du menu dont CODEMODU = X
     */
    public List<MenuTreeItemDTO> getMenuTreeForUser(String username, String moduleCode) {
        final String userUpper = username.toUpperCase();

        List<String> codeMenus = MODULE_TO_CODEMENUS.getOrDefault(moduleCode, List.of());
        if (codeMenus.isEmpty()) {
            log.debug("Aucun CODEMENU trouvé pour le module : {}", moduleCode);
            return List.of();
        }

        // Requête complète : tous les noeuds avec MENUASSO pour reconstruire l'arbre
        String sqlTree = """
            SELECT DISTINCT mmo.CODEMODU,
                            mmo.MENUASSO,
                            mmo.DESIMODU,
                            mmo.FORMAPPL,
                            NVL(mmo.ORDRAFFI, 999) AS ORDRAFFI
            FROM ORASSADM.MODULE_MENU_ORASS mmo
            WHERE mmo.CODEMENU = ?
            ORDER BY NVL(mmo.ORDRAFFI, 999)
            """;

        // Droits accordés : accès global (CODEMODU NULL — soit en override personnel
        // MENU_POSTE_TRAVAIL, soit hérité du profil MENU_PROFIL_USER, ex: profil
        // Administrateur) OU liste de CODEMODU accordés individuellement via profil /
        // override perso.
        String sqlFullAccess = """
            SELECT NVL(SUM(cnt), 0) FROM (
                SELECT COUNT(*) AS cnt FROM ORASSADM.MENU_POSTE_TRAVAIL mpt
                WHERE mpt.NOM_UTIL = ? AND mpt.CODEMENU = ? AND mpt.CODEMODU IS NULL
                UNION ALL
                SELECT COUNT(*) AS cnt
                FROM ORASSADM.MENU_PROFIL_USER mpu
                JOIN ORASSADM.POSTE_TRAVAIL pt ON pt.CODPROPR = mpu.CODEPROF
                WHERE pt.NOM_UTIL = ? AND mpu.CODEMENU = ? AND mpu.CODEMODU IS NULL
            )
            """;
        String sqlGrantedCodeModus = """
            SELECT DISTINCT mpu.CODEMODU
            FROM ORASSADM.MENU_PROFIL_USER mpu
            JOIN ORASSADM.POSTE_TRAVAIL pt ON pt.CODPROPR = mpu.CODEPROF
            WHERE pt.NOM_UTIL = ? AND mpu.CODEMENU = ? AND mpu.CODEMODU IS NOT NULL
            UNION
            SELECT DISTINCT mpt.CODEMODU
            FROM ORASSADM.MENU_POSTE_TRAVAIL mpt
            WHERE mpt.NOM_UTIL = ? AND mpt.CODEMENU = ? AND mpt.CODEMODU IS NOT NULL
            """;

        Map<String, MenuTreeItemDTO> allNodes = new LinkedHashMap<>();
        Set<String> grantedCodeModus = new HashSet<>();
        boolean fullAccess = false;

        for (String codemenu : codeMenus) {
            try {
                List<MenuTreeItemDTO> rows = jdbcTemplate.query(sqlTree, new Object[]{ codemenu },
                    (rs, rowNum) -> new MenuTreeItemDTO(
                        rs.getString("CODEMODU"),
                        rs.getString("MENUASSO"),
                        rs.getString("DESIMODU"),
                        rs.getString("FORMAPPL"),
                        rs.getInt("ORDRAFFI")
                    ));
                rows.forEach(n -> allNodes.putIfAbsent(n.getCodeModu(), n));
                log.debug("Noeuds CODEMENU={} pour {} : {} items", codemenu, userUpper, rows.size());

                Integer count = jdbcTemplate.queryForObject(
                    sqlFullAccess, Integer.class, userUpper, codemenu, userUpper, codemenu);
                if (count != null && count > 0) fullAccess = true;

                grantedCodeModus.addAll(jdbcTemplate.queryForList(
                    sqlGrantedCodeModus, String.class, userUpper, codemenu, userUpper, codemenu));
            } catch (Exception e) {
                log.warn("Erreur lecture arbre menus CODEMENU={} : {}", codemenu, e.getMessage());
            }
        }

        // Construction de l'arbre complet (avant filtrage par droits)
        List<MenuTreeItemDTO> roots = new ArrayList<>();
        for (MenuTreeItemDTO node : allNodes.values()) {
            String parentCode = node.getMenuAsso();
            if (parentCode == null || parentCode.isBlank()) {
                roots.add(node);
            } else {
                MenuTreeItemDTO parent = allNodes.get(parentCode);
                if (parent != null) {
                    parent.addChild(node);
                } else {
                    roots.add(node); // parent introuvable → traiter comme racine
                }
            }
        }

        // Filtrage par droits : un nœud est gardé s'il est lui-même accordé, ou si un de
        // ses descendants l'est (permet de garder les catégories parentes navigables).
        //
        // Accès total (fullAccess) : renvoyer l'arbre Oracle complet tel quel — valable pour
        // tous les modules, pas seulement Administration. Pour les menus richement modélisés
        // dans Oracle (modules métier legacy), c'est la vraie arborescence. Pour un menu peu
        // modélisé (ex: Administration/CODEMENU=03, une seule ligne générique côté Oracle),
        // le frontend (sidebar/module-home) sait déjà retomber sur sa liste statique quand la
        // réponse Oracle est trop pauvre (un seul nœud sans enfants) — ne pas dupliquer cette
        // décision ici au risque de casser les modules qui ont de vraies données riches.
        List<MenuTreeItemDTO> result;
        if (fullAccess) {
            result = roots;
        } else {
            result = new ArrayList<>();
            for (MenuTreeItemDTO root : roots) {
                if (pruneToGranted(root, grantedCodeModus)) {
                    result.add(root);
                }
            }
        }

        // Enrichissement : un CODEMODU générique (ex: "Administration") peut n'avoir aucune
        // route propre — l'écran réel accordé individuellement vit un niveau plus bas, en
        // CODEOPTI (ex: ABAKAR n'a que "Changement du Mot de Passe" sous CODEMODU=01, pas le
        // module entier). Sans ça, cliquer sur le nœud générique tombe sur "en construction".
        if (!fullAccess) {
            enrichWithGrantedOptions(result, userUpper, codeMenus);
        }

        return result;
    }

    /** Ajoute en enfants les options (CODEOPTI) accordées individuellement à l'utilisateur,
     *  avec leur vrai libellé/route depuis OPTION_MENU_ORASS. */
    private void enrichWithGrantedOptions(List<MenuTreeItemDTO> nodes, String userUpper, List<String> codeMenus) {
        String sqlOptionGrants = """
            SELECT DISTINCT mpt.CODEMODU, mpt.CODEOPTI
            FROM ORASSADM.MENU_POSTE_TRAVAIL mpt
            WHERE mpt.NOM_UTIL = ? AND mpt.CODEMENU = ? AND mpt.CODEMODU IS NOT NULL AND mpt.CODEOPTI IS NOT NULL
            """;
        String sqlOptionLabel = """
            SELECT DESIOPTI, FORMAPPL, NVL(ORDRAFFI, 999) AS ORDRAFFI
            FROM ORASSADM.OPTION_MENU_ORASS
            WHERE CODEMENU = ? AND CODEMODU = ? AND CODEOPTI = ?
            """;
        for (String codemenu : codeMenus) {
            try {
                List<Map<String, Object>> grants = jdbcTemplate.queryForList(sqlOptionGrants, userUpper, codemenu);
                for (Map<String, Object> grant : grants) {
                    String codeModu = (String) grant.get("CODEMODU");
                    String codeOpti = (String) grant.get("CODEOPTI");
                    MenuTreeItemDTO parent = findNodeByCodeModu(nodes, codeModu);
                    if (parent == null) continue;
                    try {
                        List<Map<String, Object>> optRows = jdbcTemplate.queryForList(
                            sqlOptionLabel, codemenu, codeModu, codeOpti);
                        if (optRows.isEmpty()) continue;
                        Map<String, Object> row = optRows.get(0);
                        String label = (String) row.get("DESIOPTI");
                        String formAppl = (String) row.get("FORMAPPL");
                        Number ordre = (Number) row.get("ORDRAFFI");
                        boolean alreadyPresent = parent.getChildren().stream()
                            .anyMatch(c -> codeOpti.equals(c.getCodeModu()));
                        if (label != null && !alreadyPresent) {
                            parent.addChild(new MenuTreeItemDTO(
                                codeOpti, parent.getCodeModu(), label, formAppl,
                                ordre != null ? ordre.intValue() : 999));
                        }
                    } catch (Exception e) {
                        log.debug("Option {}/{}/{} introuvable dans OPTION_MENU_ORASS : {}",
                            codemenu, codeModu, codeOpti, e.getMessage());
                    }
                }
            } catch (Exception e) {
                log.warn("Erreur enrichissement options pour {} CODEMENU={} : {}", userUpper, codemenu, e.getMessage());
            }
        }
    }

    private MenuTreeItemDTO findNodeByCodeModu(List<MenuTreeItemDTO> nodes, String codeModu) {
        for (MenuTreeItemDTO n : nodes) {
            if (codeModu.equals(n.getCodeModu())) return n;
            MenuTreeItemDTO found = findNodeByCodeModu(n.getChildren(), codeModu);
            if (found != null) return found;
        }
        return null;
    }

    /** Retire récursivement les sous-nœuds non accordés ; retourne true si le nœud (ou un descendant) doit être gardé. */
    private boolean pruneToGranted(MenuTreeItemDTO node, Set<String> grantedCodeModus) {
        List<MenuTreeItemDTO> keptChildren = new ArrayList<>();
        for (MenuTreeItemDTO child : node.getChildren()) {
            if (pruneToGranted(child, grantedCodeModus)) {
                keptChildren.add(child);
            }
        }
        node.setChildren(keptChildren);
        return grantedCodeModus.contains(node.getCodeModu()) || !keptChildren.isEmpty();
    }
}
