package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.BrandRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createBrand. Each UTCID is local to this sheet. */
@DisplayName("createBrand")
class CreateBrandUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"FAVET\",\"productType\":\"Thức ăn chăn nuôi\",\"note\":\"Cung ứng cám Higro\"}";

    @ParameterizedTest(name = "createBrand / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(BrandRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Tên nhãn hiệu", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID03", "Tên nhãn hiệu (255 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID05", "Ghi chú", ACCEPTED, "", "{\"note\":null}"),
                Arguments.of("UTCID04", "backend permits an omitted product type", ACCEPTED, "", "{\"productType\": null}")
        );
    }

    @Test
    @DisplayName("createBrand / UTCID06 — backend note accepts 1000 characters and rejects 1001")
    void noteLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(BrandRequest.class, VALID_REQUEST, "note", 1000, 1001);
    }
}
