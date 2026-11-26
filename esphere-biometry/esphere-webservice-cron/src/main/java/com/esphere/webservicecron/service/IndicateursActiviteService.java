package com.esphere.webservicecron.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Comparator;
import org.springframework.jdbc.core.ColumnMapRowMapper;
import org.springframework.jdbc.core.ResultSetExtractor;

@Service
@RequiredArgsConstructor
public class IndicateursActiviteService {
    private final JdbcTemplate jdbc;

    /** Cohorte des actes saisis dans la période, état observé au moment du rapport. */
    public RapportSante delais(LocalDateTime debut, LocalDateTime fin, String police, int page,
                               String agent, LocalDateTime maintenant) {
        return jdbc.query("""
                SELECT x.*, a.police, a.souscripteur, v.code_court, pr.nom AS prestataire,
                       COALESCE(NULLIF(TRIM(CONCAT_WS(' ', u.nom, u.prenom)), ''),
                                NULLIF(TRIM(u.login), ''), 'Nom non renseigné') AS agent_nom,
                       CASE WHEN NULLIF(TRIM(v.code_ayant_droit), '') IS NOT NULL
                            THEN ay.nom ELSE a.assure_principal END AS malade
                FROM (
                    SELECT 'Consultation' AS type_acte, c.id, c.visite_id,
                           COALESCE(t.nom, c.type_consultation) AS libelle, NULL AS prestataire_id,
                           c.etat_consultation AS etat, c.date AS saisie,
                           c.date_valide_rejete AS decision, c.employe_valide_rejete_id AS agent,
                           c.id AS dossier_id, 'CONSULTATION' AS type_dossier
                    FROM dbx45ty_consultation c
                    LEFT JOIN dbx45ty_type_prestation t ON t.id = c.type_consultation
                    WHERE c.supprime = '-1' AND c.date >= ? AND c.date < ?
                    UNION ALL
                    SELECT CONCAT('Prestation / ', p.nature_prestation), l.id, p.visite_id, l.nom,
                           COALESCE(l.prestataire_id, p.prestataire_id), l.etat,
                           l.date, l.date_valide_rejete, l.employe_valide_rejete_id, p.id, 'PRESTATION'
                    FROM dbx45ty_ligne_prestation l
                    JOIN dbx45ty_prestation p ON p.id = l.prestation_id AND p.supprime = '-1'
                    WHERE l.supprime = '-1' AND l.date >= ? AND l.date < ?
                ) x
                LEFT JOIN dbx45ty_visite v ON v.id = x.visite_id
                LEFT JOIN dbx45ty_prestataire pr ON pr.id = COALESCE(x.prestataire_id, v.prestataire_id)
                LEFT JOIN dbx45ty_adherent a ON a.code_adherent = v.code_adherent
                LEFT JOIN dbx45ty_ayant_droit ay ON ay.code_ayant_droit = v.code_ayant_droit
                LEFT JOIN dbx45ty_employe e ON e.id = x.agent
                LEFT JOIN dbx45ty_utilisateur u ON u.id = e.utilisateur_id
                WHERE (? IS NULL OR a.police = ?)
                  AND x.etat IN ('attente_validation', 'valide', 'rejete', 'encaisse')
                ORDER BY x.saisie DESC, x.type_acte, x.id
                """, (ResultSetExtractor<RapportSante>) rs -> {
                    var bilan = new CalculSante(page, agent, maintenant);
                    var mapper = new ColumnMapRowMapper();
                    while (rs.next()) bilan.ajouter(mapper.mapRow(rs, 0));
                    return bilan.resultat();
                }, debut, fin, debut, fin, police, police);
    }

    public record AgentBilan(String cle, String nom, long valides, long rejetes, long mesures,
                             long sansDate, String moyenne, String maximum) {}
    public record AgentChoix(String cle, String nom) {}
    public record RapportSante(List<Map<String, Object>> details, List<AgentBilan> agents,
                               long valides, long rejetes, long attente, long sansDate,
                               String moyenne, long detailsTotal, int page, long pages,
                               List<AgentChoix> choixAgents) {}

    static class CompteurAgent {
        String cle, nom;
        long valides, rejetes, mesures, secondes, maximum, sansDate;
        AgentBilan resultat() { return new AgentBilan(cle, nom, valides, rejetes, mesures, sansDate,
                mesures == 0 ? "Non calculable" : formatDuree(secondes / mesures),
                mesures == 0 ? "Non calculable" : formatDuree(maximum)); }
    }

    /** Agrège tous les résultats ; seules les 25 lignes de la page sont gardées en mémoire. */
    public static class CalculSante {
        private final int page;
        private final String filtreAgent;
        private final LocalDateTime maintenant;
        private final List<Map<String, Object>> details = new ArrayList<>();
        private final Map<String, CompteurAgent> agents = new LinkedHashMap<>();
        private final Map<String, String> choixAgents = new LinkedHashMap<>();
        private long valides, rejetes, attente, sansDate, secondes, mesures, detailsTotal;
        public CalculSante(int page, String filtreAgent, LocalDateTime maintenant) {
            this.page = Math.max(0, page); this.filtreAgent = filtreAgent; this.maintenant = maintenant;
        }
        public void ajouter(Map<String, Object> ligne) {
            String etat = (String) ligne.get("etat");
            boolean enAttente = "attente_validation".equals(etat);
            boolean rejet = "rejete".equals(etat);
            if (!enAttente && !rejet && !"valide".equals(etat) && !"encaisse".equals(etat)) return;
            LocalDateTime soumission = date(ligne.get("saisie")), decision = date(ligne.get("decision"));
            String cle = ligne.get("agent") == null ? "sans-agent" : ligne.get("agent").toString();
            String nom = nomLisible(ligne.get("agent_nom"));
            if (!enAttente) choixAgents.putIfAbsent(cle, nom);
            // Le filtre porte sur la synthèse ET le détail ; une attente n'a pas encore d'agent de décision.
            if (filtreAgent != null && (enAttente || !filtreAgent.equals(cle))) return;
            Long delai = secondes(soumission, decision, maintenant);
            if (enAttente) attente++;
            else {
                if (rejet) rejetes++; else valides++;
                var c = agents.computeIfAbsent(cle, k -> {
                    var nouveau = new CompteurAgent(); nouveau.cle = k;
                    nouveau.nom = nom;
                    return nouveau;
                });
                if (rejet) c.rejetes++; else c.valides++;
                if (delai == null) { sansDate++; c.sansDate++; }
                else { mesures++; secondes += delai; c.mesures++; c.secondes += delai; c.maximum = Math.max(c.maximum, delai); }
            }
            long position = detailsTotal++;
            if (position < (long) page * 25 || details.size() >= 25) return;
            ligne.put("agent_nom", enAttente ? "En attente d’une décision" :
                    nom);
            ligne.put("soumissionLisible", formatDate(soumission));
            ligne.put("decisionLisible", enAttente ? "—" : formatDate(decision));
            ligne.put("etatLisible", switch (etat) {
                case "rejete" -> "Rejeté"; case "encaisse" -> "Validé · encaissé";
                case "valide" -> "Validé"; default -> "En attente";
            });
            ligne.put("duree", duree(soumission, decision, etat, maintenant));
            details.add(ligne);
        }
        public RapportSante resultat() {
            return new RapportSante(details, agents.values().stream().map(CompteurAgent::resultat)
                    .sorted(Comparator.comparing(AgentBilan::nom).thenComparing(AgentBilan::cle)).toList(),
                    valides, rejetes, attente, sansDate, mesures == 0 ? "Non calculable" : formatDuree(secondes / mesures),
                    detailsTotal, page, Math.max(1, (detailsTotal + 24) / 25),
                    choixAgents.entrySet().stream().map(e -> new AgentChoix(e.getKey(), e.getValue()))
                            .sorted(Comparator.comparing(AgentChoix::nom).thenComparing(AgentChoix::cle)).toList());
        }
    }

    public static String nomLisible(Object valeur) {
        if (valeur == null) return "Nom non renseigné";
        String nom = valeur.toString();
        for (int i = 0; i < 4; i++) {
            String suivant = org.springframework.web.util.HtmlUtils.htmlUnescape(nom);
            if (suivant.equals(nom)) break;
            nom = suivant;
        }
        nom = nom.replace('\u00a0', ' ').trim();
        return nom.isBlank() ? "Nom non renseigné" : nom;
    }

    public static LocalDateTime date(Object value) {
        if (value instanceof LocalDateTime d) return d;
        if (value instanceof java.sql.Timestamp t) return t.toLocalDateTime();
        return null;
    }
    private static String formatDate(LocalDateTime d) {
        return d == null ? "Non renseignée" : d.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm:ss"));
    }
    private static Long secondes(LocalDateTime debut, LocalDateTime fin, LocalDateTime maintenant) {
        return debut == null || fin == null || fin.isBefore(debut) || fin.isAfter(maintenant)
                ? null : Duration.between(debut, fin).getSeconds();
    }
    public static String formatDuree(long secondes) {
        if (secondes < 60) return secondes + " s";
        long minutes = secondes / 60, jours = minutes / 1440, heures = minutes / 60 % 24;
        return ((jours > 0 ? jours + " j " : "") + (heures > 0 ? heures + " h " : "")
                + (minutes % 60 > 0 || heures == 0 && jours == 0 ? minutes % 60 + " min" : "")).trim();
    }

    public static String duree(LocalDateTime saisie, LocalDateTime decision, String etat, LocalDateTime maintenant) {
        if (saisie == null || etat == null) return "Non calculable";
        boolean attente = "attente_validation".equals(etat);
        if (!attente && !List.of("valide", "rejete", "encaisse").contains(etat)) return "Non applicable";
        LocalDateTime fin = attente ? maintenant : decision;
        Long secondes = secondes(saisie, fin, maintenant);
        return secondes == null ? "Non calculable" : formatDuree(secondes).trim() + (attente ? " d’attente" : "");
    }
}
