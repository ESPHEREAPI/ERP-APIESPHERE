package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.*;
import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.*;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.exception.*;
import service_administration_api.repository.ZenAttdigAsacRepository;
import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RcAuditServiceTest {
    final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
    final Infos_AdministrateurAgencePayLoadRepository agents=mock(Infos_AdministrateurAgencePayLoadRepository.class);
    final ZenAttdigAsacRepository oracle=mock(ZenAttdigAsacRepository.class);
    JdbcTemplate jdbc;RcAuditService audit;DataSourceTransactionManager tx;
    LocalDate today=LocalDate.now(ZoneId.of("Africa/Douala"));
    @BeforeEach void setup() throws Exception {
        var ds=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=Oracle;DB_CLOSE_DELAY=-1","sa","");
        var legacy=new LegacyDateDataSource(ds);
        jdbc=new JdbcTemplate(legacy);tx=new DataSourceTransactionManager(legacy);
        jdbc.execute("CREATE TABLE POSTE_TRAVAIL (NOM_UTIL VARCHAR2(255) PRIMARY KEY,NOMIMPAT VARCHAR2(255),NOEFPOTR VARCHAR2(255))");
        jdbc.execute("CREATE TABLE ZEN_INFOS_ADMIN_AGENCE (USERNAME_ASAC VARCHAR2(255) PRIMARY KEY,OFFICE_CODE VARCHAR2(255),LIBELLE_AGENCE VARCHAR2(255),LOGIN VARCHAR2(255))");
        String sql=new String(getClass().getResourceAsStream("/db/migration/V23__rc_correction_audit.sql").readAllBytes(),StandardCharsets.UTF_8);
        var statements=Pattern.compile("EXECUTE IMMEDIATE '((?:''|[^'])*)'",Pattern.DOTALL).matcher(sql);
        int count=0;while(statements.find()){jdbc.execute(statements.group(1).replace("''","'"));count++;}assertEquals(4,count);
        var target=new RcAuditService(jdbc,mapper,agents,oracle);
        var interceptor=new TransactionInterceptor();interceptor.setTransactionManager(tx);interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(interceptor);audit=(RcAuditService)proxy.getProxy();
        account("PRODUCER","producer-login","PRODUCTEUR","BD1043");
        account("ADMIN","admin-login","ADMINISTRATEUR","BD1000");login("producer-login");
    }
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    void account(String user,String login,String profile,String office){
        var a=new Infos_AdministrateurAgencePayLoad();a.setUsername(user);a.setLogin(login);a.setProfilAgent(profile);a.setOffice_code(office);a.setLibelleAgence("Office "+office);
        when(agents.findByUsername(user)).thenReturn(Optional.of(a));
    }
    void login(String name){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(name,null,List.of()));}
    ProductionPayloadRequest line(String plate,int rc,boolean trailer) throws Exception {
        return mapper.readValue("{\"police_number\":\"1009-1030000049\",\"licence_plate\":\""+plate+"\",\"vehicle_chassis\":\"CHASSIS-"+plate+"\",\"rc\":"+rc+",\"starts_at\":\"2026-12-26\",\"ends_at\":\"2027-12-25\",\"vehicle_has_trailer\":"+trailer+",\"trailer_licence_plate\":\"REM\",\"trailer_chassis\":\"CHASSIS-REM\"}",ProductionPayloadRequest.class);
    }
    InsuranceCertificateRequest request(String context,ProductionPayloadRequest... lines){return new InsuranceCertificateRequest("BD1043","117","cima",List.of(lines),context);}
    ProductionPayloadResponse success(String production,String... plates) throws Exception {
        var root=mapper.createObjectNode();root.put("status",201);root.put("message","OK");var data=root.putObject("data");data.put("reference",production);var certificates=data.putArray("certificates");
        for(String plate:plates){var cert=certificates.addObject();cert.put("reference","ATD-"+plate);cert.put("police_number","1009-1030000049");cert.put("licence_plate",plate);cert.put("chassis_number","CHASSIS-"+plate);}
        return mapper.treeToValue(root,ProductionPayloadResponse.class);
    }
    RcAuditService.Report report(){login("admin-login");return audit.report("ADMIN",today.minusDays(2),today.plusDays(2),null,null);}
    @Test void rejectionCorrectionAndRepeatedResponseAreTracedButOnlyOneAcceptedDifferenceIsCharged() throws Exception {
        var baseline=audit.capture(request(null,line("TRACTEUR",110802,false)),"PRODUCER");
        var rejectedRequest=request(baseline.rcAuditContext(),line("TRACTEUR",110802,false));var rejected=audit.begin(rejectedRequest,"PRODUCER");
        audit.rejected(rejected,new ExternalApiPayloadException(422,new ApiErrorPayloadResponse("Validation",Map.of("productions.0.rc",List.of("RC 110802, plancher 246777, tarif annuel 290326")))));
        var corrected=request(baseline.rcAuditContext(),line("TRACTEUR",246777,false));
        audit.accepted(audit.begin(corrected,"PRODUCER"),corrected,success("PROD-ONE","TRACTEUR"));
        audit.accepted(audit.begin(corrected,"PRODUCER"),corrected,success("PROD-ONE","TRACTEUR"));
        var report=report();assertEquals(1,report.acceptedCount());assertEquals(new BigDecimal("135975"),report.totalDue());
        assertEquals(Set.of("REJECTED","ACCEPTED","DUPLICATE"),new HashSet<>(report.entries().stream().map(RcAuditService.Entry::outcome).toList()));
        for(var row:report.entries())assertEquals(new BigDecimal("110802"),row.initialRc());
        assertTrue(report.entries().stream().anyMatch(row->row.response().contains("246777")&&row.response().contains("290326")));
        var row=report.entries().get(0);assertEquals(3,audit.history("ADMIN",row.context(),row.sourceKey()).size());
    }
    @Test void sourceTrailerPairCountsOneCombinedRcDifferenceAndMissingTrailerIsNotConfirmed() throws Exception {
        var loaded=audit.capture(request(null,line("TRACTEUR",250000,true)),"PRODUCER");var corrected=request(loaded.rcAuditContext(),line("TRACTEUR",361700,true));
        audit.accepted(audit.begin(corrected,"PRODUCER"),corrected,success("PROD-PAIR","TRACTEUR"));
        audit.accepted(audit.begin(corrected,"PRODUCER"),corrected,success("PROD-PAIR","TRACTEUR","REM"));
        var report=report();assertEquals(1,report.acceptedCount());assertEquals(new BigDecimal("111700"),report.totalDue());
        assertEquals(1,report.entries().stream().filter(row->row.outcome().equals("UNCONFIRMED")).count());
    }
    @Test void fleetSelectionAndOrderUseVehicleIdentityAndKeepZeroOriginalRc() throws Exception {
        var loaded=audit.capture(request(null,line("A",0,false),line("B",80000,false),line("C",40000,false)),"PRODUCER");
        var selected=request(loaded.rcAuditContext(),line("B",70000,false),line("A",30000,false));
        audit.accepted(audit.begin(selected,"PRODUCER"),selected,success("PROD-FLEET","B","A"));
        var report=report();assertEquals(2,report.acceptedCount());assertEquals(new BigDecimal("30000"),report.totalDue());assertEquals(new BigDecimal("10000"),report.reductions());
        assertFalse(report.entries().stream().anyMatch(row->row.plate().equals("C")));
    }
    @Test void producerCannotReadReportAndCannotImpersonateAdministrator() {
        assertEquals(403,assertThrows(ResponseStatusException.class,()->audit.report("PRODUCER",today,today,null,null)).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->audit.report("ADMIN",today,today,null,null)).getStatusCode().value());
    }
    @Test void unboundOrForeignVehicleContextIsRejectedBeforeAnyNetworkCall() throws Exception {
        var loaded=audit.capture(request(null,line("A",1,false)),"PRODUCER");
        assertEquals(409,assertThrows(ResponseStatusException.class,()->audit.begin(request(loaded.rcAuditContext(),line("OTHER",2,false)),"PRODUCER")).getStatusCode().value());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM ZEN_RC_AUDIT",Integer.class));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->audit.begin(request("invented",line("A",2,false)),"PRODUCER")).getStatusCode().value());
    }
    @Test void auditCommitSurvivesFailureOfCallingBusinessTransaction() throws Exception {
        var loaded=audit.capture(request(null,line("A",100,false)),"PRODUCER");var changed=request(loaded.rcAuditContext(),line("A",200,false));var response=success("PROD-COMMITTED","A");
        assertThrows(IllegalStateException.class,()->new TransactionTemplate(tx).execute(status->{
            var attempt=audit.begin(changed,"PRODUCER");audit.accepted(attempt,changed,response);throw new IllegalStateException("local PDF persistence failed");
        }));
        assertEquals(new BigDecimal("100"),report().totalDue());
    }
    @Test void legacyManualRequestWithoutOracleBaselineNeverInventsADebt() throws Exception {
        when(oracle.findByPoliceDecompose(1009L,1030000049L,null)).thenReturn(List.of());
        var manual=request(null,line("MANUAL",10000,false));audit.accepted(audit.begin(manual,"PRODUCER"),manual,success("PROD-MANUAL","MANUAL"));
        var report=report();assertEquals(BigDecimal.ZERO,report.totalDue());assertNull(report.entries().get(0).initialRc());
    }
    @Test void timeoutsStayUnconfirmedAndNeverCountInTotal() throws Exception {
        var loaded=audit.capture(request(null,line("A",100,false)),"PRODUCER");var changed=request(loaded.rcAuditContext(),line("A",200,false));
        audit.rejected(audit.begin(changed,"PRODUCER"),new IllegalStateException("timeout"));
        var report=report();assertEquals(BigDecimal.ZERO,report.totalDue());assertEquals("UNCONFIRMED",report.entries().get(0).outcome());
    }
    @Test void filtersAreParameterizedAndHistoryRequiresAdmin() throws Exception {
        var loaded=audit.capture(request(null,line("A",100,false)),"PRODUCER");var attempt=audit.begin(loaded,"PRODUCER");
        assertThrows(ResponseStatusException.class,()->audit.history("PRODUCER",attempt.context(),"anything"));
        login("admin-login");assertTrue(audit.report("ADMIN",today.minusDays(2),today.plusDays(2),"' OR 1=1 --",null).entries().isEmpty());
        assertThrows(ResponseStatusException.class,()->audit.report("ADMIN",today,today.minusDays(1),null,null));
    }
    @Test void adminHttpEndpointAndHistoryRejectNonAdminEvenWhenAccountIdIsForged() throws Exception {
        var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new service_administration_api.controller.RcAuditController(audit)).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/certificates/rc-audit")
            .param("username","ADMIN").param("from",today.toString()).param("to",today.toString()))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        login("admin-login");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/certificates/rc-audit")
            .param("username","ADMIN").param("from",today.toString()).param("to",today.toString()))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.totalDue").value(0));
    }
    @Test void acceptedPeriodUsesActualAsacIssuanceTimeAndWrongOfficeCannotCreateDebt() throws Exception {
        var loaded=audit.capture(request(null,line("A",100,false)),"PRODUCER");var changed=request(loaded.rcAuditContext(),line("A",200,false));
        var node=mapper.valueToTree(success("PROD-WRONG-OFFICE","A"));
        ((com.fasterxml.jackson.databind.node.ObjectNode)node.path("data")).putObject("office").put("code","FOREIGN");
        audit.accepted(audit.begin(changed,"PRODUCER"),changed,mapper.treeToValue(node,ProductionPayloadResponse.class));
        node=mapper.valueToTree(success("PROD-YESTERDAY","A"));
        ((com.fasterxml.jackson.databind.node.ObjectNode)node.path("data")).put("created_at",today.minusDays(1).atTime(12,0).atOffset(ZoneOffset.ofHours(1)).toString());
        audit.accepted(audit.begin(changed,"PRODUCER"),changed,mapper.treeToValue(node,ProductionPayloadResponse.class));
        login("admin-login");
        assertEquals(BigDecimal.ZERO,audit.report("ADMIN",today,today,null,null).totalDue());
        assertEquals(new BigDecimal("100"),audit.report("ADMIN",today.minusDays(1),today.minusDays(1),null,null).totalDue());
    }
    @Test void fleetErrorsFollowExpandedTrailerIndicesWithoutMixingVehiclePremiumMessages() throws Exception {
        var loaded=audit.capture(request(null,line("TRACTEUR",100000,true),line("B",10000,false)),"PRODUCER");
        var attempt=audit.begin(loaded,"PRODUCER");
        audit.rejected(attempt,new ExternalApiPayloadException(422,new ApiErrorPayloadResponse("Validation",Map.of(
            "/productions/1/rc",List.of("REMORQUE_RCMESSAGE 50000"),"productions.2.rc",List.of("B_RCMESSAGE 20000")))));
        var rows=report().entries();var tractor=rows.stream().filter(row->row.plate().equals("TRACTEUR")).findFirst().orElseThrow();
        var other=rows.stream().filter(row->row.plate().equals("B")).findFirst().orElseThrow();
        assertTrue(tractor.response().contains("REMORQUE_RCMESSAGE"));assertFalse(tractor.response().contains("B_RCMESSAGE"));
        assertTrue(other.response().contains("B_RCMESSAGE"));assertFalse(other.response().contains("REMORQUE_RCMESSAGE"));
    }
    /** H2 accepts LocalDate directly; the deployed ojdbc6 driver does not. */
    static class LegacyDateDataSource extends DelegatingDataSource {
        LegacyDateDataSource(javax.sql.DataSource delegate) { super(delegate); }
        private Object call(Object target,java.lang.reflect.Method method,Object[] args) throws Throwable {
            try { return method.invoke(target,args); }
            catch(java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
        }
        @Override public java.sql.Connection getConnection() throws java.sql.SQLException {
            var connection=super.getConnection();
            return (java.sql.Connection)java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{java.sql.Connection.class},(proxy,method,args)->{
                Object value=call(connection,method,args);
                if(value instanceof java.sql.PreparedStatement statement) {
                    return java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{java.sql.PreparedStatement.class},(p,m,parameters)->{
                        if(m.getName().equals("setObject") && parameters!=null && parameters.length>1 && parameters[1] instanceof java.time.temporal.TemporalAccessor)
                            throw new java.sql.SQLException("Invalid column type: legacy Oracle driver rejects java.time", "99999",17004);
                        return call(statement,m,parameters);
                    });
                }
                return value;
            });
        }
    }
    @Test void legacyJdbcBoundaryRejectsRawLocalDateButAuditBindsSqlDates() throws Exception {
        assertThrows(org.springframework.jdbc.UncategorizedSQLException.class,()->jdbc.update("INSERT INTO ZEN_RC_BASELINE (ID,ACTOR_LOGIN,ASAC_USERNAME,OFFICE_CODE,LOADED_AT,SNAPSHOT_JSON) VALUES ('bad','p','p','BD1043',?,'[]')",LocalDate.now()));
        var loaded=audit.capture(request(null,line("DATES",100,false)),"PRODUCER");
        audit.begin(loaded,"PRODUCER");
        assertEquals(java.sql.Date.valueOf("2026-12-26"),jdbc.queryForObject("SELECT STARTS_AT FROM ZEN_RC_AUDIT WHERE LICENCE_PLATE='DATES'",java.sql.Date.class));
        assertEquals(java.sql.Date.valueOf("2027-12-25"),jdbc.queryForObject("SELECT ENDS_AT FROM ZEN_RC_AUDIT WHERE LICENCE_PLATE='DATES'",java.sql.Date.class));
    }
    @Test void absentDatesAreExplicitSqlNullsForLegacyOracle() throws Exception {
        var node=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.valueToTree(line("NULLDATES",100,false));
        node.putNull("starts_at");node.putNull("ends_at");
        var loaded=audit.capture(request(null,mapper.treeToValue(node,ProductionPayloadRequest.class)),"PRODUCER");
        audit.begin(loaded,"PRODUCER");
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM ZEN_RC_AUDIT WHERE LICENCE_PLATE='NULLDATES' AND STARTS_AT IS NULL AND ENDS_AT IS NULL",Integer.class));
    }
    @Test void officeSelectionReturnsOnlyItsProducersWithOracleFullNamesAndStableIds() {
        jdbc.update("INSERT INTO POSTE_TRAVAIL VALUES ('USER1','NOM COMPLET UN',NULL)");
        jdbc.update("INSERT INTO POSTE_TRAVAIL VALUES ('USER2',NULL,'NOM COMPLET DEUX')");
        jdbc.update("INSERT INTO ZEN_INFOS_ADMIN_AGENCE VALUES ('ID1','BD1043','Bureau Bonaberi','user1')");
        jdbc.update("INSERT INTO ZEN_INFOS_ADMIN_AGENCE VALUES ('ID2','BD1000','Bureau siege','user2')");
        jdbc.update("INSERT INTO ZEN_INFOS_ADMIN_AGENCE VALUES ('ID3','BD1043','Bureau Bonaberi','unknown-login')");
        login("admin-login");
        assertEquals(2,audit.offices("ADMIN").size());
        var selected=audit.producers("ADMIN","BD1043");
        assertEquals(Set.of("ID1","ID3"),new HashSet<>(selected.stream().map(RcAuditService.DirectoryOption::id).toList()));
        assertEquals("NOM COMPLET UN",selected.stream().filter(o->o.id().equals("ID1")).findFirst().orElseThrow().name());
        assertEquals("NOM COMPLET DEUX",audit.producers("ADMIN","BD1000").get(0).name());
        assertTrue(audit.producers("ADMIN","' OR 1=1 --").isEmpty());
    }
    @Test void historicProducerAndOfficeRemainSelectableAndReportUsesFullNameWithoutChangingAuditIdentity() throws Exception {
        var loaded=audit.capture(request(null,line("A",100,false)),"PRODUCER");var changed=request(loaded.rcAuditContext(),line("A",200,false));
        audit.accepted(audit.begin(changed,"PRODUCER"),changed,success("PROD-NAME","A"));
        jdbc.update("INSERT INTO POSTE_TRAVAIL VALUES ('PRODUCER-LOGIN','Nom complet du producteur',NULL)");
        login("admin-login");
        assertEquals("PRODUCER",audit.producers("ADMIN","BD1043").get(0).id());
        assertEquals("Nom complet du producteur",audit.producers("ADMIN","BD1043").get(0).name());
        var report=audit.report("ADMIN",today.minusDays(1),today.plusDays(1),"BD1043","PRODUCER");
        assertEquals("Nom complet du producteur",report.producerNames().get("PRODUCER"));
        assertEquals("producer-login",report.entries().get(0).actor());assertEquals(new BigDecimal("100"),report.totalDue());
    }
    @Test void directoryEndpointsRequireAdministratorAndMatchingAuthenticatedLogin() {
        assertThrows(ResponseStatusException.class,()->audit.offices("PRODUCER"));
        assertThrows(ResponseStatusException.class,()->audit.producers("ADMIN","BD1043"));
    }
}
