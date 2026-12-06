package service_administration_api.service;
import org.junit.jupiter.api.Test;
import java.util.List;
import service_administration_api.entite.pooltpv.StockAttestation;
import static org.junit.jupiter.api.Assertions.*;
class CimaStockPolicyTest {
    StockAttestation stock(String type,int count) {var s=new StockAttestation();s.setCertTypeCode(type);s.setQuantiteDisponible(count);return s;}
    @Test void neverAddsGlobalOrPinkCardsToCima() {
        var cima=stock("CIMA",0);assertSame(cima,CimaStockPolicy.select(List.of(stock(null,82),cima,stock("carte-rose",100))).orElseThrow());
    }
    @Test void missingAndAmbiguousCimaStocksAreNotTreatedAsAnAvailableGlobalStock() {
        assertTrue(CimaStockPolicy.select(List.of(stock(null,100))).isEmpty());
        assertThrows(IllegalStateException.class,()->CimaStockPolicy.select(List.of(stock("cima",10),stock("CIMA",10))));
    }
    @Test void alertThresholdIsInclusive() {
        assertEquals("ALERTE",CimaStockPolicy.status(50,50,10));assertEquals("CRITIQUE",CimaStockPolicy.status(10,50,10));
        assertEquals("RUPTURE",CimaStockPolicy.status(0,50,10));assertEquals("NORMAL",CimaStockPolicy.status(51,50,10));
    }
}
