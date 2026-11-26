package service_administration_api.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.InsuranceCertificateRequest;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.ProductionPayloadRequest;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AsacDtaJsonTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test void newRequestSendsDtaToAsacInTheNestedProduction() throws Exception {
        var production = mapper.readValue("{\"dta\":50000,\"prime_nette\":85247,\"rc\":92497}", ProductionPayloadRequest.class);
        assertEquals(50000, production.dta());
        var request = new InsuranceCertificateRequest("117_1040", "117", "cima", List.of(production));
        var sent = mapper.readTree(mapper.writeValueAsString(request)).path("productions").get(0);
        assertEquals(50000, sent.path("dta").asInt());
        assertEquals(85247, sent.path("prime_nette").asInt());
        assertEquals(92497, sent.path("rc").asInt());
        assertFalse(sent.has("vignette"));
    }

    @Test void existingFrontendVignetteIsAcceptedButOnlyDtaIsSent() throws Exception {
        var production = mapper.readValue("{\"vignette\":50000}", ProductionPayloadRequest.class);
        assertEquals(50000, production.dta());
        var sent = mapper.readTree(mapper.writeValueAsString(production));
        assertEquals(50000, sent.path("dta").asInt());
        assertFalse(sent.has("vignette"));
    }

    @Test void zeroIsPreservedForBothInputNames() throws Exception {
        for (String name : List.of("dta", "vignette")) {
            var production = mapper.readValue("{\"" + name + "\":0}", ProductionPayloadRequest.class);
            var sent = mapper.readTree(mapper.writeValueAsString(production));
            assertEquals(0, production.dta());
            assertTrue(sent.has("dta"));
            assertEquals(0, sent.path("dta").asInt());
            assertFalse(sent.has("vignette"));
        }
    }

    @Test void absentOrNullAmountIsNotReplacedWithZero() throws Exception {
        for (String input : List.of("{}", "{\"dta\":null}", "{\"vignette\":null}")) {
            var production = mapper.readValue(input, ProductionPayloadRequest.class);
            assertNull(production.dta());
            var sent = mapper.readTree(mapper.writeValueAsString(production));
            assertFalse(sent.has("dta"));
            assertFalse(sent.has("vignette"));
        }
    }
}
