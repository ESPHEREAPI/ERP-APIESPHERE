package com.esphere.webservicecron.controller;

import com.esphere.webservicecron.dto.response.*;
import com.esphere.webservicecron.service.AdminAuthService;
import com.esphere.webservicecron.service.BlockagePoliceService;
import com.esphere.webservicecron.service.ConsultationService;
import com.esphere.webservicecron.service.GestionUtilisateurService;
import com.esphere.webservicecron.service.HistoriqueSynchronisationService;
import com.esphere.webservicecron.service.PoliceStatusService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Vues HTML (Thymeleaf + Bootstrap) du dashboard de pilotage manuel et de
 * supervision des synchronisations webservice-cron. Les actions (boutons
 * "Lancer") appellent en AJAX les endpoints REST existants sous /webservice/*
 * (voir SynchronisationController) — ce controller ne fait que du rendu.
 */
@Controller
@RequestMapping("/webservice/dashboard")
@RequiredArgsConstructor
public class WebDashboardController {

    private static final String[] TYPES_HISTORIQUE = {
            "ADHERENT", "AYANT_DROIT", "TAUX_PRESTATION",
            "DESACTIVATION_ADHERENT", "DESACTIVATION_AYANT_DROIT"
    };

    private final HistoriqueSynchronisationService historiqueSynchronisationService;
    private final PoliceStatusService policeStatusService;
    private final ConsultationService consultationService;
    private final AdminAuthService adminAuthService;
    private final BlockagePoliceService blockagePoliceService;
    private final GestionUtilisateurService gestionUtilisateurService;
    private final com.esphere.webservicecron.repository.GestionActionHistoryRepository gestionActionHistoryRepository;

    // GET /webservice/dashboard ou /webservice/dashboard/  →  vue d'ensemble
    @GetMapping({"", "/"})
    public String dashboard(Model model) {
        DashboardStatsResponse stats = historiqueSynchronisationService.obtenirStatistiquesDashboard();
        model.addAttribute("stats", stats);
        model.addAttribute("pageActive", "dashboard");
        return "dashboard";
    }

    // GET /webservice/dashboard/declenchement  →  déclenchement manuel par endpoint
    @GetMapping("/declenchement")
    public String declenchement(Model model) {
        model.addAttribute("pageActive", "declenchement");
        return "declenchement";
    }

    // GET /webservice/dashboard/historique  →  historique paginé et filtrable
    @GetMapping("/historique")
    public String historique(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String declencheur,
            @RequestParam(required = false) String police,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime dateDebut,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime dateFin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Model model) {

        String typeFiltre = (type != null && !type.isBlank()) ? type.trim() : null;
        String declencheurFiltre = (declencheur != null && !declencheur.isBlank()) ? declencheur.trim() : null;
        String policeFiltre = (police != null && !police.isBlank()) ? police.trim() : null;

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "dateDebut"));
        PageResponse<HistoriqueSyncResponse> resultat = historiqueSynchronisationService
                .rechercherHistorique(typeFiltre, declencheurFiltre, policeFiltre, dateDebut, dateFin, pageable);

        model.addAttribute("resultat", resultat);
        model.addAttribute("types", TYPES_HISTORIQUE);
        model.addAttribute("typeSelectionne", typeFiltre);
        model.addAttribute("declencheurSelectionne", declencheurFiltre);
        model.addAttribute("policeSelectionnee", policeFiltre);
        model.addAttribute("dateDebut", dateDebut);
        model.addAttribute("dateFin", dateFin);
        model.addAttribute("pageActive", "historique");
        return "historique";
    }

    // GET /webservice/dashboard/historique/{id}  →  détail d'une exécution
    @GetMapping("/historique/{id}")
    public String historiqueDetail(@PathVariable Long id, Model model) {
        HistoriqueSyncResponse detail = historiqueSynchronisationService.obtenirDetail(id);
        model.addAttribute("detail", detail);
        model.addAttribute("pageActive", "historique");
        return "historique-detail";
    }

    // GET /webservice/dashboard/police[?police=...]  →  fiche d'état d'une police
    @GetMapping("/police")
    public String policeStatus(@RequestParam(required = false) String police, Model model) {
        model.addAttribute("policeRecherchee", police);
        model.addAttribute("pageActive", "police");

        if (police != null && !police.isBlank()) {
            PoliceStatusResponse statut = policeStatusService.obtenirStatut(police.trim());
            model.addAttribute("statut", statut);
            model.addAttribute("introuvable", statut == null);
        }
        return "police";
    }

    // GET /webservice/dashboard/polices  →  vue d'ensemble de toutes les polices
    @GetMapping("/polices")
    public String toutesLesPolices(@RequestParam(defaultValue = "") String q, Model model) {
        var polices = policeStatusService.obtenirToutesLesPolices();
        String recherche = normaliserRecherchePolice(q.strip());
        model.addAttribute("totalPolices", polices.size());
        model.addAttribute("q", q.strip());
        model.addAttribute("polices", recherche.isEmpty() ? polices : polices.stream()
                .filter(p -> normaliserRecherchePolice(p.getPolice()).contains(recherche)
                        || normaliserRecherchePolice(p.getSouscripteur()).contains(recherche))
                .toList());
        model.addAttribute("pageActive", "polices");
        return "polices";
    }

    private static String normaliserRecherchePolice(String valeur) {
        return valeur == null ? "" : java.text.Normalizer.normalize(valeur, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(java.util.Locale.ROOT);
    }

    // GET /webservice/dashboard/adherents
    @GetMapping("/adherents")
    public String adherents(
            @RequestParam(required = false) String police,
            @RequestParam(required = false) String statut,
            @RequestParam(required = false) String recherche,
            @RequestParam(required = false) Double tauxMin,
            @RequestParam(required = false) Double tauxMax,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            Model model) {

        model.addAttribute("listePolices", consultationService.obtenirListePolices());
        model.addAttribute("policeSelectionnee", police);
        model.addAttribute("statutSelectionne", statut);
        model.addAttribute("recherche", recherche);
        model.addAttribute("tauxMin", tauxMin);
        model.addAttribute("tauxMax", tauxMax);
        model.addAttribute("pageActive", "adherents");

        if (police != null && !police.isBlank()) {
            Pageable pageable = PageRequest.of(page, size);
            PageResponse<AdherentListResponse> resultat = consultationService
                    .rechercherAdherents(police.trim(), statut, recherche, tauxMin, tauxMax, pageable);
            model.addAttribute("souscripteurPolice", consultationService.obtenirSouscripteurPolice(police.trim()));
            model.addAttribute("resultat", resultat);
        }
        return "adherents";
    }

    // GET /webservice/dashboard/adherents/{codeAdherent}  →  fiche détail adhérent (page)
    @GetMapping("/adherents/{codeAdherent}")
    public String adherentDetail(@PathVariable String codeAdherent, Model model) {
        model.addAttribute("detail", consultationService.obtenirDetailAdherent(codeAdherent).orElse(null));
        model.addAttribute("pageActive", "adherents");
        return "adherent-detail";
    }

    // GET /webservice/dashboard/adherents/{codeAdherent}/json  →  données pour la modale
    @GetMapping(value = "/adherents/{codeAdherent}/json", produces = "application/json")
    @org.springframework.web.bind.annotation.ResponseBody
    public AdherentDetailResponse adherentDetailJson(@PathVariable String codeAdherent) {
        return consultationService.obtenirDetailAdherent(codeAdherent).orElse(null);
    }

    // GET /webservice/dashboard/adherents/search?police=X&q=Y  →  liste JSON pour gestion
    @GetMapping(value = "/adherents/search", produces = "application/json")
    @ResponseBody
    public java.util.List<AdherentListResponse> rechercherAdherentsJson(
            @RequestParam String police,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "100") int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return consultationService.rechercherAdherents(police.trim(), null, q, null, null, pageable).getContenu();
    }

    private static final String[] TYPES_ACTION_GESTION = {
            "BLOCAGE_POLICE", "DEBLOCAGE_POLICE", "DESACTIVATION_ADHERENT", "REACTIVATION_ADHERENT"
    };

    // GET /webservice/dashboard/gestion  →  page gestion blocage/désactivation
    @GetMapping("/gestion")
    public String gestion(
            @RequestParam(required = false) String typeAction,
            @RequestParam(required = false) String operateur,
            @RequestParam(required = false) String policeHisto,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime dateDebut,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime dateFin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {

        model.addAttribute("listePolices", consultationService.obtenirListePolices());
        model.addAttribute("pageActive", "gestion");
        model.addAttribute("typesAction", TYPES_ACTION_GESTION);

        String typeFiltre = (typeAction != null && !typeAction.isBlank()) ? typeAction.trim() : null;
        String operateurFiltre = (operateur != null && !operateur.isBlank()) ? operateur.trim() : null;
        String policeFiltre = (policeHisto != null && !policeHisto.isBlank()) ? policeHisto.trim() : null;
        if (dateDebut != null && dateFin == null) dateFin = LocalDateTime.now();
        if (dateFin != null && dateDebut == null) dateDebut = LocalDateTime.of(2000, 1, 1, 0, 0);

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "dateAction"));
        var historiqueActions = gestionActionHistoryRepository.rechercherAvecFiltres(
                typeFiltre, operateurFiltre, policeFiltre, dateDebut, dateFin, pageable);

        model.addAttribute("historiqueActions", historiqueActions);
        model.addAttribute("typeActionSelectionne", typeFiltre);
        model.addAttribute("operateurFiltre", operateurFiltre);
        model.addAttribute("policeHistoFiltre", policeFiltre);
        model.addAttribute("dateDebut", dateDebut);
        model.addAttribute("dateFin", dateFin);
        return "gestion";
    }

    // POST /webservice/dashboard/gestion/bloquer  →  bloquer une police (AJAX)
    @PostMapping(value = "/gestion/bloquer", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> bloquerPolice(
            @RequestParam String police,
            @RequestParam String raison,
            @RequestParam String login,
            @RequestParam String motDePasse) {

        return adminAuthService.authentifier(login, motDePasse)
                .map(admin -> {
                    BlockagePoliceService.ResultatBlocage r =
                            blockagePoliceService.bloquerPolice(police, admin.login(), raison);
                    return ResponseEntity.ok(Map.<String, Object>of(
                            "ok", true,
                            "message", r.adherentsTouches() + " adherent(s) et "
                                    + r.ayantsDroitTouches() + " ayant(s) droit bloques.",
                            "adherents", r.adherentsTouches(),
                            "ayantsDroit", r.ayantsDroitTouches()
                    ));
                })
                .orElse(ResponseEntity.status(401).body(Map.of(
                        "ok", false, "message", "Authentification echouee ou profil insuffisant"
                )));
    }

    // POST /webservice/dashboard/gestion/debloquer  →  débloquer une police (AJAX)
    @PostMapping(value = "/gestion/debloquer", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> debloquerPolice(
            @RequestParam String police,
            @RequestParam String raison,
            @RequestParam String login,
            @RequestParam String motDePasse) {

        return adminAuthService.authentifier(login, motDePasse)
                .map(admin -> {
                    BlockagePoliceService.ResultatBlocage r =
                            blockagePoliceService.debloquerPolice(police, admin.login(), raison);
                    return ResponseEntity.ok(Map.<String, Object>of(
                            "ok", true,
                            "message", r.adherentsTouches() + " adherent(s) et "
                                    + r.ayantsDroitTouches() + " ayant(s) droit reactivés.",
                            "adherents", r.adherentsTouches(),
                            "ayantsDroit", r.ayantsDroitTouches()
                    ));
                })
                .orElse(ResponseEntity.status(401).body(Map.of(
                        "ok", false, "message", "Authentification echouee ou profil insuffisant"
                )));
    }

    // POST /webservice/dashboard/gestion/desactiver-adherent  →  désactiver individuel (AJAX)
    @PostMapping(value = "/gestion/desactiver-adherent", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> desactiverAdherent(
            @RequestParam String codeAdherent,
            @RequestParam String raison,
            @RequestParam String login,
            @RequestParam String motDePasse) {

        return adminAuthService.authentifier(login, motDePasse)
                .map(admin -> {
                    boolean ok = blockagePoliceService.desactiverAdherent(codeAdherent, admin.login(), raison);
                    return ResponseEntity.ok(Map.<String, Object>of(
                            "ok", ok,
                            "message", ok ? "Adherent desactive." : "Adherent deja bloque par action police — action individuelle impossible."
                    ));
                })
                .orElse(ResponseEntity.status(401).body(Map.of(
                        "ok", false, "message", "Authentification echouee ou profil insuffisant"
                )));
    }

    // POST /webservice/dashboard/gestion/reactiver-adherent  →  réactiver individuel (AJAX)
    @PostMapping(value = "/gestion/reactiver-adherent", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reactiverAdherent(
            @RequestParam String codeAdherent,
            @RequestParam String login,
            @RequestParam String motDePasse) {

        return adminAuthService.authentifier(login, motDePasse)
                .map(admin -> {
                    boolean ok = blockagePoliceService.reactiverAdherent(codeAdherent, admin.login());
                    return ResponseEntity.ok(Map.<String, Object>of(
                            "ok", ok,
                            "message", ok ? "Adherent reactive." : "Adherent bloque par action police — utilisez le deblocage de police."
                    ));
                })
                .orElse(ResponseEntity.status(401).body(Map.of(
                        "ok", false, "message", "Authentification echouee ou profil insuffisant"
                )));
    }

    // POST /webservice/dashboard/auth/verifier — vérification credentials admin (AJAX)
    @PostMapping(value = "/auth/verifier", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> verifierAdmin(
            @RequestParam String login,
            @RequestParam String motDePasse) {

        return adminAuthService.authentifier(login, motDePasse)
                .map(r -> ResponseEntity.ok(Map.<String, Object>of(
                        "ok", true,
                        "profilCode", r.profilCode(),
                        "nomComplet", r.nomComplet()
                )))
                .orElse(ResponseEntity.status(401).body(Map.of(
                        "ok", false,
                        "message", "Identifiants incorrects ou profil insuffisant (ADMIN requis)"
                )));
    }

    // ══ Gestion utilisateurs ══════════════════════════════════════════════

    // GET /webservice/dashboard/utilisateurs
    @GetMapping("/utilisateurs")
    public String utilisateurs(
            @RequestParam(required = false) String statut,
            @RequestParam(required = false) String recherche,
            @RequestParam(required = false) String profil,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Model model) {

        Pageable pageable = PageRequest.of(page, size);
        model.addAttribute("resultat", gestionUtilisateurService.rechercher(statut, recherche, profil, pageable));
        model.addAttribute("statutSelectionne", statut);
        model.addAttribute("recherche", recherche);
        model.addAttribute("profilSelectionne", profil);
        model.addAttribute("pageActive", "utilisateurs");
        return "utilisateurs";
    }

    // POST /webservice/dashboard/utilisateurs/desactiver
    @PostMapping(value = "/utilisateurs/desactiver", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> desactiverUtilisateur(
            @RequestParam Integer id,
            @RequestParam String login,
            @RequestParam String motDePasse) {

        return adminAuthService.authentifier(login, motDePasse)
                .map(admin -> {
                    boolean ok = gestionUtilisateurService.desactiver(id, admin.login());
                    return ResponseEntity.ok(Map.<String, Object>of(
                            "ok", ok,
                            "message", ok ? "Utilisateur desactive." : "Utilisateur deja inactif."
                    ));
                })
                .orElse(ResponseEntity.status(401).body(Map.of("ok", false, "message", "Authentification echouee")));
    }

    // POST /webservice/dashboard/utilisateurs/reactiver
    @PostMapping(value = "/utilisateurs/reactiver", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reactiverUtilisateur(
            @RequestParam Integer id,
            @RequestParam String login,
            @RequestParam String motDePasse) {

        return adminAuthService.authentifier(login, motDePasse)
                .map(admin -> {
                    boolean ok = gestionUtilisateurService.reactiver(id, admin.login());
                    return ResponseEntity.ok(Map.<String, Object>of(
                            "ok", ok,
                            "message", ok ? "Utilisateur reactive." : "Utilisateur deja actif."
                    ));
                })
                .orElse(ResponseEntity.status(401).body(Map.of("ok", false, "message", "Authentification echouee")));
    }

    // POST /webservice/dashboard/utilisateurs/changer-mdp
    @PostMapping(value = "/utilisateurs/changer-mdp", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> changerMotPasse(
            @RequestParam Integer id,
            @RequestParam String nouveauMdp,
            @RequestParam String login,
            @RequestParam String motDePasse) {

        if (nouveauMdp == null || nouveauMdp.length() < 4) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "Mot de passe trop court (4 caracteres min)."));
        }
        return adminAuthService.authentifier(login, motDePasse)
                .map(admin -> {
                    boolean ok = gestionUtilisateurService.changerMotPasse(id, nouveauMdp, admin.login());
                    return ResponseEntity.ok(Map.<String, Object>of(
                            "ok", ok,
                            "message", ok ? "Mot de passe mis a jour." : "Utilisateur introuvable."
                    ));
                })
                .orElse(ResponseEntity.status(401).body(Map.of("ok", false, "message", "Authentification echouee")));
    }

    // GET /webservice/dashboard/taux-prestation
    @GetMapping("/taux-prestation")
    public String tauxPrestation(
            @RequestParam(required = false) String police,
            @RequestParam(required = false) Short groupe,
            @RequestParam(required = false) String typeId,
            @RequestParam(required = false) Integer tauxMin,
            @RequestParam(required = false) Integer tauxMax,
            Model model) {

        model.addAttribute("listePolices", consultationService.obtenirListePolices());
        model.addAttribute("typesPrestation", consultationService.obtenirTypesPrestation());
        model.addAttribute("policeSelectionnee", police);
        model.addAttribute("groupeSelectionne", groupe);
        model.addAttribute("typeSelectionne", typeId);
        model.addAttribute("tauxMin", tauxMin);
        model.addAttribute("tauxMax", tauxMax);
        model.addAttribute("pageActive", "taux");

        boolean filtreActif = (police != null && !police.isBlank()) || groupe != null
                || (typeId != null && !typeId.isBlank()) || tauxMin != null || tauxMax != null;
        if (filtreActif) {
            model.addAttribute("resultats", consultationService.rechercherTauxPrestation(
                    police, groupe, typeId, tauxMin, tauxMax));
        }
        return "taux-prestation";
    }
}
