package com.esphere.webservicecron.service;

import com.esphere.webservicecron.repository.AdherentRepository;
import com.esphere.webservicecron.repository.AyantDroitRepository;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PoliceStatusServiceTest {
    @Test
    void ficheEtListeRetiennentLaMemePeriodeDeRenouvellement() {
        var adherents = mock(AdherentRepository.class);
        var ayants = mock(AyantDroitRepository.class);
        var service = new PoliceStatusService(adherents, ayants);
        String police = "1017-2130000110";
        LocalDate effet = LocalDate.of(2026, 8, 1);
        LocalDate echeance = LocalDate.of(2027, 7, 31);
        List<Object[]> periodes = List.of(
                new Object[]{police, "ONCC", LocalDate.of(2024, 8, 1), LocalDate.of(2025, 7, 31)},
                new Object[]{police, "ONCC", effet, echeance},
                new Object[]{police, "ONCC", effet.plusDays(1), null});
        when(adherents.trouverPeriodesPolice(police)).thenReturn(periodes);
        when(adherents.trouverPeriodesPolice(null)).thenReturn(periodes);

        for (var fiche : List.of(service.obtenirStatut(police), service.obtenirToutesLesPolices().getFirst())) {
            assertEquals(effet, fiche.getDateEffet());
            assertEquals(echeance, fiche.getDateEcheance());
            assertEquals("ONCC", fiche.getSouscripteur());
        }
    }
}
