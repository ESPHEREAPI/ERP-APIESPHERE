package service_administration_api.service;
import org.junit.jupiter.api.*;
import java.time.OffsetDateTime;
import java.util.*;
import service_administration_api.DTO.stock.OfficeStockSnapshot;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.repository.poolTPV.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class StockSyncBureauTest {
    final Infos_AdministrateurAgencePayLoadRepository agents=mock(Infos_AdministrateurAgencePayLoadRepository.class);
    final StockAttestationRepository stocks=mock(StockAttestationRepository.class);
    final AsacOfficeStockClient client=mock(AsacOfficeStockClient.class);
    final StockReconciliationService reconciliation=mock(StockReconciliationService.class);
    final StockSyncService sync=new StockSyncService(agents,stocks,client,reconciliation);
    final OfficeStockSnapshot remote=new OfficeStockSnapshot("BD1000","Office","117",100,88,12,OffsetDateTime.now());
    @BeforeEach void prepare() {
        var agent=new Infos_AdministrateurAgencePayLoad();agent.setOffice_code("BD1000");agent.setUsername("user");
        when(agents.findByUsername("user")).thenReturn(Optional.of(agent));when(client.fetch("BD1000","user")).thenReturn(remote);
    }
    @Test void createsOnlyRequestedOfficeFromExternalAvailability() {
        when(reconciliation.apply(remote,null,null)).thenReturn(true);
        assertEquals(1,sync.syncBureau("BD1000","user").created());verify(reconciliation).apply(remote,null,null);
        verify(agents,never()).findAll();
    }
    @Test void replacesExistingCountersUsingTheSnapshotNotAnAddedQuantity() {
        var stock=new StockAttestation();stock.setCertTypeCode("cima");stock.setQuantiteDisponible(2);
        org.springframework.test.util.ReflectionTestUtils.setField(stock,"id",7L);
        var updated=OffsetDateTime.now().minusHours(1);stock.setUpdatedAt(updated);
        when(stocks.findByOfficeCode("BD1000")).thenReturn(List.of(stock));
        assertEquals(1,sync.syncBureau("BD1000","user").updated());verify(reconciliation).apply(remote,7L,updated);
    }
    @Test void unavailableExternalApiReturnsFailureWithoutCreatingStock() {
        when(client.fetch("BD1000","user")).thenThrow(new IllegalStateException("STOCK_CHECK.UNAVAILABLE"));
        assertEquals(1,sync.syncBureau("BD1000","user").errors());verifyNoInteractions(reconciliation);
    }
    @Test void refusesAnotherOffice() {
        assertEquals(1,sync.syncBureau("OTHER","user").errors());verifyNoInteractions(client,reconciliation);
    }
    @Test void missingOfficeIsAnExplicitFailureAndNeverUsesAnotherOfficesStock() {
        when(client.fetch("BD1000","user")).thenThrow(new IllegalStateException("STOCK_CHECK.WRONG_OFFICE"));
        var result=sync.syncBureau("BD1000","user");assertEquals(1,result.errors());
        assertEquals("STOCK_CHECK.WRONG_OFFICE",result.errorMessage());verifyNoInteractions(reconciliation);
    }
}
