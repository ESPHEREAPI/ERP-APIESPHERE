package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import service_administration_api.DTO.pooltpv.ReinstateRequest;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ReinstatementTransportTest {
    final ReinstateRequest body=new ReinstateRequest(LocalDate.of(2027,2,16),BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO);
    final String expected="{\"ends_at\":\"2027-02-16\",\"net_premium\":0,\"total_premium\":0,\"vat\":0}";
    private CertificateService client(RestTemplate rest,String host) throws Exception {
        var service=mock(CertificateService.class,CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service,"restTemplate",rest);
        ReflectionTestUtils.setField(service,"objectMapper",new ObjectMapper().findAndRegisterModules());
        ReflectionTestUtils.setField(service,"reinstateApiUrl","https://"+host+"/api/v1/certificates/{ref}/reinstate");
        doReturn("TEST-TOKEN").when(service).JwtLoginCertificate("USER"); return service;
    }
    @Test void exactPostContractWorksWithTheConfiguredDevAndProdUrls() throws Exception {
        for(String host:new String[]{"ppeatt-api.asac.cm","eattestation-api.asac.cm"}) {
            var rest=new RestTemplate(); var server=MockRestServiceServer.bindTo(rest).build(); var client=client(rest,host);
            server.expect(requestTo("https://"+host+"/api/v1/certificates/ATD-TEST/reinstate"))
                .andExpect(method(HttpMethod.POST)).andExpect(header("Authorization","Bearer TEST-TOKEN"))
                .andExpect(content().json(expected,true)).andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body("{\"status\":201}"));
            assertEquals("{\"status\":201}",client.requestReinstatement("ATD-TEST",body,"USER")); server.verify();
        }
    }
    @Test void rejected401RenewsOnceAndKeepsExactlyTheSameBody() throws Exception {
        var rest=new RestTemplate(); var server=MockRestServiceServer.bindTo(rest).build(); var client=client(rest,"ppeatt-api.asac.cm");
        doReturn("TEST-TOKEN","RENEWED-TOKEN").when(client).JwtLoginCertificate("USER");
        server.expect(requestTo("https://ppeatt-api.asac.cm/api/v1/certificates/ATD-TEST/reinstate"))
            .andExpect(content().json(expected,true)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        server.expect(requestTo("https://ppeatt-api.asac.cm/api/v1/certificates/ATD-TEST/reinstate"))
            .andExpect(header("Authorization","Bearer RENEWED-TOKEN")).andExpect(content().json(expected,true))
            .andRespond(withStatus(HttpStatus.CREATED).body("{\"status\":201}"));
        client.requestReinstatement("ATD-TEST",body,"USER"); server.verify(); verify(client,times(2)).JwtLoginCertificate("USER");
    }
    @Test void otherErrorsAreNeverAutomaticallyRetried() throws Exception {
        for(HttpStatus status:new HttpStatus[]{HttpStatus.FORBIDDEN,HttpStatus.NOT_FOUND,HttpStatus.UNPROCESSABLE_ENTITY,HttpStatus.INTERNAL_SERVER_ERROR}) {
            var rest=new RestTemplate(); var server=MockRestServiceServer.bindTo(rest).build(); var client=client(rest,"ppeatt-api.asac.cm");
            server.expect(requestTo("https://ppeatt-api.asac.cm/api/v1/certificates/ATD-TEST/reinstate")).andRespond(withStatus(status));
            assertThrows(org.springframework.web.client.HttpStatusCodeException.class,() -> client.requestReinstatement("ATD-TEST",body,"USER"));
            server.verify(); verify(client,times(1)).JwtLoginCertificate("USER");
        }
    }
}
