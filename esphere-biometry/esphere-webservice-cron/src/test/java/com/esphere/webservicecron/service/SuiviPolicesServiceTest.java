package com.esphere.webservicecron.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ParameterizedPreparedStatementSetter;
import java.sql.PreparedStatement;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SuiviPolicesServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final SuiviPolicesService service = new SuiviPolicesService(jdbc);
    @AfterEach void nettoyer() { service.nettoyer(); }

    @SuppressWarnings("unchecked")
    private List<PreparedStatement> ecritures() {
        List<PreparedStatement> lignes = new ArrayList<>();
        when(jdbc.queryForList(anyString(), eq(String.class))).thenReturn(List.of("P", "Q"));
        when(jdbc.batchUpdate(anyString(), anyCollection(), eq(500), any(ParameterizedPreparedStatementSetter.class)))
                .thenAnswer(inv -> {
                    Collection<Object> donnees = inv.getArgument(1);
                    ParameterizedPreparedStatementSetter<Object> setter = inv.getArgument(3);
                    for (Object donnee : donnees) {
                        PreparedStatement ps = mock(PreparedStatement.class);
                        setter.setValues(ps, donnee); lignes.add(ps);
                    }
                    return new int[0][];
                });
        return lignes;
    }
    @Test void unePoliceSansLigneNestPasCertifieeTraitee() throws Exception {
        var lignes = ecritures();
        service.commencer(null, false);
        SuiviPolicesService.controle("P"); service.terminer(12, true);
        assertEquals(2, lignes.size());
        verify(lignes.get(0)).setString(6, "CONTROLEE");
        verify(lignes.get(1)).setString(6, "AUCUNE_LIGNE_TRAITEE");
    }
    @Test void erreurGlobaleEmpecheDeCertifierLesLotsPrepares() throws Exception {
        var lignes = ecritures(); service.commencer("P", false);
        SuiviPolicesService.controle("P"); service.terminer(12, false);
        verify(lignes.get(0)).setString(6, "EXECUTION_INCOMPLETE");
    }
    @Test void uneNouvellePoliceEstAjouteeEtLeContexteNeFuitPas() throws Exception {
        var lignes = ecritures(); service.commencer("P", false);
        SuiviPolicesService.erreur("R"); service.terminer(12, true);
        verify(lignes.get(1)).setBoolean(3, false);
        verify(lignes.get(1)).setString(6, "ECHEC");
        service.nettoyer(); service.terminer(13, true);
        assertEquals(2, lignes.size());
    }
}
