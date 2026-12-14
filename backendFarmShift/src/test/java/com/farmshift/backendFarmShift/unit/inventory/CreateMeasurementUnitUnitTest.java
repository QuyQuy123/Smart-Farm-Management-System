package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.MeasurementUnitRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createMeasurementUnit. Each UTCID is local to this sheet. */
@DisplayName("createMeasurementUnit")
class CreateMeasurementUnitUnitTest {
    private static final String VALID_REQUEST = "{\"code\":\"Kg\",\"name\":\"Kilogram\",\"contentQuantity\":1,\"contentUnit\":\"KG\",\"description\":\"Kilogram tiêu chuẩn\"}";

    @ParameterizedTest(name = "createMeasurementUnit / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(MeasurementUnitRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Mã đơn vị", VIOLATION, "code", "{\"code\":null}"),
                Arguments.of("UTCID03", "Mã đơn vị (255 characters)", VIOLATION, "code", "{\"code\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID04", "Tên đơn vị", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID05", "Tên đơn vị (255 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID06", "Quy cách (decimal)", ACCEPTED, "", "{\"contentQuantity\":0.1}"),
                Arguments.of("UTCID07", "Quy cách (zero)", VIOLATION, "contentQuantity", "{\"contentQuantity\":0}"),
                Arguments.of("UTCID08", "Quy cách (too big)", VIOLATION, "contentQuantity", "{\"contentQuantity\":100000000000000}"),
                Arguments.of("UTCID09", "Quy cách (char)", BINDING_ERROR, "contentQuantity", "{\"contentQuantity\":\"abc\"}"),
                Arguments.of("UTCID11", "Đơn vị", ACCEPTED, "", "{\"contentUnit\":\"G\"}"),
                Arguments.of("UTCID13", "Mô tả", ACCEPTED, "", "{\"description\":null}")
        );
    }

    @Test
    @DisplayName("createMeasurementUnit / UTCID14 — backend description accepts 1000 characters and rejects 1001")
    void descriptionLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(MeasurementUnitRequest.class, VALID_REQUEST, "description", 1000, 1001);
    }
}
