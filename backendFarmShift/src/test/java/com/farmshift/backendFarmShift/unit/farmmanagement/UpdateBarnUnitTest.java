package com.farmshift.backendFarmShift.unit.farmmanagement;

import com.farmshift.backendFarmShift.dto.request.BarnRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet updateBarn. Each UTCID is local to this sheet. */
@DisplayName("updateBarn")
class UpdateBarnUnitTest {
    private static final String VALID_REQUEST = "{\"areaId\":1,\"name\":\"Nhà B1\",\"areaM2\":500,\"capacity\":4000,\"description\":\"Khu nuôi gà Mía thương phẩm\"}";

    @ParameterizedTest(name = "updateBarn / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(BarnRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID04", "Tên chuồng (255 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID05", "Tên chuồng", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID06", "Diện tích (too big)", VIOLATION, "areaM2", "{\"areaM2\":10000000000000}"),
                Arguments.of("UTCID07", "Diện tích (negative)", VIOLATION, "areaM2", "{\"areaM2\":-1}"),
                Arguments.of("UTCID08", "Diện tích (char)", BINDING_ERROR, "areaM2", "{\"areaM2\":\"abc\"}"),
                Arguments.of("UTCID09", "Diện tích (decimal)", ACCEPTED, "", "{\"areaM2\":0.01}"),
                Arguments.of("UTCID11", "Sức chứa tối đa (zero)", VIOLATION, "capacity", "{\"capacity\":0}"),
                Arguments.of("UTCID12", "Sức chứa tối đa (negative)", VIOLATION, "capacity", "{\"capacity\":-1}"),
                Arguments.of("UTCID13", "Sức chứa tối đa (too big)", BINDING_ERROR, "capacity", "{\"capacity\":10000000000000}"),
                Arguments.of("UTCID15", "Sức chứa tối đa (char)", BINDING_ERROR, "capacity", "{\"capacity\":\"abc\"}"),
                Arguments.of("UTCID16", "Sức chứa tối đa", VIOLATION, "capacity", "{\"capacity\":null}"),
                Arguments.of("UTCID22", "Ghi chú", ACCEPTED, "", "{\"description\":null}"),
                Arguments.of("UTCID23", "Ghi chú (1001 characters)", VIOLATION, "description", "{\"description\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID10", "backend permits an omitted area measurement", ACCEPTED, "", "{\"areaM2\": null}")
        );
    }
}
