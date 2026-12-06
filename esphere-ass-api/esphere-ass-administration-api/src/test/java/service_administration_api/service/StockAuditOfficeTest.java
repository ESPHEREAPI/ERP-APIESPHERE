package service_administration_api.service;
import org.junit.jupiter.api.Test;
import java.time.OffsetDateTime;
import java.util.List;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.DTO.stock.OfficeStockSnapshot;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class StockAuditOfficeTest {
    @Test void usesTheAsacAccountAndComparesOnlyThisOfficesCimaQuota() {
        var stocks=mock(StockAttestationRepository.class);var moves=mock(MouvementStockRepository.class);
        var agents=mock(Infos_AdministrateurAgencePayLoadRepository.class);var client=mock(AsacOfficeStockClient.class);
        var agent=new Infos_AdministrateurAgencePayLoad();agent.setLogin("LOGIN");agent.setOffice_code("BD1043");agent.setUsername("ASAC-USER");
        when(agents.findAll()).thenReturn(List.of(agent));
        var global=new StockAttestation();global.setQuantiteDisponible(82);
        var cima=new StockAttestation();cima.setCertTypeCode("cima");cima.setQuantiteDisponible(35);cima.setQuantiteTotaleApprovisionnee(100);cima.setQuantiteTotalConsommee(65);
        var pink=new StockAttestation();pink.setCertTypeCode("carte-rose");pink.setQuantiteDisponible(0);
        when(stocks.findByOfficeCode("BD1043")).thenReturn(List.of(global,cima,pink));
        when(client.fetch("BD1043","ASAC-USER")).thenReturn(new OfficeStockSnapshot("BD1043","Bonaberi","117",100,16,84,OffsetDateTime.now()));
        var audit=new StockAuditService(stocks,moves,client,agents).getAudit("BD1043","login");
        assertEquals(35,audit.localTotalDisponible());assertEquals(84,audit.externalTotalAvailable());assertEquals(-49,audit.deltaDisponible());
        assertEquals(1,audit.items().size());assertNull(audit.externalApiError());verify(client).fetch("BD1043","ASAC-USER");
    }
}
