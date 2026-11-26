package com.esphere.webservicecron.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

/** Contexte limité au thread synchrone d'une exécution, supprimé en finally. */
@Service
@RequiredArgsConstructor
public class SuiviPolicesService {
    private final JdbcTemplate jdbc;
    private static final ThreadLocal<Contexte> COURANT = new ThreadLocal<>();
    private static class Compteur {
        boolean attendue;
        long controles, erreurs;
    }
    private record Contexte(Map<String, Compteur> polices, Map<String, String> membres) {}

    public void commencer(String filtre, boolean ayantsDroit) {
        Map<String, Compteur> polices = new TreeMap<>();
        jdbc.queryForList("""
                SELECT police FROM dbx45ty_adherent WHERE police IS NOT NULL
                UNION SELECT police FROM dbx45ty_taux_prestation WHERE police IS NOT NULL
                UNION SELECT police FROM dbx45ty_ayant_droit WHERE police IS NOT NULL
                """, String.class).stream().filter(p -> filtre == null || filtre.equals(p)).forEach(p -> {
                    Compteur c = new Compteur(); c.attendue = true; polices.put(p, c);
                });
        if (filtre != null) polices.computeIfAbsent(filtre, p -> new Compteur()).attendue = true;
        Map<String, String> membres = new HashMap<>();
        if (ayantsDroit) jdbc.query("SELECT code_ayant_droit, police FROM dbx45ty_ayant_droit WHERE statut = '1'",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> membres.put(rs.getString(1), rs.getString(2)));
        COURANT.set(new Contexte(polices, membres));
    }

    public static void controle(String police) { incrementer(police, false); }
    public static void erreur(String police) { incrementer(police, true); }
    private static void incrementer(String police, boolean erreur) {
        Contexte contexte = COURANT.get();
        if (contexte == null) return;
        String cle = police == null || police.isBlank() ? "[POLICE NON IDENTIFIEE]" : police.trim();
        Compteur c = contexte.polices().computeIfAbsent(cle, p -> new Compteur());
        if (erreur) c.erreurs++; else c.controles++;
    }
    public static void controlesMembres(List<String> codes) {
        Contexte c = COURANT.get();
        if (c != null) codes.forEach(code -> controle(c.membres().get(code)));
    }
    public void terminer(long execution, boolean complet) {
        Contexte contexte = COURANT.get();
        if (contexte == null) return;
        jdbc.batchUpdate("""
                INSERT INTO webservice_sync_police_history
                (execution_id, police, attendue, nb_controles, nb_erreurs, statut) VALUES (?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE nb_controles = VALUES(nb_controles),
                    nb_erreurs = VALUES(nb_erreurs), statut = VALUES(statut)
                """, contexte.polices().entrySet(), 500, (ps, entree) -> {
                    Compteur c = entree.getValue();
                    ps.setLong(1, execution); ps.setString(2, entree.getKey()); ps.setBoolean(3, c.attendue);
                    ps.setLong(4, c.controles); ps.setLong(5, c.erreurs);
                    ps.setString(6, !complet ? "EXECUTION_INCOMPLETE" : c.erreurs > 0 ? "ECHEC"
                            : c.controles > 0 ? "CONTROLEE" : "AUCUNE_LIGNE_TRAITEE");
                });
    }
    public void nettoyer() { COURANT.remove(); }
}
