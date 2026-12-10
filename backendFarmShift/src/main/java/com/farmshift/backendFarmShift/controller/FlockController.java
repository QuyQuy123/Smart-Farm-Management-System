package com.farmshift.backendFarmShift.controller;

import com.farmshift.backendFarmShift.dto.request.FlockHarvestRequest;
import com.farmshift.backendFarmShift.dto.request.FlockLossRequest;
import com.farmshift.backendFarmShift.dto.request.FlockProgramRequest;
import com.farmshift.backendFarmShift.dto.request.FlockTransferRequest;
import com.farmshift.backendFarmShift.dto.response.ApiResponse;
import com.farmshift.backendFarmShift.dto.response.FlockMovementResponse;
import com.farmshift.backendFarmShift.dto.response.FlockResponse;
import com.farmshift.backendFarmShift.service.FlockService;
import com.farmshift.backendFarmShift.service.WorkAssignmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Biến động đàn: gắn chương trình nuôi và chuyển đàn (chủ trại), hao hụt / loại thải (chủ trại, công nhân), xuất bán (chủ trại, kế toán). */
@RestController
@RequestMapping("/api/flocks")
@RequiredArgsConstructor
public class FlockController {
    private final FlockService service;
    private final WorkAssignmentService workAssignment;

    @PutMapping("/{id}")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<FlockResponse> update(@PathVariable Long id, @Valid @RequestBody com.farmshift.backendFarmShift.dto.request.FlockImportRequest request, Authentication authentication) {
        return ApiResponse.success("Đã cập nhật thông tin nhập đàn", service.updateImport(id, request, authentication.getName()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.deleteImport(id);
        return ApiResponse.success("Đã xóa khai báo nhập đàn");
    }

    @PostMapping("/{id}/transfer")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<FlockResponse> transfer(@PathVariable Long id, @Valid @RequestBody FlockTransferRequest request, Authentication authentication) {
        return ApiResponse.success("Đã chuyển đàn", service.transfer(id, request, authentication.getName()));
    }

    @PutMapping("/{id}/program")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<FlockResponse> assignProgram(@PathVariable Long id, @Valid @RequestBody FlockProgramRequest request) {
        return ApiResponse.success("Đã gắn chương trình nuôi", service.assignProgram(id, request));
    }

    @PostMapping("/{id}/losses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.write')")
    public ApiResponse<FlockMovementResponse> recordLoss(@PathVariable Long id, @Valid @RequestBody FlockLossRequest request, Authentication authentication) {
        workAssignment.requireAssigned(authentication, service.barnIdOf(id));
        return ApiResponse.success("Đã ghi hao hụt", service.recordLoss(id, request, authentication.getName()));
    }

    @PostMapping("/{id}/harvests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.harvest')")
    public ApiResponse<FlockMovementResponse> harvest(@PathVariable Long id, @Valid @RequestBody FlockHarvestRequest request, Authentication authentication) {
        return ApiResponse.success("Đã ghi xuất bán", service.harvest(id, request, authentication.getName()));
    }
}
