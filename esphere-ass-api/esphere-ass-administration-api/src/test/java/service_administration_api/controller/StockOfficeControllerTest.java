package service_administration_api.controller;
import java.time.OffsetDateTime;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import service_administration_api.service.*;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.DTO.stock.OfficeStockSnapshot;
import service_administration_api.exception.GlobalExceptionHandler;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class StockOfficeControllerTest {
    final Infos_AdministrateurAgencePayLoadRepository agents=mock(Infos_AdministrateurAgencePayLoadRepository.class);
    final StockAttestationRepository stocks=mock(StockAttestationRepository.class);
    final StockSyncService sync=mock(StockSyncService.class);
    final AsacOfficeStockClient client=mock(AsacOfficeStockClient.class);
    MockMvc mvc;
    @BeforeEach void setup() {
        var agent=new Infos_AdministrateurAgencePayLoad();agent.setUsername("ASAC");agent.setLogin("LOGIN");agent.setOffice_code("BD1043");
        when(agents.findByUsername("ASAC")).thenReturn(Optional.of(agent));
        mvc=MockMvcBuilders.standaloneSetup(new StockOfficeController(agents,stocks,sync,client)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }
    @Test void readsOnlyTheOfficeBoundToTheAuthenticatedAccount() throws Exception {
        when(client.fetch("BD1043","ASAC")).thenReturn(new OfficeStockSnapshot("BD1043","Bonaberi","117",100,16,84,OffsetDateTime.now()));
        mvc.perform(get("/stock/current/status").param("username","ASAC").param("office","OTHER").principal(()->"login"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.officeCode").value("BD1043"))
            .andExpect(jsonPath("$.data.remaining").value(84)).andExpect(jsonPath("$.data.verified").value(true));
        verify(client).fetch("BD1043","ASAC");verifyNoInteractions(sync);
    }
    @Test void aDifferentLoginCannotRefreshThisAccount() throws Exception {
        mvc.perform(post("/stock/current/refresh").param("username","ASAC").principal(()->"OTHER"))
            .andExpect(status().isForbidden());verifyNoInteractions(sync,client,stocks);
    }
    @Test void refreshFailureRetainsTheLastLocalQuantityAndMarksItUnverified() throws Exception {
        var local=new StockAttestation();local.setCertTypeCode("cima");local.setQuantiteDisponible(84);
        when(stocks.findByOfficeCode("BD1043")).thenReturn(List.of(local));
        when(sync.syncBureau("BD1043","ASAC")).thenReturn(new StockSyncService.StockSyncResult(0,0,0,1,"STOCK_CHECK.UNAVAILABLE"));
        mvc.perform(post("/stock/current/refresh").param("username","ASAC").principal(()->"LOGIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.remaining").value(84))
            .andExpect(jsonPath("$.data.verified").value(false)).andExpect(jsonPath("$.data.status").value("UNKNOWN"));
        verifyNoInteractions(client);verify(stocks,never()).save(any());
    }
}
