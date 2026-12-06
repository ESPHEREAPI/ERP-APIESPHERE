package service_administration_api.config;

import java.sql.*;
import java.util.*;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Runs the actual constraint DDL in an isolated SQL database in Oracle compatibility mode.
 * Oracle PL/SQL dictionary guards still require validation on Oracle itself.
 */
class ReinstatementMigrationTest {
    private String resource(String name) throws Exception {
        try(var stream=getClass().getResourceAsStream("/db/migration/"+name)) {
            assertNotNull(stream); return new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    private List<String> constraintSteps() throws Exception {
        String migration=resource("V22__create_reinstatements.sql");
        var matcher=Pattern.compile("EXECUTE\\s+IMMEDIATE\\s+'((?:''|[^'])*)'",Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(migration);
        var statements=new ArrayList<String>();
        while(matcher.find()) {
            String sql=matcher.group(1).replace("''", "'");
            // H2 validates added CHECK constraints by default, but does not parse Oracle ENABLE VALIDATE.
            if(sql.startsWith("ALTER TABLE ZEN_MOTIFS_ACTION")) statements.add(sql.replace(" ENABLE VALIDATE", ""));
        }
        assertEquals(3,statements.size()); return statements;
    }
    private Connection database() throws Exception {
        Connection c=DriverManager.getConnection("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=Oracle");
        String baseline=resource("V14__create_motifs_and_historique_actions.sql");
        int start=baseline.indexOf("CREATE TABLE ZEN_MOTIFS_ACTION (");
        int end=baseline.indexOf(";",start);
        c.createStatement().execute(baseline.substring(start,end));
        for(String type:List.of("ANNULATION","SUSPENSION","RESILIATION")) insert(c,type.substring(0,3),type);
        return c;
    }
    private void insert(Connection c,String code,String type) throws Exception {
        try(var statement=c.prepareStatement("INSERT INTO ZEN_MOTIFS_ACTION (CODE,TYPE_ACTION,LIBELLE,ACTIF) VALUES (?,?,?,1)")) {
            statement.setString(1,code);statement.setString(2,type);statement.setString(3,type);statement.executeUpdate();
        }
    }
    @Test void widerConstraintAllowsReinstatementAndRetainsAllThreeValidatedActionTypes() throws Exception {
        try(var c=database()) {
            assertThrows(SQLException.class,() -> insert(c,"MV001","MISE_VIGUEUR"));
            for(String ddl:constraintSteps())c.createStatement().execute(ddl);
            insert(c,"MV001","MISE_VIGUEUR");
            assertThrows(SQLException.class,() -> insert(c,"BAD","UNKNOWN_ACTION"));
            var rows=c.createStatement().executeQuery("SELECT TYPE_ACTION FROM ZEN_MOTIFS_ACTION");
            var values=new HashSet<String>();while(rows.next())values.add(rows.getString(1));
            assertEquals(Set.of("ANNULATION","SUSPENSION","RESILIATION","MISE_VIGUEUR"),values);
        }
    }
    @Test void typeValidationRemainsActiveWhenExecutionStopsBetweenConstraintChanges() throws Exception {
        try(var c=database()) {
            var steps=constraintSteps();c.createStatement().execute(steps.get(0));
            assertThrows(SQLException.class,() -> insert(c,"BAD","UNKNOWN_ACTION"));
            c.createStatement().execute(steps.get(1));
            insert(c,"MV001","MISE_VIGUEUR");
            assertThrows(SQLException.class,() -> insert(c,"BAD","UNKNOWN_ACTION"));
            c.createStatement().execute(steps.get(2));
            assertThrows(SQLException.class,() -> insert(c,"BAD","UNKNOWN_ACTION"));
        }
    }
    @Test void rerunningTheMotifInsertDoesNotDuplicateExistingRows() throws Exception {
        try(var c=database()) {
            for(String ddl:constraintSteps())c.createStatement().execute(ddl);
            String migration=resource("V22__create_reinstatements.sql");
            String insert=migration.substring(migration.indexOf("INSERT INTO ZEN_MOTIFS_ACTION")).trim();
            c.createStatement().execute(insert);c.createStatement().execute(insert);
            var rows=c.createStatement().executeQuery("SELECT COUNT(*) FROM ZEN_MOTIFS_ACTION WHERE CODE='MV001'");
            assertTrue(rows.next());assertEquals(1,rows.getInt(1));
        }
    }
}
