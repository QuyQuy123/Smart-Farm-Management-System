package com.farmshift.backendFarmShift.unit.inventory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.farmshift.backendFarmShift.dto.request.InternalStockCategoryRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet addNewReason. Each UTCID is local to this sheet. */
@DisplayName("addNewReason")
class AddNewReasonUnitTest {
    private static final String VALID_REQUEST = "{\"movementType\":\"EXPORT\",\"name\":\"Xuất tiêm phòng dịch\",\"description\":\"Dùng khi xuất vắc-xin cho đợt tiêm phòng\"}";

    @ParameterizedTest(name = "addNewReason / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(InternalStockCategoryRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Áp dụng cho loại phiếu, Tên lý do xuất/chuyển kho", ACCEPTED, "", "{\"movementType\":\"TRANSFER\",\"name\":\"Điều chuyển phân trại\"}"),
                Arguments.of("UTCID03", "Tên lý do xuất/chuyển kho (with spaces)", ACCEPTED, "", "{\"name\":\"  Xuất tiêm phòng dịch  \"}"),
                Arguments.of("UTCID04", "Mô tả & Hướng dẫn áp dụng", ACCEPTED, "", "{\"description\":null}"),
                Arguments.of("UTCID05", "Tên lý do xuất/chuyển kho", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID06", "Tên lý do xuất/chuyển kho (only spaces)", VIOLATION, "name", "{\"name\":\"   \"}")
        );
    }

    @Test
    @DisplayName("addNewReason / UTCID10 — backend name accepts 150 characters and rejects 151")
    void nameLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(InternalStockCategoryRequest.class, VALID_REQUEST, "name", 150, 151);
    }

    @Test
    @DisplayName("addNewReason / UTCID11 — backend description accepts 1000 characters and rejects 1001")
    void descriptionLengthBoundary() throws Exception {
        RequestContract.assertTextLimit(InternalStockCategoryRequest.class, VALID_REQUEST, "description", 1000, 1001);
    }
}
