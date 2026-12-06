package service_administration_api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.InsuranceCertificateRequest;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.ProductionPayloadRequest;
import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.ProductionPayloadResponse;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.entite.pooltpv.StockAttestation;
import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;
import service_administration_api.repository.poolTPV.StockAttestationRepository;
import service_administration_api.service.CertificateService;
import service_administration_api.service.StockSyncService;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CertificateStockRetryTest {
    private final CertificateService service = mock(CertificateService.class);
    private final Infos_AdministrateurAgencePayLoadRepository agents = mock(Infos_AdministrateurAgencePayLoadRepository.class);
    private final StockAttestationRepository stocks = mock(StockAttestationRepository.class);
    private final StockSyncService sync = mock(StockSyncService.class);
    private final CertificateController controller = new CertificateController(service, agents, stocks, sync, new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules());
    private final InsuranceCertificateRequest request = new InsuranceCertificateRequest(
            "BD1000", "117", "cima", List.of(mock(ProductionPayloadRequest.class)));

    @BeforeEach void setup() {
        when(sync.syncBureau("BD1000", "user")).thenReturn(new StockSyncService.StockSyncResult(0,1,0,0,null));
        var agent = new Infos_AdministrateurAgencePayLoad();
        agent.setOffice_code("BD1000");
        when(agents.findByUsername("user")).thenReturn(Optional.of(agent));
        when(service.sendAndSave(request, "user")).thenReturn(new ProductionPayloadResponse(201, "OK", null));
    }

    private List<StockAttestation> stock(int quantity) {
        var stock = new StockAttestation();
        stock.setCertTypeCode("cima");
        stock.setQuantiteDisponible(quantity);
        return List.of(stock);
    }

    @Test void sufficientStockIsVerifiedBeforeIssuance() {
        when(stocks.findByOfficeCode("BD1000")).thenReturn(stock(1));
        assertEquals(201, controller.createCertificate("user", request).getStatusCode().value());
        verify(sync).syncBureau("BD1000", "user");
        verify(service).sendAndSave(request, "user");
    }

    @Test void firstReloadSucceeds() {
        when(stocks.findByOfficeCode("BD1000")).thenReturn(List.of(), stock(1));
        assertEquals(201, controller.createCertificate("user", request).getStatusCode().value());
        verify(sync).syncBureau("BD1000", "user");
        verify(service).sendAndSave(request, "user");
    }

    @Test void secondReloadSucceedsAfterFailedSync() {
        when(sync.syncBureau("BD1000", "user"))
                .thenReturn(new StockSyncService.StockSyncResult(0, 0, 0, 1, "Unavailable"), new StockSyncService.StockSyncResult(0,1,0,0,null));
        when(stocks.findByOfficeCode("BD1000")).thenReturn(List.of(), List.of(), stock(1));
        assertEquals(201, controller.createCertificate("user", request).getStatusCode().value());
        verify(sync, times(2)).syncBureau("BD1000", "user");
        verify(service).sendAndSave(request, "user");
    }

    @Test void absentStockReturnsErrorOnlyAfterTwoReloads() {
        when(stocks.findByOfficeCode("BD1000")).thenReturn(List.of());
        var response = controller.createCertificate("user", request);
        assertEquals(422, response.getStatusCode().value());
        assertEquals("STOCK.NOT_INIT", response.getBody().message());
        verify(sync, times(2)).syncBureau("BD1000", "user");
        verify(stocks, times(3)).findByOfficeCode("BD1000");
        verify(service, never()).sendAndSave(any(), any());
    }

    @Test void insufficientStockAlsoReloadsTwice() {
        when(stocks.findByOfficeCode("BD1000")).thenReturn(stock(0));
        var response = controller.createCertificate("user", request);
        assertEquals("STOCK.INSUFFICIENT", response.getBody().message());
        verify(sync, times(2)).syncBureau("BD1000", "user");
        verify(service, never()).sendAndSave(any(), any());
    }

    @Test void unknownUserCannotTriggerReload() {
        when(agents.findByUsername("user")).thenReturn(Optional.empty());
        assertEquals(401, controller.createCertificate("user", request).getStatusCode().value());
        verifyNoInteractions(sync, stocks);
        verify(service, never()).sendAndSave(any(), any());
    }
    @Test void combinedVehicleNeedsTwoAttestationsBeforeIssuance() {
        when(request.productions().getFirst().vehicleHasTrailer()).thenReturn(true);
        when(stocks.findByOfficeCode("BD1000")).thenReturn(stock(1));
        assertEquals(422, controller.createCertificate("user", request).getStatusCode().value());
        verify(sync, times(2)).syncBureau("BD1000", "user");
        verify(service, never()).sendAndSave(any(), any());
    }
    @Test void twoAvailableAttestationsAllowCombinedVehicleAfterVerification() {
        when(request.productions().getFirst().vehicleHasTrailer()).thenReturn(true);
        when(stocks.findByOfficeCode("BD1000")).thenReturn(stock(2));
        assertEquals(201, controller.createCertificate("user", request).getStatusCode().value());
        verify(sync).syncBureau("BD1000", "user");
    }
    @Test void failedVerificationNeverAllowsIssuanceFromAnOldPositiveLocalStock() {
        when(sync.syncBureau("BD1000","user")).thenReturn(new StockSyncService.StockSyncResult(0,0,0,1,"STOCK_CHECK.UNAVAILABLE"));
        when(stocks.findByOfficeCode("BD1000")).thenReturn(stock(100));
        var result=controller.createCertificate("user",request);
        assertEquals(503,result.getStatusCode().value());assertEquals("STOCK_CHECK.UNAVAILABLE",result.getBody().message());
        verify(sync,times(2)).syncBureau("BD1000","user");verify(service,never()).sendAndSave(any(),any());
    }
    @Test void globalAndPinkCardRowsCannotMakeAnExhaustedCimaStockAvailable() {
        var global=new StockAttestation();global.setQuantiteDisponible(82);
        var pink=new StockAttestation();pink.setCertTypeCode("carte-rose");pink.setQuantiteDisponible(100);
        var cima=stock(0).getFirst();when(stocks.findByOfficeCode("BD1000")).thenReturn(List.of(global,pink,cima));
        assertEquals(422,controller.createCertificate("user",request).getStatusCode().value());
        verify(service,never()).sendAndSave(any(),any());
    }
    @Test void anotherOfficeInTheRequestCannotUseThisOfficesQuota() {
        var other=new InsuranceCertificateRequest("OTHER","117","cima",request.productions());
        assertEquals(403,controller.createCertificate("user",other).getStatusCode().value());
        verifyNoInteractions(sync,stocks);verify(service,never()).sendAndSave(any(),any());
    }
}
