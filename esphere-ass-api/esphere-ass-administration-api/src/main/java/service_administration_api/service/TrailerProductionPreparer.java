package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.*;
import service_administration_api.exception.TrailerRcException;
import service_administration_api.mapper.ZenAttdigAsacMapper;

/**
 * Expands only vehicle_has_trailer=true. Preparation is pure: no stock,
 * persistence or ASAC call. Finance follows the colleague JSON supplied by the
 * user: net=RC, fees on each line, DTA on tractor only,
 * VAT=19.25%*(RC+accessories+central file), shared group total.
 */
public final class TrailerProductionPreparer {

    private static final BigDecimal VAT_RATE = new BigDecimal("0.1925");
    private final ObjectMapper mapper;

    public TrailerProductionPreparer(ObjectMapper mapper) {
        this.mapper = mapper == null ? new ObjectMapper().findAndRegisterModules() : mapper;
    }

    public InsuranceCertificateRequest prepare(InsuranceCertificateRequest request) {
        var lines = new ArrayList<ProductionPayloadRequest>();
        for (var source : request.productions()) {
            if (!Boolean.TRUE.equals(source.vehicleHasTrailer())) {
                // Existing mapping and finance are unchanged for every vehicle without a trailer.
                lines.add(ZenAttdigAsacMapper.toProductionPayloadRequestFinal(source));
                continue;
            }
            var rc = new TrailerRcCalculator().validate(source);
            validateDetails(source);
            ObjectNode tractor = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequestFinal(source));
            // The combined case already contains ASAC codes; keep its GV12 / TV11 codes.
            tractor.put("vehicle_genre", source.GENRE_DU_VEHICULE());
            tractor.put("vehicle_type", source.TYPE_DU_VEHICULE());
            tractor.put("vehicle_has_trailer", false);
            var fields = new ArrayList<String>();
            tractor.fieldNames().forEachRemaining(fields::add);
            fields.stream().filter(name -> name.startsWith("trailer_")).forEach(tractor::remove);
            ObjectNode trailer = tractor.deepCopy();
            trailer.put("licence_plate", source.trailerLicencePlate());
            trailer.put("vehicle_chassis", source.trailerChassis());
            trailer.put("vehicle_brand", source.trailerBrand());
            trailer.put("vehicle_model", source.trailerModel());
            trailer.put("vehicle_first_registration_date", source.trailerFirstRegistrationDate().toString());
            trailer.put("vehicle_category", fallback(source.trailerCategory(), source.CATEGORIE_DU_VEHICULE()));
            String genre = source.trailerGenre();
            trailer.put("vehicle_genre", (genre == null || genre.isBlank()) ? "GV08" : genre);
            //trailer.put("vehicle_genre", source.trailerGenre());
            trailer.put("vehicle_type", fallback(source.trailerType(), source.TYPE_DU_VEHICULE()));
            trailer.put("vehicle_gross_weight", source.trailerGrossWeight());
            trailer.put("payload_capacity", source.trailerPayloadCapacity());
            int tractorVat = vat(rc.rc_without_trailer(), source);
            int trailerVat = vat(rc.rc_trailer(), source);
            int total = Math.toIntExact((long) rc.rc_total() + source.dta() + tractorVat + trailerVat
                    + 2L * (source.accessoires() + (long) source.fichier_central() + source.carte_rose()));
            setFinance(tractor, rc.rc_without_trailer(), source.dta(), tractorVat, source.code_exoneration(), total);
            setFinance(trailer, rc.rc_trailer(), 0, trailerVat, "EXO-01", total);
            lines.add(read(tractor));
            lines.add(read(trailer));
        }
        System.out.println("lignes: " + List.copyOf(lines));
        return new InsuranceCertificateRequest(request.office_code(), "117", "cima", List.copyOf(lines));
    }

    public void validateDetails(ProductionPayloadRequest p) {
        var missing = new ArrayList<String>();
        required(missing, "trailer_licence_plate", p.trailerLicencePlate());
        required(missing, "trailer_chassis", p.trailerChassis());
        required(missing, "trailer_brand", p.trailerBrand());
        required(missing, "trailer_model", p.trailerModel());
        if (p.trailerFirstRegistrationDate() == null) {
            missing.add("trailer_first_registration_date");
        }
        if (!Set.of("GV08", "GV10").contains(Objects.toString(p.trailerGenre(), ""))) {
            missing.add("trailer_genre");
        }
        required(missing, "trailer_category", fallback(p.trailerCategory(), p.CATEGORIE_DU_VEHICULE()));
        required(missing, "trailer_type", fallback(p.trailerType(), p.TYPE_DU_VEHICULE()));
        if (p.trailerGrossWeight() == null || p.trailerGrossWeight() < 0) {
            missing.add("trailer_gross_weight");
        }
        if (p.trailerPayloadCapacity() == null || p.trailerPayloadCapacity() < 0) {
            missing.add("trailer_payload_capacity");
        }
        required(missing, "vehicle_genre", p.GENRE_DU_VEHICULE());
        required(missing, "vehicle_type", p.TYPE_DU_VEHICULE());
        if (!missing.isEmpty()) {
            throw new TrailerRcException("DETAILS_REQUIRED", Map.of("fields", String.join(", ", missing)));
        }
        if (same(p.trailerChassis(), p.NUMERO_DE_CHASSIS_DU_VEHICULE())
                || same(p.trailerLicencePlate(), p.IMMATRICULATION_DU_VEHICULE())) {
            throw new TrailerRcException("DISTINCT_VEHICLES");
        }
        if (!"EXO-00".equals(p.code_exoneration())) {
            throw new TrailerRcException("FINANCE_UNSUPPORTED");
        }
        for (Integer amount : new Integer[]{p.dta(), p.carte_rose(), p.fichier_central(), p.accessoires()}) {
            if (amount == null || amount < 0) {
                throw new TrailerRcException("FINANCE_REQUIRED");
            }
        }
    }

    private static int vat(int rc, ProductionPayloadRequest p) {
        return BigDecimal.valueOf((long) rc + p.accessoires() + p.fichier_central())
                .multiply(VAT_RATE).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    private static void setFinance(ObjectNode line, int rc, int dta, int vat, String exemption, int total) {
        line.put("rc", rc);
        line.put("prime_nette", rc);
        line.put("dta", dta);
        line.put("tva", vat);
        line.put("code_exoneration", exemption);
        line.put("prime_total", total);
    }

    private ProductionPayloadRequest read(ObjectNode json) {
        try {
            return mapper.treeToValue(json, ProductionPayloadRequest.class);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Cannot prepare trailer production", e);
        }
    }

    private static String fallback(String value, String base) {
        return value == null || value.isBlank() ? base : value;
    }

    private static void required(List<String> fields, String name, String value) {
        if (value == null || value.isBlank()) {
            fields.add(name);
        }
    }

    private static boolean same(String a, String b) {
        return a != null && b != null && a.replaceAll("\\s", "").equalsIgnoreCase(b.replaceAll("\\s", ""));
    }
}
