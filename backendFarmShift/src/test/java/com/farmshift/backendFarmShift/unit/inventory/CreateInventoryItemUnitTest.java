package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.InventoryItemRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createInventoryItem. Each UTCID is local to this sheet. */
@DisplayName("createInventoryItem")
class CreateInventoryItemUnitTest {
    private static final String VALID_REQUEST = "{\"warehouseId\":1,\"name\":\"Cám gà úm\",\"unitId\":1,\"price\":450000,\"brandId\":null}";

    @ParameterizedTest(name = "createInventoryItem / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(InventoryItemRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID03", "Tên hàng hóa", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID05", "Đơn vị", VIOLATION, "unitId", "{\"unitId\":null}"),
                Arguments.of("UTCID06", "Gía tiền (zaro), Nhãn hiệu", ACCEPTED, "", "{\"price\":0,\"brandId\":1}"),
                Arguments.of("UTCID07", "Gía tiền (negative)", VIOLATION, "price", "{\"price\":-1}"),
                Arguments.of("UTCID08", "Gía tiền (char)", BINDING_ERROR, "price", "{\"price\":\"abc\"}"),
                Arguments.of("UTCID09", "Gía tiền", VIOLATION, "price", "{\"price\":null}")
        );
    }

    @Test
    @DisplayName("createInventoryItem / UTCID04 — backend name accepts 150 characters and rejects 255")
    void nameLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(InventoryItemRequest.class, VALID_REQUEST, "name", 150, 255);
    }
}
