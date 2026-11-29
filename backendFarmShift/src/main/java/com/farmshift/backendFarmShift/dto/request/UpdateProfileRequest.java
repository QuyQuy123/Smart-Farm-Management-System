package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProfileRequest {
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$", message = "Email không hợp lệ")
    @Size(max = 255, message = "Email không được vượt quá 255 ký tự")
    private String email;
    
    @NotBlank(message = "Vui lòng nhập họ và tên.")
    @Size(max = 255, message = "Họ và tên không được vượt quá 255 ký tự.")
    private String fullName;
    
    private String avatarUrl;
    
    @Pattern(regexp = "^\\d{10,11}$", message = "Số điện thoại phải có 10 hoặc 11 chữ số.")
    private String phone;
    
    @Pattern(regexp = "^(\\d{9}|\\d{12})$", message = "Số căn cước phải có 9 hoặc 12 chữ số.")
    private String citizenId;
    
    private String address;
    
    @Past(message = "Ngày sinh phải trước ngày hôm nay.")
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    private java.time.LocalDate dateOfBirth; 
}
