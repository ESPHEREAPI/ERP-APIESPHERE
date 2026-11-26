package com.esphere.webservicecron.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ControleAttenteActeTemplateTest {
    @Test void ficheImprimableRendToutLeDossierEtSonBeneficiaire() throws Exception {
        var servlet = new MockServletContext();
        var context = new WebContext(JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(new MockHttpServletRequest(servlet), new MockHttpServletResponse()), Locale.FRANCE);
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        var lignes = new ArrayList<ControleAttenteActeService.Ligne>();
        for (int i = 0; i < 35; i++) lignes.add(ControleAttenteActeService.ligne(i + 1, "Examen de démonstration " + (i + 1),
                "attente_validation", ControleAttenteActeServiceTest.NOW.minusHours(i + 1), null, null, ControleAttenteActeServiceTest.NOW));
        context.setVariable("type", "PRESTATION"); context.setVariable("identifiant", 5785); context.setVariable("reference", "14578");
        context.setVariable("fiche", ControleAttenteActeService.bilan(ControleAttenteActeServiceTest.entete(), lignes, ControleAttenteActeServiceTest.NOW));
        String html = engine.process("controle-attente-acte", context);
        assertTrue(html.contains("Prestation n° 5785")); assertTrue(html.contains("Ayant droit de démonstration"));
        assertTrue(html.contains("Examen de démonstration 35")); assertTrue(html.contains("Imprimer la fiche / PDF"));
        assertTrue(html.contains("@page"));
        var p = java.nio.file.Path.of("target/rapport-preview/controle-attente.html");
        java.nio.file.Files.createDirectories(p.getParent()); java.nio.file.Files.writeString(p, html);
    }
}
