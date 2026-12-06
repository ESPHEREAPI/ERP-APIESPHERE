package service_administration_api.service;
import java.util.*;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.DTO.stock.OfficeStockSnapshot;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class StockSyncCronTest {
    final Infos_AdministrateurAgencePayLoadRepository agents=mock(Infos_AdministrateurAgencePayLoadRepository.class);
    final StockAttestationRepository stocks=mock(StockAttestationRepository.class);
    final AsacOfficeStockClient client=mock(AsacOfficeStockClient.class);
    final StockReconciliationService reconciliation=mock(StockReconciliationService.class);
    final StockSyncService sync=new StockSyncService(agents,stocks,client,reconciliation);
    Infos_AdministrateurAgencePayLoad account(String office,String user) {
        var a=new Infos_AdministrateurAgencePayLoad();a.setOffice_code(office);a.setUsername(user);return a;
    }
    @Test void scheduledRunUpdatesEveryOfficeWithoutAnyLoggedInUserAndTriesAnotherAccountOn403() {
        var denied=account("BD1043","DENIED");var good=account("BD1043","GOOD");var other=account("BD1000","OTHER");
        when(agents.findAll()).thenReturn(List.of(denied,good,other));
        for(var a:List.of(denied,good,other)) when(agents.findByUsername(a.getUsername())).thenReturn(Optional.of(a));
        when(client.fetch("BD1043","DENIED")).thenThrow(new IllegalStateException("STOCK_CHECK.FORBIDDEN"));
        var first=new OfficeStockSnapshot("BD1043","Office","117",100,16,84,OffsetDateTime.now());
        var second=new OfficeStockSnapshot("BD1000","Office","117",500,500,0,OffsetDateTime.now());
        when(client.fetch("BD1043","GOOD")).thenReturn(first);when(client.fetch("BD1000","OTHER")).thenReturn(second);
        sync.syncScheduled();
        assertEquals(0,sync.getLastResult().errors());assertEquals(2,sync.getLastResult().updated());
        verify(reconciliation).apply(first,null,null);verify(reconciliation).apply(second,null,null);
    }
    @Test void unavailableOfficeRetainsItsStockAndDoesNotPreventTheNextOfficeFromUpdating() {
        var bad=account("BAD","U1");var good=account("GOOD","U2");
        when(agents.findAll()).thenReturn(List.of(bad,good));
        when(agents.findByUsername("U1")).thenReturn(Optional.of(bad));when(agents.findByUsername("U2")).thenReturn(Optional.of(good));
        when(client.fetch("BAD","U1")).thenThrow(new IllegalStateException("STOCK_CHECK.UNAVAILABLE"));
        var next=new OfficeStockSnapshot("GOOD","Office","117",100,16,84,OffsetDateTime.now());when(client.fetch("GOOD","U2")).thenReturn(next);
        var result=sync.syncNow();assertEquals(1,result.errors());verify(reconciliation).apply(next,null,null);verifyNoMoreInteractions(reconciliation);
    }
    @Test void aUserFromAnotherOfficeCannotTriggerItsSynchronization() {
        when(agents.findByUsername("USER")).thenReturn(Optional.of(account("OTHER","USER")));
        assertEquals(1,sync.syncBureau("TARGET","USER").errors());verifyNoInteractions(client,reconciliation);
    }
}
