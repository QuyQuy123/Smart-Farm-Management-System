package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.FlockHarvestRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet harvestFlock. Each UTCID is local to this sheet. */
@DisplayName("harvestFlock")
class HarvestFlockUnitTest {
    private static final String VALID_REQUEST = "{\"movementDate\":\"2026-11-26\",\"quantity\":100,\"weightKg\":200,\"unitPrice\":60000,\"note\":null}";

    @ParameterizedTest(name = "harvestFlock / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(FlockHarvestRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Đơn giá bán (đ/kg) (zero)", ACCEPTED, "", "{\"unitPrice\":0}"),
                Arguments.of("UTCID05", "Tổng khối lượng (kg) (test value)", VIOLATION, "weightKg", "{\"weightKg\":0}"),
                Arguments.of("UTCID06", "Đơn giá bán (đ/kg) (blank)", VIOLATION, "unitPrice", "{\"unitPrice\":null}")
        );
    }
}
