package com.esphere.webservicecron.service;

import com.esphere.webservicecron.entity.*;
import com.esphere.webservicecron.dto.response.*;
import com.esphere.webservicecron.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Mono;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SynchronisationBlocageTest {
    private final AdherentRepository adherents = mock(AdherentRepository.class);
    private final AyantDroitRepository ayants = mock(AyantDroitRepository.class);
    private final ObjectMapper mapper = new ObjectMapper();

    private SynchronisationService service(Object response) throws Exception {
        String json = mapper.writeValueAsString(response);
        WebClient client = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(org.springframework.http.HttpStatus.OK).body(json).build())).build();
        return new SynchronisationService(client, mapper, adherents, ayants,
                mock(TypePrestationRepository.class), mock(TauxPrestationRepository.class));
    }

    private Adherent adherent(String id, boolean bloque) {
        Adherent a = new Adherent();
        a.setCodeAdherent(id + "_P"); a.setPolice("P"); a.setBloque(bloque); a.setStatut("-1");
        a.setBloquePar("admin"); a.setRaisonBlocage("Prime impayee");
        return a;
    }

    @Test void sourcePresenceNeverReactivatesBlockedMember() throws Exception {
        Adherent blocked = adherent("1", true), normal = adherent("2", false);
        when(adherents.findByPolice("P")).thenReturn(List.of(blocked, normal));
        AdherentExterneDTO first = AdherentExterneDTO.builder().police("P").codeAssure("1").build();
        AdherentExterneDTO second = AdherentExterneDTO.builder().police("P").codeAssure("2").build();
        var result = service(new AdherentExterneResponse("", List.of(first, second))).desactiverAdherents("P");
        assertEquals("-1", blocked.getStatut());
        assertTrue(blocked.getBloque());
        assertEquals("Prime impayee", blocked.getRaisonBlocage());
        assertEquals("1", normal.getStatut());
        assertEquals(1, result.getNbMisAJour());
        verify(adherents, never()).findAll();
    }

    @Test void importRepairsBlockedMemberAlreadyReactivatedByOldCron() throws Exception {
        Adherent blocked = adherent("1", true); blocked.setStatut("1");
        when(adherents.findById("1_P")).thenReturn(Optional.of(blocked));
        var dto = AdherentExterneDTO.builder().police("P").codeAssure("1").build();
        service(new AdherentExterneResponse("", List.of(dto))).importerAdherents("P");
        assertEquals("-1", blocked.getStatut());
        assertEquals("admin", blocked.getBloquePar());
        verify(adherents).save(blocked);
    }

    @Test void newDependentInheritsParentBlockAndJustification() throws Exception {
        Adherent blocked = adherent("1", true);
        when(adherents.findAllById(any())).thenReturn(List.of(blocked));
        when(ayants.findAllById(any())).thenReturn(List.of());
        AyantDroitExterneDTO dto = new AyantDroitExterneDTO();
        dto.setPolice("P"); dto.setCodeAssure("1"); dto.setCodeAyantD("2");
        doAnswer(invocation -> {
            List<AyantDroit> batch = invocation.getArgument(0);
            assertEquals(1, batch.size());
            assertTrue(batch.get(0).getBloque());
            assertEquals("-1", batch.get(0).getStatut());
            assertEquals("Prime impayee", batch.get(0).getRaisonBlocage());
            return batch;
        }).when(ayants).saveAll(any());
        service(new AyantDroitExterneResponse("", List.of(dto))).importerAyantsDroit("P");
        verify(ayants).saveAll(any());
    }
    @Test void newMemberOfBlockedPolicyInheritsBlock() throws Exception {
        Adherent reference = adherent("1", true);
        when(adherents.findById("3_P")).thenReturn(Optional.empty());
        when(adherents.findFirstByPoliceAndBloque("P", true)).thenReturn(Optional.of(reference));
        var dto = AdherentExterneDTO.builder().police("P").codeAssure("3").build();
        service(new AdherentExterneResponse("", List.of(dto))).importerAdherents("P");
        var saved = org.mockito.ArgumentCaptor.forClass(Adherent.class);
        verify(adherents).save(saved.capture());
        assertTrue(saved.getValue().getBloque());
        assertEquals("-1", saved.getValue().getStatut());
        assertEquals("Prime impayee", saved.getValue().getRaisonBlocage());
    }

    @Test void importRenseigneLeGroupeEtConserveLesGroupesSansValeurSourceValide() throws Exception {
        Adherent existant = adherent("1", false);
        existant.setGroupe((short) 3);
        Adherent aCompleter = adherent("2", false);
        when(adherents.findById("1_P")).thenReturn(Optional.of(existant));
        when(adherents.findById("2_P")).thenReturn(Optional.of(aCompleter));
        var lignes = List.of(
                AdherentExterneDTO.builder().police("P").codeAssure("1").groupe("inconnu").build(),
                AdherentExterneDTO.builder().police("P").codeAssure("2").groupe(" 7 ").build(),
                AdherentExterneDTO.builder().police("P").codeAssure("3").groupe("8").build(),
                AdherentExterneDTO.builder().police("P").codeAssure("4").build());
        var rapport = service(new AdherentExterneResponse("", lignes)).importerAdherents("P");
        var sauvegardes = org.mockito.ArgumentCaptor.forClass(Adherent.class);
        verify(adherents, times(4)).save(sauvegardes.capture());
        assertEquals(Short.valueOf((short) 3), existant.getGroupe());
        assertEquals(Short.valueOf((short) 7), aCompleter.getGroupe());
        assertEquals(Short.valueOf((short) 8), sauvegardes.getAllValues().get(2).getGroupe());
        assertNull(sauvegardes.getAllValues().get(3).getGroupe());
        assertTrue(rapport.getLignesTraitees().get(3).contains("[GROUPE NON RENSEIGNE]"));
    }

    @Test void importPreserveUnGroupeExceptionDejaApplique() throws Exception {
        String police = "1017-2130000110";
        Adherent oncc = adherent("54", false);
        oncc.setCodeAdherent("54_" + police);
        oncc.setGroupe((short) 22);
        when(adherents.findById("54_" + police)).thenReturn(Optional.of(oncc));
        var dto = AdherentExterneDTO.builder().police(police).codeAssure("54").groupe("2").build();
        service(new AdherentExterneResponse("", List.of(dto))).importerAdherents(police);
        assertEquals(Short.valueOf((short) 22), oncc.getGroupe());
        verify(adherents).save(oncc);
    }
}