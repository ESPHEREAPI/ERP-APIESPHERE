package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.jpa.repository.Query;
import service_administration_api.entite.ZenAttdigAsac;
import service_administration_api.mapper.ZenAttdigAsacMapper;
import service_administration_api.repository.ZenAttdigAsacRepository;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class VehicleFlagsTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private ZenAttdigAsac source(Boolean rc, Boolean dual, Boolean utility, Boolean engine) {
        var row = new ZenAttdigAsac();
        row.setTypeSouscripteur("PP");
        row.setCivil_liability(rc);
        row.setVehicle_dual_control(dual);
        row.setVehicle_is_utility(utility);
        row.setVehicle_engine_type(engine);
        return row;
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void allFourFlagsAreExplicitBooleansOnLookupAndAsacRequest(boolean flag) throws Exception {
        var lookup = ZenAttdigAsacMapper.toProductionPayloadRequest(source(flag, flag, flag, flag));
        var asac = ZenAttdigAsacMapper.toProductionPayloadRequestFinal(lookup);
        for (var payload : List.of(lookup, asac)) {
            var json = mapper.readTree(mapper.writeValueAsString(payload));
            for (String field : List.of("civil_liability", "vehicle_dual_control", "vehicle_is_utility", "vehicle_engine_type")) {
                assertTrue(json.path(field).isBoolean(), field);
                assertEquals(flag, json.path(field).booleanValue(), field);
            }
        }
    }

    @Test void missingFlagsUseTheExistingUncheckedDefault() throws Exception {
        var lookup = ZenAttdigAsacMapper.toProductionPayloadRequest(source(null, null, null, null));
        var json = mapper.readTree(mapper.writeValueAsString(lookup));
        for (String field : List.of("civil_liability", "vehicle_dual_control", "vehicle_is_utility", "vehicle_engine_type")) {
            assertTrue(json.path(field).isBoolean(), field);
            assertFalse(json.path(field).booleanValue(), field);
        }
    }

    @Test void mixedFleetFlagsDoNotLeakAcrossVehicles() {
        var a = ZenAttdigAsacMapper.toProductionPayloadRequestFinal(
                ZenAttdigAsacMapper.toProductionPayloadRequest(source(true, false, true, false)));
        var b = ZenAttdigAsacMapper.toProductionPayloadRequestFinal(
                ZenAttdigAsacMapper.toProductionPayloadRequest(source(false, true, false, true)));
        assertTrue(a.CIVIL_LIABILITY()); assertFalse(b.CIVIL_LIABILITY());
        assertFalse(a.VEHICLE_DUAL_CONTROL()); assertTrue(b.VEHICLE_DUAL_CONTROL());
        assertTrue(a.VEHICLE_IS_UTILITY()); assertFalse(b.VEHICLE_IS_UTILITY());
        assertFalse(a.VEHICLE_ENGINE_TYPE()); assertTrue(b.VEHICLE_ENGINE_TYPE());
    }

    @Test void bothNativeQueriesExposeNumericFlagsInsteadOfLegacyText() throws Exception {
        for (var method : ZenAttdigAsacRepository.class.getMethods()) {
            if (!method.getName().equals("findByNumeroPoliceNative") && !method.getName().equals("findByPoliceDecompose")) continue;
            String sql = method.getAnnotation(Query.class).value().replaceAll("\\s+", " ");
            assertTrue(sql.contains("CASE WHEN NVL(valenume, 0) > 0 THEN 1 ELSE 0 END"));
            assertTrue(sql.contains("DECODE(valebool, 'O', 1, 0)"));
            assertTrue(sql.contains("DECODE (valecode, 4, 1, 5, 1, 2, 1, 0)"));
            assertTrue(sql.contains("DECODE (valecode, 2, 0, 1)"));
        }
    }
}
