package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ForgotPasswordRequest {

    @NotBlank(message = "Vui lòng nhập email.")
    @Email(message = "Địa chỉ email không hợp lệ.")
    @jakarta.validation.constraints.Size(max = 100, message = "Email không được vượt quá 100 ký tự.")
    @jakarta.validation.constraints.Pattern(regexp = "^\\S+$", message = "Email không được chứa khoảng trắng.")
    private String email;
}
