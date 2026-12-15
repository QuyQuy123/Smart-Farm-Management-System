package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.FlockTransferRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet transferFlock. Each UTCID is local to this sheet. */
@DisplayName("transferFlock")
class TransferFlockUnitTest {
    private static final String VALID_REQUEST = "{\"targetBarnId\":2,\"quantity\":1,\"transferDate\":\"2026-11-20\",\"name\":\"GÀ TA LẠC THỦY C2\",\"avgWeight\":null,\"note\":null}";

    @ParameterizedTest(name = "transferFlock / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(FlockTransferRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Số con chuyển (half of 2773), Ngày chuyển (today), Tên đàn mới (blank), Trọng lượng TB (kg/con) (valid)", ACCEPTED, "", "{\"quantity\":1386,\"transferDate\":\"2026-11-26\",\"name\":null,\"avgWeight\":1.25}"),
                Arguments.of("UTCID03", "Số con chuyển (entire flock), Ngày chuyển (today)", ACCEPTED, "", "{\"quantity\":2773,\"transferDate\":\"2026-11-26\"}"),
                Arguments.of("UTCID04", "Số con chuyển (blank), Ngày chuyển (today)", VIOLATION, "quantity", "{\"quantity\":null,\"transferDate\":\"2026-11-26\"}"),
                Arguments.of("UTCID05", "Số con chuyển (zero), Ngày chuyển (today)", VIOLATION, "quantity", "{\"quantity\":0,\"transferDate\":\"2026-11-26\"}"),
                Arguments.of("UTCID10", "Chuồng trống nhận đàn (no available barn), Ngày chuyển (today)", VIOLATION, "targetBarnId", "{\"targetBarnId\":null,\"transferDate\":\"2026-11-26\"}"),
                Arguments.of("UTCID11", "Ngày chuyển (today), Trọng lượng TB (kg/con) (zero)", VIOLATION, "avgWeight", "{\"transferDate\":\"2026-11-26\",\"avgWeight\":0}"),
                Arguments.of("UTCID12", "Ngày chuyển (today), Trọng lượng TB (kg/con) (above maximum)", VIOLATION, "avgWeight", "{\"transferDate\":\"2026-11-26\",\"avgWeight\":500.001}"),
                Arguments.of("UTCID13", "Ngày chuyển (today), Tên đàn mới (151 characters)", VIOLATION, "name", "{\"transferDate\":\"2026-11-26\",\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID14", "Ngày chuyển (today), Ghi chú (1001 characters)", VIOLATION, "note", "{\"transferDate\":\"2026-11-26\",\"note\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}")
        );
    }
}
