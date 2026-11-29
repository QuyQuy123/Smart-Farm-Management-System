package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.dto.response.ApiResponse;
import com.farmshift.backendFarmShift.exception.PublicMessages;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PublicMessagesTest {
    @Test void preservesBusinessDetailsAndKeepsCodeInMetadata() {
        var response = ApiResponse.error("Số lượng xuất bán (3000) vượt tồn của đàn (1223 con) (MSG27).");
        assertEquals("Số lượng xuất bán (3000) vượt tồn của đàn (1223 con).", response.getMessage());
        assertEquals("MSG27", response.getErrorCode());
    }

    @Test void builderAlsoUsesThePresentationPolicyAndKeepsExplicitCodes() {
        var response = ApiResponse.builder().success(false).message("Tồn vừa thay đổi [MSG27].").errorCode("STOCK_CHANGED").build();
        assertEquals("Tồn vừa thay đổi.", response.getMessage());
        assertEquals("STOCK_CHANGED", response.getErrorCode());
    }

    @Test void removesPrefixesMultipleCodesAndLeavesOtherParenthesesAlone() {
        assertEquals("Không có quyền.", PublicMessages.vietnamese("Không có quyền (MSG05 / MSG60)."));
        assertEquals("Dữ liệu chỉ là bản nháp.", PublicMessages.vietnamese("MSG30: Dữ liệu chỉ là bản nháp."));
        assertEquals("Không có quyền.", PublicMessages.vietnamese("Không có quyền (mã lỗi: MSG05)."));
    }

    @Test void unknownEnglishDiagnosticsHaveSafeVietnameseFallbacks() {
        assertEquals(PublicMessages.FALLBACK, PublicMessages.vietnamese("Unknown provider error"));
        assertEquals(PublicMessages.FALLBACK, PublicMessages.vietnamese("Lỗi SQLState: 23505"));
        assertEquals("Trường này là bắt buộc.", PublicMessages.vietnamese("must not be null"));
        assertEquals("Giá trị phải lớn hơn hoặc bằng 0.001.", PublicMessages.vietnamese("must be greater than or equal to 0.001"));
        assertEquals("Độ dài phải từ 8 đến 50 ký tự.", PublicMessages.vietnamese("size must be between 8 and 50"));
        assertEquals("Thao tác thành công.", ApiResponse.success("Unknown success message").getMessage());
        assertNull(ApiResponse.success("Đã lưu.").getErrorCode());
    }
}
