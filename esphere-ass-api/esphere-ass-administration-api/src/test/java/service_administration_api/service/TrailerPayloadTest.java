package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import service_administration_api.entite.ZenAttdigAsac;
import service_administration_api.mapper.ZenAttdigAsacMapper;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.InsuranceCertificateRequest;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.ProductionPayloadRequest;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TrailerPayloadTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private ZenAttdigAsac source(String flag, String plate) {
        var row = new ZenAttdigAsac();
        row.setTypeSouscripteur("PP");
        row.setNumeroPolice("1009-1030000049");
        row.setTrailerFlag(flag);
        row.setTrailerLicencePlate(plate);
        return row;
    }

    @Test void oracleTrailerSurvivesLookupFrontendRoundTripAndAsacMapping() throws Exception {
        var lookup = ZenAttdigAsacMapper.toProductionPayloadRequest(source("O", "EX123RQ"));
        var request = new InsuranceCertificateRequest("BUREAU-TEST", "117", "cima", List.of(lookup));
        var lookupJson = mapper.readTree(mapper.writeValueAsString(request)).path("productions").get(0);
        assertTrue(lookupJson.path("vehicle_has_trailer").asBoolean());
        assertEquals("EX123RQ", lookupJson.path("trailer_licence_plate").asText());
        var posted = mapper.readValue(lookupJson.toString(), ProductionPayloadRequest.class);
        var asac = ZenAttdigAsacMapper.toProductionPayloadRequestFinal(posted);
        assertTrue(asac.vehicleHasTrailer());
        assertEquals("EX123RQ", asac.trailerLicencePlate());
        var sent = mapper.readTree(mapper.writeValueAsString(asac));
        assertTrue(sent.path("vehicle_has_trailer").asBoolean());
        assertEquals("EX123RQ", sent.path("trailer_licence_plate").asText());
    }

    @Test void vehicleWithoutTrailerDoesNotSendAStaleTrailerPlate() {
        var asac = ZenAttdigAsacMapper.toProductionPayloadRequestFinal(
                ZenAttdigAsacMapper.toProductionPayloadRequest(source("N", "OLD-PLATE")));
        assertFalse(asac.vehicleHasTrailer());
        assertNull(asac.trailerLicencePlate());
    }

    @Test void manualTrailerInputFromTheExistingFormIsAccepted() throws Exception {
        var posted = mapper.readValue("{\"vehicle_has_trailer\":true,\"trailer_licence_plate\":\"EX456RQ\"}", ProductionPayloadRequest.class);
        var asac = ZenAttdigAsacMapper.toProductionPayloadRequestFinal(posted);
        assertTrue(asac.vehicleHasTrailer());
        assertEquals("EX456RQ", asac.trailerLicencePlate());
    }

    @Test void fleetKeepsEachVehiclesOwnTrailerData() throws Exception {
        var withTrailer = ZenAttdigAsacMapper.toProductionPayloadRequest(source(" O ", "EX123RQ"));
        var withoutTrailer = ZenAttdigAsacMapper.toProductionPayloadRequest(source(null, null));
        var productions = List.of(withTrailer, withoutTrailer).stream()
                .map(ZenAttdigAsacMapper::toProductionPayloadRequestFinal).toList();
        var json = mapper.readTree(mapper.writeValueAsString(
                new InsuranceCertificateRequest("BUREAU-TEST", "117", "cima", productions))).path("productions");
        assertTrue(json.get(0).path("vehicle_has_trailer").asBoolean());
        assertEquals("EX123RQ", json.get(0).path("trailer_licence_plate").asText());
        assertFalse(json.get(1).path("vehicle_has_trailer").asBoolean());
        assertFalse(json.get(1).has("trailer_licence_plate"));
    }
    @Test void lookupExposesOwnTrailerIdentityAndKeepsItSeparateFromTractor() throws Exception {
        var row = source("O", "REMORQUE-TEST");
        row.setMarque("TRACTEUR");
        row.setModele("MODELE-TRACTEUR");
        row.setNumeroChassis("CHASSIS-TRACTEUR");
        row.setTrailerBrand("MARQUE-REMORQUE");
        row.setTrailerModel("MODELE-REMORQUE");
        row.setTrailerChassis("CHASSIS-REMORQUE");
        var lookup = ZenAttdigAsacMapper.toProductionPayloadRequest(row);
        var json = mapper.valueToTree(lookup);
        assertEquals("MARQUE-REMORQUE", json.path("trailer_brand").asText());
        assertEquals("MODELE-REMORQUE", json.path("trailer_model").asText());
        assertEquals("CHASSIS-REMORQUE", json.path("trailer_chassis").asText());
        assertEquals("CHASSIS-TRACTEUR", json.path("vehicle_chassis").asText());
        var posted = mapper.treeToValue(json, ProductionPayloadRequest.class);
        assertEquals("CHASSIS-REMORQUE", posted.trailerChassis());
        // Extra form metadata must not silently change the existing ASAC contract.
        var outbound = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequestFinal(posted));
        assertFalse(outbound.has("trailer_brand"));
        assertFalse(outbound.has("trailer_model"));
        assertFalse(outbound.has("trailer_chassis"));
    }

    @Test void lookupWithoutTrailerDoesNotCopyTractorIdentity() {
        var row = source("N", null);
        row.setMarque("TRACTEUR");
        row.setTrailerBrand("ANCIENNE-REMORQUE");
        var json = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequest(row));
        assertFalse(json.has("trailer_brand"));
        assertFalse(json.has("trailer_model"));
        assertFalse(json.has("trailer_chassis"));
    }
    @Test void trailerRegistrationDateIsIndependentAndUsesIsoJsonForTheForm() throws Exception {
        var row = source("O", "REMORQUE-TEST");
        row.setDateMiseCirculation(java.time.LocalDate.of(2006, 3, 9));
        row.setTrailerFirstRegistrationDate(java.time.LocalDate.of(2012, 7, 24));
        var json = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequest(row));
        assertEquals("2012-07-24", json.path("trailer_first_registration_date").asText());
        assertEquals("2006-03-09", json.path("vehicle_first_registration_date").asText());
        var posted = mapper.treeToValue(json, ProductionPayloadRequest.class);
        assertEquals(java.time.LocalDate.of(2012, 7, 24), posted.trailerFirstRegistrationDate());
        assertFalse(mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequestFinal(posted))
                .has("trailer_first_registration_date"));
        row.setTrailerFirstRegistrationDate(null);
        assertFalse(mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequest(row))
                .has("trailer_first_registration_date"));
        row.setTrailerFirstRegistrationDate(java.time.LocalDate.of(2012, 7, 24));
        row.setTrailerFlag("N");
        assertNull(ZenAttdigAsacMapper.toProductionPayloadRequest(row).trailerFirstRegistrationDate());
    }
    @Test void trailerWeightsReachTheFormWithoutUsingTheTractorWeight() throws Exception {
        var row = source("O", "REMORQUE-TEST");
        row.setVehiculpoids(15000);
        row.setTrailerGrossWeight(8000);
        row.setTrailerPayloadCapacity(8000);
        var json = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequest(row));
        assertEquals(8000, json.path("trailer_gross_weight").asInt());
        assertEquals(8000, json.path("trailer_payload_capacity").asInt());
        assertEquals(15000, json.path("vehicle_gross_weight").asInt());
        var posted = mapper.treeToValue(json, ProductionPayloadRequest.class);
        assertEquals(8000, posted.trailerGrossWeight());
        assertEquals(8000, posted.trailerPayloadCapacity());
        var outbound = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequestFinal(posted));
        assertFalse(outbound.has("trailer_gross_weight"));
        assertFalse(outbound.has("trailer_payload_capacity"));
    }

    @Test void trailerWeightsKeepZeroAndMissingDistinctAndDisappearWithoutTrailer() {
        var row = source("O", "REMORQUE-TEST");
        assertNull(ZenAttdigAsacMapper.toProductionPayloadRequest(row).trailerGrossWeight());
        assertNull(ZenAttdigAsacMapper.toProductionPayloadRequest(row).trailerPayloadCapacity());
        row.setTrailerGrossWeight(0);
        row.setTrailerPayloadCapacity(0);
        var json = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequest(row));
        assertTrue(json.has("trailer_gross_weight"));
        assertEquals(0, json.path("trailer_gross_weight").asInt());
        assertTrue(json.has("trailer_payload_capacity"));
        assertEquals(0, json.path("trailer_payload_capacity").asInt());
        row.setTrailerFlag("N");
        var without = mapper.valueToTree(ZenAttdigAsacMapper.toProductionPayloadRequest(row));
        assertFalse(without.has("trailer_gross_weight"));
        assertFalse(without.has("trailer_payload_capacity"));
    }
}
