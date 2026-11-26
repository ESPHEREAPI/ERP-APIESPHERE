package com.esphere.webservicecron.service;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.esphere.webservicecron.service.ControleAttenteActeService.*;

class ControleAttenteActeServiceTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 15, 0);
    static Entete entete() { return new Entete(5785, "PRESTATION", "examen", "14578", "VISITE-DEMO",
            NOW.minusHours(5), "Assuré de démonstration", "Ayant droit de démonstration", "Ayant droit",
            "POLICE-DEMO", "Souscripteur exemple", "Centre médical de démonstration"); }
    @Test void attenteIgnoreUneDateDeDecisionInitialiseeEtUnAncienAgent() {
        var l = ligne(1, "Examen", "attente_validation", NOW.minusHours(5), NOW.minusHours(5), "Agent ancien", NOW);
        assertNull(l.decision()); assertEquals("Aucune décision enregistrée", l.agent()); assertEquals("5 h d’attente", l.duree());
    }
    @Test void bilanContientToutesLesLignesPasSeulementLaPremierePage() {
        var lignes = new ArrayList<Ligne>();
        for (int i = 0; i < 31; i++) lignes.add(ligne(i, "Examen " + i, "attente_validation", NOW.minusHours(i + 1), null, null, NOW));
        lignes.add(ligne(50, "Consultation", "encaisse", NOW.minusHours(5), NOW.minusHours(3), "TEM S&eacute;v&eacute;rine", NOW));
        var f = bilan(entete(), lignes, NOW);
        assertEquals(32, f.lignes().size()); assertEquals(31, f.attentes()); assertEquals(1, f.valides());
        assertEquals("1 j 7 h d’attente", f.plusLongueAttente());
        assertEquals("2 h", f.lignes().getLast().duree()); assertEquals("TEM Sévérine", f.lignes().getLast().agent());
    }
    @Test void dateManquanteNestPasUnDelaiZero() {
        var f = bilan(entete(), List.of(ligne(1, "Examen", "attente_validation", null, null, null, NOW)), NOW);
        assertEquals(1, f.attentes()); assertEquals("Non calculable", f.plusLongueAttente());
    }
}
