package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ResetPasswordRequest {

    @NotBlank(message = "Vui lòng nhập email.")
    @Email(message = "Địa chỉ email không hợp lệ.")
    @Size(max = 255, message = "Email không được vượt quá 255 ký tự.")
    private String email;

    /** 6-digit OTP delivered to the user's inbox. */
    @NotBlank(message = "Vui lòng nhập mã xác thực.")
    @Pattern(regexp = "^\\d{6}$", message = "Mã xác thực phải có đúng 6 chữ số.")
    private String otp;

    /** New plain-text password — will be BCrypt-hashed before persistence. */
    @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
    @Size(min = 8, max = 50, message = "Mật khẩu phải có từ 8 đến 50 ký tự.")
    @Pattern(regexp = "^\\S+$", message = "Mật khẩu không được chứa khoảng trắng.")
    private String newPassword;
}
