package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.entite.pooltpv.StockAttestation;
import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;
import service_administration_api.repository.poolTPV.StockAttestationRepository;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StockSyncBureauTest {
    private final Infos_AdministrateurAgencePayLoadRepository agents = mock(Infos_AdministrateurAgencePayLoadRepository.class);
    private final StockAttestationRepository stocks = mock(StockAttestationRepository.class);
    private final StockAttestationService stockService = mock(StockAttestationService.class);
    private final CertificateService certificates = mock(CertificateService.class);
    private final RestTemplate http = mock(RestTemplate.class);
    private final StockSyncService sync = new StockSyncService(
            agents, stocks, stockService, certificates, http, new ObjectMapper());

    private void prepare() {
        var agent = new Infos_AdministrateurAgencePayLoad();
        agent.setOffice_code("BD1000");
        agent.setUsername("user");
        when(agents.findByUsername("user")).thenReturn(Optional.of(agent));
        when(certificates.ensureTokenAndGet("user")).thenReturn("test-token");
        ReflectionTestUtils.setField(sync, "statisticsUrl", "https://example.test/usage");
        when(http.exchange(eq("https://example.test/usage"), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("""
                  {"status":200,"message":"OK","data":{"items":[
                    {"office_code":"OTHER","values":[{"certificate_type":"cima","details":{"available":999}}]},
                    {"office_code":"BD1000","values":[{"certificate_type":"cima","details":{"available":12}}]}
                  ]}}
                  """));
    }

    @Test void createsOnlyRequestedOfficeFromExternalAvailability() {
        prepare();
        assertEquals(1, sync.syncBureau("BD1000", "user").created());
        verify(stockService).initierStock(argThat(r ->
                "BD1000".equals(r.getOfficeCode()) && "cima".equals(r.getCertTypeCode())
                && r.getQuantiteInitiale() == 12), eq("SYSTEM-SYNC"));
        verify(agents, never()).findOneRepresentantParBureau();
        verifyNoMoreInteractions(stockService);
    }

    @Test void replenishesExistingStockUsingDelta() {
        prepare();
        when(stocks.countByOfficeAndTypes("BD1000", "cima", null)).thenReturn(1L);
        var stock = new StockAttestation();
        stock.setQuantiteDisponible(2);
        when(stocks.findByOfficeAndType("BD1000", "cima", null)).thenReturn(Optional.of(stock));
        assertEquals(1, sync.syncBureau("BD1000", "user").updated());
        verify(stockService).ajuster(eq("BD1000"), argThat(r -> r.getDelta() == 10), eq("SYSTEM-SYNC"));
    }

    @Test void unavailableExternalApiReturnsFailureWithoutCreatingStock() {
        prepare();
        when(http.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenThrow(new IllegalStateException("API unavailable"));
        assertEquals(1, sync.syncBureau("BD1000", "user").errors());
        verifyNoInteractions(stockService);
    }

    @Test void refusesAnotherOffice() {
        prepare();
        assertEquals(1, sync.syncBureau("OTHER", "user").errors());
        verifyNoInteractions(http, stockService);
    }

    @Test void missingOfficeIsAnExplicitFailureAndNeverUsesAnotherOfficesStock() {
        prepare();
        when(http.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("""
                  {"status":200,"data":{"items":[
                    {"office_code":"OTHER","values":[{"certificate_type":"cima","details":{"available":999}}]}
                  ]}}
                  """));
        var result = sync.syncBureau("BD1000", "user");
        assertEquals(1, result.errors());
        assertTrue(result.errorMessage().contains("absent"));
        verifyNoInteractions(stockService);
    }

    @Test void officeWithoutStockIsDistinguishedFromMissingOffice() {
        prepare();
        when(http.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("""
                  {"status":200,"data":{"items":[{"office_code":"BD1000","values":[]}]}}
                  """));
        var result = sync.syncBureau("BD1000", "user");
        assertEquals(1, result.errors());
        assertTrue(result.errorMessage().contains("présent"));
        verifyNoInteractions(stockService);
    }
}
