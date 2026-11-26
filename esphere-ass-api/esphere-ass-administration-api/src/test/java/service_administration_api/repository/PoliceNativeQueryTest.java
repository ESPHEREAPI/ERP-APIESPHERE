package service_administration_api.repository;

import jakarta.persistence.Column;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;
import service_administration_api.entite.ZenAttdigAsac;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class PoliceNativeQueryTest {
    private String sql() throws Exception {
        return ZenAttdigAsacRepository.class
                .getMethod("findByPoliceDecompose", Long.class, Long.class, Integer.class)
                .getAnnotation(Query.class).value();
    }

    @Test void everyEntityColumnIsExposedByNativeProjection() throws Exception {
        // Parse only the outer SELECT; nested lookup aliases cannot satisfy entity mapping.
        String query = sql().replaceAll("--[^\\r\\n]*", " ")
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("'(?:''|[^'])*'", "''").toUpperCase(Locale.ROOT);
        int start = query.indexOf("SELECT") + 6;
        int depth = 0;
        Set<String> columns = new HashSet<>();
        for (int i = start; i < query.length(); i++) {
            char c = query.charAt(i);
            if (c == '(') depth++;
            if (c == ')') depth--;
            boolean from = depth == 0 && query.startsWith("FROM", i)
                    && Character.isWhitespace(query.charAt(i - 1));
            if (depth == 0 && (c == ',' || from)) {
                String expression = query.substring(start, i).trim();
                assertFalse(expression.isEmpty(), "Empty SELECT expression: extra comma in native query");
                columns.add(expression.replaceAll("(?s).*?[\\s.]([A-Z_][A-Z_0-9]*)$", "$1"));
                start = i + 1;
                if (from) break;
            }
        }
        for (var field : ZenAttdigAsac.class.getDeclaredFields()) {
            Column column = field.getAnnotation(Column.class);
            if (column != null) assertTrue(columns.contains(column.name().toUpperCase(Locale.ROOT)),
                    "Missing native result column: " + column.name());
        }
    }

    @Test void filtersEachLargeSourceBeforeAggregation() throws Exception {
        String query = sql().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        assertEquals(3, query.split("codeinte = :codeinte", -1).length - 1);
        assertEquals(3, query.split("numepoli = :numepoli", -1).length - 1);
        assertEquals(2, query.split("or numeaven = :numeaven", -1).length - 1);
        assertFalse(query.contains("fetch first"));
        assertFalse(query.contains("rownum")); // A fleet must not be truncated.
    }
    @Test void temporarilyUsesChautireForBothTrailerWeights() throws Exception {
        String query = sql().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
        assertTrue(query.contains("MAX (CHAUTIRE) POIDS_REMORQUE"));
        assertTrue(query.contains("MAX (CHAUTIRE) CHARGE_UTILE_REMORQUE"));
    }
}
