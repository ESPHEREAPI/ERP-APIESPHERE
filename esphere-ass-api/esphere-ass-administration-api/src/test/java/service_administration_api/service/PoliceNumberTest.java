package service_administration_api.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PoliceNumberTest {
    @Test void timeoutIsNotReportedAsMissingPolice() {
        var handler = new service_administration_api.exception.GlobalExceptionHandler();
        var response = handler.handleQueryTimeout(new org.springframework.dao.QueryTimeoutException("ORA-01013"));
        assertEquals(504, response.getStatusCode().value());
        assertNotNull(response.getBody());
    }

    @Test void keepsExactNumberAndOptionalEndorsement() {
        assertEquals("0010-001234-03", CertificateService.normalizePoliceNumber(" 0010 - 001234 - 03 "));
        assertEquals("2133-1010000198", CertificateService.normalizePoliceNumber("2133-1010000198"));
    }
    @Test void rejectsMalformedNumbersBeforeQuerying() {
        for (String value : new String[]{"", "  ", "123", "12-34-5-6", "12-%", "12-34' OR 1=1"}) {
            assertThrows(IllegalArgumentException.class, () -> CertificateService.normalizePoliceNumber(value));
        }
        assertThrows(IllegalArgumentException.class, () -> CertificateService.normalizePoliceNumber(null));
    }
}
