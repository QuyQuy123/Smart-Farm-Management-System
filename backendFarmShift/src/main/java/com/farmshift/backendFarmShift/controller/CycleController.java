package com.farmshift.backendFarmShift.controller;

import com.farmshift.backendFarmShift.dto.request.*;
import com.farmshift.backendFarmShift.dto.response.ApiResponse;
import com.farmshift.backendFarmShift.dto.response.CycleClosePreviewResponse;
import com.farmshift.backendFarmShift.dto.response.CycleDetailResponse;
import com.farmshift.backendFarmShift.dto.response.CycleHistoryItemResponse;
import com.farmshift.backendFarmShift.dto.response.CycleSummaryResponse;
import com.farmshift.backendFarmShift.dto.response.FlockResponse;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.farmshift.backendFarmShift.service.CycleRecordService;
import com.farmshift.backendFarmShift.service.CycleService;
import com.farmshift.backendFarmShift.service.FlockService;
import com.farmshift.backendFarmShift.service.WorkAssignmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Lứa nuôi và nhật ký của lứa. Quyền: chủ trại khai báo/kết thúc lứa, nhập đàn (chọn chương trình nuôi theo giống);
 * công nhân ghi cám và cân mẫu; kế toán ghi khoản chi. Mọi tài khoản đã đăng nhập được xem.
 */
@RestController
@RequiredArgsConstructor
public class CycleController {
    private final com.farmshift.backendFarmShift.security.RolePermissionService permissions;
    private static final Set<String> FINANCE_ROLES = Set.of(RoleNames.FARM_OWNER, RoleNames.ACCOUNTANT);
    private final CycleService service;
    private final FlockService flockService;
    private final CycleRecordService recordService;
    private final WorkAssignmentService workAssignment;

    private boolean canSeeFinance(Authentication authentication) {
        return permissions.allowed(authentication, "expense.view");
    }

    private static boolean isWorker(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> RoleNames.FARM_WORKER.equals(a.getAuthority()));
    }

    @GetMapping("/api/barns/{barnId}/cycles")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'farm.view')")
    public ApiResponse<List<CycleSummaryResponse>> list(@PathVariable Long barnId, Authentication authentication) {
        if (isWorker(authentication)) {
            workAssignment.requireAssigned(authentication, barnId);
        }
        return ApiResponse.success("Danh sách lứa nuôi", service.list(barnId));
    }

    @PostMapping("/api/barns/{barnId}/cycles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<CycleSummaryResponse> start(@PathVariable Long barnId, @Valid @RequestBody StartCycleRequest request) {
        return ApiResponse.success("Đã khai báo lứa nuôi", service.start(barnId, request));
    }

    @GetMapping("/api/cycles/history")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'farm.view')")
    public ApiResponse<List<CycleHistoryItemResponse>> history(
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long barnId,
            @RequestParam(required = false) Long programId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String search,
            Authentication authentication
    ) {
        String workerEmail = isWorker(authentication) ? authentication.getName() : null;
        return ApiResponse.success("Lịch sử lứa nuôi đã kết thúc toàn trại",
                service.closedHistory(areaId, barnId, programId, from, to, search, canSeeFinance(authentication), workerEmail));
    }

    @GetMapping("/api/cycles/{id}")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'farm.view')")
    public ApiResponse<CycleDetailResponse> detail(@PathVariable Long id, Authentication authentication) {
        if (isWorker(authentication)) {
            workAssignment.requireAssigned(authentication, service.barnIdOf(id));
        }
        return ApiResponse.success("Chi tiết lứa nuôi", service.detail(id, canSeeFinance(authentication)));
    }

    @GetMapping("/api/cycles/{id}/close-preview")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<CycleClosePreviewResponse> closePreview(@PathVariable Long id) {
        return ApiResponse.success("Xem trước kết thúc lứa nuôi", service.closePreview(id));
    }

    @PostMapping("/api/cycles/{id}/close")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<CycleSummaryResponse> close(@PathVariable Long id, @Valid @RequestBody CloseCycleRequest request, Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "system";
        return ApiResponse.success("Đã kết thúc lứa nuôi", service.close(id, request, actor));
    }

    @PostMapping("/api/cycles/{id}/flocks")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<FlockResponse> importFlock(@PathVariable Long id, @Valid @RequestBody FlockImportRequest request, Authentication authentication) {
        return ApiResponse.success("Đã nhập đàn", flockService.importFlock(id, request, authentication.getName()));
    }

    @PutMapping("/api/cycles/{id}/program")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'cycle.manage')")
    public ApiResponse<List<FlockResponse>> assignProgram(@PathVariable Long id, @Valid @RequestBody FlockProgramRequest request) {
        return ApiResponse.success("Đã gắn chương trình nuôi cho tất cả đàn", flockService.assignProgramToCycle(id, request));
    }

    @PostMapping("/api/cycles/{id}/feed-records")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.write')")
    public ApiResponse<Long> addFeed(@PathVariable Long id, @Valid @RequestBody FeedRecordRequest request, Authentication authentication) {
        workAssignment.requireAssigned(authentication, service.barnIdOf(id));
        return ApiResponse.success("Đã ghi nhật ký cám", recordService.addFeed(id, request, authentication.getName()));
    }

    @DeleteMapping("/api/cycles/{id}/feed-records/{recordId}")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.undo')")
    public ApiResponse<Void> deleteFeed(@PathVariable Long id, @PathVariable Long recordId) {
        recordService.deleteFeed(id, recordId);
        return ApiResponse.success("Đã xóa nhật ký cám");
    }

    @PostMapping("/api/cycles/{id}/weight-samples")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.write')")
    public ApiResponse<Long> addWeight(@PathVariable Long id, @Valid @RequestBody WeightSampleRequest request, Authentication authentication) {
        workAssignment.requireAssigned(authentication, service.barnIdOf(id));
        return ApiResponse.success("Đã ghi thông số vật nuôi", recordService.addWeight(id, request, authentication.getName()));
    }

    @DeleteMapping("/api/cycles/{id}/weight-samples/{sampleId}")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.undo')")
    public ApiResponse<Void> deleteWeight(@PathVariable Long id, @PathVariable Long sampleId) {
        recordService.deleteWeight(id, sampleId);
        return ApiResponse.success("Đã xóa thông số vật nuôi");
    }

    @PostMapping("/api/cycles/{id}/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@rolePermissions.allowed(authentication, 'expense.manage')")
    public ApiResponse<Long> addExpense(@PathVariable Long id, @Valid @RequestBody CycleExpenseRequest request, Authentication authentication) {
        return ApiResponse.success("Đã ghi khoản chi", recordService.addExpense(id, request, authentication.getName()));
    }

    @DeleteMapping("/api/cycles/{id}/expenses/{expenseId}")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'expense.manage')")
    public ApiResponse<Void> deleteExpense(@PathVariable Long id, @PathVariable Long expenseId) {
        recordService.deleteExpense(id, expenseId);
        return ApiResponse.success("Đã xóa khoản chi");
    }
}
