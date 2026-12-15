package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.FlockLossRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet recordFlockLoss. Each UTCID is local to this sheet. */
@DisplayName("recordFlockLoss")
class RecordFlockLossUnitTest {
    private static final String VALID_REQUEST = "{\"type\":\"DEATH\",\"movementDate\":\"2026-11-26\",\"quantity\":1,\"weightKg\":null,\"note\":null}";

    @ParameterizedTest(name = "recordFlockLoss / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(FlockLossRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Loại ghi nhận (test value)", ACCEPTED, "", "{\"type\":\"CULL\"}"),
                Arguments.of("UTCID03", "Số con (blank)", VIOLATION, "quantity", "{\"quantity\":null}"),
                Arguments.of("UTCID04", "Số con (zero)", VIOLATION, "quantity", "{\"quantity\":0}")
        );
    }
}
