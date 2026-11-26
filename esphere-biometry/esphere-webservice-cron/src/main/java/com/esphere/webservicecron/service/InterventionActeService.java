package com.esphere.webservicecron.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class InterventionActeService {
    public enum Type { PRESTATION, CONSULTATION }
    public enum Action { CORRIGER, REJETER, TOUT_REJETER }

    private static final Set<String> ETATS_AUTORISES = Set.of("enregistre", "valide", "encaisse");

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AdminAuthService auth;

    public record Ligne(int id, String libelle, String prestataire, String etat,
                        BigDecimal valeur, BigDecimal quantite, BigDecimal valeurModif, BigDecimal quantiteModif) {
        public boolean isEligible() { return etat != null && ETATS_AUTORISES.contains(etat); }
        public String getInformation() {
            if ("attente_validation".equals(etat)) return "En attente de validation : aucune intervention nécessaire.";
            if ("rejete".equals(etat)) return "Déjà rejeté : aucune intervention nécessaire.";
            return isEligible() ? "" : "Cet état ne permet pas une intervention.";
        }
    }
    public record Trace(String date, String operateur, int ligne, String action, String motif,
                        String avant, String apres) {}
    public record Dossier(List<Ligne> lignes, String empreinte, long eligibles, List<Trace> traces, ConsultationTrouvee consultation) {}

    public record ConsultationTrouvee(int id, String visite, String codeCourt, String date,
                                      String libelle, String prestataire, String etat, BigDecimal montant,
                                      String assure, String malade, String souscripteur, String nature, BigDecimal taux) {}

    private static final String CONSULTATIONS_SQL = """
            SELECT c.id, c.visite_id, v.code_court, c.date, COALESCE(t.nom, c.type_consultation),
                   COALESCE(p.nom, v.prestataire_id), c.etat_consultation, COALESCE(c.montant_modif, c.montant),
                   a.assure_principal,
                   CASE WHEN NULLIF(TRIM(v.code_ayant_droit), '') IS NULL THEN a.assure_principal ELSE ay.nom END,
                   a.souscripteur, c.nature_consultation, c.taux
            FROM dbx45ty_consultation c
            LEFT JOIN dbx45ty_visite v ON v.id = c.visite_id
            LEFT JOIN dbx45ty_adherent a ON a.code_adherent = v.code_adherent
            LEFT JOIN dbx45ty_ayant_droit ay ON ay.code_ayant_droit = v.code_ayant_droit
            LEFT JOIN dbx45ty_type_prestation t ON t.id = c.type_consultation
            LEFT JOIN dbx45ty_prestataire p ON p.id = v.prestataire_id
            WHERE c.supprime = '-1'
            """;

    private List<ConsultationTrouvee> lireConsultations(String filtre, Object... params) {
        return jdbc.query(CONSULTATIONS_SQL + filtre, (rs, n) -> new ConsultationTrouvee(
                rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getString(6), rs.getString(7), rs.getBigDecimal(8), rs.getString(9),
                rs.getString(10), rs.getString(11), rs.getString(12), rs.getBigDecimal(13)), params);
    }

    @Transactional(readOnly = true)
    public List<ConsultationTrouvee> rechercherConsultations(String reference, String login, String motDePasse) {
        operateur(login, motDePasse);
        String code = reference.strip();
        if (code.isEmpty() || code.length() > 100) {
            throw erreur(HttpStatus.BAD_REQUEST, "Référence de visite invalide.");
        }
        return lireConsultations("""
                AND (v.id = ? OR v.code_court = ?)
                ORDER BY c.date DESC, c.id DESC LIMIT 51
                """, code, code);
    }

    @Transactional(readOnly = true)
    public Dossier consulter(Type type, int dossierId, String login, String motDePasse) {
        operateur(login, motDePasse);
        List<Ligne> lignes = lire(type, dossierId, false);
        List<Trace> traces = jdbc.query("""
                SELECT date_action, operateur, ligne_id, action, motif, avant, apres
                FROM gestion_acte_audit WHERE type_acte = ? AND dossier_id = ?
                ORDER BY id DESC LIMIT 100
                """, (rs, n) -> new Trace(rs.getString(1), rs.getString(2), rs.getInt(3),
                rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7)), type.name(), dossierId);
        ConsultationTrouvee consultation = type == Type.CONSULTATION && !lignes.isEmpty()
                ? lireConsultations(" AND c.id = ?", dossierId).stream().findFirst().orElse(null) : null;
        return new Dossier(lignes, empreinte(lignes), lignes.stream().filter(Ligne::isEligible).count(), traces, consultation);
    }

    @Transactional
    public int appliquer(Type type, int dossierId, Integer ligneId, Action action,
                         BigDecimal valeur, BigDecimal quantite, String motif,
                         String version, String login, String motDePasse) {
        String admin = operateur(login, motDePasse);
        motif = motif == null ? "" : motif.strip();
        if (motif.length() > 500 || (action != Action.CORRIGER && motif.isBlank())) {
            throw erreur(HttpStatus.BAD_REQUEST, "Le motif du rejet est obligatoire (500 caractères maximum).");
        }
        if (action == Action.TOUT_REJETER && type != Type.PRESTATION) {
            throw erreur(HttpStatus.BAD_REQUEST, "Le rejet groupé est réservé aux prestations.");
        }
        List<Ligne> lignes = lire(type, dossierId, true);
        if (!empreinte(lignes).equals(version)) {
            throw erreur(HttpStatus.CONFLICT, "Le dossier a changé. Rechargez-le avant de confirmer.");
        }
        List<Ligne> cibles = action == Action.TOUT_REJETER
                ? lignes.stream().filter(Ligne::isEligible).toList()
                : lignes.stream().filter(l -> ligneId != null && l.id() == ligneId).toList();
        if (cibles.isEmpty()) throw erreur(HttpStatus.BAD_REQUEST, "Aucune ligne éligible sélectionnée.");

        for (Ligne ligne : cibles) {
            if (!ligne.isEligible()) throw erreur(HttpStatus.CONFLICT, ligne.getInformation());
            if (action == Action.CORRIGER) {
                if ((valeur == null && quantite == null) || (type == Type.CONSULTATION && quantite != null)) {
                    throw erreur(HttpStatus.BAD_REQUEST, "Renseignez au moins un champ modifiable.");
                }
                verifierPlafond(valeur, ligne.valeur(), "Montant");
                verifierPlafond(quantite, ligne.quantite(), "Quantité");
                if (type == Type.PRESTATION) {
                    jdbc.update("""
                            UPDATE dbx45ty_ligne_prestation SET valeur_modif = COALESCE(?, valeur_modif),
                            nbre_modif = COALESCE(?, nbre_modif) WHERE id = ?
                            """, valeur, quantite, ligne.id());
                } else {
                    jdbc.update("UPDATE dbx45ty_consultation SET montant_modif = ? WHERE id = ?", valeur, ligne.id());
                }
            } else if (type == Type.PRESTATION) {
                jdbc.update("UPDATE dbx45ty_ligne_prestation SET etat = 'rejete' WHERE id = ?", ligne.id());
            } else {
                jdbc.update("UPDATE dbx45ty_consultation SET etat_consultation = 'rejete' WHERE id = ?", ligne.id());
            }
        }

        var apres = lire(type, dossierId, false).stream().collect(
                java.util.stream.Collectors.toMap(Ligne::id, l -> l));
        for (Ligne ligne : cibles) {
            jdbc.update("""
                    INSERT INTO gestion_acte_audit
                    (operateur, type_acte, dossier_id, ligne_id, action, motif, avant, apres)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, admin, type.name(), dossierId, ligne.id(), action.name(), motif,
                    json(ligne), json(apres.get(ligne.id())));
        }
        return cibles.size();
    }

    private List<Ligne> lire(Type type, int dossierId, boolean verrouiller) {
        String sql = type == Type.PRESTATION ? """
                SELECT id, nom, prestataire_id, etat, valeur, nbre, valeur_modif, nbre_modif
                FROM dbx45ty_ligne_prestation WHERE prestation_id = ? AND supprime = '-1' ORDER BY id
                """ : """
                SELECT c.id, c.nature_consultation, v.prestataire_id, c.etat_consultation,
                       c.montant, NULL, c.montant_modif, NULL
                FROM dbx45ty_consultation c LEFT JOIN dbx45ty_visite v ON v.id = c.visite_id
                WHERE c.id = ? AND c.supprime = '-1'
                """;
        return jdbc.query(sql + (verrouiller ? " FOR UPDATE" : ""), (rs, n) ->
                new Ligne(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBigDecimal(5), rs.getBigDecimal(6), rs.getBigDecimal(7), rs.getBigDecimal(8)), dossierId);
    }

    private String operateur(String login, String motDePasse) {
        if (login.isBlank() || motDePasse.isBlank() || login.length() > 100 || motDePasse.length() > 256) {
            throw erreur(HttpStatus.UNAUTHORIZED, "Identifiants incorrects ou droits insuffisants.");
        }
        return auth.authentifier(login.strip(), motDePasse).map(AdminAuthService.ResultatAuth::login)
                .orElseThrow(() -> erreur(HttpStatus.UNAUTHORIZED, "Identifiants incorrects ou droits insuffisants."));
    }

    static void verifierPlafond(BigDecimal saisie, BigDecimal origine, String champ) {
        if (saisie != null && (origine == null || saisie.signum() < 0 || saisie.compareTo(origine) > 0)) {
            throw erreur(HttpStatus.BAD_REQUEST, champ + " : la saisie doit être comprise entre zéro et la valeur d’origine renseignée.");
        }
    }

    private String empreinte(List<Ligne> lignes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(json(lignes).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String json(Object objet) {
        try {
            return mapper.writeValueAsString(objet);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResponseStatusException erreur(HttpStatus statut, String message) {
        return new ResponseStatusException(statut, message);
    }
}
