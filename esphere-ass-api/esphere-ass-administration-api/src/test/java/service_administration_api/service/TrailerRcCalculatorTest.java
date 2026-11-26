package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.*;
import service_administration_api.exception.TrailerRcException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrailerRcCalculatorTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private ProductionPayloadRequest input(int total) throws Exception {
        return mapper.readValue("""
            {"vehicle_has_trailer":true,"vehicle_category":"03","vehicule_usage":"UV304",
             "vehicle_energy":"SEDI","fiscal_power":32,"circulation_zone":"B",
             "starts_at":"2026-03-17","ends_at":"2027-03-16","rc":%d}
            """.formatted(total), ProductionPayloadRequest.class);
    }
    @Test void annualTariffHasNoTenPercentReductionAndReconcilesExactly() throws Exception {
        var quote = new TrailerRcCalculator().validate(input(361700));
        assertEquals(278229, quote.rc_without_trailer());
        assertEquals(83471, quote.rc_trailer());
        assertEquals(quote.rc_total(), quote.rc_without_trailer() + quote.rc_trailer());
        assertEquals(176, quote.tariff_row());
    }
    @Test void zeroAndNegativeTrailerAmountsAreBothBlocked() throws Exception {
        for (int total : new int[] {278229, 250406}) {
            var production = input(total);
            var ex = assertThrows(TrailerRcException.class, () -> new TrailerRcCalculator().validate(production));
            assertEquals("CERT_FORM.TRAILER_RC.POSITIVE_REQUIRED", ex.getMessage());
            assertEquals(total - 278229, ex.getParameters().get("trailer"));
        }
    }
    @Test void missingAndAmbiguousTariffsCannotBeGuessed() throws Exception {
        var tree = mapper.valueToTree(input(361700));
        ((com.fasterxml.jackson.databind.node.ObjectNode) tree).put("fiscal_power", 100000);
        var missing = mapper.treeToValue(tree, ProductionPayloadRequest.class);
        assertEquals("CERT_FORM.TRAILER_RC.TARIFF_NOT_FOUND",
                assertThrows(TrailerRcException.class, () -> new TrailerRcCalculator().calculate(missing)).getMessage());
    }
    @Test void badTrailerAmountStopsTheServiceBeforeAnyExternalCall() throws Exception {
        var service = mock(CertificateService.class, CALLS_REAL_METHODS);
        var request = new InsuranceCertificateRequest("TEST", "117", "cima", List.of(input(278229)));
        assertThrows(TrailerRcException.class, () -> service.sendAndSave(request, "TEST"));
        verify(service, never()).JwtLoginCertificate(anyString());
    }
    @Test void vehicleWithoutTrailerKeepsTheExistingFlow() throws Exception {
        var service = mock(CertificateService.class, CALLS_REAL_METHODS);
        var production = mapper.readValue("{\"vehicle_has_trailer\":false}", ProductionPayloadRequest.class);
        assertDoesNotThrow(() -> service.validateTrailerRc(new InsuranceCertificateRequest("TEST", "117", "cima", List.of(production))));
    }
    private ProductionPayloadRequest dated(String start, String end, int total) throws Exception {
        var json = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(input(total));
        json.put("starts_at", start); json.put("ends_at", end);
        return mapper.treeToValue(json, ProductionPayloadRequest.class);
    }
    @Test void shortContractCountsBothDatesAndRoundsToNearestFranc() throws Exception {
        var quote = new TrailerRcCalculator().validate(dated("2026-01-01", "2026-06-30", 200000));
        assertEquals(181, quote.covered_days());
        assertEquals(365, quote.annual_days());
        assertEquals(137971, quote.rc_without_trailer());
        assertEquals(62029, quote.rc_trailer());
        var day = new TrailerRcCalculator().calculate(dated("2026-01-01", "2026-01-01", 1000));
        assertEquals(1, day.covered_days());
        assertEquals(762, day.rc_without_trailer());
    }
    @Test void leapYearContractUsesItsActualAnnualDuration() throws Exception {
        var quote = new TrailerRcCalculator().validate(dated("2023-03-01", "2024-02-29", 361700));
        assertEquals(366, quote.covered_days());
        assertEquals(366, quote.annual_days());
        assertEquals(278229, quote.rc_without_trailer());
        assertEquals(83471, quote.rc_trailer());
    }
    @Test void reversedMissingAndLongerThanAnnualDatesAreRejected() throws Exception {
        var calculator = new TrailerRcCalculator();
        var reversed = dated("2026-06-30", "2026-01-01", 361700);
        assertEquals("CERT_FORM.TRAILER_RC.INVALID_DATES", assertThrows(TrailerRcException.class,
                () -> calculator.calculate(reversed)).getMessage());
        var longContract = dated("2026-01-01", "2027-01-01", 361700);
        assertEquals("CERT_FORM.TRAILER_RC.MAX_ONE_YEAR", assertThrows(TrailerRcException.class,
                () -> calculator.calculate(longContract)).getMessage());
    }
    @Test void httpQuoteAndIssuanceGuardRunBeforeStockOrAsac() throws Exception {
        var service = mock(CertificateService.class, CALLS_REAL_METHODS);
        var agencies = mock(service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository.class);
        var stock = mock(service_administration_api.repository.poolTPV.StockAttestationRepository.class);
        var sync = mock(StockSyncService.class);
        var agency = new service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad();
        agency.setOffice_code("TEST");
        when(agencies.findByUsername("TEST")).thenReturn(java.util.Optional.of(agency));
        var controller = new service_administration_api.controller.CertificateController(service, agencies, stock, sync, mapper);
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new service_administration_api.exception.GlobalExceptionHandler())
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(mapper)).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/certificates/trailer-rc/quote")
                .contentType("application/json").content(mapper.writeValueAsString(input(361700))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.rc_trailer").value(83471));
        var request = new InsuranceCertificateRequest("TEST", "117", "cima", List.of(input(278229)));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/certificates/TEST")
                .contentType("application/json").content(mapper.writeValueAsString(request)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnprocessableEntity())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("CERT_FORM.TRAILER_RC.POSITIVE_REQUIRED"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.params.trailer").value(0));
        verifyNoInteractions(stock, sync);
        verify(service, never()).sendAndSave(any(), anyString());
        verify(service, never()).JwtLoginCertificate(anyString());
    }
}
