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
 * Payload for {@code PUT /api/employees/{id}}.
 *
 * <p>{@code roleName} and {@code isActive} are optional: {@code null} means "keep current value".
 * The password is intentionally not editable here — employees change it themselves.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeUpdateRequest {

    @NotBlank(message = "Vui lòng nhập họ và tên.")
    @Size(max = 255, message = "Họ và tên không được vượt quá 255 ký tự.")
    private String fullName;

    @NotBlank(message = "Vui lòng nhập email.")
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$", message = "Địa chỉ email không hợp lệ.")
    @Size(max = 255, message = "Email không được vượt quá 255 ký tự.")
    private String email;

    @Pattern(regexp = "^(\\d{10,11})?$", message = "Số điện thoại phải có 10 hoặc 11 chữ số.")
    private String phone;

    private String avatarUrl;

    private String roleName;

    private Boolean isActive;
}
