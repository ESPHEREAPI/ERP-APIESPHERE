package service_administration_api.repository;

import jakarta.persistence.Column;
import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.DirectFieldAccessor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.stereotype.Repository;
import service_administration_api.entite.ZenAttdigAsac;

/** Lecture seule de la vue legacy : pas d'identité JPA fondée sur la plaque. */
@Repository
public class ZenAttdigAsacSearchRepository {
    static final String SQL = """
        SELECT z.*
        FROM ZEN_ATTDIG_ASAC z
        WHERE z.NUMERO_DE_POLICE = ?
        """;
    private final JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Value("${police.search.timeout-seconds:90}")
    private int timeoutSeconds = 90;

    public ZenAttdigAsacSearchRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ZenAttdigAsac> findByNumeroPolice(String numeroPolice) {
        List<ZenAttdigAsac> rows = jdbc.query(connection -> {
            var statement = connection.prepareStatement(SQL);
            statement.setString(1, numeroPolice);
            statement.setFetchSize(256);
            statement.setQueryTimeout(Math.max(1, Math.min(timeoutSeconds, 110)));
            return statement;
        }, new ViewRowMapper());
        rows.sort(java.util.Comparator.comparing(ZenAttdigAsac::getImmatriculation, java.util.Comparator.nullsLast(String::compareTo))
                .thenComparing(ZenAttdigAsac::getNumeroChassis, java.util.Comparator.nullsLast(String::compareTo)));
        return rows;
    }

    /** Les colonnes complémentaires absentes de certaines versions de la vue restent nulles. */
    static class ViewRowMapper implements RowMapper<ZenAttdigAsac> {
        private final Map<String, Field> fields = new HashMap<>();
        ViewRowMapper() {
            for (Field field : ZenAttdigAsac.class.getDeclaredFields()) {
                Column column = field.getAnnotation(Column.class);
                if (column != null) fields.put(column.name().toUpperCase(Locale.ROOT), field);
            }
        }
        @Override
        public ZenAttdigAsac mapRow(ResultSet rs, int rowNum) throws SQLException {
            var entity = new ZenAttdigAsac();
            var accessor = new DirectFieldAccessor(entity);
            var metadata = rs.getMetaData();
            for (int i = 1; i <= metadata.getColumnCount(); i++) {
                Field field = fields.get(JdbcUtils.lookupColumnName(metadata, i).toUpperCase(Locale.ROOT));
                if (field == null) continue;
                Object value;
                if (field.getType() == LocalDate.class) {
                    var date = rs.getDate(i);
                    value = date == null ? null : date.toLocalDate();
                } else {
                    value = JdbcUtils.getResultSetValue(rs, i, field.getType());
                }
                accessor.setPropertyValue(field.getName(), value);
            }
            return entity;
        }
    }
}
