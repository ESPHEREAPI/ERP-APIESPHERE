package service_administration_api.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.*;
import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.*;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.exception.ExternalApiPayloadException;
import service_administration_api.mapper.ZenAttdigAsacMapper;
import service_administration_api.repository.ZenAttdigAsacRepository;
import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;

@Service
public class RcAuditService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Infos_AdministrateurAgencePayLoadRepository agents;
    private final ZenAttdigAsacRepository oracle;
    public RcAuditService(JdbcTemplate jdbc, ObjectMapper mapper,
            Infos_AdministrateurAgencePayLoadRepository agents, ZenAttdigAsacRepository oracle) {
        this.jdbc=jdbc; this.mapper=mapper; this.agents=agents; this.oracle=oracle;
    }
    public record Source(String key, String policy, String plate, String chassis, Integer rc,
                         LocalDate starts, LocalDate ends) {}
    public record Attempt(String id, String context, List<String> rows, List<List<Integer>> externalIndices) {}
    public record Entry(String id, String context, String sourceKey, String actor, String producer,
        String office, String officeName, String policy, String plate, String chassis,
        String starts, String ends, BigDecimal initialRc, BigDecimal submittedRc,
        String outcome, String attemptedAt, String production, String certificates,
        String response, String loadedBy, String acceptedAt) {
        public BigDecimal difference() {
            return "ACCEPTED".equals(outcome) && initialRc!=null && submittedRc!=null
                ? submittedRc.subtract(initialRc) : BigDecimal.ZERO;
        }
    }
    public record Report(List<Entry> entries, BigDecimal totalDue, BigDecimal reductions,
                         int acceptedCount, String generatedAt, String generatedBy, Map<String,String> producerNames) {}

    public Infos_AdministrateurAgencePayLoad actor(String username) {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !auth.isAuthenticated()) throw forbidden();
        var account=agents.findByUsername(username).orElseThrow(RcAuditService::forbidden);
        if(account.getLogin()==null || !account.getLogin().equalsIgnoreCase(auth.getName())) throw forbidden();
        return account;
    }
    public void requireAdmin(String username) {
        if(!"ADMINISTRATEUR".equals(actor(username).getProfilAgent())) throw forbidden();
    }
    private static ResponseStatusException forbidden() { return new ResponseStatusException(HttpStatus.FORBIDDEN,"RC_AUDIT.FORBIDDEN"); }
    private static ResponseStatusException invalid() { return new ResponseStatusException(HttpStatus.CONFLICT,"RC_AUDIT.INVALID_CONTEXT"); }
    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch(Exception e) { throw new IllegalStateException("RC_AUDIT.SERIALIZATION_FAILED",e); }
    }
    // ojdbc6 does not support java.time values in PreparedStatement.setObject.
    // Explicit DATE typing also keeps absent dates compatible with the legacy driver.
    private static org.springframework.jdbc.core.SqlParameterValue jdbcDate(LocalDate date) {
        return new org.springframework.jdbc.core.SqlParameterValue(java.sql.Types.DATE,
            date == null ? null : java.sql.Date.valueOf(date));
    }
    private static String norm(String s) { return s==null?"":s.replaceAll("\\s+", "").toUpperCase(Locale.ROOT); }
    private static String hash(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
    private Source source(ProductionPayloadRequest p) {
        String key=hash(norm(p.NUMERO_DE_POLICE())+"|"+norm(p.IMMATRICULATION_DU_VEHICULE())+"|"+norm(p.NUMERO_DE_CHASSIS_DU_VEHICULE()));
        return new Source(key,p.NUMERO_DE_POLICE(),p.IMMATRICULATION_DU_VEHICULE(),p.NUMERO_DE_CHASSIS_DU_VEHICULE(),p.PRIME_RC(),p.DATE_D_EFFET_DU_CONTRAT(),p.DATE_D_ECHEANCE_DU_CONTRAT());
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public InsuranceCertificateRequest capture(InsuranceCertificateRequest request, String username) {
        var account=actor(username);
        String context=saveBaseline(request,account);
        return new InsuranceCertificateRequest(request.office_code(),request.organization_code(),request.certificate_type(),request.productions(),context);
    }
    private String saveBaseline(InsuranceCertificateRequest request, Infos_AdministrateurAgencePayLoad account) {
        if(!Objects.equals(request.office_code(),account.getOffice_code())) throw forbidden();
        return saveSources(account,request.productions().stream().map(this::source).toList());
    }
    private String saveSources(Infos_AdministrateurAgencePayLoad account,List<Source> sources) {
        String context=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ZEN_RC_BASELINE (ID,ACTOR_LOGIN,ASAC_USERNAME,OFFICE_CODE,OFFICE_NAME,LOADED_AT,SNAPSHOT_JSON) VALUES (?,?,?,?,?,?,?)",
            context,account.getLogin(),account.getUsername(),account.getOffice_code(),account.getLibelleAgence(),Timestamp.from(Instant.now()),json(sources));
        return context;
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public Attempt begin(InsuranceCertificateRequest request,String username) {
        var account=actor(username);
        String context=request.rcAuditContext();
        // Older/mobile clients still get a baseline from Oracle, never from supplied RC values.
        if(context==null || context.isBlank()) {
            var originals=new ArrayList<ProductionPayloadRequest>();
            for(String policy:request.productions().stream().map(ProductionPayloadRequest::NUMERO_DE_POLICE).distinct().toList()) {
                String[] parts=Objects.toString(policy,"").trim().split("-");
                if(parts.length<2) throw invalid();
                try { oracle.findByPoliceDecompose(Long.valueOf(parts[0]),Long.valueOf(parts[1]),parts.length>2?Integer.valueOf(parts[2]):null)
                    .stream().map(ZenAttdigAsacMapper::toProductionPayloadRequest).forEach(originals::add); }
                catch(NumberFormatException e) { throw invalid(); }
            }
            var baseline=new ArrayList<>(originals.stream().map(this::source).toList());
            for(var p:request.productions()) {
                Source submitted=source(p);
                if(baseline.stream().noneMatch(original->matches(original,p))) {
                    baseline.add(new Source(submitted.key(),submitted.policy(),submitted.plate(),submitted.chassis(),null,submitted.starts(),submitted.ends()));
                }
            }
            context=saveSources(account,baseline);
        }
        var snapshots=jdbc.query("SELECT OFFICE_CODE,SNAPSHOT_JSON FROM ZEN_RC_BASELINE WHERE ID=?",
            (rs,n)->Map.of("office",rs.getString(1),"json",rs.getString(2)),context);
        if(snapshots.size()!=1 || !account.getOffice_code().equals(snapshots.get(0).get("office")) || !account.getOffice_code().equals(request.office_code())) throw invalid();
        List<Source> sources;
        try { sources=mapper.readValue(snapshots.get(0).get("json"),new TypeReference<List<Source>>(){}); }
        catch(Exception e) { throw invalid(); }
        String attempt=UUID.randomUUID().toString(); var ids=new ArrayList<String>(); var seen=new HashSet<String>();
        var externalIndices=new ArrayList<List<Integer>>(); int externalIndex=0;
        for(var p:request.productions()) {
            var candidates=sources.stream().filter(original->matches(original,p)).toList();
            if(candidates.size()!=1 || !seen.add(candidates.get(0).key())) throw invalid();
            var original=candidates.get(0); String id=UUID.randomUUID().toString(); ids.add(id);
            int units=Boolean.TRUE.equals(p.vehicleHasTrailer())?2:1;
            externalIndices.add(units==2?List.of(externalIndex,externalIndex+1):List.of(externalIndex));externalIndex+=units;
            jdbc.update("INSERT INTO ZEN_RC_AUDIT (ID,ATTEMPT_ID,CONTEXT_ID,SOURCE_KEY,ACTOR_LOGIN,ASAC_USERNAME,OFFICE_CODE,OFFICE_NAME,POLICY_NUMBER,LICENCE_PLATE,VEHICLE_CHASSIS,STARTS_AT,ENDS_AT,INITIAL_RC,SUBMITTED_RC,OUTCOME,ATTEMPT_AT) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'PENDING',?)",
                id,attempt,context,original.key(),account.getLogin(),username,account.getOffice_code(),account.getLibelleAgence(),p.NUMERO_DE_POLICE(),p.IMMATRICULATION_DU_VEHICULE(),p.NUMERO_DE_CHASSIS_DU_VEHICULE(),jdbcDate(p.DATE_D_EFFET_DU_CONTRAT()),jdbcDate(p.DATE_D_ECHEANCE_DU_CONTRAT()),original.rc(),p.PRIME_RC(),Timestamp.from(Instant.now()));
        }
        return new Attempt(attempt,context,List.copyOf(ids),List.copyOf(externalIndices));
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void rejected(Attempt attempt, RuntimeException error) {
        String outcome=error instanceof ExternalApiPayloadException ex && ex.getHttpStatus()>=400 && ex.getHttpStatus()<500 ? "REJECTED":"UNCONFIRMED";
        for(int i=0;i<attempt.rows().size();i++) {
            String response=json(Map.of("message","RC_AUDIT.UNCONFIRMED"));
            if(error instanceof ExternalApiPayloadException ex) {
                var payload=ex.getApiErrorResponse();var details=new LinkedHashMap<String,List<String>>();
                for(var field:(payload.errors()==null?Map.<String,List<String>>of():payload.errors()).entrySet()) {
                    var match=java.util.regex.Pattern.compile("productions[./](\\d+)(?:[./]|$)").matcher(field.getKey());
                    if(!match.find() || attempt.externalIndices().get(i).contains(Integer.parseInt(match.group(1)))) details.put(field.getKey(),field.getValue());
                }
                response=json(new service_administration_api.exception.ApiErrorPayloadResponse(payload.message(),details));
            }
            jdbc.update("UPDATE ZEN_RC_AUDIT SET OUTCOME=?, RESPONSE_JSON=? WHERE ID=? AND OUTCOME='PENDING'",outcome,response,attempt.rows().get(i));
        }
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void accepted(Attempt attempt, InsuranceCertificateRequest request, ProductionPayloadResponse response) {
        // Match actual returned certificates; never count a rejected line or a pink card twice.
        List<CertificateInfo> certificates=response.data()==null || response.data().certificates()==null?List.of():response.data().certificates();
        String production=response.data()==null?null:response.data().reference();
        for(int i=0;i<request.productions().size();i++) {
            var p=request.productions().get(i); var references=new LinkedHashSet<String>();
            collect(certificates,p.NUMERO_DE_POLICE(),p.IMMATRICULATION_DU_VEHICULE(),p.NUMERO_DE_CHASSIS_DU_VEHICULE(),references);
            boolean complete=!references.isEmpty();
            if(Boolean.TRUE.equals(p.vehicleHasTrailer())) {
                int before=references.size();collect(certificates,p.NUMERO_DE_POLICE(),p.trailerLicencePlate(),p.trailerChassis(),references);
                complete &= references.size()>before;
            }
            boolean success=response.status()!=null && response.status()>=200 && response.status()<300 && production!=null && complete;
            if(response.data()!=null && response.data().office()!=null && response.data().office().code()!=null)
                success &= Objects.equals(request.office_code(),response.data().office().code());
            // Lock the baseline to serialize repeat responses for this source/context.
            jdbc.queryForObject("SELECT ID FROM ZEN_RC_BASELINE WHERE ID=? FOR UPDATE",String.class,attempt.context());
            String key=success?hash(production+"|"+String.join("|",references.stream().sorted().toList())):null;
            boolean duplicate=key!=null && jdbc.queryForObject("SELECT COUNT(*) FROM ZEN_RC_AUDIT WHERE ACCEPTED_KEY=?",Integer.class,key)>0;
            jdbc.update("UPDATE ZEN_RC_AUDIT SET OUTCOME=?,PRODUCTION_REF=?,CERTIFICATE_REFS=?,ACCEPTED_KEY=?,ACCEPTED_AT=?,RESPONSE_JSON=? WHERE ID=? AND OUTCOME='PENDING'",
                duplicate?"DUPLICATE":success?"ACCEPTED":"UNCONFIRMED",production,String.join(", ",references),duplicate?null:key,success?Timestamp.from(response.data().createdAt()==null?Instant.now():response.data().createdAt().toInstant()):null,
                json(Map.of("status",Objects.toString(response.status(),""),"message",Objects.toString(response.message(),""))),attempt.rows().get(i));
        }
    }
    private boolean matches(Source original,ProductionPayloadRequest p) {
        return norm(original.policy()).equals(norm(p.NUMERO_DE_POLICE())) &&
            ((!norm(original.chassis()).isEmpty() && norm(original.chassis()).equals(norm(p.NUMERO_DE_CHASSIS_DU_VEHICULE()))) ||
             (!norm(original.plate()).isEmpty() && norm(original.plate()).equals(norm(p.IMMATRICULATION_DU_VEHICULE()))));
    }
    private void collect(List<CertificateInfo> certificates,String policy,String plate,String chassis,Set<String> references) {
        for(var cert:certificates) if(cert.reference()!=null && norm(policy).equals(norm(cert.policeNumber())) &&
            ((!norm(chassis).isEmpty() && norm(chassis).equals(norm(cert.chassisNumber()))) ||
             (!norm(plate).isEmpty() && norm(plate).equals(norm(cert.licencePlate()))))) references.add(cert.reference());
    }
    private Entry entry(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Entry(rs.getString("ID"),rs.getString("CONTEXT_ID"),rs.getString("SOURCE_KEY"),rs.getString("ACTOR_LOGIN"),rs.getString("ASAC_USERNAME"),rs.getString("OFFICE_CODE"),rs.getString("OFFICE_NAME"),rs.getString("POLICY_NUMBER"),rs.getString("LICENCE_PLATE"),rs.getString("VEHICLE_CHASSIS"),Objects.toString(rs.getDate("STARTS_AT"),""),Objects.toString(rs.getDate("ENDS_AT"),""),rs.getBigDecimal("INITIAL_RC"),rs.getBigDecimal("SUBMITTED_RC"),rs.getString("OUTCOME"),rs.getTimestamp("ATTEMPT_AT").toInstant().toString(),rs.getString("PRODUCTION_REF"),rs.getString("CERTIFICATE_REFS"),rs.getString("RESPONSE_JSON"),rs.getString("LOADED_BY"),rs.getTimestamp("ACCEPTED_AT")==null?null:rs.getTimestamp("ACCEPTED_AT").toInstant().toString());
    }
    @Transactional(readOnly=true)
    public List<Entry> history(String username,String context,String sourceKey) {
        requireAdmin(username);
        return jdbc.query("SELECT a.*,b.ACTOR_LOGIN AS LOADED_BY FROM ZEN_RC_AUDIT a JOIN ZEN_RC_BASELINE b ON b.ID=a.CONTEXT_ID WHERE a.CONTEXT_ID=? AND a.SOURCE_KEY=? ORDER BY a.ATTEMPT_AT,a.ID",
            (rs,n)->entry(rs),context,sourceKey);
    }
    public record DirectoryOption(String id,String name) {}
    @Transactional(readOnly=true)
    public List<DirectoryOption> offices(String username) {
        requireAdmin(username);
        var names=new TreeMap<String,String>();
        jdbc.query("SELECT OFFICE_CODE, MAX(OFFICE_NAME) AS NAME FROM ZEN_RC_AUDIT WHERE OFFICE_CODE IS NOT NULL GROUP BY OFFICE_CODE",
            (org.springframework.jdbc.core.RowCallbackHandler)rs->names.put(rs.getString(1),Objects.toString(rs.getString(2),rs.getString(1))));
        jdbc.query("SELECT TRIM(OFFICE_CODE),MAX(TRIM(LIBELLE_AGENCE)) FROM ZEN_INFOS_ADMIN_AGENCE WHERE TRIM(OFFICE_CODE) IS NOT NULL GROUP BY TRIM(OFFICE_CODE)",
            (org.springframework.jdbc.core.RowCallbackHandler)rs->{String code=rs.getString(1);if(code!=null&&!code.isBlank())names.put(code,Objects.toString(rs.getString(2),code));});
        return options(names);
    }
    @Transactional(readOnly=true)
    public List<DirectoryOption> producers(String username,String office) {
        requireAdmin(username);
        return office==null||office.isBlank()?List.of():options(producerDirectory(office.trim()));
    }
    private List<DirectoryOption> options(Map<String,String> names) {
        return names.entrySet().stream().map(e->new DirectoryOption(e.getKey(),e.getValue()))
            .sorted(Comparator.comparing(DirectoryOption::name,String.CASE_INSENSITIVE_ORDER).thenComparing(DirectoryOption::id)).toList();
    }
    private Map<String,String> producerDirectory(String office) {
        var names=new TreeMap<String,String>();
        var args=office==null||office.isBlank()?new Object[]{}:new Object[]{office.trim()};
        String fullName="COALESCE(TRIM(p.NOMIMPAT),TRIM(p.NOEFPOTR),TRIM(a.ACTOR_LOGIN),a.ASAC_USERNAME)";
        String sql="SELECT a.ASAC_USERNAME, MIN("+fullName+") FROM ZEN_RC_AUDIT a LEFT JOIN POSTE_TRAVAIL p ON UPPER(TRIM(p.NOM_UTIL))=UPPER(TRIM(a.ACTOR_LOGIN)) WHERE a.ASAC_USERNAME IS NOT NULL";
        if(args.length>0)sql+=" AND a.OFFICE_CODE=?";
        sql+=" GROUP BY a.ASAC_USERNAME";
        jdbc.query(sql,(org.springframework.jdbc.core.RowCallbackHandler)rs->names.put(rs.getString(1),rs.getString(2)),args);
        fullName="COALESCE(TRIM(p.NOMIMPAT),TRIM(p.NOEFPOTR),TRIM(a.LOGIN),a.USERNAME_ASAC)";
        sql="SELECT a.USERNAME_ASAC, MIN("+fullName+") FROM ZEN_INFOS_ADMIN_AGENCE a LEFT JOIN POSTE_TRAVAIL p ON UPPER(TRIM(p.NOM_UTIL))=UPPER(TRIM(a.LOGIN)) WHERE a.USERNAME_ASAC IS NOT NULL";
        if(args.length>0)sql+=" AND TRIM(a.OFFICE_CODE)=?";
        sql+=" GROUP BY a.USERNAME_ASAC";
        jdbc.query(sql,(org.springframework.jdbc.core.RowCallbackHandler)rs->names.put(rs.getString(1),rs.getString(2)),args);
        return Map.copyOf(names);
    }
    @Transactional(readOnly=true)
    public Report report(String username, LocalDate from, LocalDate to, String office, String producer) {
        requireAdmin(username);
        if(from==null || to==null || to.isBefore(from) || java.time.temporal.ChronoUnit.DAYS.between(from,to)>366) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"RC_AUDIT.INVALID_PERIOD");
        String sql="SELECT a.*,b.ACTOR_LOGIN AS LOADED_BY FROM ZEN_RC_AUDIT a JOIN ZEN_RC_BASELINE b ON b.ID=a.CONTEXT_ID WHERE COALESCE(a.ACCEPTED_AT,a.ATTEMPT_AT)>=? AND COALESCE(a.ACCEPTED_AT,a.ATTEMPT_AT)<?";
        var args=new ArrayList<Object>(List.of(Timestamp.from(from.atStartOfDay(ZoneId.of("Africa/Douala")).toInstant()),Timestamp.from(to.plusDays(1).atStartOfDay(ZoneId.of("Africa/Douala")).toInstant())));
        if(office!=null && !office.isBlank()) { sql+=" AND a.OFFICE_CODE=?"; args.add(office.trim()); }
        if(producer!=null && !producer.isBlank()) { sql+=" AND a.ASAC_USERNAME=?"; args.add(producer.trim()); }
        sql+=" ORDER BY a.OFFICE_CODE,a.ASAC_USERNAME,a.ATTEMPT_AT,a.ID";
        List<Entry> rows=jdbc.query(sql,(rs,n)->entry(rs),args.toArray());
        BigDecimal due=BigDecimal.ZERO,reductions=BigDecimal.ZERO;int count=0;
        for(var row:rows) { var delta=row.difference(); if("ACCEPTED".equals(row.outcome()))count++; if(delta.signum()>0)due=due.add(delta);if(delta.signum()<0)reductions=reductions.add(delta.abs()); }
        return new Report(List.copyOf(rows),due,reductions,count,Instant.now().toString(),SecurityContextHolder.getContext().getAuthentication().getName(),producerDirectory(office));
    }
}
