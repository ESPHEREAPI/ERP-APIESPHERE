package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import service_administration_api.DTO.pooltpv.ReinstateRequest;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.mapper.ProductionMapper;
import service_administration_api.exception.ReinstatementException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReinstatementServiceTest {
    final CertificateService client=mock(CertificateService.class);
    final CertificateRepository certificates=mock(CertificateRepository.class);
    final ProductionPayloadRepository productions=mock(ProductionPayloadRepository.class);
    final HistoriqueActionRepository history=mock(HistoriqueActionRepository.class);
    final Infos_AdministrateurAgencePayLoadRepository agents=mock(Infos_AdministrateurAgencePayLoadRepository.class);
    final ReinstatementRepository records=mock(ReinstatementRepository.class);
    final PlatformTransactionManager transactionManager=mock(PlatformTransactionManager.class);
    final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
    final Map<String,CertificatePlayLoad> certs=new HashMap<>();
    final Map<String,ReinstatementRecord> attempts=new HashMap<>();
    CertificatePlayLoad source; Infos_AdministrateurAgencePayLoad agent; ReinstatementService service;
    final ReinstateRequest request=new ReinstateRequest(LocalDate.of(2027,2,16),BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO);
    static final String RESPONSE="""
        {"status":201,"message":"OK","data":{
          "endorsement":{"reference":"AVN-2609-0001","type":"reinstatement","replaced_certificate":"OLD","contract_starts_at":"01/01/2026"},
          "certificate":{"reference":"NEW","starts_at":"01/09/2026","ends_at":"16/02/2027","download_link":"https://files.example.invalid/new",
            "child_certificate":{"reference":"NEW-ROSE","download_link":"https://files.example.invalid/rose","starts_at":"01/09/2026","ends_at":"16/02/2027"}},
          "extra_preserved":{"important":"raw response"}}}
        """;
    @BeforeEach void setup() {
        source=new CertificatePlayLoad(); source.setReference("OLD"); source.setStateName("suspended"); source.setStateLabel("Suspendu");
        source.setStartsAt("01/01/2026"); source.setEndsAt("31/12/2026"); source.setOfficeCode("OFFICE-1");
        source.setPoliceNumber("POLICY"); source.setLicencePlate("PLATE"); source.setChassisNumber("CHASSIS"); source.setInsuredName("INSURED");
        source.setDownloadLink("https://files.example.invalid/old"); source.setPdfBytes(new byte[]{1});
        source.setChildReference("OLD-ROSE"); source.setChildDocumentBytes(new byte[]{2});
        var production=new ProductionPayload(); production.setReference("PROD-OLD"); production.setOfficeCode("OFFICE-1"); source.setProduction(production);
        certs.put("OLD",source);
        agent=new Infos_AdministrateurAgencePayLoad(); agent.setUsername("ASAC-USER"); agent.setLogin("LOGIN"); agent.setOffice_code("OFFICE-1"); agent.setProfilAgent("PRODUCTEUR");
        when(agents.findByUsername("ASAC-USER")).thenReturn(Optional.of(agent));
        when(certificates.findByReference(anyString())).thenAnswer(i -> Optional.ofNullable(certs.get(i.getArgument(0))));
        when(records.findBySourceReference(anyString())).thenAnswer(i -> Optional.ofNullable(attempts.get(i.getArgument(0))));
        when(records.findByNewReference(anyString())).thenAnswer(i -> attempts.values().stream().filter(r -> i.getArgument(0).equals(r.getNewReference())).findFirst());
        when(records.saveAndFlush(any())).thenAnswer(i -> {
            ReinstatementRecord incoming=i.getArgument(0); var previous=attempts.get(incoming.getSourceReference());
            if (previous!=null && !java.util.Objects.equals(incoming.getVersion(),previous.getVersion()))
                throw new org.springframework.orm.ObjectOptimisticLockingFailureException(ReinstatementRecord.class,incoming.getId());
            var saved=new ReinstatementRecord(); org.springframework.beans.BeanUtils.copyProperties(incoming,saved);
            saved.setId(incoming.getId()==null?1L:incoming.getId());
            saved.setVersion(previous==null?0L:(previous.getVersion()==null?0L:previous.getVersion())+1L);
            attempts.put(saved.getSourceReference(),saved); return saved;
        });
        when(productions.saveAndFlush(any())).thenAnswer(i -> { ProductionPayload p=i.getArgument(0); p.setId(42L); for(var c:p.getCertificates())certs.put(c.getReference(),c); return p; });
        var suspension=new HistoriqueAction(); suspension.setTypeAction("SUSPENSION"); suspension.setReponseApi("OK"); suspension.setDateAction(LocalDateTime.of(2026,7,1,10,0));
        when(history.findByCertificateReferenceOrderByDateActionDesc(anyString())).thenReturn(List.of(suspension));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(client.requestReinstatement(anyString(),any(),anyString())).thenReturn(RESPONSE);
        service=new ReinstatementService(client,certificates,productions,history,agents,records,new ProductionMapper(),mapper,transactionManager);
        ReflectionTestUtils.setField(service,"clock",Clock.fixed(Instant.parse("2026-09-01T09:00:00Z"),ZoneId.of("Africa/Lagos")));
    }
    @Test void contextIsReadOnlyAndDisplaysTheAllowedWindow() {
        var context=service.context("OLD","ASAC-USER");
        assertTrue(context.allowed()); assertEquals(62,context.window().suspensionDays()); assertEquals(request.endsAt(),context.window().maxEndsAt());
        verifyNoInteractions(client); verify(productions,never()).saveAndFlush(any()); verify(records,never()).saveAndFlush(any());
    }
    @Test void successReplacesOldCertificateAndCreatesSeparateCertificateAndPinkCardWithoutOldBytes() {
        var result=service.reinstate("OLD","ASAC-USER",request);
        assertEquals("NEW",result.path("data").path("certificate").path("reference").asText());
        assertEquals(42,result.path("local_production_id").asInt()); assertEquals("replaced",source.getStateName()); assertEquals(0,source.getStateValid());
        var issued=certs.get("NEW"); assertNotNull(issued); assertEquals("active",issued.getStateName()); assertEquals("PLATE",issued.getLicencePlate());
        assertEquals("NEW-ROSE",issued.getChildReference()); assertNull(issued.getPdfBytes()); assertNull(issued.getChildDocumentBytes());
        assertEquals("https://files.example.invalid/new",issued.getDownloadLink());
        assertEquals("AVN-2609-0001",issued.getProduction().getReference()); assertEquals(1,issued.getProduction().getQuantity());
        assertTrue(issued.getProduction().getAsacResponseJson().contains("extra_preserved"));
        assertEquals("COMPLETED",attempts.get("OLD").getOutcome());
        verify(client).requestReinstatement("OLD",request,"ASAC-USER");
        var event=org.mockito.ArgumentCaptor.forClass(HistoriqueAction.class); verify(history).save(event.capture());
        assertEquals("REPLACED",event.getValue().getStatutApres()); assertEquals("MISE_VIGUEUR",event.getValue().getTypeAction());
        service.reinstate("OLD","ASAC-USER",request); verify(client,times(1)).requestReinstatement(anyString(),any(),anyString());
        assertEquals("REINSTATE.ALREADY_REINSTATED",service.context("OLD","ASAC-USER").reasonKey());
    }
    @Test void onlySuperProducerCanOperateAcrossOffices() {
        agent.setOffice_code("OTHER");
        assertThrows(ReinstatementException.class,() -> service.context("OLD","ASAC-USER")); verifyNoInteractions(client);
        agent.setProfilAgent("SUPER_PRODUCTEUR"); assertTrue(service.context("OLD","ASAC-USER").allowed());
        service.reinstate("OLD","ASAC-USER",request);
        var event=org.mockito.ArgumentCaptor.forClass(HistoriqueAction.class); verify(history).save(event.capture());
        assertEquals("OTHER",event.getValue().getOfficeCode());
        assertEquals("OFFICE-1",certs.get("NEW").getOfficeCode());
    }
    @Test void activeAndExpiredContractsCannotBeSentToAsac() {
        source.setStateName("active"); assertFalse(service.context("OLD","ASAC-USER").allowed());
        assertThrows(ReinstatementException.class,() -> service.reinstate("OLD","ASAC-USER",request));
        source.setStateName("suspended"); source.setEndsAt("31/12/2025"); source.setStartsAt("01/01/2025");
        assertEquals("REINSTATE.EXPIRED",service.context("OLD","ASAC-USER").reasonKey()); verifyNoInteractions(client);
    }
    @Test void outOfWindowDateAndLockedAmountsFailBeforeAnyRemoteOrPersistenceCall() {
        var badDate=new ReinstateRequest(request.endsAt().plusDays(1),BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO);
        assertThrows(ReinstatementException.class,() -> service.reinstate("OLD","ASAC-USER",badDate));
        var badPremium=new ReinstateRequest(request.endsAt(),BigDecimal.ONE,BigDecimal.ONE,BigDecimal.ZERO);
        assertThrows(ReinstatementException.class,() -> service.reinstate("OLD","ASAC-USER",badPremium));
        verifyNoInteractions(client); verify(records,never()).saveAndFlush(any());
    }
    @Test void asacValidationErrorPreservesTheSuspendedStateAndFullError() {
        String raw="{\"status\":422,\"errors\":[{\"detail\":\"Bad expiry\",\"source\":{\"pointer\":\"/ends_at\"}}]}";
        when(client.requestReinstatement(anyString(),any(),anyString())).thenThrow(new org.springframework.web.client.HttpClientErrorException(
          org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,"validation",raw.getBytes(java.nio.charset.StandardCharsets.UTF_8),java.nio.charset.StandardCharsets.UTF_8));
        var error=assertThrows(ReinstatementException.class,() -> service.reinstate("OLD","ASAC-USER",request));
        assertEquals(422,error.getStatus()); assertTrue(error.getDetails().path("errors").isArray());
        assertEquals("suspended",source.getStateName()); assertEquals(raw,attempts.get("OLD").getResponseJson()); assertEquals("REJECTED",attempts.get("OLD").getOutcome());
        verify(productions,never()).saveAndFlush(any());
    }
    @Test void networkUncertaintyBlocksAnotherIssueInsteadOfBlindlyRetrying() {
        when(client.requestReinstatement(anyString(),any(),anyString())).thenThrow(new org.springframework.web.client.ResourceAccessException("timeout"));
        assertThrows(ReinstatementException.class,() -> service.reinstate("OLD","ASAC-USER",request));
        assertEquals("UNCERTAIN",attempts.get("OLD").getOutcome());
        assertThrows(ReinstatementException.class,() -> service.reinstate("OLD","ASAC-USER",request));
        verify(client,times(1)).requestReinstatement(anyString(),any(),anyString()); assertEquals("suspended",source.getStateName());
    }
    @Test void receivedResponseCanBeCompletedLocallyWithoutAnotherAsacCall() {
        var record=new ReinstatementRecord(); record.setId(1L); record.setSourceReference("OLD"); record.setNewReference("NEW");
        record.setEndorsementReference("AVN-2609-0001"); record.setOutcome("RECEIVED"); record.setResponseJson(RESPONSE);
        record.setRequestJson("{\"ends_at\":\"2027-02-16\",\"net_premium\":0,\"total_premium\":0,\"vat\":0}"); attempts.put("OLD",record);
        service.reinstate("OLD","ASAC-USER",request); verifyNoInteractions(client); assertEquals("COMPLETED",attempts.get("OLD").getOutcome());
    }
    @Test void originalAnnualPeriodIsRetainedForASecondSuspensionOfTheNewCertificate() {
        service.reinstate("OLD","ASAC-USER",request); certs.get("NEW").setStateName("suspended");
        var suspension=new HistoriqueAction(); suspension.setTypeAction("SUSPENSION"); suspension.setReponseApi("OK"); suspension.setDateAction(LocalDateTime.of(2026,9,2,10,0));
        when(history.findByCertificateReferenceOrderByDateActionDesc("NEW")).thenReturn(List.of(suspension));
        ReflectionTestUtils.setField(service,"clock",Clock.fixed(Instant.parse("2026-09-20T09:00:00Z"),ZoneId.of("Africa/Lagos")));
        var context=service.context("NEW","ASAC-USER"); assertTrue(context.allowed());
        assertEquals(LocalDate.of(2026,1,1),context.window().contractStartsAt());
        assertEquals(LocalDate.of(2027,2,16),context.window().maxEndsAt());
    }
    @Test void stateSynchronizationKeepsACompletedReinstatementReplacedAfterRestart() {
        var syncClient=mock(CertificateService.class,CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(syncClient,"historiqueActionRepository",history);
        ReflectionTestUtils.setField(syncClient,"certificateRepository",certificates);
        var suspension=new HistoriqueAction(); suspension.setCertificateReference("OLD"); suspension.setTypeAction("SUSPENSION"); suspension.setDateAction(LocalDateTime.of(2026,7,1,10,0));
        var completed=new HistoriqueAction(); completed.setCertificateReference("OLD"); completed.setTypeAction("MISE_VIGUEUR"); completed.setStatutApres("REPLACED"); completed.setDateAction(LocalDateTime.of(2026,9,1,10,0));
        when(history.findAll()).thenReturn(List.of(suspension,completed));
        syncClient.syncCertificateStatesFromHistorique(); assertEquals("replaced",source.getStateName());
    }
    @Test void failedReinstatementHistoryCannotMakeTheOldCertificateReplaced() {
        var syncClient=mock(CertificateService.class,CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(syncClient,"historiqueActionRepository",history);
        ReflectionTestUtils.setField(syncClient,"certificateRepository",certificates);
        var failed=new HistoriqueAction(); failed.setCertificateReference("OLD"); failed.setTypeAction("MISE_VIGUEUR"); failed.setStatutApres("SUSPENDED"); failed.setDateAction(LocalDateTime.of(2026,9,1,10,0));
        when(history.findAll()).thenReturn(List.of(failed));
        syncClient.syncCertificateStatesFromHistorique(); assertEquals("suspended",source.getStateName());
    }
    @Test void incompleteSuccessResponseIsArchivedWithoutReplacingTheSource() {
        when(client.requestReinstatement(anyString(),any(),anyString())).thenReturn("{\"status\":201,\"data\":{}}");
        assertEquals("REINSTATE.INVALID_RESPONSE",assertThrows(ReinstatementException.class,
            () -> service.reinstate("OLD","ASAC-USER",request)).getMessage());
        assertEquals("UNCERTAIN",attempts.get("OLD").getOutcome()); assertEquals("suspended",source.getStateName());
        verify(productions,never()).saveAndFlush(any());
    }
}
