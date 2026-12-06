package service_administration_api.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpStatusCodeException;
import service_administration_api.DTO.pooltpv.*;
import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.CertificateInfo;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.exception.ReinstatementException;
import service_administration_api.mapper.ProductionMapper;

@Service
public class ReinstatementService {
    public record Context(CertificateInfoDTO certificate, boolean allowed, String reasonKey, Map<String,Object> params,
                          ReinstatementPolicy.Window window, boolean canEditPremiums) {}
    private final CertificateService client;
    private final CertificateRepository certificates;
    private final ProductionPayloadRepository productions;
    private final HistoriqueActionRepository history;
    private final Infos_AdministrateurAgencePayLoadRepository agents;
    private final ReinstatementRepository records;
    private final ProductionMapper productionMapper;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;
    private Clock clock = Clock.system(ZoneId.of("Africa/Lagos"));
    public ReinstatementService(CertificateService client, CertificateRepository certificates,
            ProductionPayloadRepository productions, HistoriqueActionRepository history,
            Infos_AdministrateurAgencePayLoadRepository agents, ReinstatementRepository records,
            ProductionMapper productionMapper, ObjectMapper mapper, PlatformTransactionManager transactionManager) {
        this.client=client; this.certificates=certificates; this.productions=productions; this.history=history;
        this.agents=agents; this.records=records; this.productionMapper=productionMapper; this.mapper=mapper;
        this.tx=new TransactionTemplate(transactionManager);
    }
    private CertificatePlayLoad certificate(String reference) {
        return certificates.findByReference(reference).orElseThrow(() -> new ReinstatementException(404,"NOT_FOUND"));
    }
    private Infos_AdministrateurAgencePayLoad authorize(String username, CertificatePlayLoad certificate) {
        var agent = agents.findByUsername(username).orElseThrow(() -> new ReinstatementException(403,"FORBIDDEN"));
        String profile=Objects.toString(agent.getProfilAgent(),"").toUpperCase(Locale.ROOT);
        if (!Set.of("PRODUCTEUR","SUPER_PRODUCTEUR","CHEF_BUREAU_AGENT","CHEF_BUREAU_DIRECT_SIEGE","ADMINISTRATEUR").contains(profile))
            throw new ReinstatementException(403,"FORBIDDEN");
        if (!"SUPER_PRODUCTEUR".equals(profile) && (agent.getOffice_code()==null || !agent.getOffice_code().equals(certificate.getOfficeCode())))
            throw new ReinstatementException(403,"WRONG_OFFICE");
        return agent; // ASAC remains authoritative for the effective account permissions.
    }
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Context context(String reference, String username) {
        var certificate=certificate(reference); var agent=authorize(username,certificate);
        try {
            var existing=records.findBySourceReference(reference);
            if (existing.isPresent() && !"REJECTED".equals(existing.get().getOutcome()))
                throw new ReinstatementException(409,"COMPLETED".equals(existing.get().getOutcome()) ? "ALREADY_REINSTATED" : "PENDING");
            return new Context(info(certificate),true,"",Map.of(),window(certificate),agent.isCanEdit());
        } catch (ReinstatementException e) {
            return new Context(info(certificate),false,e.getMessage(),e.getParameters(),null,agent.isCanEdit());
        }
    }
    private ReinstatementPolicy.Window window(CertificatePlayLoad certificate) {
        String state=Objects.toString(certificate.getStateName(),"").toLowerCase(Locale.ROOT);
        if (!Set.of("suspended","suspendu").contains(state)) throw new ReinstatementException(422,"SUSPENDED_REQUIRED");
        var prior=records.findByNewReference(certificate.getReference());
        LocalDate originalStart=prior.map(ReinstatementRecord::getContractStartsAt)
                .orElseGet(() -> ReinstatementPolicy.date(certificate.getStartsAt()));
        LocalDate originalEnd=prior.map(ReinstatementRecord::getContractEndsAt)
                .orElseGet(() -> ReinstatementPolicy.date(certificate.getEndsAt()));
        LocalDate suspended=history.findByCertificateReferenceOrderByDateActionDesc(certificate.getReference()).stream()
                .filter(h -> "SUSPENSION".equals(h.getTypeAction()) && "OK".equalsIgnoreCase(Objects.toString(h.getReponseApi(),"").trim()))
                .map(HistoriqueAction::getDateAction).filter(Objects::nonNull).max(LocalDateTime::compareTo)
                .map(LocalDateTime::toLocalDate).orElse(null);
        return ReinstatementPolicy.window(originalStart,originalEnd,ReinstatementPolicy.date(certificate.getEndsAt()),suspended,LocalDate.now(clock));
    }
    public JsonNode reinstate(String reference,String username,ReinstateRequest request) {
        var source=certificate(reference); var agent=authorize(username,source);
        var existing=records.findBySourceReference(reference);
        if (existing.isPresent() && "COMPLETED".equals(existing.get().getOutcome())) return response(existing.get());
        if (existing.isPresent() && "RECEIVED".equals(existing.get().getOutcome())) return complete(existing.get(),agent);
        var window=window(source); ReinstatementPolicy.validateEnd(window,request.endsAt());
        if (!agent.isCanEdit() && (request.netPremium().signum()!=0 || request.totalPremium().signum()!=0 || request.vat().signum()!=0))
            throw new ReinstatementException(403,"PREMIUMS_LOCKED");
        ReinstatementRecord attempt;
        try {
            attempt=tx.execute(status -> {
                var record=records.findBySourceReference(reference).orElseGet(ReinstatementRecord::new);
                if (record.getId()!=null && !"REJECTED".equals(record.getOutcome())) throw new ReinstatementException(409,"PENDING");
                record.setSourceReference(reference); record.setOutcome("IN_PROGRESS");
                record.setContractStartsAt(window.contractStartsAt()); record.setContractEndsAt(window.contractEndsAt());
                record.setRequestJson(json(request)); record.setResponseJson(null);
                if (record.getCreatedAt()==null) record.setCreatedAt(LocalDateTime.now(clock));
                record.setUpdatedAt(LocalDateTime.now(clock));
                return records.saveAndFlush(record);
            });
        } catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException e) { throw new ReinstatementException(409,"PENDING"); }
        String raw;
        try { raw=client.requestReinstatement(reference,request,username); }
        catch (HttpStatusCodeException e) {
            reject(attempt,agent,e.getResponseBodyAsString(),e.getStatusCode().is4xxClientError());
            String key=switch(e.getStatusCode().value()) { case 401 -> "AUTH_FAILED"; case 403 -> "ASAC_FORBIDDEN";
                case 404 -> "ASAC_NOT_FOUND"; case 422 -> "ASAC_VALIDATION"; default -> "ASAC_ERROR"; };
            throw new ReinstatementException(e.getStatusCode().value(),key,tree(e.getResponseBodyAsString()),Map.of());
        } catch (ReinstatementException e) {
            reject(attempt,agent,e.getMessage(),e.getMessage().endsWith("AUTH_FAILED")); throw e;
        } catch (RuntimeException e) {
            reject(attempt,agent,"Transport failure",false); throw new ReinstatementException(503,"PENDING");
        }
        final String received=raw;
        var document=tree(raw);
        String newRef=document.path("data").path("certificate").path("reference").asText("");
        String endorsement=document.path("data").path("endorsement").path("reference").asText("");
        if (newRef.isBlank() || newRef.equals(reference) || endorsement.isBlank()) {
            reject(attempt,agent,raw,false); throw new ReinstatementException(502,"INVALID_RESPONSE");
        }
        ReinstatementRecord receivedAttempt=tx.execute(status -> {
            attempt.setResponseJson(received); attempt.setNewReference(newRef); attempt.setEndorsementReference(endorsement);
            attempt.setOutcome("RECEIVED"); attempt.setUpdatedAt(LocalDateTime.now(clock));
            return records.saveAndFlush(attempt); // Keep the merged entity's updated optimistic-lock version.
        });
        return complete(receivedAttempt,agent);
    }
    private JsonNode complete(ReinstatementRecord attempt, Infos_AdministrateurAgencePayLoad agent) {
        return tx.execute(status -> {
            var source=certificate(attempt.getSourceReference());
            var document=tree(attempt.getResponseJson());
            if (certificates.findByReference(attempt.getNewReference()).isPresent()) throw new ReinstatementException(409,"PENDING");
            var data=document.path("data"); var issued=(ObjectNode)data.path("certificate").deepCopy();
            // Inherit identification only. Never reuse the suspended certificate's document or pink card.
            JsonNode old=mapper.valueToTree(productionMapper.entityToCertInfo(source));
            for (String key:List.of("organization","office","certificate_type","certificate_variant","licence_plate","chassis_number",
                    "police_number","insured_name","insured_phone","insured_email"))
                if (!issued.hasNonNull(key) && old.hasNonNull(key)) issued.set(key,old.get(key));
            issued.remove("production");
            normalizeState(issued);
            if (issued.path("child_certificate").isObject()) normalizeState((ObjectNode)issued.path("child_certificate"));
            // Dates are returned by ASAC; retain their exact calendar day and validate before local replacement.
            ReinstatementPolicy.date(issued.path("starts_at").asText(null));
            ReinstateRequest request=read(attempt.getRequestJson(),ReinstateRequest.class);
            if (!request.endsAt().equals(ReinstatementPolicy.date(issued.path("ends_at").asText(null))))
                throw new ReinstatementException(502,"INVALID_RESPONSE");
            var production=new ProductionPayload();
            if (source.getProduction()!=null) BeanUtils.copyProperties(source.getProduction(),production,
                    "id","certificates","downloadLink","asacResponseJson","externalId","reference","createdAt","updatedAt","formattedCreatedAt","userId");
            production.setReference(attempt.getEndorsementReference()); production.setExternalId(attempt.getEndorsementReference());
            production.setChannel("api"); production.setQuantity(1); production.setDownloadLink(data.path("download_link").asText(null));
            production.setAsacResponseJson(attempt.getResponseJson()); production.setOfficeCode(source.getOfficeCode());
            production.setUserName(agent.getUsername()); production.setUserEmail(agent.getEmail());
            var now=OffsetDateTime.now(clock); production.setCreatedAt(now); production.setUpdatedAt(now);
            production.setFormattedCreatedAt(now.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
            var certificate=productionMapper.certInfoToEntity(read(issued.toString(),CertificateInfo.class),production);
            certificate.setOfficeCode(source.getOfficeCode());
            production.setCertificates(new ArrayList<>(List.of(certificate)));
            production=productions.saveAndFlush(production);
            source.setStateName("replaced"); source.setStateLabel("Remplacée"); source.setStateValid(0);
            source.setStateVerdict("Replaced by " + attempt.getNewReference());
            if (source.getChildReference()!=null) { source.setChildStateName("replaced"); source.setChildStateLabel("Remplacée"); source.setChildStateValid(0); }
            certificates.save(source);
            action(attempt,agent,"REPLACED","OK " + attempt.getEndorsementReference());
            attempt.setLocalProductionId(production.getId()); attempt.setOutcome("COMPLETED");
            attempt.setUpdatedAt(LocalDateTime.now(clock)); records.saveAndFlush(attempt);
            return response(attempt);
        });
    }
    private static void normalizeState(ObjectNode certificate) {
        if (!certificate.hasNonNull("state") || certificate.path("state").isTextual()) {
            String state=certificate.path("state").asText("active");
            ObjectNode value=certificate.putObject("state"); value.put("name",state); value.put("label",state); value.put("valid",true);
        }
    }
    private void reject(ReinstatementRecord attempt,Infos_AdministrateurAgencePayLoad agent,String raw,boolean retryable) {
        tx.executeWithoutResult(status -> {
            attempt.setOutcome(retryable?"REJECTED":"UNCERTAIN"); attempt.setResponseJson(raw);
            attempt.setUpdatedAt(LocalDateTime.now(clock)); records.saveAndFlush(attempt);
            action(attempt,agent,"SUSPENDED",raw);
        });
    }
    private void action(ReinstatementRecord attempt,Infos_AdministrateurAgencePayLoad agent,String state,String result) {
        var h=new HistoriqueAction(); h.setCertificateReference(attempt.getSourceReference()); h.setTypeAction("MISE_VIGUEUR");
        h.setMotifCode("MV001"); h.setMotifLibelle("Remise en vigueur"); h.setUsernameExecutant(agent.getUsername());
        h.setProfilExecutant(agent.getProfilAgent()); h.setOfficeCode(agent.getOffice_code());
        h.setStatutAvant("SUSPENDED"); h.setStatutApres(state); h.setDateAction(LocalDateTime.now(clock));
        h.setReponseApi(result==null?"":result.substring(0,Math.min(result.length(),500))); history.save(h);
    }
    private JsonNode response(ReinstatementRecord record) {
        ObjectNode document=(ObjectNode)tree(record.getResponseJson()).deepCopy();
        if(record.getLocalProductionId()!=null) document.put("local_production_id",record.getLocalProductionId());
        document.put("local_production_reference",record.getEndorsementReference()); return document;
    }
    private String json(Object value) { try { return mapper.writeValueAsString(value); } catch (Exception e) { throw new IllegalStateException(e); } }
    private JsonNode tree(String raw) { try { return mapper.readTree(raw); } catch (Exception e) { return mapper.createObjectNode(); } }
    private <T>T read(String raw,Class<T> type) { try { return mapper.readValue(raw,type); } catch (Exception e) { throw new ReinstatementException(502,"INVALID_RESPONSE"); } }
    private CertificateInfoDTO info(CertificatePlayLoad c) {
        return CertificateInfoDTO.from(c);
    }
}
