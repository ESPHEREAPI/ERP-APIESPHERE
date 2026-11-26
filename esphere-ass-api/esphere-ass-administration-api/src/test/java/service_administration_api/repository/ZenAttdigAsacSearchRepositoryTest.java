package service_administration_api.repository;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.sql.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ZenAttdigAsacSearchRepositoryTest {
    @Test void searchesViewWithBoundParameterAndKeepsTenThousandRows() throws Exception {
        DataSource source = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet result = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(ZenAttdigAsacSearchRepository.SQL)).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(result);
        when(result.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(3);
        when(meta.getColumnLabel(1)).thenReturn("NUMERO_DE_POLICE");
        when(meta.getColumnLabel(2)).thenReturn("IMMATRICULATION_DU_VEHICULE");
        when(meta.getColumnLabel(3)).thenReturn("NUMERO_DE_CHASSIS_DU_VEHICULE");
        AtomicInteger row = new AtomicInteger();
        when(result.next()).thenAnswer(i -> row.incrementAndGet() <= 10000);
        when(result.getString(1)).thenReturn("2133-1010000198-3");
        when(result.getString(2)).thenReturn("MEME-PLAQUE");
        when(result.getString(3)).thenAnswer(i -> "CHASSIS-" + row.get());
        var repository = new ZenAttdigAsacSearchRepository(new JdbcTemplate(source));
        var rows = repository.findByNumeroPolice("2133-1010000198-3");
        assertEquals(10000, rows.size());
        assertEquals("CHASSIS-1", rows.getFirst().getNumeroChassis());
        assertTrue(rows.stream().anyMatch(r -> "CHASSIS-10000".equals(r.getNumeroChassis())));
        assertNotSame(rows.getFirst(), rows.getLast());
        assertNull(rows.getFirst().getPayload_capacity());
        verify(statement).setString(1, "2133-1010000198-3");
        verify(statement).setFetchSize(256);
        verify(statement).setQueryTimeout(90);
        verify(result).close();
        verify(statement).close();
    }

    @Test void mapsOracleDatesAndNullableNumbersWithoutInventingZero() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(3);
        when(meta.getColumnLabel(1)).thenReturn("DATE_D_EFFET_DU_CONTRAT");
        when(meta.getColumnLabel(2)).thenReturn("PRIME_RC");
        when(meta.getColumnLabel(3)).thenReturn("IMMATRICULATION_DU_VEHICULE");
        when(rs.getDate(1)).thenReturn(Date.valueOf("2025-09-18"));
        when(rs.getInt(2)).thenReturn(0);
        when(rs.wasNull()).thenReturn(true);
        var row = new ZenAttdigAsacSearchRepository.ViewRowMapper().mapRow(rs,0);
        assertEquals(java.time.LocalDate.of(2025,9,18),row.getDateEffet());
        assertNull(row.getPrimeRc());
        assertNull(row.getImmatriculation());
    }
    @Test void readsFullTrailerDateFromOracleAndPreservesNull() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(1);
        when(meta.getColumnLabel(1)).thenReturn("ANNE_REMORQUE");
        when(rs.getDate(1)).thenReturn(Date.valueOf("2012-07-24"), (Date) null);
        var rowMapper = new ZenAttdigAsacSearchRepository.ViewRowMapper();
        assertEquals(java.time.LocalDate.of(2012, 7, 24), rowMapper.mapRow(rs, 0).getTrailerFirstRegistrationDate());
        assertNull(rowMapper.mapRow(rs, 1).getTrailerFirstRegistrationDate());
    }
}
