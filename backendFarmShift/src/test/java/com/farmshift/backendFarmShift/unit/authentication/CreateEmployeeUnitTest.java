package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.EmployeeCreateRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createEmployee. Each UTCID is local to this sheet. */
class CreateEmployeeUnitTest {
    private static final String VALID_REQUEST = "{\"fullName\":\"Nguyễn Văn A\",\"email\":\"mienbinh@smartfarm.com\",\"phone\":\"0965122004\",\"roleName\":\"ROLE_FARM_WORKER\",\"password\":\"Test123@\"}";

    @ParameterizedTest(name = "createEmployee / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(EmployeeCreateRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID03", "Họ và tên", VIOLATION, "fullName", "{\"fullName\":null}"),
                Arguments.of("UTCID04", "Họ và tên (256 characters)", VIOLATION, "fullName", "{\"fullName\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID05", "Email (wrong email)", VIOLATION, "email", "{\"email\":\"mienbinh\"}"),
                Arguments.of("UTCID06", "Email (with space)", VIOLATION, "email", "{\"email\":\"mienbinh@smartfarm.    com\"}"),
                Arguments.of("UTCID07", "Email (256 characters)", VIOLATION, "email", "{\"email\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa@gmail.com\"}"),
                Arguments.of("UTCID09", "Email", VIOLATION, "email", "{\"email\":null}"),
                Arguments.of("UTCID11", "Số điện thoại (wrong phone)", VIOLATION, "phone", "{\"phone\":\"abcd\"}"),
                Arguments.of("UTCID12", "Số điện thoại", ACCEPTED, "", "{\"phone\":null}"),
                Arguments.of("UTCID13", "Mật khẩu khởi tạo", ACCEPTED, "", "{\"password\":null}"),
                Arguments.of("UTCID14", "Mật khẩu khởi tạo (wrong password)", VIOLATION, "password", "{\"password\":\"12345\"}"),
                Arguments.of("UTCID15", "Mật khẩu khởi tạo (with space)", VIOLATION, "password", "{\"password\":\" Test123@ \"}"),
                Arguments.of("UTCID16", "Mật khẩu khởi tạo (256 characters)", VIOLATION, "password", "{\"password\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID17", "Họ và tên, Email, Số điện thoại, Vai trò", ACCEPTED, "", "{\"fullName\":\"Phạm Đức T\",\"email\":\"phamduct@gmail.com\",\"phone\":\"0320178265\",\"roleName\":\"ROLE_ACCOUNTANT\"}")
        );
    }
}
