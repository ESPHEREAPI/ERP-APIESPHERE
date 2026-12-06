package service_administration_api.service;

import java.time.*;
import java.time.format.*;
import java.time.temporal.ChronoUnit;
import service_administration_api.exception.ReinstatementException;

/** ASAC dates can be ISO or dd/MM/yyyy. Suspension duration excludes its initial day. */
public final class ReinstatementPolicy {
    public record Window(LocalDate contractStartsAt, LocalDate contractEndsAt, LocalDate currentEndsAt,
        LocalDate suspendedAt, LocalDate today, long suspensionDays, LocalDate minEndsAt, LocalDate maxEndsAt) {}
    public static LocalDate date(String value) {
        if (value == null || value.isBlank()) throw new ReinstatementException(422,"MISSING_DATES");
        try { return LocalDate.parse(value.trim(), DateTimeFormatter.ISO_LOCAL_DATE); }
        catch (DateTimeParseException e) {
            try { return LocalDate.parse(value.trim(), DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)); }
            catch (DateTimeParseException ignored) { throw new ReinstatementException(422,"MISSING_DATES"); }
        }
    }
    public static Window window(LocalDate originalStart, LocalDate originalEnd, LocalDate currentEnd,
                                LocalDate suspended, LocalDate today) {
        if (originalStart == null || originalEnd == null || currentEnd == null) throw new ReinstatementException(422,"MISSING_DATES");
        if (!originalStart.plusYears(1).minusDays(1).equals(originalEnd)) throw new ReinstatementException(422,"ANNUAL_REQUIRED");
        if (today.isAfter(currentEnd)) throw new ReinstatementException(422,"EXPIRED");
        if (suspended == null || suspended.isAfter(today)) throw new ReinstatementException(422,"MISSING_SUSPENSION_DATE");
        long days = ChronoUnit.DAYS.between(suspended, today);
        long extension = days <= 28 ? 0 : (3 * days + 3) / 4;
        return new Window(originalStart, originalEnd, currentEnd, suspended, today, days, currentEnd, currentEnd.plusDays(extension));
    }
    public static void validateEnd(Window window, LocalDate endsAt) {
        if (endsAt == null || endsAt.isBefore(window.minEndsAt()) || endsAt.isAfter(window.maxEndsAt()))
            throw new ReinstatementException(422,"INVALID_ENDS_AT", null,
                java.util.Map.of("min",window.minEndsAt().toString(),"max",window.maxEndsAt().toString()));
    }
}
