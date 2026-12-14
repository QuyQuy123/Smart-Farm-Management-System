package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.ProductCategoryRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createProductCategory. Each UTCID is local to this sheet. */
@DisplayName("createProductCategory")
class CreateProductCategoryUnitTest {
    private static final String VALID_REQUEST = "{\"warehouseId\":1,\"name\":\"Cám gà thịt\",\"specification\":\"Bao (25kg)\",\"brand\":\"FAVET\",\"productType\":\"Thức ăn chăn nuôi\",\"description\":\"Cung ứng cám\"}";

    @ParameterizedTest(name = "createProductCategory / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(ProductCategoryRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Kho lưu trữ", VIOLATION, "warehouseId", "{\"warehouseId\":null}"),
                Arguments.of("UTCID03", "Tên hàng hóa", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID04", "Tên hàng hóa (255 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID08", "Mô tả", ACCEPTED, "", "{\"description\":null}"),
                Arguments.of("UTCID05", "backend permits an omitted specification", ACCEPTED, "", "{\"specification\": null}"),
                Arguments.of("UTCID06", "backend permits an omitted brand", ACCEPTED, "", "{\"brand\": null}"),
                Arguments.of("UTCID07", "backend permits an omitted productType", ACCEPTED, "", "{\"productType\": null}")
        );
    }

    @Test
    @DisplayName("createProductCategory / UTCID09 — backend description accepts 1000 characters and rejects 1001")
    void descriptionLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(ProductCategoryRequest.class, VALID_REQUEST, "description", 1000, 1001);
    }
}
