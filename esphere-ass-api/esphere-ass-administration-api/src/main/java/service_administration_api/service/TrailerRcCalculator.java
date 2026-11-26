package service_administration_api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.*;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.ProductionPayloadRequest;
import service_administration_api.exception.TrailerRcException;

/** Annual tariff without discount, prorated by inclusive contract days. */
public final class TrailerRcCalculator {
    public record Quote(int rc_total, int rc_without_trailer, int rc_trailer, int tariff_row, int annual_tariff, long covered_days, long annual_days) {}
    private static class Tariffs {
        static final JsonNode ROWS = load();
        static JsonNode load() {
            try (var stream = TrailerRcCalculator.class.getResourceAsStream("/tariffs/auto-without-trailer.json")) {
                if (stream == null) throw new IllegalStateException("Missing annual auto tariff resource");
                return new ObjectMapper().readTree(stream).path("rows");
            } catch (java.io.IOException e) { throw new IllegalStateException("Cannot read annual auto tariff", e); }
        }
    }
    public Quote calculate(ProductionPayloadRequest p) {
        if (!Boolean.TRUE.equals(p.vehicleHasTrailer())) throw new TrailerRcException("NO_TRAILER");
        var start = p.DATE_D_EFFET_DU_CONTRAT();
        var end = p.DATE_D_ECHEANCE_DU_CONTRAT();
        if (start == null || end == null || end.isBefore(start)) throw new TrailerRcException("INVALID_DATES");
        long annualDays = java.time.temporal.ChronoUnit.DAYS.between(start, start.plusYears(1));
        long coveredDays = java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1;
        if (coveredDays > annualDays) throw new TrailerRcException("MAX_ONE_YEAR");
        if (p.PRIME_RC() == null || p.PRIME_RC() < 0) throw new TrailerRcException("TOTAL_REQUIRED");
        var matches = new ArrayList<JsonNode>();
        for (JsonNode entry : Tariffs.ROWS) {
            JsonNode r = entry.path("values");
            if (matches(p, r)) matches.add(entry);
        }
        if (matches.isEmpty()) throw new TrailerRcException("TARIFF_NOT_FOUND");
        var amounts = new HashSet<Integer>();
        for (var entry : matches) amounts.add(entry.path("values").get(19).intValue());
        if (amounts.size() != 1) throw new TrailerRcException("TARIFF_AMBIGUOUS");
        int annualTariff = amounts.iterator().next();
        int tractor = BigDecimal.valueOf(annualTariff).multiply(BigDecimal.valueOf(coveredDays))
                .divide(BigDecimal.valueOf(annualDays), 0, java.math.RoundingMode.HALF_UP).intValueExact();
        return new Quote(p.PRIME_RC(), tractor, Math.subtractExact(p.PRIME_RC(), tractor),
                matches.getFirst().path("row").asInt(), annualTariff, coveredDays, annualDays);
    }
    public Quote validate(ProductionPayloadRequest p) {
        var quote = calculate(p);
        if (quote.rc_trailer() <= 0) throw new TrailerRcException("POSITIVE_REQUIRED", Map.of(
                "total", quote.rc_total(), "tractor", quote.rc_without_trailer(), "trailer", quote.rc_trailer()));
        return quote;
    }
    private boolean matches(ProductionPayloadRequest p, JsonNode r) {
        if (!norm(r.get(0)).equals(norm(p.CATEGORIE_DU_VEHICULE()).replaceFirst("^0+(?!$)", ""))) return false;
        String usages = norm(r.get(4));
        if (!usages.isEmpty() && Arrays.stream(usages.split(",")).map(String::trim)
                .noneMatch(norm(p.USAGE_DU_VEHICULE())::equals)) return false;
        String energy = switch (norm(p.ENERGIE_DU_VEHICULE())) { case "SEES" -> "E"; case "SEDI" -> "D"; default -> ""; };
        if (!equalOrBlank(r.get(5), p.ZONE_DE_CIRCULATION()) || !equalOrBlank(r.get(6), energy)) return false;
        // No conversion between tons/kg or card-count inference without an agreed source contract.
        if (!norm(r.get(11)).isEmpty() || !norm(r.get(12)).isEmpty() || !norm(r.get(16)).isEmpty()) return false;
        return inRange(p.PUISSANCE_FISCALE(), r.get(7), r.get(8))
            && inRange(p.VEHICLE_DISPLACEMENT(), r.get(9), r.get(10))
            && inRange(p.NOMBRE_DE_PLACE_DU_VEHICULE(), r.get(14), r.get(15))
            && flag(r.get(17), p.CIVIL_LIABILITY()) && flag(r.get(18), p.VEHICLE_DUAL_CONTROL());
    }
    private static boolean inRange(Integer value, JsonNode min, JsonNode max) {
        if (norm(min).isEmpty() && norm(max).isEmpty()) return true;
        if (value == null) return false;
        var number = BigDecimal.valueOf(value);
        return (norm(min).isEmpty() || number.compareTo(min.decimalValue()) >= 0)
            && (norm(max).isEmpty() || number.compareTo(max.decimalValue()) <= 0);
    }
    private static boolean flag(JsonNode expected, Boolean actual) {
        return norm(expected).isEmpty() || (actual != null && (norm(expected).equals("OUI") == actual));
    }
    private static boolean equalOrBlank(JsonNode expected, String value) {
        return norm(expected).isEmpty() || norm(expected).equals(norm(value));
    }
    private static String norm(JsonNode value) { return value == null || value.isNull() ? "" : norm(value.asText()); }
    private static String norm(String value) { return value == null ? "" : value.trim().toUpperCase(Locale.ROOT); }
}
