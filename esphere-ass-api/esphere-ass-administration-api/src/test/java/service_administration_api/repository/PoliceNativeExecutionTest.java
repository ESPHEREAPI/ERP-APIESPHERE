package service_administration_api.repository;

import java.sql.Types;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.data.jpa.repository.Query;
import static org.junit.jupiter.api.Assertions.*;

/** Executes the actual native SQL in isolated H2 Oracle mode; live Oracle remains separate validation. */
class PoliceNativeExecutionTest {
    JdbcTemplate jdbc;
    NamedParameterJdbcTemplate named;
    String query;
    @BeforeEach void setup() throws Exception {
        var source=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=Oracle;DB_CLOSE_DELAY=-1","sa","");
        jdbc=new JdbcTemplate(source);named=new NamedParameterJdbcTemplate(source);
        query=ZenAttdigAsacRepository.class.getMethod("findByPoliceDecompose",Long.class,Long.class,Integer.class).getAnnotation(Query.class).value();
        for(String ddl:List.of(
            "CREATE TABLE v_ch_affaire_garantie (typemouv VARCHAR2(20),codeinte NUMBER,numepoli NUMBER,codecate NUMBER,codecate_q NUMBER,coderisq NUMBER,codeassu NUMBER,dateeffe DATE,dateeche DATE,numeaven NUMBER,datecomp DATE,numequit NUMBER,taxepri2 NUMBER,taxepri3 NUMBER,accequit NUMBER,taxeprim NUMBER,taxeacce NUMBER,timbdime NUMBER,primnett NUMBER,primtota NUMBER,timbgrad NUMBER,sortquit NUMBER,codegara VARCHAR2(10))",
            "CREATE TABLE risque (codeinte NUMBER,numepoli NUMBER,coderisq NUMBER,avenmodi NUMBER,numechas VARCHAR2(100),numeimma VARCHAR2(50),nombplac NUMBER,typevehi VARCHAR2(100),marqvehi VARCHAR2(100),codgenau VARCHAR2(10),puisvehi NUMBER,typemote VARCHAR2(10),codezone VARCHAR2(10),date_mec DATE,nom_agen VARCHAR2(100),liberisq VARCHAR2(100),datenais DATE,numeperm VARCHAR2(100),codtyppe VARCHAR2(10),datdelpe DATE,codusaau VARCHAR2(10),flagatte VARCHAR2(1),matrremo VARCHAR2(50),chasremo VARCHAR2(100),marqremo VARCHAR2(100),typeremo VARCHAR2(100),anneremo DATE,chautire NUMBER,matiinFl VARCHAR2(1),poidvehi NUMBER,cylivehi NUMBER)",
            "CREATE TABLE assure (codeassu NUMBER,genrassu VARCHAR2(2),teleassu VARCHAR2(50),adreassu VARCHAR2(100),mailres1 VARCHAR2(100),raissoci VARCHAR2(100),prenassu VARCHAR2(100),codeprof NUMBER,codevill VARCHAR2(100),datecrea DATE,regicomm VARCHAR2(100),numepate VARCHAR2(100),numpieid VARCHAR2(100))",
            "CREATE TABLE police (codeinte NUMBER,numepoli NUMBER,flaexotg VARCHAR2(10))",
            "CREATE TABLE zen_exon_digit (code_exo VARCHAR2(10),flaexotg VARCHAR2(10))",
            "CREATE TABLE zen_genre_digit (codgenre VARCHAR2(10),codgenau VARCHAR2(10))",
            "CREATE TABLE zen_asac_genre (libgenre VARCHAR2(100),codgenre VARCHAR2(10))",
            "CREATE TABLE zen_type_digit (codetype VARCHAR2(10),codgenau VARCHAR2(10),codusaau VARCHAR2(10))",
            "CREATE TABLE zen_asac_typevehi (libetype VARCHAR2(100),codetype VARCHAR2(10))",
            "CREATE TABLE zen_usage_digit (codeusa VARCHAR2(10),codecate NUMBER,codusaau VARCHAR2(10))",
            "CREATE TABLE zen_asac_usage (libeusa VARCHAR2(100),codeusa VARCHAR2(10))",
            "CREATE TABLE zen_profession_digit (codprofasac VARCHAR2(10),codeprof NUMBER)",
            "CREATE TABLE zen_asac_prof (libeprof VARCHAR2(100),codeprof VARCHAR2(10))",
            "CREATE TABLE risque_caract (codeinte NUMBER,numepoli NUMBER,coderisq NUMBER,codecara VARCHAR2(10),valenume NUMBER,valebool VARCHAR2(1),valecode NUMBER)",
            "CREATE TABLE zen_quittance (numequit NUMBER,flag_imp VARCHAR2(1))",
            "CREATE TABLE genre_auto (codgenau VARCHAR2(10))",
            "CREATE TABLE usage_auto (codusaau VARCHAR2(10))")) jdbc.execute(ddl);
        jdbc.update("INSERT INTO assure (codeassu,genrassu,raissoci) VALUES (1,'PM','INSURED')");
    }
    void invoice(long office,long policy,int risk,int endorsement,int category,int invoice,int settled,int premium,String imported) {
        jdbc.update("INSERT INTO v_ch_affaire_garantie (typemouv,codeinte,numepoli,codecate,codecate_q,coderisq,codeassu,dateeffe,dateeche,numeaven,datecomp,numequit,taxepri2,taxepri3,accequit,taxeprim,taxeacce,timbdime,primnett,primtota,timbgrad,sortquit,codegara) VALUES ('EMIS',?,?,?,?,?,1,CURRENT_DATE-10,CURRENT_DATE+354,?,CURRENT_DATE,?,0,0,0,0,0,0,?,?,0,?,'A')",
            office,policy,category,category,risk,endorsement,invoice,premium,premium,settled);
        jdbc.update("INSERT INTO zen_quittance VALUES (?,?)",invoice,imported);
    }
    void vehicle(long office,long policy,int risk,boolean trailer) {
        // RISQUE has no NUMEAVEN column: the new source must not retain a HIST_RISQUE range join.
        jdbc.update("INSERT INTO risque (codeinte,numepoli,coderisq,avenmodi,numechas,numeimma,nombplac,typevehi,marqvehi,codgenau,puisvehi,typemote,codezone,date_mec,flagatte,matrremo,chasremo,marqremo,typeremo,anneremo,chautire,matiinFl,poidvehi,cylivehi) VALUES (?,?,?,7,?,?,2,'MODEL','BRAND','TR',32,'D','B',DATE '2006-03-09',?,?,?,?,?,DATE '2021-03-01',3000,'N',13500,250)",
            office,policy,risk,"CHASSIS-"+risk,"PLATE-"+risk,trailer?"O":"N",trailer?"TRAILER-PLATE":null,trailer?"TRAILER-CHASSIS":null,trailer?"TRAILER-BRAND":null,trailer?"TRAILER-MODEL":null);
    }
    List<Map<String,Object>> rows(long office,long policy,Integer endorsement) {
        var params=new MapSqlParameterSource().addValue("codeinte",office,Types.BIGINT).addValue("numepoli",policy,Types.BIGINT)
            .addValue("numeaven",endorsement,Types.INTEGER);
        return named.queryForList(query,params);
    }
    int value(Map<String,Object> row,String name) {return ((Number)row.get(name)).intValue();}
    @Test void readsCurrentVehiclePayloadAndTrailerMetadataWithTheEntityAliases() {
        vehicle(1043,1001,1,true);invoice(1043,1001,1,0,1030,1,1,100,"N");
        var row=rows(1043,1001,null).getFirst();
        assertEquals(13500,value(row,"PAYLOAD_CAPACITY"));assertEquals(13500,value(row,"VEHICLE_GROSS_WEIGHT"));assertEquals(250,value(row,"CYLINDREE"));
        assertEquals("TRAILER-CHASSIS",row.get("CHASSIS_REMORQUE"));assertEquals("TRAILER-MODEL",row.get("TYPE_REMORQUE"));
        assertEquals(3000,value(row,"POIDS_REMORQUE"));assertEquals(3000,value(row,"CHARGE_UTILE_REMORQUE"));
        assertTrue(String.valueOf(row.get("ANNE_REMORQUE")).startsWith("2021-03-01"));
    }
    @Test void anOrdinaryUnsettledInvoiceIsNotIncludedInRc() {
        vehicle(1043,1001,1,false);invoice(1043,1001,1,0,1030,1,1,100,"N");invoice(1043,1001,1,0,1030,2,0,25,"N");
        assertEquals(100,value(rows(1043,1001,null).getFirst(),"PRIME_RC"));
    }
    @Test void anImportedUnsettledInvoiceIsIncludedInRcButNotInTheSettledNetPremium() {
        vehicle(1043,1001,1,false);invoice(1043,1001,1,0,1030,1,1,100,"N");invoice(1043,1001,1,0,1030,2,0,25,"O");
        var row=rows(1043,1001,null).getFirst();assertEquals(125,value(row,"PRIME_RC"));assertEquals(100,value(row,"PRIME_NETTE"));
    }
    @Test void the1017ExceptionIncludesAnUnsettledInvoiceWithoutAnImportFlag() {
        vehicle(1017,1001,1,false);invoice(1017,1001,1,0,1030,1,1,100,"N");invoice(1017,1001,1,0,1030,2,0,25,"N");
        assertEquals(125,value(rows(1017,1001,null).getFirst(),"PRIME_RC"));
    }
    @Test void filtersOfficePolicyAndEndorsementBeforeAggregating() {
        vehicle(1043,1001,1,false);vehicle(2000,1001,1,false);vehicle(1043,2002,1,false);
        invoice(1043,1001,1,0,1030,1,1,100,"N");invoice(1043,1001,1,2,1030,2,1,200,"N");
        invoice(2000,1001,1,0,1030,3,1,999,"N");invoice(1043,2002,1,0,1030,4,1,999,"N");
        var base=rows(1043,1001,null);var endorsement=rows(1043,1001,2);
        assertEquals(1,base.size());assertEquals(100,value(base.getFirst(),"PRIME_RC"));
        assertEquals(1,endorsement.size());assertEquals(200,value(endorsement.getFirst(),"PRIME_RC"));
        assertEquals("1043-1001-2",endorsement.getFirst().get("NUMERO_DE_POLICE"));
    }
    @Test void keepsEveryVehicleInTheFleet() {
        vehicle(1043,1001,1,false);vehicle(1043,1001,2,true);
        invoice(1043,1001,1,0,1030,1,1,100,"N");invoice(1043,1001,2,0,1030,2,1,200,"N");
        var rows=rows(1043,1001,null);assertEquals(2,rows.size());
        assertEquals(Set.of("PLATE-1","PLATE-2"),rows.stream().map(row->row.get("IMMATRICULATION_DU_VEHICULE")).collect(java.util.stream.Collectors.toSet()));
    }
    @Test void retainsMotoCategoryAndNumericBooleanMappings() {
        vehicle(1043,1001,1,false);invoice(1043,1001,1,0,1050,1,1,100,"N");
        jdbc.update("INSERT INTO risque_caract VALUES (1043,1001,1,'CRGR',200,NULL,NULL)");
        jdbc.update("INSERT INTO risque_caract VALUES (1043,1001,1,'ADC',NULL,'O',NULL)");
        jdbc.update("INSERT INTO risque_caract VALUES (1043,1001,1,'VCAT',NULL,NULL,4)");
        jdbc.update("INSERT INTO risque_caract VALUES (1043,1001,1,'TEC',NULL,NULL,2)");
        var row=rows(1043,1001,null).getFirst();assertEquals("moto",row.get("COULEUR_D_ATTESTATION_A_EDITER"));assertEquals("05",row.get("CATEGORIE_DU_VEHICULE"));
        assertEquals(1,value(row,"CIVIL_LIABILITY"));assertEquals(1,value(row,"VEHICLE_DUAL_CONTROL"));
        assertEquals(1,value(row,"VEHICLE_IS_UTILITY"));assertEquals(0,value(row,"VEHICLE_ENGINE_TYPE"));assertEquals("N",row.get("REMORQUE"));
    }
}
