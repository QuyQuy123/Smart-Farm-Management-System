package com.farmshift.backendFarmShift.unit.inventory;

import com.farmshift.backendFarmShift.dto.request.SupplierRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createSupplier. Each UTCID is local to this sheet. */
@DisplayName("createSupplier")
class CreateSupplierUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"Công ty Minh An\",\"representative\":\"Phạm Đức T\",\"phone\":\"0788251925\",\"productTypeId\":1}";

    @ParameterizedTest(name = "createSupplier / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(SupplierRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID03", "Đơn vị cung cấp", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID04", "Người đại diện", VIOLATION, "representative", "{\"representative\":null}"),
                Arguments.of("UTCID05", "Số điện thoại (wrong phone)", VIOLATION, "phone", "{\"phone\":\"abcd\"}"),
                Arguments.of("UTCID06", "Số điện thoại (wrong phone)", VIOLATION, "phone", "{\"phone\":\"0121314151617\"}"),
                Arguments.of("UTCID07", "Số điện thoại", VIOLATION, "phone", "{\"phone\":null}"),
                Arguments.of("UTCID08", "Nhóm nhà cung cấp", VIOLATION, "productTypeId", "{\"productTypeId\":null}")
        );
    }
}
