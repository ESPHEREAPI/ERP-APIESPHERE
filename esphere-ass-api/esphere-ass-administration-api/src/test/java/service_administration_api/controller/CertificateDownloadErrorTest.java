package service_administration_api.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import service_administration_api.exception.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.service.*;
import java.util.Map;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CertificateDownloadErrorTest {
    @Test void pdfRequestReceivesJsonErrorWithoutErrorDispatch() throws Exception {
        var service = mock(CertificateService.class);
        when(service.getPdfBytes("REF")).thenThrow(new ExternalApiPayloadException(502,
                new ApiErrorPayloadResponse("Document ASAC indisponible", Map.of())));
        var controller = new CertificateController(service,
                mock(Infos_AdministrateurAgencePayLoadRepository.class),
                mock(StockAttestationRepository.class), mock(StockSyncService.class), new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules());
        var mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(get("/certificates/ref/REF/download").accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("Document ASAC indisponible"));
    }
}
