package com.esphere.webservicecron.controller;

import com.esphere.webservicecron.service.InterventionActeService;
import com.esphere.webservicecron.service.InterventionActeService.Action;
import com.esphere.webservicecron.service.InterventionActeService.Type;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

@Controller
@RequestMapping("/webservice/dashboard/gestion/actes")
@RequiredArgsConstructor
public class InterventionActeController {
    private static final String VUE = "gestion-actes";
    private final InterventionActeService service;

    @GetMapping
    public String page(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return VUE;
    }

    @PostMapping(value = "/rechercher", consumes = "application/x-www-form-urlencoded")
    public String rechercher(@RequestParam Type type, @RequestParam int dossierId,
                             @RequestParam String login, @RequestParam String motDePasse,
                             HttpServletResponse reponse, Model modele) {
        return traiter(reponse, modele, type, dossierId, () ->
                modele.addAttribute("dossier", service.consulter(type, dossierId, login, motDePasse)));
    }

    @PostMapping(value = "/rechercher-consultations", consumes = "application/x-www-form-urlencoded")
    public String rechercherConsultations(@RequestParam String reference,
                                         @RequestParam String login, @RequestParam String motDePasse,
                                         HttpServletResponse reponse, Model modele) {
        reponse.setHeader("Cache-Control", "no-store");
        modele.addAttribute("type", Type.CONSULTATION.name());
        modele.addAttribute("reference", reference.strip());
        try {
            var resultats = service.rechercherConsultations(reference, login, motDePasse);
            modele.addAttribute("consultations", resultats.stream().limit(50).toList());
            modele.addAttribute("consultationsLimite", resultats.size() > 50);
        } catch (ResponseStatusException e) {
            reponse.setStatus(e.getStatusCode().value());
            modele.addAttribute("erreur", e.getReason());
        }
        return VUE;
    }

    @PostMapping(value = "/confirmer", consumes = "application/x-www-form-urlencoded")
    public String confirmer(@RequestParam Type type, @RequestParam int dossierId,
                            @RequestParam(required = false) Integer ligneId, @RequestParam Action action,
                            @RequestParam(required = false) BigDecimal valeur,
                            @RequestParam(required = false) BigDecimal quantite,
                            @RequestParam(required = false) String motif, @RequestParam String version,
                            @RequestParam String login, @RequestParam String motDePasse,
                            HttpServletResponse reponse, Model modele) {
        return traiter(reponse, modele, type, dossierId, () -> {
            int nombre = service.appliquer(type, dossierId, ligneId, action, valeur, quantite, motif,
                    version, login, motDePasse);
            modele.addAttribute("succes", nombre + (nombre == 1 ? " élément traité. " : " éléments traités. ")
                    + "L’intervention est enregistrée dans le journal.");
        });
    }

    private String traiter(HttpServletResponse rep, Model modele,
                           Type type, int dossierId, Runnable operation) {
        rep.setHeader("Cache-Control", "no-store");
        modele.addAttribute("type", type.name());
        modele.addAttribute("dossierId", dossierId);
        try {
            if (dossierId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identifiant invalide.");
            operation.run();
        } catch (ResponseStatusException e) {
            rep.setStatus(e.getStatusCode().value());
            modele.addAttribute("erreur", e.getReason());
        }
        return VUE;
    }

}
