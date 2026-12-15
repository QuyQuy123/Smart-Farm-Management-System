package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.WarehouseCategoryRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createWarehouseCategory. Each UTCID is local to this sheet. */
@DisplayName("createWarehouseCategory")
class CreateWarehouseCategoryUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"Kho cám\",\"description\":\"Cám cho các chuồng Khu đông tảo\"}";

    @ParameterizedTest(name = "createWarehouseCategory / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(WarehouseCategoryRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Tên danh mục", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID04", "Tên danh mục (255 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID05", "Mô tả", ACCEPTED, "", "{\"description\":null}")
        );
    }

    @Test
    @DisplayName("createWarehouseCategory / UTCID06 — backend description accepts 1000 characters and rejects 1001")
    void descriptionLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(WarehouseCategoryRequest.class, VALID_REQUEST, "description", 1000, 1001);
    }
}
