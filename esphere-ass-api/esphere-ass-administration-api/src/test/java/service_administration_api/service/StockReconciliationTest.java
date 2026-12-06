package service_administration_api.service;
import java.util.*;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.DTO.stock.OfficeStockSnapshot;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class StockReconciliationTest {
    final StockAttestationRepository stocks=mock(StockAttestationRepository.class);
    final MouvementStockRepository movements=mock(MouvementStockRepository.class);
    final StockReconciliationService service=new StockReconciliationService(stocks,movements);
    final OffsetDateTime old=OffsetDateTime.parse("2026-12-01T12:00:00+01:00");
    StockAttestation stock;
    @BeforeEach void setup() {
        stock=new StockAttestation();org.springframework.test.util.ReflectionTestUtils.setField(stock,"id",7L);stock.setCertTypeCode("CIMA");stock.setOfficeCode("BD1043");stock.setUpdatedAt(old);
        stock.setQuantiteDisponible(117);stock.setSeuilAlerte(90);
        when(stocks.lockCimaByOffice("BD1043")).thenReturn(List.of(stock));
    }
    OfficeStockSnapshot snapshot(int used,int remaining) {return new OfficeStockSnapshot("BD1043","Bonaberi","117",100,used,remaining,old.plusMinutes(1));}
    @Test void alignsAllThreeCountersWithoutAddingLegacyOrPinkCardStockAndKeepsTheThreshold() {
        assertFalse(service.apply(snapshot(16,84),7L,old));
        assertEquals(84,stock.getQuantiteDisponible());assertEquals(16,stock.getQuantiteTotalConsommee());
        assertEquals(100,stock.getQuantiteTotaleApprovisionnee());assertEquals(90,stock.getSeuilAlerte());assertEquals("ALERTE",stock.getStatut());
        var movement=org.mockito.ArgumentCaptor.forClass(MouvementStock.class);verify(movements).save(movement.capture());
        assertEquals(117,movement.getValue().getQuantiteAvant());assertEquals(84,movement.getValue().getQuantiteApres());assertEquals(33,movement.getValue().getQuantite());
    }
    @Test void concurrentDeductionRejectsTheStaleSnapshotRatherThanRestoringConsumedStock() {
        stock.setUpdatedAt(old.plusSeconds(2));stock.setQuantiteDisponible(83);
        assertThrows(IllegalStateException.class,()->service.apply(snapshot(16,84),7L,old));
        assertEquals(83,stock.getQuantiteDisponible());verify(stocks,never()).saveAndFlush(any());verifyNoInteractions(movements);
    }
    @Test void zeroIsAppliedOnlyFromAnExplicitValidSnapshot() {
        service.apply(snapshot(100,0),7L,old);assertEquals(0,stock.getQuantiteDisponible());assertEquals("RUPTURE",stock.getStatut());
    }
    @Test void repeatedSynchronizationDoesNotDuplicateStockMovements() {
        service.apply(snapshot(16,84),7L,old);
        service.apply(snapshot(16,84),7L,stock.getUpdatedAt());verify(movements,times(1)).save(any());
    }
    @Test void newZeroStockCanBeCreatedWithoutResettingOtherRecords() {
        when(stocks.lockCimaByOffice("BD1043")).thenReturn(List.of());
        assertTrue(service.apply(snapshot(100,0),null,null));
        var record=org.mockito.ArgumentCaptor.forClass(StockAttestation.class);verify(stocks).saveAndFlush(record.capture());
        assertEquals("cima",record.getValue().getCertTypeCode());assertEquals(100,record.getValue().getQuantiteTotalConsommee());
        verifyNoInteractions(movements);
    }
}
