package service_administration_api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import service_administration_api.service.ReinstatementService;
import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.exception.GlobalExceptionHandler;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReinstatementControllerTest {
    final ReinstatementService service=mock(ReinstatementService.class);
    final Infos_AdministrateurAgencePayLoadRepository agents=mock(Infos_AdministrateurAgencePayLoadRepository.class);
    final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
    MockMvc mvc;
    @BeforeEach void setup() {
        var agent=new Infos_AdministrateurAgencePayLoad(); agent.setLogin("LOGIN"); agent.setUsername("ASAC-USER");
        when(agents.findByUsername("ASAC-USER")).thenReturn(java.util.Optional.of(agent));
        mvc=MockMvcBuilders.standaloneSetup(new ReinstatementController(service,agents)).setControllerAdvice(new GlobalExceptionHandler())
          .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
    }
    @Test void effectiveAsacUserMustBelongToTheAuthenticatedLogin() throws Exception {
        mvc.perform(get("/certificates/ATD-TEST/reinstate/context").param("username","ANOTHER-ASAC-USER").principal(() -> "LOGIN"))
          .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("REINSTATE.FORBIDDEN"));
        verifyNoInteractions(service);
    }
    @Test void selectedAccountWorksEvenWhenLoginHasMultipleAccounts() throws Exception {
        when(agents.findByLoginIgnoreCase(anyString())).thenThrow(
            new org.springframework.dao.IncorrectResultSizeDataAccessException(1,2));
        var second=new Infos_AdministrateurAgencePayLoad(); second.setLogin("LOGIN"); second.setUsername("SECOND-ASAC");
        when(agents.findByUsername("SECOND-ASAC")).thenReturn(java.util.Optional.of(second));
        for(String selected:java.util.List.of("ASAC-USER","SECOND-ASAC")) {
            mvc.perform(get("/certificates/ATD-TEST/reinstate/context").param("username",selected).principal(() -> "login"))
                .andExpect(status().isOk());
            verify(service).context("ATD-TEST",selected);
        }
        verify(agents,never()).findByLoginIgnoreCase(anyString());
    }
    @Test void anotherLoginsAccountIsForbidden() throws Exception {
        var other=new Infos_AdministrateurAgencePayLoad(); other.setLogin("OTHER-LOGIN"); other.setUsername("OTHER-ASAC");
        when(agents.findByUsername("OTHER-ASAC")).thenReturn(java.util.Optional.of(other));
        mvc.perform(get("/certificates/ATD-TEST/reinstate/context").param("username","OTHER-ASAC").principal(() -> "LOGIN"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("REINSTATE.FORBIDDEN"));
        verifyNoInteractions(service);
    }
    @Test void unauthenticatedRequestCannotResolveAnAccount() throws Exception {
        mvc.perform(get("/certificates/ATD-TEST/reinstate/context").param("username","ASAC-USER"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(agents,service);
    }
    @Test void missingFieldsCannotReachTheExternalOperation() throws Exception {
        mvc.perform(post("/certificates/ATD-TEST/reinstate").param("username","ASAC-USER").principal(() -> "LOGIN")
          .contentType("application/json").content("{\"ends_at\":\"2027-02-16\",\"net_premium\":0,\"total_premium\":0}"))
          .andExpect(status().isUnprocessableEntity()); verifyNoInteractions(service);
    }
    @Test void documentedBodyReturns201AndDelegatesOnlyOnce() throws Exception {
        when(service.reinstate(eq("ATD-TEST"),eq("ASAC-USER"),any())).thenReturn(mapper.readTree("{\"status\":201,\"data\":{\"certificate\":{\"reference\":\"NEW\"}}}"));
        mvc.perform(post("/certificates/ATD-TEST/reinstate").param("username","ASAC-USER").principal(() -> "LOGIN")
          .contentType("application/json").content("{\"ends_at\":\"2027-02-16\",\"net_premium\":0,\"total_premium\":0,\"vat\":0}"))
          .andExpect(status().isCreated()).andExpect(jsonPath("$.data.certificate.reference").value("NEW"));
        verify(service).reinstate(eq("ATD-TEST"),eq("ASAC-USER"),any());
    }
}
