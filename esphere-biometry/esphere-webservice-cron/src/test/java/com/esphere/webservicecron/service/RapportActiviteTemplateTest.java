package com.esphere.webservicecron.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RapportActiviteTemplateTest {
    @ParameterizedTest
    @ValueSource(strings = {"sante", "synchronisations", "types", "journal"})
    void rendUnSeulVoletALaFois(String volet) throws Exception {
        var servlet = new MockServletContext();
        var requete = new MockHttpServletRequest(servlet);
        var contexte = new WebContext(JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(requete, new MockHttpServletResponse()), Locale.FRANCE);
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        contexte.setVariable("debut", LocalDate.of(2026, 11, 1));
        contexte.setVariable("fin", LocalDate.of(2026, 11, 25));
        contexte.setVariable("police", "P");
        contexte.setVariable("volet", volet);
        contexte.setVariable("rapportDisponible", true);
        contexte.setVariable("annexe", true);
        contexte.setVariable("dateEdition", "26/11/2026 à 10:00");
        contexte.setVariable("evenements", List.of());
        contexte.setVariable("synchronisations", 0); contexte.setVariable("actionsGestion", 0);
        contexte.setVariable("lignesActes", 0); contexte.setVariable("desactivations", 0);
        Map<String, Object> delai = new HashMap<>();
        for (String champ : List.of("code_court", "libelle", "police", "souscripteur", "malade", "prestataire", "saisie", "decision", "agent")) delai.put(champ, null);
        delai.put("type_acte", "Consultation"); delai.put("id", 7); delai.put("etat", "valide");
        delai.put("agent", 238); delai.put("agent_nom", "Marie Exemple");
        delai.put("libelle", "Consultation spécialiste"); delai.put("malade", "Patient de démonstration");
        delai.put("prestataire", "Centre médical de démonstration");
        var soumission = java.time.LocalDateTime.of(2026, 11, 25, 8, 0);
        delai.put("saisie", soumission); delai.put("decision", soumission.plusMinutes(4));
        var calcul = new IndicateursActiviteService.CalculSante(0, null, soumission.plusDays(1));
        calcul.ajouter(delai); contexte.setVariable("sante", calcul.resultat());
        contexte.setVariable("controleTypes", ControleTypesPoliceService.comparer(
                List.of(new ControleTypesPoliceService.Reference("TEST", "Type absent"),
                        new ControleTypesPoliceService.Reference("CG", "Généraliste"),
                        new ControleTypesPoliceService.Reference("CS0", "Consultation généraliste"),
                        new ControleTypesPoliceService.Reference("PARTIEL", "Type partiel")),
                List.of(new ControleTypesPoliceService.Configuration("CS0", 1),
                        new ControleTypesPoliceService.Configuration("CS0", 2),
                        new ControleTypesPoliceService.Configuration("PARTIEL", 1)),
                List.of(1, 2), 130, "Souscripteur exemple"));
        Map<String, Object> couverture = new HashMap<>();
        for (String champ : List.of("police", "attendue", "nb_controles", "nb_erreurs")) couverture.put(champ, null);
        couverture.putAll(Map.of("id", 12, "date_debut", soumission, "type_synchronisation", "ADHERENT", "couverture", "NON_VERIFIABLE"));
        contexte.setVariable("couverturePolices", List.of(couverture));
        String html = engine.process("rapport-activite", contexte);
        var apercus = java.nio.file.Path.of("target", "rapport-preview");
        java.nio.file.Files.createDirectories(apercus);
        String papier = engine.process("rapport-activite-impression", contexte);
        assertTrue(papier.contains("@page"));
        assertTrue(papier.contains("26/11/2026 à 10:00"));
        org.junit.jupiter.api.Assertions.assertFalse(papier.contains("<nav"));
        org.junit.jupiter.api.Assertions.assertFalse(papier.contains("<details"));
        java.nio.file.Files.writeString(apercus.resolve("print-" + volet + ".html"), papier);
        if (volet.equals("sante")) {
            assertTrue(html.contains("Marie Exemple")); assertTrue(html.contains("4 min"));
            assertTrue(html.contains("25/11/2026 à 08:00:00"));
            org.junit.jupiter.api.Assertions.assertFalse(html.contains("NON_VERIFIABLE"));
            org.junit.jupiter.api.Assertions.assertFalse(html.contains("Type absent"));
            var dossier = java.nio.file.Path.of("target", "rapport-preview");
            java.nio.file.Files.createDirectories(dossier.resolve("css"));
            java.nio.file.Files.writeString(dossier.resolve("index.html"), html);
            java.nio.file.Files.copy(java.nio.file.Path.of("src/main/resources/static/css/app.css"),
                    dossier.resolve("css/app.css"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            contexte.setVariable("annexe", false);
            java.nio.file.Files.writeString(apercus.resolve("print-sante-synthese.html"), engine.process("rapport-activite-impression", contexte));
            contexte.setVariable("annexe", true);
            var parAgent = new IndicateursActiviteService.CalculSante(0, "239", soumission.plusDays(1));
            parAgent.ajouter(new HashMap<>(delai));
            var autre = new HashMap<>(delai); autre.put("agent", 239);
            autre.put("agent_nom", "TEM S&amp;eacute;v&amp;eacute;rine");
            autre.put("decision", soumission.plusMinutes(30)); parAgent.ajouter(autre);
            contexte.setVariable("sante", parAgent.resultat()); contexte.setVariable("agent", "239");
            contexte.setVariable("agentNom", "TEM Sévérine");
            String papierAgent = engine.process("rapport-activite-impression", contexte);
            assertTrue(papierAgent.contains("TEM Sévérine")); assertTrue(papierAgent.contains("30 min"));
            org.junit.jupiter.api.Assertions.assertFalse(papierAgent.contains("Marie Exemple"));
            org.junit.jupiter.api.Assertions.assertFalse(papierAgent.contains("Tous les agents du périmètre"));
            org.junit.jupiter.api.Assertions.assertFalse(papierAgent.contains("&amp;eacute;"));
            java.nio.file.Files.writeString(apercus.resolve("print-agent.html"), papierAgent);
            String ecranAgent = engine.process("rapport-activite", contexte);
            assertTrue(ecranAgent.contains("Imprimer cet agent")); assertTrue(ecranAgent.contains("agent=239"));
            contexte.setVariable("agent", null); contexte.setVariable("agentNom", null);
            var stress = new IndicateursActiviteService.CalculSante(0, null, soumission.plusDays(1));
            for (int i = 0; i < 70; i++) {
                var acte = new HashMap<>(delai);
                acte.put("agent", i + 1000); acte.put("agent_nom", String.format("Agent de démonstration %02d", i + 1));
                stress.ajouter(acte);
            }
            contexte.setVariable("sante", stress.resultat());
            java.nio.file.Files.writeString(apercus.resolve("print-sante-long.html"), engine.process("rapport-activite-impression", contexte));
            contexte.setVariable("sante", new IndicateursActiviteService.CalculSante(0, null, soumission).resultat());
            String vide = engine.process("rapport-activite-impression", contexte);
            assertTrue(vide.contains("Aucun acte soumis"));
            org.junit.jupiter.api.Assertions.assertFalse(vide.contains("Non calculable"));
            java.nio.file.Files.writeString(apercus.resolve("print-sante-vide.html"), vide);
        } else if (volet.equals("types")) {
            assertTrue(html.contains("Type absent")); assertTrue(html.contains("Type partiel"));
            assertTrue(html.contains("CS0")); assertTrue(html.contains("Souscripteur exemple"));
            org.junit.jupiter.api.Assertions.assertFalse(html.contains("Date de début"));
        }
    }
}
