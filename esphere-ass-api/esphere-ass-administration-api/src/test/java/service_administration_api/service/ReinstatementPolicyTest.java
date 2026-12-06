package service_administration_api.service;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import service_administration_api.exception.ReinstatementException;
import static org.junit.jupiter.api.Assertions.*;

class ReinstatementPolicyTest {
    private final LocalDate start=LocalDate.of(2026,1,1), end=LocalDate.of(2026,12,31), today=LocalDate.of(2026,9,1);
    @Test void suspensionOfTwentyEightDaysKeepsTheExpiryUnchanged() {
        var window=ReinstatementPolicy.window(start,end,end,today.minusDays(28),today);
        assertEquals(28,window.suspensionDays()); assertEquals(end,window.minEndsAt()); assertEquals(end,window.maxEndsAt());
        ReinstatementPolicy.validateEnd(window,end);
        assertThrows(ReinstatementException.class,() -> ReinstatementPolicy.validateEnd(window,end.plusDays(1)));
    }
    @Test void afterTwentyEightDaysThreeQuartersAreRoundedUp() {
        var window=ReinstatementPolicy.window(start,end,end,today.minusDays(29),today);
        assertEquals(end.plusDays(22),window.maxEndsAt());
        ReinstatementPolicy.validateEnd(window,end.plusDays(22));
        assertThrows(ReinstatementException.class,() -> ReinstatementPolicy.validateEnd(window,end.plusDays(23)));
        assertThrows(ReinstatementException.class,() -> ReinstatementPolicy.validateEnd(window,end.minusDays(1)));
    }
    @Test void documentationExampleAllowsFebruarySixteen() {
        var window=ReinstatementPolicy.window(start,end,end,LocalDate.of(2026,7,1),today);
        assertEquals(62,window.suspensionDays()); assertEquals(LocalDate.of(2027,2,16),window.maxEndsAt());
    }
    @Test void actionIsAllowedOnExpiryButNotAfterExpiry() {
        assertDoesNotThrow(() -> ReinstatementPolicy.window(start,end,end,end.minusDays(10),end));
        assertEquals("REINSTATE.EXPIRED",assertThrows(ReinstatementException.class,
            () -> ReinstatementPolicy.window(start,end,end,end.minusDays(10),end.plusDays(1))).getMessage());
    }
    @Test void shortContractsAndUnknownSuspensionDatesAreNotGuessed() {
        assertEquals("REINSTATE.ANNUAL_REQUIRED",assertThrows(ReinstatementException.class,
            () -> ReinstatementPolicy.window(start,end.minusDays(10),end,start,today)).getMessage());
        assertEquals("REINSTATE.MISSING_SUSPENSION_DATE",assertThrows(ReinstatementException.class,
            () -> ReinstatementPolicy.window(start,end,end,null,today)).getMessage());
        assertThrows(ReinstatementException.class,() -> ReinstatementPolicy.window(start,end,end,today.plusDays(1),today));
    }
    @Test void datesAreStrictAndSupportLeapYearContracts() {
        assertEquals(LocalDate.of(2026,12,31),ReinstatementPolicy.date("31/12/2026"));
        assertEquals(LocalDate.of(2026,12,31),ReinstatementPolicy.date("2026-12-31"));
        assertThrows(ReinstatementException.class,() -> ReinstatementPolicy.date("31/02/2026"));
        assertDoesNotThrow(() -> ReinstatementPolicy.window(LocalDate.of(2023,3,1),LocalDate.of(2024,2,29),
            LocalDate.of(2024,2,29),LocalDate.of(2023,10,1),LocalDate.of(2023,11,1)));
    }
}
