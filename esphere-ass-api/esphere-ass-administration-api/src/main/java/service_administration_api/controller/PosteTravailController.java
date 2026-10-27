package service_administration_api.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import service_administration_api.DTO.ApiResponse;
import service_administration_api.DTO.PosteTravailDTO;
import service_administration_api.entite.Branche;
import service_administration_api.entite.DetailPosteTravail;
import service_administration_api.entite.DetailPosteTravailId;
import service_administration_api.entite.Intermediaire;
import service_administration_api.entite.MenuPosteTravail;
import service_administration_api.entite.MenuPosteTravailId;
import service_administration_api.entite.PosteTravail;
import service_administration_api.entite.ProfilUser;
import service_administration_api.repository.BrancheRepository;
import service_administration_api.repository.DetailPosteTravailRepository;
import service_administration_api.repository.IntermediaireRepository;
import service_administration_api.repository.MenuPosteTravailRepository;
import service_administration_api.repository.PosteTravailRepository;
import service_administration_api.repository.ProfilUserRepository;

@RestController
@RequestMapping("/poste-travail")
public class PosteTravailController {

    private static final Logger log = LoggerFactory.getLogger(PosteTravailController.class);

    @Autowired private PosteTravailRepository posteTravailRepo;
    @Autowired private DetailPosteTravailRepository detailRepo;
    @Autowired private MenuPosteTravailRepository menuRepo;
    @Autowired private ProfilUserRepository profilRepo;
    @Autowired private BrancheRepository brancheRepo;
    @Autowired private IntermediaireRepository intermediaireRepo;
    @Autowired private JdbcTemplate jdbc;

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail  — liste tous les postes de travail
    // ─────────────────────────────────────────────────────────────
    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<PosteTravailDTO>>> findAll() {
        List<PosteTravail> list = posteTravailRepo.findAll();

        // Précharger tous les intermédiaires en UNE seule requête IN(...) pour éviter le N+1
        Set<Integer> codesInte = list.stream()
            .map(PosteTravail::getCodeinte)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Map<Integer, String> inteLibeMap = codesInte.isEmpty() ? Map.of() :
            intermediaireRepo.findAllById(codesInte).stream()
                .collect(Collectors.toMap(
                    i -> i.getCodeInte(),
                    i -> i.getRaiSocIn() != null ? i.getRaiSocIn() : "",
                    (a, b) -> a
                ));

        List<PosteTravailDTO> dtos = list.stream().map(p -> {
            PosteTravailDTO dto = toDTO(p, false);
            if (p.getCodeinte() != null) {
                dto.setLibeInte(inteLibeMap.get(p.getCodeinte()));
            }
            return dto;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/{nomUtil}
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/{nomUtil}")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<PosteTravailDTO>> findByNomUtil(@PathVariable String nomUtil) {
        PosteTravail pt = posteTravailRepo.posteTravailByUsername(nomUtil.toUpperCase());
        if (pt == null) {
            return ResponseEntity.ok(ApiResponse.error("Utilisateur introuvable : " + nomUtil, "NOT_FOUND"));
        }
        return ResponseEntity.ok(ApiResponse.success(toDTO(pt, true)));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/{nomUtil}/statut  — vérification bidirectionnelle
    // Oracle (DBA_USERS) x POSTE_TRAVAIL, pour distinguer NOUVEAU / OPEN /
    // BLOQUE / compte Oracle orphelin (créé par l'ancien système ou un
    // backup, sans configuration POSTE_TRAVAIL) / poste configuré sans
    // compte Oracle (compte perdu lors d'une restauration).
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/{nomUtil}/statut")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStatut(@PathVariable String nomUtil) {
        String upper = nomUtil.toUpperCase();

        String oracleStatus = null;
        try {
            oracleStatus = jdbc.queryForObject(
                "SELECT ACCOUNT_STATUS FROM DBA_USERS WHERE USERNAME = ?", String.class, upper);
        } catch (Exception ignored) {
            // utilisateur Oracle introuvable
        }
        boolean oracleExists = oracleStatus != null;
        boolean posteExists = posteTravailRepo.posteTravailByUsername(upper) != null;

        String etat;
        if (!oracleExists && !posteExists) {
            etat = "NOUVEAU";
        } else if (oracleExists && !posteExists) {
            etat = "ORACLE_ORPHELIN";
        } else if (!oracleExists) {
            etat = "ORACLE_MANQUANT";
        } else if ("OPEN".equals(oracleStatus)) {
            etat = "OPEN";
        } else {
            etat = "BLOQUE";
        }

        Map<String, Object> result = new HashMap<>();
        result.put("nomUtil", upper);
        result.put("oracleExists", oracleExists);
        result.put("oracleStatus", oracleStatus);
        result.put("posteTravailExists", posteExists);
        result.put("etat", etat);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ─────────────────────────────────────────────────────────────
    // POST /poste-travail  — créer/mettre à jour le poste de travail
    // ─────────────────────────────────────────────────────────────
    @PostMapping
    @Transactional
    public ResponseEntity<ApiResponse<PosteTravailDTO>> save(@RequestBody PosteTravailDTO dto) {
        PosteTravail pt = fromDTO(dto);
        PosteTravail saved = posteTravailRepo.save(pt);
        return ResponseEntity.ok(ApiResponse.success(toDTO(saved, true)));
    }

    // ─────────────────────────────────────────────────────────────
    // PUT /poste-travail/{nomUtil}
    // ─────────────────────────────────────────────────────────────
    @PutMapping("/{nomUtil}")
    @Transactional
    public ResponseEntity<ApiResponse<PosteTravailDTO>> update(
            @PathVariable String nomUtil,
            @RequestBody PosteTravailDTO dto) {
        dto.setNomUtil(nomUtil.toUpperCase());
        PosteTravail pt = fromDTO(dto);
        PosteTravail saved = posteTravailRepo.save(pt);
        return ResponseEntity.ok(ApiResponse.success(toDTO(saved, true)));
    }

    // ─────────────────────────────────────────────────────────────
    // DELETE /poste-travail/{nomUtil}
    // ─────────────────────────────────────────────────────────────
    @DeleteMapping("/{nomUtil}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String nomUtil) {
        String upper = nomUtil.toUpperCase();
        // DELETE via JdbcTemplate : évite le bug Hibernate deleteBy... sur clé composite nullable
        // (voir saveDetails / saveMenus / copieDroits — session du 2026-07-23)
        jdbc.update("DELETE FROM DETAIL_POSTE_TRAVAIL WHERE NOM_UTIL = ?", upper);
        jdbc.update("DELETE FROM MENU_POSTE_TRAVAIL WHERE NOM_UTIL = ?", upper);
        posteTravailRepo.deleteById(upper);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/{nomUtil}/details  — onglet Intermédiaires et Produits
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/{nomUtil}/details")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDetails(@PathVariable String nomUtil) {
        String upper = nomUtil.toUpperCase();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT NOM_UTIL, CODEINTE, CODEBRAN, CODECATE, VALI__AN, VALI__AV, STOCATTE, CLASCATE, DECLSINI " +
                "FROM DETAIL_POSTE_TRAVAIL WHERE NOM_UTIL = ?", upper);

            Set<Integer> codesInte = rows.stream()
                .map(r -> r.get("CODEINTE") != null ? ((Number) r.get("CODEINTE")).intValue() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
            Map<Integer, String> inteMap = codesInte.isEmpty() ? Map.of() :
                intermediaireRepo.findAllById(codesInte).stream()
                    .collect(Collectors.toMap(
                        i -> i.getCodeInte(),
                        i -> i.getRaiSocIn() != null ? i.getRaiSocIn() : "",
                        (a, b) -> a
                    ));

            Set<Short> codesBranD = rows.stream()
                .map(r -> r.get("CODEBRAN") != null ? ((Number) r.get("CODEBRAN")).shortValue() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
            Map<Integer, String> branMapD = codesBranD.isEmpty() ? Map.of() :
                brancheRepo.findAllById(codesBranD).stream()
                    .collect(Collectors.toMap(
                        b -> (int) b.getCodebran(),
                        b -> b.getLibebran() != null ? b.getLibebran() : "",
                        (a, b) -> a
                    ));

            List<Map<String, Object>> result = rows.stream().map(r -> {
                Map<String, Object> m = new HashMap<>();
                m.put("nomUtil",  r.get("NOM_UTIL"));
                Integer ci = r.get("CODEINTE") != null ? ((Number) r.get("CODEINTE")).intValue() : null;
                Integer cb = r.get("CODEBRAN") != null ? ((Number) r.get("CODEBRAN")).intValue() : null;
                Integer cc = r.get("CODECATE") != null ? ((Number) r.get("CODECATE")).intValue() : null;
                m.put("codeInte", ci);
                m.put("codeBran", cb);
                m.put("codecate", cc);
                m.put("valiAn",   r.get("VALI__AN"));
                m.put("valiAv",   r.get("VALI__AV"));
                m.put("stocAtte", r.get("STOCATTE"));
                m.put("clascate", r.get("CLASCATE"));
                m.put("declsini", r.get("DECLSINI"));
                if (ci != null) m.put("libeInte", inteMap.get(ci));
                if (cb != null) m.put("libeBran", branMapD.get(cb));
                return m;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Erreur getDetails pour {}: {}", upper, e.getMessage(), e);
            return ResponseEntity.ok(ApiResponse.error("Erreur chargement détails : " + e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // POST /poste-travail/{nomUtil}/details/batch  — sauvegarder tous les détails
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/{nomUtil}/details/batch")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> saveDetails(
            @PathVariable String nomUtil,
            @RequestBody List<Map<String, Object>> rows) {
        String upper = nomUtil.toUpperCase();
        // DELETE via JdbcTemplate : évite le bug Hibernate "attempt to create delete event with
        // null entity" — deleteByIdNomUtil() charge les entités puis les remove() une à une, et
        // Hibernate matérialise une entité null dès qu'un composant de l'@EmbeddedId (codeInte/codecate) est null.
        jdbc.update("DELETE FROM DETAIL_POSTE_TRAVAIL WHERE NOM_UTIL = ?", upper);
        List<DetailPosteTravail> toSave = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            DetailPosteTravailId id = new DetailPosteTravailId(
                upper,
                toInt(row.get("codeInte")),
                toInt(row.get("codeBran")),
                toInt(row.get("codecate"))
            );
            DetailPosteTravail d = new DetailPosteTravail(id);
            d.setValiAn(toString(row.get("valiAn"), "O"));
            d.setValiAv(toString(row.get("valiAv"), "O"));
            d.setStocAtte(toString(row.get("stocAtte"), null));
            toSave.add(d);
        }
        detailRepo.saveAll(toSave);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/menus-profil/{codeprof}  — menus hérités
    // d'un profil (MENU_PROFIL_USER), pour pré-remplir l'onglet "Accès aux menus"
    // quand l'admin choisit un Profil Principal. Même forme que GET .../menus.
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/menus-profil/{codeprof}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMenusProfil(@PathVariable Integer codeprof) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT m.CODEBRAN, b.LIBEBRAN, " +
                "  m.CODEMENU, mo.DESIMENU AS LIBEMENU, " +
                "  m.CODEMODU, mm.DESIMODU AS LIBEMODU, " +
                "  m.CODEOPTI, op.DESIOPTI AS LIBEOPTI, " +
                "  m.CODSOUOP, so.DESIOPTI AS LIBESOUOP " +
                "FROM MENU_PROFIL_USER m " +
                "LEFT JOIN BRANCHE b ON b.CODEBRAN = m.CODEBRAN " +
                "LEFT JOIN MENU_ORASS mo ON mo.CODEMENU = m.CODEMENU AND mo.CODELANG = 'FR' " +
                "LEFT JOIN MODULE_MENU_ORASS mm ON mm.CODEMENU = m.CODEMENU AND mm.CODEMODU = m.CODEMODU AND mm.CODELANG = 'FR' " +
                "LEFT JOIN OPTION_MENU_ORASS op ON op.CODEMENU = m.CODEMENU AND op.CODEMODU = m.CODEMODU AND op.CODEOPTI = m.CODEOPTI AND op.CODELANG = 'FR' " +
                "LEFT JOIN OPTION_MENU_ORASS so ON so.CODEMENU = m.CODEMENU AND so.CODEMODU = m.CODEMODU AND so.CODEOPTI = m.CODSOUOP AND so.CODELANG = 'FR' " +
                "WHERE m.CODEPROF = ? " +
                "ORDER BY m.CODEBRAN NULLS FIRST, m.CODEMENU, m.CODEMODU NULLS FIRST, m.CODEOPTI NULLS FIRST, m.CODSOUOP NULLS FIRST",
                codeprof);

            List<Map<String, Object>> result = rows.stream().map(r -> {
                Map<String, Object> m = new HashMap<>();
                m.put("codeBran", r.get("CODEBRAN") != null ? ((Number) r.get("CODEBRAN")).intValue() : null);
                m.put("libeBran", r.get("LIBEBRAN"));
                m.put("codeMenu", r.get("CODEMENU"));
                m.put("libeMenu", r.get("LIBEMENU"));
                m.put("codeModu", r.get("CODEMODU"));
                m.put("libeModu", r.get("LIBEMODU"));
                m.put("codeOpti", r.get("CODEOPTI"));
                m.put("libeOpti", r.get("LIBEOPTI"));
                m.put("codSouOp", r.get("CODSOUOP"));
                m.put("libeSouOp", r.get("LIBESOUOP"));
                return m;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Erreur getMenusProfil pour {}: {}", codeprof, e.getMessage(), e);
            return ResponseEntity.ok(ApiResponse.success(List.of()));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/{nomUtil}/menus  — onglet Accès aux menus
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/{nomUtil}/menus")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMenus(@PathVariable String nomUtil) {
        String upper = nomUtil.toUpperCase();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT m.NOM_UTIL, m.CODEBRAN, b.LIBEBRAN, " +
                "  m.CODEMENU, mo.DESIMENU AS LIBEMENU, " +
                "  m.CODEMODU, mm.DESIMODU AS LIBEMODU, " +
                "  m.CODEOPTI, op.DESIOPTI AS LIBEOPTI, " +
                "  m.CODSOUOP, so.DESIOPTI AS LIBESOUOP " +
                "FROM MENU_POSTE_TRAVAIL m " +
                "LEFT JOIN BRANCHE b ON b.CODEBRAN = m.CODEBRAN " +
                "LEFT JOIN MENU_ORASS mo ON mo.CODEMENU = m.CODEMENU AND mo.CODELANG = 'FR' " +
                "LEFT JOIN MODULE_MENU_ORASS mm ON mm.CODEMENU = m.CODEMENU AND mm.CODEMODU = m.CODEMODU AND mm.CODELANG = 'FR' " +
                "LEFT JOIN OPTION_MENU_ORASS op ON op.CODEMENU = m.CODEMENU AND op.CODEMODU = m.CODEMODU AND op.CODEOPTI = m.CODEOPTI AND op.CODELANG = 'FR' " +
                "LEFT JOIN OPTION_MENU_ORASS so ON so.CODEMENU = m.CODEMENU AND so.CODEMODU = m.CODEMODU AND so.CODEOPTI = m.CODSOUOP AND so.CODELANG = 'FR' " +
                "WHERE m.NOM_UTIL = ? " +
                "ORDER BY m.CODEBRAN NULLS FIRST, m.CODEMENU, m.CODEMODU NULLS FIRST, m.CODEOPTI NULLS FIRST, m.CODSOUOP NULLS FIRST",
                upper);

            List<Map<String, Object>> result = rows.stream().map(r -> {
                Map<String, Object> m = new HashMap<>();
                m.put("nomUtil",  r.get("NOM_UTIL"));
                m.put("codeBran", r.get("CODEBRAN") != null ? ((Number) r.get("CODEBRAN")).intValue() : null);
                m.put("libeBran", r.get("LIBEBRAN"));
                m.put("codeMenu", r.get("CODEMENU"));
                m.put("libeMenu", r.get("LIBEMENU"));
                m.put("codeModu", r.get("CODEMODU"));
                m.put("libeModu", r.get("LIBEMODU"));
                m.put("codeOpti", r.get("CODEOPTI"));
                m.put("libeOpti", r.get("LIBEOPTI"));
                m.put("codSouOp", r.get("CODSOUOP"));
                m.put("libeSouOp", r.get("LIBESOUOP"));
                return m;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Erreur getMenus pour {}: {}", upper, e.getMessage(), e);
            return ResponseEntity.ok(ApiResponse.error("Erreur chargement menus : " + e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // POST /poste-travail/{nomUtil}/menus/batch
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/{nomUtil}/menus/batch")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> saveMenus(
            @PathVariable String nomUtil,
            @RequestBody List<Map<String, Object>> rows) {
        String upper = nomUtil.toUpperCase();
        // DELETE via JdbcTemplate : même bug Hibernate que deleteByIdNomUtil (clé composite nullable)
        jdbc.update("DELETE FROM MENU_POSTE_TRAVAIL WHERE NOM_UTIL = ?", upper);
        List<MenuPosteTravail> toSave = rows.stream().map(row -> {
            MenuPosteTravailId id = new MenuPosteTravailId(
                upper,
                toLong(row.get("codeBran")),
                toString(row.get("codeMenu"), ""),
                toString(row.get("codeModu"), null),
                toString(row.get("codeOpti"), null),
                toString(row.get("codSouOp"), null)
            );
            return new MenuPosteTravail(id);
        }).collect(Collectors.toList());
        menuRepo.saveAll(toSave);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/profils
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/profils")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getProfils() {
        List<Map<String, Object>> profils = profilRepo.findAllOrdered().stream().map(p -> {
            Map<String, Object> m = new HashMap<>();
            m.put("code",  p.getCodeprof());
            m.put("libe",  p.getLibeprof());
            return m;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(profils));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/branches
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/branches")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getBranches() {
        List<Map<String, Object>> branches = brancheRepo.findAllOrdered().stream().map(b -> {
            Map<String, Object> m = new HashMap<>();
            m.put("code", b.getCodebran());
            m.put("libe", b.getLibebran());
            return m;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(branches));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/intermediaires?search=X
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/intermediaires")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getIntermediaires(
            @RequestParam(required = false, defaultValue = "") String search) {
        try {
            String s = search.trim().toUpperCase();
            List<Map<String, Object>> rows;
            if (s.isEmpty()) {
                rows = jdbc.queryForList(
                    "SELECT CODEINTE, RAISOCIN FROM INTERMEDIAIRE WHERE ROWNUM <= 30 ORDER BY CODEINTE");
            } else {
                rows = jdbc.queryForList(
                    "SELECT CODEINTE, RAISOCIN FROM INTERMEDIAIRE " +
                    "WHERE ROWNUM <= 30 AND (TO_CHAR(CODEINTE) LIKE ? OR UPPER(RAISOCIN) LIKE ?) " +
                    "ORDER BY CODEINTE",
                    s + "%", "%" + s + "%");
            }
            List<Map<String, Object>> result = rows.stream().map(r -> {
                Map<String, Object> m = new HashMap<>();
                m.put("code", r.get("CODEINTE") != null ? ((Number) r.get("CODEINTE")).intValue() : null);
                m.put("libe", r.get("RAISOCIN"));
                return m;
            }).collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Erreur getIntermediaires: {}", e.getMessage());
            return ResponseEntity.ok(ApiResponse.success(List.of()));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/categories?codebran=X
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/categories")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getCategories(
            @RequestParam(required = false) Integer codebran) {
        try {
            List<Map<String, Object>> rows;
            if (codebran != null) {
                rows = jdbc.queryForList(
                    "SELECT CODECATE, LIBECATE FROM CATEGORIE WHERE CODEBRAN = ? ORDER BY CODECATE",
                    codebran);
            } else {
                rows = jdbc.queryForList(
                    "SELECT CODECATE, LIBECATE FROM CATEGORIE WHERE ROWNUM <= 50 ORDER BY CODECATE");
            }
            List<Map<String, Object>> result = rows.stream().map(r -> {
                Map<String, Object> m = new HashMap<>();
                m.put("code", r.get("CODECATE") != null ? ((Number) r.get("CODECATE")).intValue() : null);
                m.put("libe", r.get("LIBECATE"));
                return m;
            }).collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Erreur getCategories: {}", e.getMessage());
            return ResponseEntity.ok(ApiResponse.success(List.of()));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/modules-menu?codemenu=X  — pour l'onglet
    // "Accès aux menus" : liste des CODEMODU disponibles pour un CODEMENU donné.
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/modules-menu")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getModulesMenu(
            @RequestParam String codemenu) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT DISTINCT CODEMODU, DESIMODU FROM MODULE_MENU_ORASS WHERE CODEMENU = ? ORDER BY CODEMODU",
                codemenu);
            List<Map<String, Object>> result = rows.stream().map(r -> {
                Map<String, Object> m = new HashMap<>();
                m.put("code", r.get("CODEMODU"));
                m.put("libe", r.get("DESIMODU"));
                return m;
            }).collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Erreur getModulesMenu: {}", e.getMessage());
            return ResponseEntity.ok(ApiResponse.success(List.of()));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/options-menu?codemenu=X&codemodu=Y  — pour
    // l'onglet "Accès aux menus" : liste des CODEOPTI disponibles (utilisée pour
    // les colonnes Option ET Sous Option, qui référencent la même table).
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/options-menu")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getOptionsMenu(
            @RequestParam String codemenu, @RequestParam String codemodu) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT DISTINCT CODEOPTI, DESIOPTI FROM OPTION_MENU_ORASS " +
                "WHERE CODEMENU = ? AND CODEMODU = ? ORDER BY CODEOPTI",
                codemenu, codemodu);
            List<Map<String, Object>> result = rows.stream().map(r -> {
                Map<String, Object> m = new HashMap<>();
                m.put("code", r.get("CODEOPTI"));
                m.put("libe", r.get("DESIOPTI"));
                return m;
            }).collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Erreur getOptionsMenu: {}", e.getMessage());
            return ResponseEntity.ok(ApiResponse.success(List.of()));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/connectes  — utilisateurs Oracle connectés
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/connectes")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getConnectes() {
        try {
            String sql = "SELECT USERNAME, ACCOUNT_STATUS, LAST_LOGIN FROM DBA_USERS " +
                         "WHERE ACCOUNT_STATUS = 'OPEN' ORDER BY USERNAME";
            List<Map<String, Object>> rows = jdbc.queryForList(sql);
            return ResponseEntity.ok(ApiResponse.success(rows));
        } catch (Exception e) {
            log.warn("Impossible de lire DBA_USERS: {}", e.getMessage());
            // Fallback: lire depuis POSTE_TRAVAIL
            List<Map<String, Object>> fallback = posteTravailRepo.findAll().stream().map(p -> {
                Map<String, Object> m = new HashMap<>();
                m.put("USERNAME", p.getNomUtil());
                m.put("ACCOUNT_STATUS", "OPEN");
                return m;
            }).collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.success(fallback));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // DEBUG TEMPORAIRE — à supprimer après diagnostic du modèle de droits
    // GET /poste-travail/debug/menu-profil/{codeprof}/{codemenu}
    // GET /poste-travail/debug/menu-poste/{nomUtil}/{codemenu}
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/debug/roles/{name}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> debugRoles(@PathVariable String name) {
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT * FROM DBA_ROLES WHERE ROLE LIKE ?", "%" + name.toUpperCase() + "%");
        return ResponseEntity.ok(ApiResponse.success(rows));
    }

    @GetMapping("/debug/menu-profil/{codeprof}/{codemenu}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> debugMenuProfil(
            @PathVariable Integer codeprof, @PathVariable String codemenu) {
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT * FROM ORASSADM.MENU_PROFIL_USER WHERE CODEPROF = ? AND CODEMENU = ? ORDER BY CODEMODU",
            codeprof, codemenu);
        return ResponseEntity.ok(ApiResponse.success(rows));
    }

    @GetMapping("/debug/menu-poste/{nomUtil}/{codemenu}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> debugMenuPoste(
            @PathVariable String nomUtil, @PathVariable String codemenu) {
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT * FROM ORASSADM.MENU_POSTE_TRAVAIL WHERE NOM_UTIL = ? AND CODEMENU = ? ORDER BY CODEMODU",
            nomUtil.toUpperCase(), codemenu);
        return ResponseEntity.ok(ApiResponse.success(rows));
    }

    // ─────────────────────────────────────────────────────────────
    // POST /poste-travail/oracle-user  — créer utilisateur Oracle (bouton Génération)
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/oracle-user")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createOracleUser(
            @RequestBody Map<String, Object> req) {
        String username = toString(req.get("username"), "").toUpperCase().trim();
        String password = toString(req.get("password"), "").toUpperCase().trim();
        String tablespace = toString(req.get("tablespace"), "USERS");
        String tempTablespace = toString(req.get("tempTablespace"), "TEMP");
        String profil = toString(req.get("profil"), "DEFAULT");
        boolean possibiliteCreation = Boolean.TRUE.equals(req.get("possibiliteCreation"));

        if (username.isEmpty() || password.isEmpty()) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Nom utilisateur et mot de passe obligatoires", "VALIDATION_ERROR"));
        }

        try {
            // Vérifier si l'utilisateur Oracle existe déjà
            String checkSql = "SELECT COUNT(*) FROM DBA_USERS WHERE USERNAME = ?";
            Integer count = jdbc.queryForObject(checkSql, Integer.class, username);
            if (count != null && count > 0) {
                return ResponseEntity.badRequest()
                    .body(ApiResponse.error("L'utilisateur Oracle '" + username + "' existe déjà", "USER_EXISTS"));
            }

            // Créer l'utilisateur Oracle
            jdbc.execute(String.format(
                "CREATE USER %s IDENTIFIED BY %s DEFAULT TABLESPACE %s TEMPORARY TABLESPACE %s PROFILE %s ACCOUNT UNLOCK",
                username, password, tablespace, tempTablespace, profil
            ));
            // Droits de connexion — le rôle Oracle "ORASSADM" n'existe pas dans cette base
            // (confirmé via DBA_ROLES) et n'est de toute façon pas nécessaire : ce compte
            // sert uniquement à valider les identifiants au login (tryOracleLogin, connexion
            // ponctuelle refermée aussitôt) — toutes les requêtes métier passent par le pool
            // de connexion partagé de l'application, jamais par la session de cet utilisateur.
            jdbc.execute("GRANT CONNECT TO " + username);

            if (possibiliteCreation) {
                jdbc.execute("GRANT CREATE USER TO " + username);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("username", username);
            result.put("status", "CREATED");
            return ResponseEntity.ok(ApiResponse.success(result));

        } catch (Exception e) {
            log.error("Erreur création utilisateur Oracle {}: {}", username, e.getMessage());
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Erreur création Oracle: " + e.getMessage(), "ORACLE_ERROR"));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // POST /poste-travail/oracle-user/unlock  — débloquer / réinitialiser
    // un compte Oracle existant (LOCKED, EXPIRED...). Impacte les deux
    // portails de connexion (ESPHERE hybride et PAYLOAD Oracle direct),
    // puisqu'ils s'appuient tous deux sur le même compte DBA_USERS.
    // ─────────────────────────────────────────────────────────────
    private static final java.util.regex.Pattern ORACLE_USERNAME_PATTERN =
        java.util.regex.Pattern.compile("^[A-Z][A-Z0-9_]{0,29}$");
    private static final java.util.regex.Pattern ORACLE_PASSWORD_PATTERN =
        java.util.regex.Pattern.compile("^[^'\";\\s]{1,30}$");

    @PostMapping("/oracle-user/unlock")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> unlockOracleUser(
            @RequestBody Map<String, Object> req) {
        String username = toString(req.get("username"), "").toUpperCase().trim();
        String newPassword = toString(req.get("newPassword"), null);

        if (username.isEmpty() || !ORACLE_USERNAME_PATTERN.matcher(username).matches()) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Nom utilisateur Oracle invalide", "VALIDATION_ERROR"));
        }
        if (newPassword != null && !ORACLE_PASSWORD_PATTERN.matcher(newPassword).matches()) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Mot de passe invalide (pas d'espace ni de guillemet, 30 caractères max)", "VALIDATION_ERROR"));
        }

        String status;
        try {
            status = jdbc.queryForObject(
                "SELECT ACCOUNT_STATUS FROM DBA_USERS WHERE USERNAME = ?", String.class, username);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Utilisateur Oracle introuvable : " + username, "USER_NOT_FOUND"));
        }

        boolean expired = status != null && status.contains("EXPIRED");
        boolean locked = status != null && status.contains("LOCKED");

        if (expired && (newPassword == null || newPassword.isBlank())) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                "Le compte est EXPIRED : un nouveau mot de passe est obligatoire pour le débloquer", "PASSWORD_REQUIRED"));
        }

        try {
            if (newPassword != null && !newPassword.isBlank()) {
                jdbc.execute(String.format(
                    "ALTER USER %s IDENTIFIED BY %s ACCOUNT UNLOCK", username, newPassword));
            } else if (locked) {
                jdbc.execute("ALTER USER " + username + " ACCOUNT UNLOCK");
            }

            String newStatus = jdbc.queryForObject(
                "SELECT ACCOUNT_STATUS FROM DBA_USERS WHERE USERNAME = ?", String.class, username);

            Map<String, Object> result = new HashMap<>();
            result.put("username", username);
            result.put("status", newStatus);
            return ResponseEntity.ok(ApiResponse.success("Compte débloqué : " + newStatus, result));

        } catch (Exception e) {
            log.error("Erreur déblocage utilisateur Oracle {}: {}", username, e.getMessage());
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Erreur lors du déblocage : " + e.getMessage(), "ORACLE_ERROR"));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // POST /poste-travail/copie-droits  — copier droits d'un user vers un autre
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/copie-droits")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> copieDroits(@RequestBody Map<String, Object> req) {
        String source = toString(req.get("source"), "").toUpperCase();
        String cible  = toString(req.get("cible"),  "").toUpperCase();
        if (source.isEmpty() || cible.isEmpty()) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Utilisateur source et cible obligatoires", "VALIDATION_ERROR"));
        }
        PosteTravail ptSource = posteTravailRepo.posteTravailByUsername(source);
        PosteTravail ptCible  = posteTravailRepo.posteTravailByUsername(cible);

        // Cible absente de POSTE_TRAVAIL : on ne l'invente pas — l'Intermédiaire doit
        // avoir été explicitement renseigné par l'admin dans le formulaire au préalable
        // (règle : demander la saisie à l'utilisateur avant toute opération de validation).
        boolean cibleEtaitAbsente = (ptCible == null);
        if (cibleEtaitAbsente) {
            Integer codeinte = toInt(req.get("codeinte"));
            if (codeinte == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error(
                    "Utilisateur cible introuvable dans POSTE_TRAVAIL : " + cible +
                    " — renseignez d'abord le champ Intermédiaire pour " + cible + " avant de copier des droits",
                    "TARGET_NOT_CONFIGURED"));
            }
            ptCible = new PosteTravail(cible);
            ptCible.setCodeinte(codeinte);
        }

        // Copier les champs d'autorisation seulement si la source existe dans POSTE_TRAVAIL
        if (ptSource != null) {
            ptCible.setCodpropr(ptSource.getCodpropr());
            ptCible.setSuivsini(ptSource.getSuivsini());
            ptCible.setAucrasva(ptSource.getAucrasva());
            ptCible.setCtrimpat(ptSource.getCtrimpat());
            ptCible.setAczoatpr(ptSource.getAczoatpr());
            ptCible.setForinteq(ptSource.getForinteq());
            ptCible.setOusisusi(ptSource.getOusisusi());
            ptCible.setValtecre(ptSource.getValtecre());
            ptCible.setValcomre(ptSource.getValcomre());
            ptCible.setFlagstoc(ptSource.getFlagstoc());
            ptCible.setFordevat(ptSource.getFordevat());
            ptCible.setForintre(ptSource.getForintre());
            ptCible.setFlagfoia(ptSource.getFlagfoia());
            ptCible.setAutaccbe(ptSource.getAutaccbe());
            ptCible.setDevarapp(ptSource.getDevarapp());
            ptCible.setRecutech(ptSource.getRecutech());
            ptCible.setTauencco(ptSource.getTauencco());
            posteTravailRepo.save(ptCible);
        } else if (cibleEtaitAbsente) {
            // Toujours persister la fiche de base (nomUtil + codeinte) même sans source valide
            posteTravailRepo.save(ptCible);
            log.warn("Source {} introuvable dans POSTE_TRAVAIL — fiche {} créée avec Intermédiaire seul, copie des détails/menus uniquement", source, cible);
        } else {
            log.warn("Source {} introuvable dans POSTE_TRAVAIL — copie des détails/menus uniquement", source);
        }

        // IMPORTANT : forcer le flush Hibernate ici si la fiche POSTE_TRAVAIL de la cible
        // vient d'être créée. Les jdbc.update() ci-dessous passent par JdbcTemplate, qui
        // n'a aucune visibilité sur les écritures en attente dans la session Hibernate —
        // sans ce flush, l'INSERT de POSTE_TRAVAIL n'est pas encore en base au moment où
        // DETAIL_POSTE_TRAVAIL tente d'y référencer sa clé étrangère (ORA-02291).
        if (cibleEtaitAbsente) {
            posteTravailRepo.flush();
        }

        // Copier les détails via JdbcTemplate (évite le bug Hibernate nullable composite key)
        jdbc.update("DELETE FROM DETAIL_POSTE_TRAVAIL WHERE NOM_UTIL = ?", cible);
        List<Map<String, Object>> sourceDets = jdbc.queryForList(
            "SELECT CODEINTE, CODEBRAN, CODECATE, VALI__AN, VALI__AV, STOCATTE, CLASCATE, DECLSINI " +
            "FROM DETAIL_POSTE_TRAVAIL WHERE NOM_UTIL = ?", source);
        for (Map<String, Object> d : sourceDets) {
            jdbc.update(
                "INSERT INTO DETAIL_POSTE_TRAVAIL (NOM_UTIL, CODEINTE, CODEBRAN, CODECATE, VALI__AN, VALI__AV, STOCATTE, CLASCATE, DECLSINI) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                cible,
                d.get("CODEINTE"), d.get("CODEBRAN"), d.get("CODECATE"),
                d.get("VALI__AN"), d.get("VALI__AV"), d.get("STOCATTE"),
                d.get("CLASCATE"), d.get("DECLSINI")
            );
        }

        // Copier les menus via JdbcTemplate
        jdbc.update("DELETE FROM MENU_POSTE_TRAVAIL WHERE NOM_UTIL = ?", cible);
        List<Map<String, Object>> sourceMenus = jdbc.queryForList(
            "SELECT CODEBRAN, CODEMENU, CODEMODU, CODEOPTI, CODSOUOP " +
            "FROM MENU_POSTE_TRAVAIL WHERE NOM_UTIL = ?", source);
        for (Map<String, Object> m : sourceMenus) {
            jdbc.update(
                "INSERT INTO MENU_POSTE_TRAVAIL (NOM_UTIL, CODEBRAN, CODEMENU, CODEMODU, CODEOPTI, CODSOUOP) " +
                "VALUES (?, ?, ?, ?, ?, ?)",
                cible,
                m.get("CODEBRAN"), m.get("CODEMENU"), m.get("CODEMODU"),
                m.get("CODEOPTI"), m.get("CODSOUOP")
            );
        }

        log.info("Copie droits : {} → {} ({} détails, {} menus)", source, cible, sourceDets.size(), sourceMenus.size());
        return ResponseEntity.ok(ApiResponse.success("Droits copiés : " + sourceDets.size() + " détails, " + sourceMenus.size() + " menus", null));
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/tablespaces  — pour la modal Création
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/tablespaces")
    public ResponseEntity<ApiResponse<List<String>>> getTablespaces() {
        try {
            List<String> ts = jdbc.queryForList(
                "SELECT TABLESPACE_NAME FROM DBA_TABLESPACES ORDER BY TABLESPACE_NAME",
                String.class
            );
            return ResponseEntity.ok(ApiResponse.success(ts));
        } catch (Exception e) {
            // fallback liste statique des tablespaces visibles sur la capture
            return ResponseEntity.ok(ApiResponse.success(
                List.of("ORASS", "ORASS_IX", "SYSAUX", "SYSTEM", "USERS")
            ));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // GET /poste-travail/referentiels/oracle-profils  — pour la clause
    // CREATE USER ... PROFILE de la modal Création. Ce sont des profils Oracle
    // (limites de ressources / politique de mot de passe, DBA_PROFILES) —
    // à ne pas confondre avec les "Profils Utilisateurs" métier (PROFIL_USER)
    // utilisés ailleurs sur cet écran (Profil Principal, MENU_PROFIL_USER...).
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/referentiels/oracle-profils")
    public ResponseEntity<ApiResponse<List<String>>> getOracleProfils() {
        try {
            List<String> profils = jdbc.queryForList(
                "SELECT DISTINCT PROFILE FROM DBA_PROFILES ORDER BY PROFILE",
                String.class
            );
            return ResponseEntity.ok(ApiResponse.success(profils));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.success(List.of("DEFAULT")));
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────
    private PosteTravailDTO toDTO(PosteTravail p, boolean fetchInterme) {
        PosteTravailDTO dto = new PosteTravailDTO();
        dto.setNomUtil(p.getNomUtil());
        dto.setCodeinte(p.getCodeinte());
        dto.setNoefpotr(p.getNoefpotr());
        dto.setEntigest(p.getEntigest());
        dto.setIntgessi(p.getIntgessi());
        dto.setChemword(p.getChemword());
        dto.setNombacat(p.getNombacat());
        dto.setNatuutil(p.getNatuutil());
        dto.setNomimpat(p.getNomimpat());
        dto.setSuivsini(p.getSuivsini());
        dto.setAucrasva(p.getAucrasva());
        dto.setCtrimpat(p.getCtrimpat());
        dto.setAczoatpr(p.getAczoatpr());
        dto.setAbreuser(p.getAbreuser());
        dto.setForinteq(p.getForinteq());
        dto.setOusisusi(p.getOusisusi());
        dto.setForintre(p.getForintre());
        dto.setFlagfoia(p.getFlagfoia());
        dto.setFixerecu(p.getFixerecu());
        dto.setValtecre(p.getValtecre());
        dto.setValcomre(p.getValcomre());
        dto.setFordevat(p.getFordevat());
        dto.setCodelang(p.getCodelang());
        dto.setAgenenca(p.getAgenenca());
        dto.setCaisrece(p.getCaisrece());
        dto.setCaisdepe(p.getCaisdepe());
        dto.setFlagstoc(p.getFlagstoc());
        dto.setAutocomp(p.getAutocomp());
        dto.setAutaccbe(p.getAutaccbe());
        dto.setSitecomp(p.getSitecomp());
        dto.setTauencco(p.getTauencco());
        dto.setDevarapp(p.getDevarapp());
        dto.setCaischeq(p.getCaischeq());
        dto.setRecutech(p.getRecutech());
        dto.setMailuser(p.getMailuser());
        dto.setGsmUser(p.getGsmUser());
        dto.setCondwher(p.getCondwher());
        dto.setCodageba(p.getCodageba());
        dto.setCodbanba(p.getCodbanba());
        dto.setNivvisdo(p.getNivvisdo());
        // Profil
        if (p.getCodpropr() != null) {
            dto.setCodpropr(p.getCodpropr().getCodeprof());
            dto.setLibeProf(p.getCodpropr().getLibeprof());
        }
        if (fetchInterme && p.getCodeinte() != null) {
            try {
                intermediaireRepo.findById(p.getCodeinte()).ifPresent(i -> dto.setLibeInte(i.getRaiSocIn()));
            } catch (Exception ignored) {}
        }
        // Libellés Agence Enca et Entité Comptable
        if (p.getAgenenca() != null) {
            try {
                intermediaireRepo.findById(p.getAgenenca()).ifPresent(i -> dto.setLibeAgenEnca(i.getRaiSocIn()));
            } catch (Exception ignored) {}
        }
        if (p.getSitecomp() != null) {
            try {
                intermediaireRepo.findById(p.getSitecomp()).ifPresent(i -> dto.setLibeSiteComp(i.getRaiSocIn()));
            } catch (Exception ignored) {}
        }
        return dto;
    }

    private PosteTravail fromDTO(PosteTravailDTO dto) {
        PosteTravail p = new PosteTravail(dto.getNomUtil() != null ? dto.getNomUtil().toUpperCase() : null);
        p.setCodeinte(dto.getCodeinte());
        p.setNoefpotr(dto.getNoefpotr());
        p.setEntigest(dto.getEntigest());
        p.setIntgessi(dto.getIntgessi());
        p.setChemword(dto.getChemword());
        p.setNombacat(dto.getNombacat());
        p.setNatuutil(dto.getNatuutil());
        p.setNomimpat(dto.getNomimpat());
        p.setSuivsini(dto.getSuivsini());
        p.setAucrasva(dto.getAucrasva());
        p.setCtrimpat(dto.getCtrimpat());
        p.setAczoatpr(dto.getAczoatpr());
        p.setAbreuser(dto.getAbreuser());
        p.setForinteq(dto.getForinteq());
        p.setOusisusi(dto.getOusisusi());
        p.setForintre(dto.getForintre());
        p.setFlagfoia(dto.getFlagfoia());
        p.setFixerecu(dto.getFixerecu());
        p.setValtecre(dto.getValtecre());
        p.setValcomre(dto.getValcomre());
        p.setFordevat(dto.getFordevat());
        p.setCodelang(dto.getCodelang());
        p.setAgenenca(dto.getAgenenca());
        p.setCaisrece(dto.getCaisrece());
        p.setCaisdepe(dto.getCaisdepe());
        p.setFlagstoc(dto.getFlagstoc());
        p.setAutocomp(dto.getAutocomp());
        p.setAutaccbe(dto.getAutaccbe());
        p.setSitecomp(dto.getSitecomp());
        p.setTauencco(dto.getTauencco());
        p.setDevarapp(dto.getDevarapp());
        p.setCaischeq(dto.getCaischeq());
        p.setRecutech(dto.getRecutech());
        p.setMailuser(dto.getMailuser());
        p.setGsmUser(dto.getGsmUser());
        p.setCondwher(dto.getCondwher());
        p.setCodageba(dto.getCodageba());
        p.setCodbanba(dto.getCodbanba());
        p.setNivvisdo(dto.getNivvisdo());
        if (dto.getCodpropr() != null) {
            p.setCodpropr(profilRepo.findById(dto.getCodpropr()).orElse(null));
        }
        return p;
    }

    private Integer toInt(Object v) {
        if (v == null) return null;
        if (v instanceof Number) return ((Number) v).intValue();
        try { return Integer.parseInt(v.toString()); } catch (Exception e) { return null; }
    }

    private Long toLong(Object v) {
        if (v == null) return null;
        if (v instanceof Number) return ((Number) v).longValue();
        try { return Long.parseLong(v.toString()); } catch (Exception e) { return null; }
    }

    private String toString(Object v, String def) {
        if (v == null) return def;
        String s = v.toString().trim();
        return s.isEmpty() ? def : s;
    }
}
