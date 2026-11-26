package com.esphere.webservicecron.controller;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class RapportActiviteController {
    private final JdbcTemplate jdbc;
    private final com.esphere.webservicecron.service.IndicateursActiviteService indicateurs;
    private final com.esphere.webservicecron.service.ControleTypesPoliceService controleTypes;

    public record Evenement(LocalDateTime date, String categorie, String action, String origine,
                            String reference, String resultat, Integer traites, Integer desactives,
                            Integer erreurs, Long executionId) {}

    @GetMapping("/webservice/dashboard/rapport-activite")
    public String rapport(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin,
                          @RequestParam(required = false) String police,
                          @RequestParam(defaultValue = "sante") String volet,
                          @RequestParam(required = false) String agent,
                          @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "false") boolean impression,
                          @RequestParam(defaultValue = "false") boolean annexe,
                          Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        LocalDate jour = LocalDate.now();
        fin = fin == null ? jour : fin;
        debut = debut == null ? fin.withDayOfMonth(1) : debut;
        model.addAttribute("debut", debut);
        model.addAttribute("fin", fin);
        police = police == null || police.isBlank() ? null : police.trim();
        model.addAttribute("police", police);
        volet = List.of("sante", "synchronisations", "types", "journal").contains(volet) ? volet : "sante";
        agent = agent == null || agent.isBlank() ? null : agent.trim();
        model.addAttribute("volet", volet);
        model.addAttribute("agent", agent);
        model.addAttribute("pageActive", "historique");
        model.addAttribute("annexe", annexe);
        model.addAttribute("dateEdition", java.time.ZonedDateTime.now(java.time.ZoneId.of("Africa/Lagos"))
                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm")));
        String vue = impression ? "rapport-activite-impression" : "rapport-activite";
        if (debut.isAfter(fin) || ChronoUnit.DAYS.between(debut, fin) > 365
                || debut.getYear() < 1000 || fin.getYear() > 9998) {
            model.addAttribute("erreur", "Choisissez une période valide de 366 jours maximum.");
            return vue;
        }

        LocalDateTime du = debut.atStartOfDay();
        LocalDateTime au = fin.plusDays(1).atStartOfDay();
        if ("synchronisations".equals(volet)) model.addAttribute("couverturePolices", jdbc.queryForList("""
                SELECT h.id, h.date_debut, h.type_synchronisation, h.statut AS execution,
                       p.police, p.attendue, p.nb_controles, p.nb_erreurs,
                       COALESCE(p.statut, 'NON_VERIFIABLE') AS couverture
                FROM webservice_sync_history h
                LEFT JOIN webservice_sync_police_history p ON p.execution_id = h.id
                WHERE h.declencheur = 'CRON' AND h.date_debut >= ? AND h.date_debut < ?
                  AND (? IS NULL OR p.police = ? OR p.execution_id IS NULL)
                ORDER BY h.date_debut DESC, h.id DESC, p.police
                """, du, au, police, police));
        if ("sante".equals(volet)) {
            LocalDateTime maintenant = LocalDateTime.now();
            var sante = indicateurs.delais(du, au, police, Math.min(1_000_000, Math.max(0, page)), agent, maintenant);
            if (sante.page() >= sante.pages()) sante = indicateurs.delais(du, au, police, (int) sante.pages() - 1, agent, maintenant);
            model.addAttribute("sante", sante);
            String agentRecherche = agent;
            model.addAttribute("agentNom", agent == null ? null : sante.choixAgents().stream()
                    .filter(a -> a.cle().equals(agentRecherche)).map(a -> a.nom()).findFirst()
                    .orElse("Agent sans acte sur cette période"));
        }
        if (police != null && "types".equals(volet)) {
            model.addAttribute("controleTypes", controleTypes.verifier(police));
        }
        if (!"journal".equals(volet)) {
            model.addAttribute("rapportDisponible", true);
            return vue;
        }
        List<Evenement> evenements = jdbc.query("""
                SELECT date_evt, categorie, action_evt, origine, reference_evt, resultat,
                       traites, desactives, erreurs, execution_id
                FROM (
                    SELECT date_debut AS date_evt, 'Synchronisation' AS categorie,
                           type_synchronisation AS action_evt, declencheur AS origine,
                           police_filtre AS reference_evt, statut AS resultat, nb_traites AS traites,
                           nb_desactives AS desactives, nb_echecs AS erreurs, id AS execution_id, id AS tri
                    FROM webservice_sync_history WHERE date_debut >= ? AND date_debut < ?
                    UNION ALL
                    SELECT date_action, 'Gestion', type_action, 'Manuel', police,
                           CASE WHEN succes = 1 THEN 'SUCCES' ELSE 'ECHEC' END,
                           CASE WHEN nb_adherents IS NULL AND nb_ayants_droit IS NULL THEN NULL
                                ELSE COALESCE(nb_adherents, 0) + COALESCE(nb_ayants_droit, 0) END,
                           NULL, NULL, NULL, id
                    FROM gestion_action_history WHERE date_action >= ? AND date_action < ?
                    UNION ALL
                    SELECT date_action, 'Actes', CONCAT(action, ' — ', type_acte), 'Manuel',
                           CONCAT('Dossier #', dossier_id, ' / ligne #', ligne_id),
                           'SUCCES', 1, NULL, NULL, NULL, id
                    FROM gestion_acte_audit WHERE date_action >= ? AND date_action < ?
                ) journal
                ORDER BY date_evt DESC, categorie, tri DESC
                """, (rs, n) -> new Evenement(rs.getObject(1, LocalDateTime.class), rs.getString(2),
                rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                rs.getObject(7, Integer.class), rs.getObject(8, Integer.class),
                rs.getObject(9, Integer.class), rs.getObject(10, Long.class)), du, au, du, au, du, au);

        model.addAttribute("evenements", evenements);
        model.addAttribute("synchronisations", evenements.stream().filter(e -> e.executionId() != null).count());
        model.addAttribute("actionsGestion", evenements.stream().filter(e -> "Gestion".equals(e.categorie())).count());
        model.addAttribute("lignesActes", evenements.stream().filter(e -> "Actes".equals(e.categorie())).count());
        model.addAttribute("desactivations", evenements.stream().filter(e -> e.desactives() != null)
                .mapToLong(Evenement::desactives).sum());
        model.addAttribute("rapportDisponible", true);
        return vue;
    }

}
