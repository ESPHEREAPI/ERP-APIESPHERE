package com.esphere.webservicecron.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ControleAttenteActeService {
    private final JdbcTemplate jdbc;
    public enum Type { PRESTATION, CONSULTATION }
    public record Entete(int id, String type, String nature, String codeCourt, String visite,
                         LocalDateTime soumission, String assure, String beneficiaire, String qualite,
                         String police, String souscripteur, String prestataire) {}
    public record Ligne(int id, String libelle, String etat, LocalDateTime soumission,
                        LocalDateTime decision, String agent, String duree) {}
    public record Fiche(Entete entete, List<Ligne> lignes, long attentes, long valides, long rejetes,
                        String plusLongueAttente, String dateEdition) {}

    @Transactional(readOnly = true)
    public List<Entete> rechercher(Type type, Integer id, String reference) {
        String source = type == Type.PRESTATION
                ? "SELECT id, visite_id, date, nature_prestation AS nature, prestataire_id FROM dbx45ty_prestation WHERE supprime = '-1'"
                : "SELECT id, visite_id, date, nature_consultation AS nature, NULL AS prestataire_id FROM dbx45ty_consultation WHERE supprime = '-1'";
        return jdbc.query("""
                SELECT d.id, d.nature, v.code_court, d.visite_id, d.date,
                       a.assure_principal,
                       CASE WHEN NULLIF(TRIM(v.code_ayant_droit), '') IS NOT NULL THEN ay.nom ELSE a.assure_principal END,
                       CASE WHEN NULLIF(TRIM(v.code_ayant_droit), '') IS NOT NULL THEN 'Ayant droit' ELSE 'Assuré principal' END,
                       a.police, a.souscripteur, pr.nom
                FROM (
                """ + source + """
                ) d
                LEFT JOIN dbx45ty_visite v ON v.id = d.visite_id
                LEFT JOIN dbx45ty_adherent a ON a.code_adherent = v.code_adherent
                LEFT JOIN dbx45ty_ayant_droit ay ON ay.code_ayant_droit = v.code_ayant_droit
                LEFT JOIN dbx45ty_prestataire pr ON pr.id = COALESCE(d.prestataire_id, v.prestataire_id)
                WHERE (? IS NULL OR d.id = ?) AND (? IS NULL OR v.code_court = ? OR v.id = ?)
                ORDER BY d.date DESC, d.id DESC LIMIT 101
                """, (rs, n) -> new Entete(rs.getInt(1), type.name(), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getObject(5, LocalDateTime.class), lisible(rs.getString(6)), lisible(rs.getString(7)),
                rs.getString(8), rs.getString(9), lisible(rs.getString(10)), lisible(rs.getString(11))), id, id, reference, reference, reference);
    }

    @Transactional(readOnly = true)
    public Fiche fiche(Entete entete, LocalDateTime maintenant) {
        String source = Type.PRESTATION.name().equals(entete.type()) ? """
                SELECT id, nom AS libelle, etat, date, date_valide_rejete, employe_valide_rejete_id
                FROM dbx45ty_ligne_prestation WHERE prestation_id = ? AND supprime = '-1'
                """ : """
                SELECT c.id, COALESCE(t.nom, c.type_consultation) AS libelle, c.etat_consultation AS etat,
                       c.date, c.date_valide_rejete, c.employe_valide_rejete_id
                FROM dbx45ty_consultation c LEFT JOIN dbx45ty_type_prestation t ON t.id = c.type_consultation
                WHERE c.id = ? AND c.supprime = '-1'
                """;
        var lignes = jdbc.query("""
                SELECT l.*, COALESCE(NULLIF(TRIM(CONCAT_WS(' ', u.nom, u.prenom)), ''), u.login) AS agent_nom
                FROM (
                """ + source + """
                ) l LEFT JOIN dbx45ty_employe e ON e.id = l.employe_valide_rejete_id
                LEFT JOIN dbx45ty_utilisateur u ON u.id = e.utilisateur_id
                ORDER BY CASE WHEN l.etat = 'attente_validation' THEN 0 ELSE 1 END, l.date, l.id
                """, (rs, n) -> ligne(rs.getInt("id"), rs.getString("libelle"), rs.getString("etat"),
                rs.getObject("date", LocalDateTime.class), rs.getObject("date_valide_rejete", LocalDateTime.class),
                rs.getString("agent_nom"), maintenant), entete.id());
        return bilan(entete, lignes, maintenant);
    }
    static Ligne ligne(int id, String libelle, String etat, LocalDateTime soumission,
                        LocalDateTime decision, String agent, LocalDateTime maintenant) {
        boolean attente = "attente_validation".equals(etat);
        boolean traite = Set.of("valide", "rejete", "encaisse").contains(etat == null ? "" : etat);
        return new Ligne(id, lisible(libelle), etat, soumission, traite ? decision : null,
                attente ? "Aucune décision enregistrée" : traite ? lisible(agent) : "Pas de décision de validation/rejet",
                IndicateursActiviteService.duree(soumission, decision, etat, maintenant));
    }
    public static Fiche bilan(Entete entete, List<Ligne> lignes, LocalDateTime maintenant) {
        var debut = lignes.stream().filter(l -> "attente_validation".equals(l.etat()))
                .map(Ligne::soumission).filter(Objects::nonNull).filter(d -> !d.isAfter(maintenant))
                .min(Comparator.naturalOrder()).orElse(null);
        return new Fiche(entete, lignes, lignes.stream().filter(l -> "attente_validation".equals(l.etat())).count(),
                lignes.stream().filter(l -> Set.of("valide", "encaisse").contains(l.etat() == null ? "" : l.etat())).count(),
                lignes.stream().filter(l -> "rejete".equals(l.etat())).count(),
                debut == null ? "Non calculable" : IndicateursActiviteService.duree(debut, null, "attente_validation", maintenant),
                maintenant.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm:ss")));
    }
    private static String lisible(String v) { return v == null || v.isBlank() ? "Non renseigné" : IndicateursActiviteService.nomLisible(v); }
}
