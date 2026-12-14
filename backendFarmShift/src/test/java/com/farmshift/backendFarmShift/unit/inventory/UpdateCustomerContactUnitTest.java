package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.CustomerContactRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet updateCustomerContact. Each UTCID is local to this sheet. */
@DisplayName("updateCustomerContact")
class UpdateCustomerContactUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"Phạm Đức T\",\"phone\":\"0788251925\"}";

    @ParameterizedTest(name = "updateCustomerContact / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(CustomerContactRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Tên khách hàng (with spaces)", ACCEPTED, "", "{\"name\":\"Nguyen Van A\"}"),
                Arguments.of("UTCID03", "Tên khách hàng", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID06", "Số điện thoại (wrong phone)", VIOLATION, "phone", "{\"phone\":\"0121314151617\"}"),
                Arguments.of("UTCID07", "Số điện thoại (wrong phone)", VIOLATION, "phone", "{\"phone\":\"abcd\"}"),
                Arguments.of("UTCID08", "Số điện thoại", VIOLATION, "phone", "{\"phone\":null}")
        );
    }

    @Test
    @DisplayName("updateCustomerContact / UTCID04 — backend name accepts 200 characters and rejects 255")
    void nameLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(CustomerContactRequest.class, VALID_REQUEST, "name", 200, 255);
    }
}
