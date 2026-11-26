package com.esphere.webservicecron.controller;

import com.esphere.webservicecron.service.AdminAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Endpoint de re-authentification pour les actions critiques (désactivation).
 * Vérifie login + mot de passe avant d'autoriser l'action côté client.
 */
@RestController
@RequestMapping("/webservice/auth")
@RequiredArgsConstructor
public class AuthVerifController {

    private final AdminAuthService adminAuthService;

    @PostMapping("/verifier")
    public ResponseEntity<Map<String, Object>> verifier(@RequestBody Map<String, String> body) {
        String login = body.getOrDefault("login", "").trim();
        String motDePasse = body.getOrDefault("motDePasse", "");

        if (login.isBlank() || motDePasse.isBlank()) {
            return ResponseEntity.ok(Map.of("ok", false, "message", "Login et mot de passe requis."));
        }

        return adminAuthService.authentifier(login, motDePasse)
                .<ResponseEntity<Map<String, Object>>>map(r -> ResponseEntity.ok(Map.of(
                        "ok", true,
                        "login", r.login(),
                        "nomComplet", r.nomComplet(),
                        "profil", r.profilLibelle()
                )))
                .orElseGet(() -> ResponseEntity.ok(Map.of(
                        "ok", false,
                        "message", "Login ou mot de passe incorrect, ou droits insuffisants."
                )));
    }
}
