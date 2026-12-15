package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.ProductTypeRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createProductType. Each UTCID is local to this sheet. */
@DisplayName("createProductType")
class CreateProductTypeUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"Thuốc vắc-xin\",\"description\":\"Thuốc trị bệnh\"}";

    @ParameterizedTest(name = "createProductType / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(ProductTypeRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Tên loại hàng", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID04", "Tên loại hàng (255 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID05", "Mô tả", ACCEPTED, "", "{\"description\":null}")
        );
    }

    @Test
    @DisplayName("createProductType / UTCID06 — backend description accepts 1000 characters and rejects 1001")
    void descriptionLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(ProductTypeRequest.class, VALID_REQUEST, "description", 1000, 1001);
    }
}
