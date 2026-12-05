package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payload for {@code POST /api/employees}. Only the Farm Owner may call it.
 * The role must be ROLE_ACCOUNTANT or ROLE_FARM_WORKER (enforced in the service — MSG48).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeCreateRequest {

    @NotBlank(message = "Vui lòng nhập họ và tên.")
    @Size(max = 255, message = "Họ và tên không được vượt quá 255 ký tự.")
    private String fullName;

    @NotBlank(message = "Vui lòng nhập email.")
    @Email(message = "Địa chỉ email không hợp lệ.")
    @Size(max = 255, message = "Email không được vượt quá 255 ký tự.")
    private String email;

    /** Optional. Empty string is accepted and stored as null. */
    @Pattern(regexp = "^(\\d{10,11})?$", message = "Số điện thoại phải có 10 hoặc 11 chữ số.")
    private String phone;

    /** Initial password; if left blank or null, defaults to '123456'. Must be 6-50 characters with no whitespace if provided. */
    @Size(max = 50, message = "Mật khẩu không được vượt quá 50 ký tự.")
    @Pattern(regexp = "^$|^\\S{6,50}$", message = "Mật khẩu phải có từ 6 đến 50 ký tự và không được chứa khoảng trắng.")
    private String password;

    private String avatarUrl;

    @NotBlank(message = "Vui lòng chọn vai trò.")
    private String roleName;
}
