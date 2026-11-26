package com.esphere.webservicecron.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static com.esphere.webservicecron.service.InterventionActeService.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InterventionActeServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AdminAuthService auth = mock(AdminAuthService.class);
    private final InterventionActeService service = new InterventionActeService(jdbc, new ObjectMapper(), auth);

    private Ligne ligne(int id, String etat) {
        return new Ligne(id, "Acte", "P", etat, new BigDecimal("2500"), new BigDecimal("3"),
                new BigDecimal("2500"), new BigDecimal("3"));
    }

    private String dossier(Ligne... lignes) {
        when(auth.authentifier("admin", "secret")).thenReturn(Optional.of(
                new AdminAuthService.ResultatAuth("admin", "Admin", "ADMIN", "Admin")));
        when(jdbc.query(contains("FROM dbx45ty_ligne_prestation"), org.mockito.ArgumentMatchers.<RowMapper<Ligne>>any(), eq(10)))
                .thenReturn(List.of(lignes));
        return service.consulter(Type.PRESTATION, 10, "admin", "secret").empreinte();
    }

    @Test void refuseUneQuantiteAuDessusDuPlafondSansEcrire() {
        String version = dossier(ligne(1, "encaisse"));
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.appliquer(
                Type.PRESTATION, 10, 1, Action.CORRIGER, new BigDecimal("2000"),
                new BigDecimal("5"), null, version, "admin", "secret")).getStatusCode().value());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test void correctionEcritUniquementLesColonnesModifiees() {
        String version = dossier(ligne(1, "encaisse"));
        var valeur = new BigDecimal("2000");
        assertEquals(1, service.appliquer(Type.PRESTATION, 10, 1, Action.CORRIGER, valeur,
                null, null, version, "admin", "secret"));
        verify(jdbc).update(contains("SET valeur_modif = COALESCE(?, valeur_modif)"), eq(valeur), isNull(), eq(1));
        verify(jdbc).update(contains("INSERT INTO gestion_acte_audit"),
                eq("admin"), eq("PRESTATION"), eq(10), eq(1), eq("CORRIGER"), eq(""), anyString(), anyString());
    }

    @Test void rejetGroupeInclutEncaisseEtIgnoreAttenteEtRejet() {
        String version = dossier(ligne(1, "encaisse"), ligne(2, "attente_validation"), ligne(3, "rejete"));
        assertEquals(1, service.appliquer(Type.PRESTATION, 10, null, Action.TOUT_REJETER, null,
                null, "Erreur signalée", version, "admin", "secret"));
        verify(jdbc).update(contains("SET etat = 'rejete'"), eq(1));
        verify(jdbc, never()).update(contains("SET etat = 'rejete'"), intThat(id -> id != 1));
    }

    @Test void refuseUnRejetSansMotifOuSurUnDossierModifie() {
        dossier(ligne(1, "valide"));
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.appliquer(
                Type.PRESTATION, 10, 1, Action.REJETER, null, null, " ", "ancienne",
                "admin", "secret")).getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.appliquer(
                Type.PRESTATION, 10, 1, Action.REJETER, null, null, "Motif", "ancienne",
                "admin", "secret")).getStatusCode().value());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }
}
