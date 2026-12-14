package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.UpdateProfileRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet updateProfile. Each UTCID is local to this sheet. */
@DisplayName("updateProfile")
class UpdateProfileUnitTest {
    private static final String VALID_REQUEST = "{\"fullName\":\"Nguyễn Văn B\",\"email\":\"binhmien@smartfarm.com\",\"phone\":\"0965122005\",\"citizenId\":\"001204000003\",\"dateOfBirth\":\"2001-12-05\",\"address\":\"Vĩnh Phúc\"}";

    @ParameterizedTest(name = "updateProfile / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(UpdateProfileRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Họ và tên (with spaces)", ACCEPTED, "", "{\"fullName\":\"Nguyen Van B\"}"),
                Arguments.of("UTCID03", "Họ và tên", VIOLATION, "fullName", "{\"fullName\":null}"),
                Arguments.of("UTCID05", "Email (wrong email)", VIOLATION, "email", "{\"email\":\"binhmien\"}"),
                Arguments.of("UTCID10", "Số điện thoại (wrong phone)", VIOLATION, "phone", "{\"phone\":\"abcd\"}"),
                Arguments.of("UTCID11", "Số điện thoại", ACCEPTED, "", "{\"phone\":null}"),
                Arguments.of("UTCID12", "Số CMND/CCCD (short)", VIOLATION, "citizenId", "{\"citizenId\":\"0012040\"}"),
                Arguments.of("UTCID13", "Email (with space)", VIOLATION, "email", "{\"email\":\"mienbinh@smartfarm.    com\"}"),
                Arguments.of("UTCID15", "Ngày sinh", VIOLATION, "dateOfBirth", "{\"dateOfBirth\":\"2030-12-05\"}"),
                Arguments.of("UTCID16", "Số CMND/CCCD", ACCEPTED, "", "{\"citizenId\":null}"),
                Arguments.of("UTCID18", "Số CMND/CCCD (char)", VIOLATION, "citizenId", "{\"citizenId\":\"abc\"}"),
                Arguments.of("UTCID19", "Địa chỉ hiện tại", ACCEPTED, "", "{\"address\":null}"),
                Arguments.of("UTCID04", "backend accepts a 101-character full name", ACCEPTED, "", "{\"fullName\": \"NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN\"}"),
                Arguments.of("UTCID06", "backend accepts a valid 52-character email address", ACCEPTED, "", "{\"email\": \"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa@example.com\"}"),
                Arguments.of("UTCID08", "backend permits omission of email when updating other profile fields", ACCEPTED, "", "{\"email\": null}"),
                Arguments.of("UTCID14", "backend validates date of birth as a past date", ACCEPTED, "", "{\"dateOfBirth\": \"2020-12-05\"}"),
                Arguments.of("UTCID17", "backend rejects a raw 16-digit citizen ID", VIOLATION, "citizenId", "{\"citizenId\": \"0012001204000003\"}")
        );
    }
}
