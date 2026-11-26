package com.esphere.webservicecron.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static com.esphere.webservicecron.service.ControleTypesPoliceService.*;
import static org.junit.jupiter.api.Assertions.*;

class ControleTypesPoliceServiceTest {
    @Test void codesSourcesNeSontPasAffichesCommeAbsencesQuandLeCodeImporteExiste() {
        var b = comparer(List.of(new Reference("CG", "Généraliste"), new Reference("CGN", "Généraliste nuit"),
                new Reference("CS0", "Consultation généraliste"), new Reference("CS", "Spécialiste"),
                new Reference("CS1", "Consultation spécialiste")),
                List.of(new Configuration("CS0", 1), new Configuration("CS1", 1)), List.of(1), 0, "CAMTEL");
        assertEquals(2, b.referenceTotal()); assertEquals(2, b.configures()); assertTrue(b.absents().isEmpty());
        assertEquals("CG, CGN", b.presents().getFirst().codesSources());
    }
    @Test void absencePoliceEtAbsenceDeGroupeSontSepareesSansFusionParLibelle() {
        var b = comparer(List.of(new Reference("A", "Même libellé"), new Reference("B", "Même libellé")),
                List.of(new Configuration("A", 2)), List.of(1, 2), 130, "CAMTEL");
        assertEquals("B", b.absents().getFirst().code());
        assertEquals("A", b.partiels().getFirst().code());
        assertEquals("1", b.partiels().getFirst().groupesAbsents());
        assertEquals("2", b.partiels().getFirst().groupesPresents()); assertEquals(130, b.sansGroupe());
    }
    @Test void aucunGroupeNeProduitPasUneFausseListeDAbsences() {
        var b = comparer(List.of(new Reference("A", "Acte")), List.of(), List.of(), 5, null);
        assertTrue(b.groupes().isEmpty()); assertTrue(b.absents().isEmpty()); assertEquals(0, b.configures());
    }
    @Test void ancienCodeDejaEnBaseEstCompareSelonLaMemeCorrespondanceQueLImport() {
        var b = comparer(List.of(new Reference("PH02", "Pharmacie"), new Reference("ME01", "Médicament")),
                List.of(new Configuration("ME01", 1), new Configuration("PH02", 2)), List.of(1, 2), 0, "Test");
        assertEquals(1, b.presents().size()); assertTrue(b.absents().isEmpty()); assertTrue(b.partiels().isEmpty());
    }
    @Test void correspondancesRestentIdentiquesAuContratDeLImport() {
        for (String c : List.of("CG", "CGJ", "CGN")) assertEquals("CS0", CorrespondanceTypesPrestation.codeImport(c));
        for (String c : List.of("CS", "CSJ", "CSN")) assertEquals("CS1", CorrespondanceTypesPrestation.codeImport(c));
        for (String c : List.of("CP", "CPJ", "CPN")) assertEquals("CS2", CorrespondanceTypesPrestation.codeImport(c));
        assertEquals("PH02", CorrespondanceTypesPrestation.codeImport("ME01"));
        assertEquals("CGNDF", CorrespondanceTypesPrestation.codeImport("CGNDF"));
        assertEquals(" CG ", CorrespondanceTypesPrestation.codeImport(" CG "));
    }
}
