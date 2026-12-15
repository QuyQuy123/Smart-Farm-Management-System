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

/** Report 5.1, sheet createDailyLog. Each UTCID is local to this sheet. */
@DisplayName("createDailyLog")
class CreateDailyLogUnitTest {
    private static final String VALID_REQUEST = "{\"type\":\"DEATH\",\"movementDate\":\"2026-11-11\",\"quantity\":20,\"note\":\"Bệnh. Cần điều chỉnh\",\"photoUrls\":[\"/img/test-loss.png\"]}";

    @ParameterizedTest(name = "createDailyLog / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(FlockLossRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Ngày (before today), Nguyên nhân, Ghi chú, Ảnh đính kèm", ACCEPTED, "", "{\"movementDate\":\"2026-11-10\",\"note\":\"Đè/ngạt\",\"photoUrls\":null}"),
                Arguments.of("UTCID04", "Số con (zero), Nguyên nhân", VIOLATION, "quantity", "{\"quantity\":0,\"note\":\"Đè/ngạt. Cần điều chỉnh\"}"),
                Arguments.of("UTCID05", "Số con (negative)", VIOLATION, "quantity", "{\"quantity\":-1}"),
                Arguments.of("UTCID06", "Số con (char), Nguyên nhân", BINDING_ERROR, "quantity", "{\"quantity\":\"abc\",\"note\":\"Đè/ngạt. Cần điều chỉnh\"}"),
                Arguments.of("UTCID07", "Số con, Nguyên nhân", VIOLATION, "quantity", "{\"quantity\":null,\"note\":\"Nóng. Cần điều chỉnh\"}")
        );
    }
}
