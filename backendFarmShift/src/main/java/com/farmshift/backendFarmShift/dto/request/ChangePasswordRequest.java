package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChangePasswordRequest {
    
    @NotBlank(message = "Vui lòng nhập mật khẩu hiện tại.")
    private String currentPassword;
    
    @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
    @Size(min = 8, max = 50, message = "Mật khẩu mới phải có từ 8 đến 50 ký tự.")
    @jakarta.validation.constraints.Pattern(regexp = "^\\S+$", message = "Mật khẩu mới không được chứa khoảng trắng.")
    private String newPassword;
}
