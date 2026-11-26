package service_administration_api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.InsuranceCertificateRequest;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.ProductionPayloadRequest;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.service.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CertificatePoliceFormResponseTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final CertificateService service = mock(CertificateService.class);
    private final CertificateController controller = new CertificateController(service,
            mock(Infos_AdministrateurAgencePayLoadRepository.class),
            mock(StockAttestationRepository.class), mock(StockSyncService.class), mapper);

    @Test void lookupExposesVignetteWithoutChangingTheAsacPayload() throws Exception {
        var production = mapper.readValue("{\"dta\":50000,\"prime_nette\":85247,\"police_number\":\"1013-1010000772-6\",\"starts_at\":\"2026-10-27\"}", ProductionPayloadRequest.class);
        var request = new InsuranceCertificateRequest("117_1040", "117", "cima", List.of(production));
        when(service.checkPolice("1013-1010000772-6", "user")).thenReturn(request);
        var response = controller.checkPolice("1013-1010000772-6", "user");
        assertEquals(200, response.getStatusCode().value());
        var form = response.getBody().path("productions").get(0);
        assertEquals(50000, form.path("vignette").asInt());
        assertFalse(form.has("dta"));
        assertEquals(85247, form.path("prime_nette").asInt());
        assertEquals("2026-10-27", form.path("starts_at").asText());
        var asac = mapper.readTree(mapper.writeValueAsString(request)).path("productions").get(0);
        assertEquals(50000, asac.path("dta").asInt());
        assertFalse(asac.has("vignette"));
    }

    @Test void lookupPreservesZeroAndEachFleetAmount() throws Exception {
        var zero = mapper.readValue("{\"dta\":0}", ProductionPayloadRequest.class);
        var amount = mapper.readValue("{\"dta\":2000}", ProductionPayloadRequest.class);
        when(service.checkPolice("1013-1", "user")).thenReturn(
                new InsuranceCertificateRequest("117_1040", "117", "cima", List.of(zero, amount)));
        var productions = controller.checkPolice("1013-1", "user").getBody().path("productions");
        assertTrue(productions.get(0).has("vignette"));
        assertEquals(0, productions.get(0).path("vignette").asInt());
        assertEquals(2000, productions.get(1).path("vignette").asInt());
    }

    @Test void lookupKeepsMissingAmountsAbsent() throws Exception {
        var production = mapper.readValue("{}", ProductionPayloadRequest.class);
        when(service.checkPolice("1013-1", "user")).thenReturn(
                new InsuranceCertificateRequest("117_1040", "117", "cima", List.of(production)));
        var form = controller.checkPolice("1013-1", "user").getBody().path("productions").get(0);
        assertFalse(form.has("vignette"));
        assertFalse(form.has("dta"));
    }

    @Test void lookupStillReturnsAnEmptyListWhenPoliceIsNotFound() {
        when(service.checkPolice("1013-1", "user")).thenReturn(
                new InsuranceCertificateRequest("117_1040", "117", "cima", List.of()));
        assertEquals(0, controller.checkPolice("1013-1", "user").getBody().path("productions").size());
    }
}
