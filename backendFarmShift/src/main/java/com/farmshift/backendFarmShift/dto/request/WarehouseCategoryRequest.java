package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WarehouseCategoryRequest(
        @NotBlank(message = "Vui lòng nhập tên danh mục kho.")
        @Size(max = 150, message = "Tên danh mục không quá 150 ký tự.") String name,
        @Size(max = 1000, message = "Mô tả không quá 1000 ký tự.") String description,
        Boolean generalWarehouse) {
    public WarehouseCategoryRequest(String name, String description) { this(name, description, null); }
}
