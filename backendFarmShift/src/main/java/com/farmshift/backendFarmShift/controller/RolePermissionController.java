package com.farmshift.backendFarmShift.controller;
import com.farmshift.backendFarmShift.security.*;
import com.farmshift.backendFarmShift.dto.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/role-permissions") @RequiredArgsConstructor
public class RolePermissionController {
    private final RolePermissionService service;
    @GetMapping("/me")
    public ApiResponse<RolePermissionService.RolePolicy> me(Authentication auth) {
        String role = auth.getAuthorities().stream().map(a -> a.getAuthority()).filter(r -> r.startsWith("ROLE_")).findFirst().orElse("");
        return ApiResponse.success("Quyền hiện tại", service.policy(role));
    }
    @GetMapping @PreAuthorize("hasAuthority('ROLE_FARM_OWNER')")
    public ApiResponse<RolePermissionService.Configuration> configuration() { return ApiResponse.success("Cấu hình phân quyền", service.configuration()); }
    @PutMapping("/{role}") @PreAuthorize("hasAuthority('ROLE_FARM_OWNER')")
    public ApiResponse<RolePermissionService.RolePolicy> update(@PathVariable String role, @RequestBody RolePermissionService.Update request, Authentication auth) { return ApiResponse.success("Đã lưu phân quyền", service.update(role,request,auth)); }
    @GetMapping("/history") @PreAuthorize("hasAuthority('ROLE_FARM_OWNER')")
    public ApiResponse<?> history() { return ApiResponse.success("Lịch sử phân quyền", service.history()); }
}
