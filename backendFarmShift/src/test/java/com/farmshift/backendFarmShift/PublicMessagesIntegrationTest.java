package com.farmshift.backendFarmShift;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class PublicMessagesIntegrationTest {
    @Autowired MockMvc mvc;

    @Test void missingAuthenticationUsesVietnameseJsonBeforeControllers() throws Exception {
        mvc.perform(get("/api/sales/orders")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Vui lòng đăng nhập để tiếp tục."))
                .andExpect(jsonPath("$.errorCode").value("MSG06"));
    }

    @Test @WithMockUser(authorities="ROLE_FARM_WORKER")
    void forbiddenResponseIsVietnameseAndCodeIsOnlyMetadata() throws Exception {
        mvc.perform(get("/api/sales/orders")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Bạn không có quyền thực hiện hành động này."))
                .andExpect(jsonPath("$.errorCode").value("MSG05"));
    }

    @Test void loginFieldErrorsAreVietnameseForBothExplicitAndDefaultValidationMessages() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Dữ liệu không hợp lệ")))
                .andExpect(jsonPath("$.data.email").value(not(matchesPattern(".*(?:required|must|MSG[0-9]).*"))))
                .andExpect(jsonPath("$.data.password").value("Vui lòng nhập mật khẩu."));
    }

    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void missingQueryAndMalformedParametersHaveVietnameseMessages() throws Exception {
        mvc.perform(get("/api/sales/orders/unknown/invoice")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(not(containsString("MSG"))));
        mvc.perform(get("/api/cycles/not-a-number")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Giá trị tham số không hợp lệ. Vui lòng kiểm tra và thử lại."))
                .andExpect(jsonPath("$.errorCode").value("MSG07"));
    }
}
