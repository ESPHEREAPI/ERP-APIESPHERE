package com.esphere.webservicecron.service;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.assertEquals;

class IndicateursActiviteServiceTest {
    private final LocalDateTime debut = LocalDateTime.of(2026, 11, 25, 8, 0);

    @Test void encaisseConserveLeDelaiDeDecision() {
        assertEquals("2 h 30 min", IndicateursActiviteService.duree(
                debut, debut.plusMinutes(150), "encaisse", debut.plusDays(2)));
    }
    @Test void attenteIgnoreLaDateDeDecisionInitialiseeALaCreation() {
        assertEquals("1 j d’attente", IndicateursActiviteService.duree(
                debut, debut, "attente_validation", debut.plusDays(1)));
    }
    @Test void dateAbsenteOuNegativeNestPasUnDelaiZero() {
        assertEquals("Non calculable", IndicateursActiviteService.duree(
                debut, null, "valide", debut.plusDays(1)));
        assertEquals("Non calculable", IndicateursActiviteService.duree(
                debut, debut.minusMinutes(1), "rejete", debut.plusDays(1)));
    }
    @Test void acteNonSoumisNestPasComptabiliseCommeAttente() {
        assertEquals("Non applicable", IndicateursActiviteService.duree(
                debut, debut, "enregistre", debut.plusDays(1)));
    }

    private java.util.Map<String, Object> acte(String etat, Integer agent, int minutes) {
        var ligne = new java.util.HashMap<String, Object>();
        ligne.put("etat", etat); ligne.put("agent", agent); ligne.put("agent_nom", "Agent Exemple");
        ligne.put("saisie", debut); ligne.put("decision", minutes < 0 ? null : debut.plusMinutes(minutes));
        return ligne;
    }
    @Test void moyennePondereeSurTousLesActesPasSeulementLaPageAffichee() {
        var bilan = new IndicateursActiviteService.CalculSante(0, null, debut.plusDays(2));
        for (int i = 0; i < 2100; i++) bilan.ajouter(acte("valide", 238, 10));
        bilan.ajouter(acte("rejete", 238, 40));
        bilan.ajouter(acte("attente_validation", null, 0));
        var resultat = bilan.resultat();
        assertEquals(2100, resultat.valides()); assertEquals(1, resultat.rejetes());
        assertEquals(1, resultat.attente()); assertEquals(25, resultat.details().size());
        assertEquals(2102, resultat.detailsTotal()); assertEquals("10 min", resultat.moyenne());
        assertEquals(2101, resultat.agents().getFirst().mesures());
        assertEquals("40 min", resultat.agents().getFirst().maximum());
    }
    @Test void datesInvalidesEtAttenteNeFaussentPasLaMoyenneDeLAgent() {
        var bilan = new IndicateursActiviteService.CalculSante(0, "238", debut.plusDays(2));
        bilan.ajouter(acte("valide", 238, 10)); bilan.ajouter(acte("rejete", 238, 30));
        bilan.ajouter(acte("encaisse", 238, -1)); bilan.ajouter(acte("attente_validation", 238, 0));
        bilan.ajouter(acte("valide", 239, 60));
        var resultat = bilan.resultat();
        assertEquals("20 min", resultat.agents().getFirst().moyenne());
        assertEquals(1, resultat.sansDate()); assertEquals(3, resultat.detailsTotal());
        assertEquals(1, resultat.agents().size()); assertEquals(2, resultat.valides());
        assertEquals(1, resultat.rejetes()); assertEquals(0, resultat.attente());
        assertEquals("20 min", resultat.moyenne()); assertEquals(2, resultat.choixAgents().size());
        assertEquals("Agent Exemple", resultat.details().getFirst().get("agent_nom"));
        assertEquals("25/11/2026 à 08:00:00", resultat.details().getFirst().get("soumissionLisible"));
    }
    @Test void nomsHistoriquesSontDecodesSansModifierLesIdentifiants() {
        assertEquals("TEM Sévérine", IndicateursActiviteService.nomLisible("TEM S&amp;eacute;v&amp;eacute;rine"));
        assertEquals("André", IndicateursActiviteService.nomLisible("Andr&#233;"));
        var bilan = new IndicateursActiviteService.CalculSante(0, "238", debut.plusDays(1));
        var premier = acte("valide", 238, 10); premier.put("agent_nom", "TEM S&eacute;v&eacute;rine");
        bilan.ajouter(premier); bilan.ajouter(acte("valide", 239, 600));
        assertEquals("TEM Sévérine", bilan.resultat().agents().getFirst().nom());
        assertEquals("TEM Sévérine", bilan.resultat().details().getFirst().get("agent_nom"));
        assertEquals("10 min", bilan.resultat().moyenne());
    }
}
