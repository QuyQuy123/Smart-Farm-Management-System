package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.EmployeeUpdateRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet updateEmployee. Each UTCID is local to this sheet. */
@DisplayName("updateEmployee")
class UpdateEmployeeUnitTest {
    private static final String VALID_REQUEST = "{\"fullName\":\"Nguyễn Văn B\",\"email\":\"binhmien@smartfarm.com\",\"phone\":\"0965122005\",\"roleName\":\"ROLE_FARM_WORKER\",\"isActive\":true}";

    @ParameterizedTest(name = "updateEmployee / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(EmployeeUpdateRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID03", "Họ và tên", VIOLATION, "fullName", "{\"fullName\":null}"),
                Arguments.of("UTCID05", "Email (wrong email)", VIOLATION, "email", "{\"email\":\"binhmien\"}"),
                Arguments.of("UTCID06", "Email (with space)", VIOLATION, "email", "{\"email\":\"mienbinh@smartfarm.    com\"}"),
                Arguments.of("UTCID09", "Email", VIOLATION, "email", "{\"email\":null}"),
                Arguments.of("UTCID11", "Số điện thoại (wrong phone)", VIOLATION, "phone", "{\"phone\":\"abcd\"}"),
                Arguments.of("UTCID12", "Số điện thoại", ACCEPTED, "", "{\"phone\":null}"),
                Arguments.of("UTCID13", "Vai trò, Trạng thái hoạt động", ACCEPTED, "", "{\"roleName\":\"ROLE_ACCOUNTANT\",\"isActive\":false}"),
                Arguments.of("UTCID02", "backend permits surrounding whitespace in a nonblank name", ACCEPTED, "", "{\"fullName\": \" Nguyen Van B \"}"),
                Arguments.of("UTCID04", "backend accepts an employee name at the 255-character limit", ACCEPTED, "", "{\"fullName\": \"NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN\"}"),
                Arguments.of("UTCID07", "backend accepts a valid address at the 255-character limit", ACCEPTED, "", "{\"email\": \"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa@aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc.com\"}")
        );
    }
}
