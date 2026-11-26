package com.esphere.webservicecron.controller;

import com.esphere.webservicecron.service.ControleAttenteActeService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Controller
@RequiredArgsConstructor
public class ControleAttenteActeController {
    private final ControleAttenteActeService service;
    @GetMapping("/webservice/dashboard/rapport-activite/acte")
    public String controler(@RequestParam(defaultValue = "PRESTATION") ControleAttenteActeService.Type type,
                            @RequestParam(required = false) Integer id,
                            @RequestParam(required = false) String reference,
                            Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        reference = reference == null || reference.isBlank() ? null : reference.strip();
        model.addAttribute("type", type.name()); model.addAttribute("identifiant", id); model.addAttribute("reference", reference);
        if (id == null && reference == null) model.addAttribute("erreur", "Indiquez le numéro de prestation ou le code court de la visite.");
        else if (id != null && id <= 0 || reference != null && reference.length() > 100)
            model.addAttribute("erreur", "Le numéro ou la référence est invalide.");
        else {
            var dossiers = service.rechercher(type, id, reference);
            if (dossiers.isEmpty()) model.addAttribute("erreur", "Aucun dossier ne correspond aux références indiquées.");
            else if (dossiers.size() > 1) {
                model.addAttribute("dossiers", dossiers.size() > 100 ? dossiers.subList(0, 100) : dossiers);
                model.addAttribute("limite", dossiers.size() > 100);
            } else model.addAttribute("fiche", service.fiche(dossiers.getFirst(), LocalDateTime.now(ZoneId.of("Africa/Lagos"))));
        }
        return "controle-attente-acte";
    }
}
