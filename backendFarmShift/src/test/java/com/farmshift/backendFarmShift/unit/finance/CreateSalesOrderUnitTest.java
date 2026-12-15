package com.farmshift.backendFarmShift.unit.finance;

import com.farmshift.backendFarmShift.dto.request.SalesOrderRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createSalesOrder. Each UTCID is local to this sheet. */
@DisplayName("createSalesOrder")
class CreateSalesOrderUnitTest {
    private static final String VALID_REQUEST = "{\"id\":\"BH00001\",\"customer\":\"Nguyễn Văn A\",\"date\":\"2026-11-26\",\"phone\":\"0912345678\",\"address\":\"Hà Nội\",\"flock\":\"Khu A - Chuồng A - L000002\",\"quantity\":10,\"totalWeight\":20,\"unitPrice\":50000,\"taxCode\":null,\"status\":\"Đã thanh toán\",\"paymentMethod\":\"Tiền mặt\",\"paidAmount\":null,\"note\":null}";

    @ParameterizedTest(name = "createSalesOrder / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(SalesOrderRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Người mua (blank)", VIOLATION, "customer", "{\"customer\":null}"),
                Arguments.of("UTCID03", "Số điện thoại (too short)", VIOLATION, "phone", "{\"phone\":\"0912\"}"),
                Arguments.of("UTCID04", "Số điện thoại (letters removed)", VIOLATION, "phone", "{\"phone\":\"\"}"),
                Arguments.of("UTCID05", "Địa chỉ (blank)", VIOLATION, "address", "{\"address\":null}"),
                Arguments.of("UTCID06", "Khu nuôi - chuồng - lứa", VIOLATION, "flock", "{\"flock\":null}"),
                Arguments.of("UTCID07", "Số con xuất (zero)", VIOLATION, "quantity", "{\"quantity\":0}"),
                Arguments.of("UTCID09", "Tổng khối lượng (kg) (zero)", VIOLATION, "totalWeight", "{\"totalWeight\":0}"),
                Arguments.of("UTCID10", "Đơn giá (đ/kg) (zero)", VIOLATION, "unitPrice", "{\"unitPrice\":0}"),
                Arguments.of("UTCID11", "Hình thức thanh toán", ACCEPTED, "", "{\"paymentMethod\":\"Chuyển khoản\"}")
        );
    }
}
