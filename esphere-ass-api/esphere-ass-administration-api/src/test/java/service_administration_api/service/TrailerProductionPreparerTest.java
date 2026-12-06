package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import java.util.List;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.*;
import service_administration_api.exception.TrailerRcException;
import service_administration_api.mapper.ZenAttdigAsacMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrailerProductionPreparerTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final TrailerProductionPreparer preparer = new TrailerProductionPreparer(mapper);
    private ProductionPayloadRequest source() throws Exception {
        return mapper.readValue("""
        {"certificate_variant_code":"auto","rc":361700,"police_number":"1009-1030000049",
         "starts_at":"2026-03-17","ends_at":"2027-03-16","customer_name":"GEOPROS SA",
         "customer_type":"TSPM","insured_name":"GEOPROS SA","customer_phone":"699806102",
         "licence_plate":"LTTR 897 AU","vehicle_chassis":"WDB9540321K376779","vehicle_brand":"MERCEDES",
         "vehicle_model":"954032","vehicle_category":"03","vehicle_genre":"GV12","vehicle_type":"TV11",
         "vehicule_usage":"UV304","vehicle_energy":"SEDI","fiscal_power":32,"circulation_zone":"B",
         "vehicle_first_registration_date":"2006-03-09","vehicle_has_trailer":true,
         "trailer_licence_plate":"LTSR 127 AX","trailer_brand":"WILLIAMS","trailer_model":"DSAP-2813",
         "trailer_chassis":"DSAP2813SR1357031","trailer_first_registration_date":"2021-03-01",
         "trailer_category":"03","trailer_genre":"GV08","trailer_type":"TV11",
         "trailer_gross_weight":1,"trailer_payload_capacity":1,"driver_name":"CONDUCTEUR TEST",
         "vignette":150000,"prime_nette":367900,"prime_total":572471,"tva":51071,
         "code_exoneration":"EXO-00","carte_rose":1000,"fichier_central":1000,"accessoires":2500}
        """, ProductionPayloadRequest.class);
    }
    private InsuranceCertificateRequest request(ProductionPayloadRequest... productions) {
        return new InsuranceCertificateRequest("100C206", "117", "cima", List.of(productions));
    }
    @Test void userExampleBecomesTwoDistinctAsacLinesWithConservedRc() throws Exception {
        var input = source();
        var result = preparer.prepare(request(input));
        assertEquals(2, result.productions().size());
        var tractor = result.productions().get(0); var trailer = result.productions().get(1);
        assertEquals(278229, tractor.PRIME_RC()); assertEquals(83471, trailer.PRIME_RC());
        assertEquals(input.PRIME_RC(), tractor.PRIME_RC() + trailer.PRIME_RC());
        assertFalse(tractor.vehicleHasTrailer()); assertFalse(trailer.vehicleHasTrailer());
        assertEquals("GV12", tractor.GENRE_DU_VEHICULE()); assertEquals("TV11", tractor.TYPE_DU_VEHICULE());
        assertEquals("LTTR 897 AU", tractor.IMMATRICULATION_DU_VEHICULE());
        assertEquals("LTSR 127 AX", trailer.IMMATRICULATION_DU_VEHICULE());
        assertEquals("DSAP2813SR1357031", trailer.NUMERO_DE_CHASSIS_DU_VEHICULE());
        assertEquals("WILLIAMS", trailer.MARQUE_DU_VEHICULE()); assertEquals("DSAP-2813", trailer.MODELE_DU_VEHICULE());
        assertEquals("GV08", trailer.GENRE_DU_VEHICULE()); assertEquals("TV11", trailer.TYPE_DU_VEHICULE());
        assertEquals(java.time.LocalDate.of(2021,3,1), trailer.DATE_PREMIERE_MISE_EN_CIRCULATION());
        assertEquals(1, trailer.VEHICLE_GROSS_WEIGHT()); assertEquals(1, trailer.PAYLOAD_CAPACITY());
        assertEquals(input.NOM_DU_SOUSCRIPTEUR(), trailer.NOM_DU_SOUSCRIPTEUR());
        assertEquals(input.NOM_PRENOM_CONDUCTEUR(), trailer.NOM_PRENOM_CONDUCTEUR());
        assertEquals(input.USAGE_DU_VEHICULE(), trailer.USAGE_DU_VEHICULE());
        assertEquals(input.NUMERO_DE_POLICE(), trailer.NUMERO_DE_POLICE());
        for (var line : result.productions()) {
            var json = mapper.valueToTree(line);
            assertFalse(json.has("trailer_chassis")); assertFalse(json.has("trailer_licence_plate"));
            assertTrue(json.has("dta")); assertFalse(json.has("vignette"));
        }
        assertTrue(input.vehicleHasTrailer()); assertEquals(361700, input.PRIME_RC());
    }
    @Test void financeMatchesColleagueStructureAndGroupTotalIsNotAddedTwice() throws Exception {
        var result = preparer.prepare(request(source()));
        var tractor = result.productions().get(0); var trailer = result.productions().get(1);
        assertEquals(tractor.PRIME_RC(), tractor.prime_nette()); assertEquals(trailer.PRIME_RC(), trailer.prime_nette());
        assertEquals(150000, tractor.dta()); assertEquals(0, trailer.dta());
        assertEquals(54233, tractor.tva()); assertEquals(16742, trailer.tva());
        assertEquals("EXO-00", tractor.code_exoneration()); assertEquals("EXO-01", trailer.code_exoneration());
        int combined = 0;
        for (var line : result.productions()) {
            assertEquals(2500, line.accessoires()); assertEquals(1000, line.carte_rose()); assertEquals(1000, line.fichier_central());
            combined += line.prime_nette() + line.tva() + line.dta() + line.carte_rose() + line.fichier_central() + line.accessoires();
        }
        assertEquals(591675, combined);
        assertEquals(combined, tractor.prime_total()); assertEquals(combined, trailer.prime_total());
    }
    @Test void allVehiclesWithoutTrailerRetainExactlyTheirOldMapping() throws Exception {
        for (String variant : List.of("auto", "moto")) {
            ObjectNode json = mapper.valueToTree(source()); json.put("vehicle_has_trailer", false);
            json.put("certificate_variant_code", variant); json.put("rc", 12345);
            var input = mapper.treeToValue(json, ProductionPayloadRequest.class);
            var result = preparer.prepare(request(input));
            assertEquals(1, result.productions().size());
            assertEquals(mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequestFinal(input)), mapper.valueToTree(result.productions().getFirst()));
        }
    }
    @Test void mixedFleetOnlyExpandsTheCombinedVehicleAndDoesNotMixData() throws Exception {
        ObjectNode json = mapper.valueToTree(source()); json.put("vehicle_has_trailer", false); json.put("licence_plate", "AUTRE-VEHICULE");
        var other = mapper.treeToValue(json, ProductionPayloadRequest.class);
        var result = preparer.prepare(request(other, source(), other));
        assertEquals(4, result.productions().size());
        assertEquals("AUTRE-VEHICULE", result.productions().get(0).IMMATRICULATION_DU_VEHICULE());
        assertEquals("LTSR 127 AX", result.productions().get(2).IMMATRICULATION_DU_VEHICULE());
        assertEquals("AUTRE-VEHICULE", result.productions().get(3).IMMATRICULATION_DU_VEHICULE());
    }
    @Test void incompleteTrailerAndZeroTrailerRcCannotBePrepared() throws Exception {
        ObjectNode json = mapper.valueToTree(source()); json.remove("trailer_chassis");
        var missing = mapper.treeToValue(json, ProductionPayloadRequest.class);
        assertEquals("CERT_FORM.TRAILER_RC.DETAILS_REQUIRED", assertThrows(TrailerRcException.class, () -> preparer.prepare(request(missing))).getMessage());
        json = mapper.valueToTree(source()); json.put("rc", 278229);
        var zero = mapper.treeToValue(json, ProductionPayloadRequest.class);
        assertEquals("CERT_FORM.TRAILER_RC.POSITIVE_REQUIRED", assertThrows(TrailerRcException.class, () -> preparer.prepare(request(zero))).getMessage());
    }
    @Test void preparationEndpointReturnsTwoLinesWithoutIssuingAnything() throws Exception {
        var service = mock(CertificateService.class, CALLS_REAL_METHODS);
        var agencies = mock(service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository.class);
        var stock = mock(service_administration_api.repository.poolTPV.StockAttestationRepository.class);
        var sync = mock(StockSyncService.class);
        var controller = new service_administration_api.controller.CertificateController(service, agencies, stock, sync, mapper);
        var response = controller.prepareCertificate(request(source()));
        assertEquals(2, response.getBody().productions().size());
        verifyNoInteractions(agencies, stock, sync);
        verify(service, never()).sendAndSave(any(), anyString()); verify(service, never()).JwtLoginCertificate(anyString());
    }
    @Test void actualHttpBodyMatchesPreviewAndTokenRetryNeverExpandsAgain() throws Exception {
        var rest = new org.springframework.web.client.RestTemplate();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(rest).build();
        var service = mock(CertificateService.class, CALLS_REAL_METHODS);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "restTemplate", rest);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "rcAudit", mock(RcAuditService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "objectMapper", mapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "externalApiUrl", "https://asac.example.invalid/productions");
        org.springframework.test.util.ReflectionTestUtils.setField(service, "token_final", "TEST-TOKEN");
        org.springframework.test.util.ReflectionTestUtils.setField(service, "tokenOwnerUsername", "TEST");
        doAnswer(invocation -> {
            org.springframework.test.util.ReflectionTestUtils.setField(service, "token_final", "RENEWED-TEST-TOKEN");
            return "RENEWED-TEST-TOKEN";
        }).when(service).JwtLoginCertificate("TEST");
        doAnswer(invocation -> invocation.getArgument(0)).when(service).persistProduction(any(), eq("TEST"));
        var input = request(source());
        String expected = mapper.writeValueAsString(preparer.prepare(input));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://asac.example.invalid/productions"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.method(org.springframework.http.HttpMethod.POST))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content().json(expected, true))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://asac.example.invalid/productions"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content().json(expected, true))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header("Authorization", "Bearer RENEWED-TEST-TOKEN"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                    "{\"status\":201,\"message\":\"OK\",\"data\":{\"id\":\"TEST\",\"quantity\":2,\"certificates\":[]}}", org.springframework.http.MediaType.APPLICATION_JSON));
        var result = service.sendAndSave(input, "TEST");
        assertEquals(201, result.status()); assertEquals(2, result.data().quantity());
        server.verify();
        verify(service).prepareCertificateRequest(input);
        verify(service).JwtLoginCertificate("TEST");
        verify(service).persistProduction(any(), eq("TEST"));
    }
    @Test void localAuditContextIsRemovedFromTheAsacPreparedPayload() throws Exception {
        var request=mapper.readValue("{\"office_code\":\"BD1000\",\"organization_code\":\"117\",\"certificate_type\":\"cima\",\"rc_audit_context\":\"PRIVATE-LOCAL-CONTEXT\",\"productions\":[]}",InsuranceCertificateRequest.class);
        assertEquals("PRIVATE-LOCAL-CONTEXT",request.rcAuditContext());
        assertFalse(mapper.valueToTree(new TrailerProductionPreparer(mapper).prepare(request)).has("rc_audit_context"));
    }
}
