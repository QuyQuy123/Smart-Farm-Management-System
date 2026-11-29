package com.farmshift.backendFarmShift.unit.farmmanagement;

import com.farmshift.backendFarmShift.dto.request.UpdateFarmRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet updateCurrentFarm. Each UTCID is local to this sheet. */
class UpdateCurrentFarmUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"an binh farm\",\"owner\":\"nguyen van an\",\"phone\":\"0901234567\",\"scale\":\"35000\",\"address\":\"Vĩnh Phúc\",\"type\":\"gà thịt\"}";

    @ParameterizedTest(name = "updateCurrentFarm / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(UpdateFarmRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Tên cơ sở (blank farm name)", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID03", "Người đại diện (blank)", VIOLATION, "owner", "{\"owner\":null}"),
                Arguments.of("UTCID04", "Số điện thoại (blank phone number)", VIOLATION, "phone", "{\"phone\":null}"),
                Arguments.of("UTCID05", "Số điện thoại (out of range)", VIOLATION, "phone", "{\"phone\":\"12345678\"}"),
                Arguments.of("UTCID06", "Số điện thoại (letters)", VIOLATION, "phone", "{\"phone\":\"abcd\"}")
        );
    }
}
