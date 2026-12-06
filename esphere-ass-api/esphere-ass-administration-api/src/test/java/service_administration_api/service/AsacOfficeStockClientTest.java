package service_administration_api.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.http.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AsacOfficeStockClientTest {
    CertificateService certificates=mock(CertificateService.class);
    RestTemplate http=new RestTemplate();
    MockRestServiceServer server=MockRestServiceServer.bindTo(http).build();
    AsacOfficeStockClient client=new AsacOfficeStockClient(certificates,http,new ObjectMapper());
    static final String URL="https://asac.example/api/v1/organizations/117/stock/offices/BD1043";
    static final String BODY="{\"data\":{\"office\":{\"code\":\"BD1043\",\"name\":\"Bonaberi\",\"organization\":{\"code\":\"117\"}},\"delivered\":100,\"used\":16,\"remaining\":84}}";
    @BeforeEach void setup() throws Exception {
        ReflectionTestUtils.setField(client,"url","https://asac.example/api/v1/organizations/{organization}/stock/offices/{office}");
        ReflectionTestUtils.setField(client,"organization","117");
        when(certificates.JwtLoginCertificate("USER")).thenReturn("first-token","second-token");
    }
    @Test void readsOnlyTheRequestedOfficeWithItsOwnToken() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET)).andExpect(header("Authorization","Bearer first-token"))
            .andRespond(withSuccess(BODY,MediaType.APPLICATION_JSON));
        var result=client.fetch("BD1043","USER");
        assertEquals(84,result.remaining());assertEquals(16,result.used());assertEquals(100,result.delivered());
        server.verify();
    }
    @Test void refreshes401OnceAndUsesTheNewReturnedToken() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        server.expect(requestTo(URL)).andExpect(header("Authorization","Bearer second-token")).andRespond(withSuccess(BODY,MediaType.APPLICATION_JSON));
        assertEquals(84,client.fetch("BD1043","USER").remaining());server.verify();
    }
    @Test void forbiddenIsAnErrorRatherThanAnEmptyStock() throws Exception {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertEquals("STOCK_CHECK.FORBIDDEN",assertThrows(IllegalStateException.class,()->client.fetch("BD1043","USER")).getMessage());
        verify(certificates,times(1)).JwtLoginCertificate("USER");server.verify();
    }
    @Test void rejectsOtherOfficesAndOrganizations() {
        assertThrows(IllegalStateException.class,()->client.parse(BODY,"OTHER","117"));
        assertThrows(IllegalStateException.class,()->client.parse(BODY,"BD1043","OTHER"));
    }
    @Test void rejectsMissingNegativeStringAndInconsistentCounts() {
        for(String body:new String[]{BODY.replace(",\"remaining\":84",""),BODY.replace("\"remaining\":84","\"remaining\":-1"),
            BODY.replace("\"remaining\":84","\"remaining\":\"84\""),BODY.replace("\"used\":16","\"used\":15")})
            assertThrows(IllegalStateException.class,()->client.parse(body,"BD1043","117"));
    }
    @Test void acceptsAnExplicitlyExhaustedStock() {
        var result=client.parse(BODY.replace("\"used\":16","\"used\":100").replace("\"remaining\":84","\"remaining\":0"),"BD1043","117");
        assertEquals(0,result.remaining());
    }
}
