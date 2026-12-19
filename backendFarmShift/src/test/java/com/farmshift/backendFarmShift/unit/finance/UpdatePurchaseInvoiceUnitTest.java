package com.farmshift.backendFarmShift.unit.finance;

import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceEditRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet updatePurchaseInvoice. Each UTCID is local to this sheet. */
@DisplayName("updatePurchaseInvoice")
class UpdatePurchaseInvoiceUnitTest {
    private static final String VALID_REQUEST = "{\"date\":\"2026-11-26\",\"items\":[{\"name\":\"cám gà\",\"qty\":2,\"unit\":\"Kg\",\"price\":1000}],\"supplierId\":1,\"referenceCode\":null,\"note\":null,\"tagIds\":null,\"discountAmount\":0,\"otherCost\":0}";

    @ParameterizedTest(name = "updatePurchaseInvoice / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(PurchaseInvoiceEditRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Nhà cung cấp (blank)", VIOLATION, "supplierId", "{\"supplierId\":null}"),
                Arguments.of("UTCID03", "Tên hàng hóa (blank)", VIOLATION, "items[0].name", "{\"items\":[{\"name\":null,\"qty\":2,\"unit\":\"Kg\",\"price\":1000}]}"),
                Arguments.of("UTCID04", "Số lượng", VIOLATION, "items[0].qty", "{\"items\":[{\"name\":\"cám gà\",\"qty\":0,\"unit\":\"Kg\",\"price\":1000}]}"),
                Arguments.of("UTCID05", "Đơn vị (blank)", VIOLATION, "items[0].unit", "{\"items\":[{\"name\":\"cám gà\",\"qty\":2,\"unit\":null,\"price\":1000}]}"),
                Arguments.of("UTCID06", "Đơn giá (VNĐ)", VIOLATION, "items[0].price", "{\"items\":[{\"name\":\"cám gà\",\"qty\":2,\"unit\":\"Kg\",\"price\":0}]}"),
                Arguments.of("UTCID10", "Nhà cung cấp (blank), Tên hàng hóa (blank), Số lượng, Đơn vị (blank), Đơn giá (VNĐ) (blank), Trạng thái thanh toán, Trạng thái kho hàng", VIOLATION, "items[0].name", "{\"items\":[{\"name\":null,\"qty\":1,\"unit\":null,\"price\":null}],\"supplierId\":null}"),
                Arguments.of("UTCID11", "Trạng thái thanh toán, Trạng thái kho hàng, Gắn thẻ Tag phân loại đơn nhập, Chiết khấu giảm giá (VNĐ), Chi phí khác / Vận chuyển (VNĐ)", ACCEPTED, "", "{\"tagIds\":[2],\"discountAmount\":200,\"otherCost\":50}"),
                Arguments.of("UTCID12", "Chiết khấu giảm giá (VNĐ) (negative)", VIOLATION, "discountAmount", "{\"discountAmount\":-1}"),
                Arguments.of("UTCID14", "Chi phí khác / Vận chuyển (VNĐ) (negative)", VIOLATION, "otherCost", "{\"otherCost\":-1}")
        );
    }
}
