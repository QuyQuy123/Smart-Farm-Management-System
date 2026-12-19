package com.farmshift.backendFarmShift.unit.inventory;

import com.farmshift.backendFarmShift.dto.request.InternalStockVoucherRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createInternalStockVoucher. Each UTCID is local to this sheet. */
@DisplayName("createInternalStockVoucher")
class CreateInternalStockVoucherUnitTest {
    private static final String VALID_REQUEST = "{\"movementType\":\"EXPORT\",\"items\":[{\"inventoryItemId\":1,\"unitId\":1,\"quantity\":1,\"note\":null}],\"categoryId\":1,\"sourceWarehouseId\":1,\"movementDate\":\"2026-11-27\",\"note\":null}";

    @ParameterizedTest(name = "createInternalStockVoucher / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(InternalStockVoucherRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID03", "Lý do xuất kho (default), Chọn kho, Ngày thực hiện (before), Số lượng", VIOLATION, "items[0].quantity", "{\"items\":[{\"inventoryItemId\":1,\"unitId\":1,\"quantity\":-1,\"note\":null}],\"sourceWarehouseId\":2,\"movementDate\":\"2026-01-01\"}"),
                Arguments.of("UTCID04", "Chọn kho, Ngày thực hiện (after), Số lượng", VIOLATION, "items[0].quantity", "{\"items\":[{\"inventoryItemId\":1,\"unitId\":1,\"quantity\":null,\"note\":null}],\"sourceWarehouseId\":2,\"movementDate\":\"2026-11-30\"}")
        );
    }
}
