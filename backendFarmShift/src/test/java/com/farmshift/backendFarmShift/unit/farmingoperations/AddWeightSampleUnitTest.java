package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.WeightSampleRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet addWeightSample. Each UTCID is local to this sheet. */
@DisplayName("addWeightSample")
class AddWeightSampleUnitTest {
    private static final String VALID_REQUEST = "{\"sampleDate\":\"2026-11-26\",\"avgWeightKg\":1.25,\"sampleSize\":null,\"note\":null}";

    @ParameterizedTest(name = "addWeightSample / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(WeightSampleRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Số con cân mẫu (test value)", ACCEPTED, "", "{\"sampleSize\":10}"),
                Arguments.of("UTCID03", "Trọng lượng TB (kg/con) (zero)", VIOLATION, "avgWeightKg", "{\"avgWeightKg\":0}"),
                Arguments.of("UTCID04", "Trọng lượng TB (kg/con) (blank)", VIOLATION, "avgWeightKg", "{\"avgWeightKg\":null}")
        );
    }
}
