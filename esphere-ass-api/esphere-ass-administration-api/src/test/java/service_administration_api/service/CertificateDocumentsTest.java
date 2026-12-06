package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import service_administration_api.mapper.ProductionMapper;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.*;
import org.springframework.web.client.RestTemplate;
import java.util.Optional;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CertificateDocumentsTest {
    @Mock CertificateRepository certificateRepository;
    @Mock ProductionPayloadRepository productionRepository;
    @Mock RestTemplate restTemplate;
    @Spy ProductionMapper mapper = new ProductionMapper();
    @org.mockito.Mock service_administration_api.service.RcAuditService rcAudit;
    @InjectMocks CertificateService service;

    @Test void signedParentUsesExactLinkWithoutSharedTokenAndArchivesDocument() {
        CertificatePlayLoad cert = new CertificatePlayLoad();
        cert.setDownloadLink("https://example.test/document?signature=a%2Fb&expires=123");
        byte[] jpeg = new byte[]{(byte) 255, (byte) 216, (byte) 255, 0};
        when(certificateRepository.findByReference("PARENT")).thenReturn(Optional.of(cert));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "token_final", "another-office-token");
        when(restTemplate.exchange(eq(java.net.URI.create(cert.getDownloadLink())),
                eq(org.springframework.http.HttpMethod.GET),
                argThat((org.springframework.http.HttpEntity<?> request) ->
                        !request.getHeaders().containsKey("Authorization")), eq(byte[].class)))
                .thenReturn(org.springframework.http.ResponseEntity.ok(jpeg));
        assertArrayEquals(jpeg, service.getPdfBytes("PARENT"));
        assertArrayEquals(jpeg, cert.getPdfBytes());
        verify(certificateRepository).save(cert);
        clearInvocations(restTemplate);
        assertArrayEquals(jpeg, service.getPdfBytes("PARENT"));
        verifyNoInteractions(restTemplate);
    }

    @Test void signedChildArchivesOnlyTheRoseAndRecoversAnEmptyBlob() {
        CertificatePlayLoad cert = new CertificatePlayLoad();
        cert.setPdfBytes("%PDF-parent".getBytes());
        cert.setChildDocumentBytes(new byte[0]);
        cert.setChildDownloadLink("https://example.test/rose?signature=child");
        when(certificateRepository.findByReference("CHILD")).thenReturn(Optional.empty());
        when(certificateRepository.findByChildReference("CHILD")).thenReturn(Optional.of(cert));
        byte[] pdf = "%PDF-child".getBytes();
        when(restTemplate.exchange(eq(java.net.URI.create(cert.getChildDownloadLink())),
                eq(org.springframework.http.HttpMethod.GET), any(org.springframework.http.HttpEntity.class),
                eq(byte[].class))).thenReturn(org.springframework.http.ResponseEntity.ok(pdf));
        assertArrayEquals(pdf, service.getPdfBytes("CHILD"));
        assertArrayEquals(pdf, cert.getChildDocumentBytes());
        assertArrayEquals("%PDF-parent".getBytes(), cert.getPdfBytes());
        verify(certificateRepository).save(cert);
    }

    @Test void unsignedDocumentKeepsItsAuthentication() {
        CertificatePlayLoad cert = new CertificatePlayLoad();
        cert.setDownloadLink("https://example.test/private-document");
        when(certificateRepository.findByReference("PARENT")).thenReturn(Optional.of(cert));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "token_final", "own-token");
        when(restTemplate.exchange(eq(java.net.URI.create(cert.getDownloadLink())),
                eq(org.springframework.http.HttpMethod.GET),
                argThat((org.springframework.http.HttpEntity<?> request) ->
                        "Bearer own-token".equals(request.getHeaders().getFirst("Authorization"))), eq(byte[].class)))
                .thenReturn(org.springframework.http.ResponseEntity.ok("%PDF-parent".getBytes()));
        assertArrayEquals("%PDF-parent".getBytes(), service.getPdfBytes("PARENT"));
    }

    @Test void external404DoesNotBecomeALocalAuthenticationError() {
        CertificatePlayLoad cert = new CertificatePlayLoad();
        cert.setDownloadLink("https://example.test/document?signature=a%2Fb");
        when(certificateRepository.findByReference("PARENT")).thenReturn(Optional.of(cert));
        when(restTemplate.exchange(eq(java.net.URI.create(cert.getDownloadLink())),
                eq(org.springframework.http.HttpMethod.GET), any(org.springframework.http.HttpEntity.class),
                eq(byte[].class))).thenThrow(org.springframework.web.client.HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Not found",
                        org.springframework.http.HttpHeaders.EMPTY, new byte[0], null));
        var error = assertThrows(service_administration_api.exception.ExternalApiPayloadException.class,
                () -> service.getPdfBytes("PARENT"));
        assertEquals(502, error.getHttpStatus());
        assertTrue(error.getMessage().contains("404"));
        verify(certificateRepository, never()).save(any());
    }

    @Test void archivedParentDoesNotFetchZip() {
        CertificatePlayLoad cert = new CertificatePlayLoad();
        byte[] bytes = "%PDF-parent".getBytes();
        cert.setPdfBytes(bytes);
        when(certificateRepository.findByReference("PARENT")).thenReturn(Optional.of(cert));
        assertArrayEquals(bytes, service.getPdfBytes("PARENT"));
        verifyNoInteractions(restTemplate);
    }
    @Test void childReferenceReturnsOwnArchivedDocument() {
        CertificatePlayLoad cert = new CertificatePlayLoad();
        cert.setPdfBytes("parent".getBytes());
        cert.setChildDocumentBytes("child".getBytes());
        when(certificateRepository.findByReference("CHILD")).thenReturn(Optional.empty());
        when(certificateRepository.findByChildReference("CHILD")).thenReturn(Optional.of(cert));
        assertArrayEquals("child".getBytes(), service.getPdfBytes("CHILD"));
        verifyNoInteractions(restTemplate);
    }
    @Test void childMetadataSurvivesMappingWithoutChangingParentType() throws Exception {
        String json = """
          {"reference":"PARENT","download_link":"https://example.test/parent",
           "child_certificate":{"reference":"CHILD",
             "certificate_type":{"id":"external-id","code":"carte-rose","name":"Carte Rose"},
             "state":{"name":"active","label":"Valide","valid":true,"verdict":"Valide"},
             "download_link":"https://example.test/child","starts_at":"17/09/2026","ends_at":"16/12/2026"}}
          """;
        CertificateInfo info = new ObjectMapper().readValue(json, CertificateInfo.class);
        CertificatePlayLoad entity = mapper.certInfoToEntity(info, new ProductionPayload());
        assertNull(entity.getCertTypeCode());
        CertificateInfo restored = mapper.entityToCertInfo(entity);
        assertEquals(info.childCertificate(), restored.childCertificate());
        assertEquals(info.downloadLink(), restored.downloadLink());
    }
    @Test void fullRawResponseIsSavedIncludingUnknownFields() throws Exception {
        String raw = """
          {"status":201,"message":"OK","future_property":{"keep":true},
           "data":{"reference":"PROD","download_link":"https://example.test/archive.zip","certificates":[]}}
          """;
        var parsed = new ObjectMapper().readValue(raw, ProductionPayloadResponse.class);
        var response = new ProductionPayloadResponse(parsed.status(), parsed.message(), parsed.data(), raw);
        when(productionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service.persistProduction(response, "agent");
        var captured = org.mockito.ArgumentCaptor.forClass(ProductionPayload.class);
        verify(productionRepository).save(captured.capture());
        assertEquals(raw, captured.getValue().getAsacResponseJson());
        assertEquals("https://example.test/archive.zip", captured.getValue().getDownloadLink());
        assertFalse(new ObjectMapper().writeValueAsString(response).contains("rawResponse"));
    }
}
