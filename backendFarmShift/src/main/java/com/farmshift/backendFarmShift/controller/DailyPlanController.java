package com.farmshift.backendFarmShift.controller;

import com.farmshift.backendFarmShift.dto.request.DailyTaskConfirmRequest;
import com.farmshift.backendFarmShift.dto.request.RoutineTaskCheckRequest;
import com.farmshift.backendFarmShift.dto.response.ApiResponse;
import com.farmshift.backendFarmShift.dto.response.BarnDayPlan;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.farmshift.backendFarmShift.service.DailyPlanService;
import com.farmshift.backendFarmShift.service.WorkAssignmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

/**
 * Phiếu việc hằng ngày theo chương trình nuôi. Chủ trại và kế toán xem mọi chuồng; công nhân chỉ xem chuồng mình phụ trách.
 * Chủ trại và công nhân xác nhận / hoàn tác. Tiền chỉ trả về cho chủ trại và kế toán.
 */
@RestController
@RequiredArgsConstructor
public class DailyPlanController {
    private final com.farmshift.backendFarmShift.security.RolePermissionService permissions;
    private final DailyPlanService service;
    private final WorkAssignmentService workAssignment;

    @GetMapping("/api/daily-plan")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.view')")
    public ApiResponse<List<BarnDayPlan>> farm(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                               Authentication authentication) {
        return ApiResponse.success("Phiếu việc trong ngày", service.farm(date, canSeeFinance(authentication), workerEmail(authentication)));
    }

    @GetMapping("/api/cycles/{id}/daily-plan")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.view')")
    public ApiResponse<BarnDayPlan> barn(@PathVariable Long id, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                         Authentication authentication) {
        requireAssigned(id, authentication);
        return ApiResponse.success("Phiếu việc của chuồng", service.barn(id, date, canSeeFinance(authentication), workerEmail(authentication)));
    }

    @PostMapping("/api/cycles/{id}/daily-plan/tasks")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.check')")
    public ApiResponse<BarnDayPlan> confirm(@PathVariable Long id, @Valid @RequestBody DailyTaskConfirmRequest request, Authentication authentication) {
        requireAssigned(id, authentication);
        return ApiResponse.success("Đã xác nhận hoàn thành",
                service.confirm(id, request, authentication.getName(), canSeeFinance(authentication), workerEmail(authentication)));
    }

    @DeleteMapping("/api/cycles/{id}/daily-plan/tasks")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.check')")
    public ApiResponse<BarnDayPlan> undo(@PathVariable Long id, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                         @RequestParam String taskKey, Authentication authentication) {
        requireAssigned(id, authentication);
        boolean owner = hasRole(authentication, RoleNames.FARM_OWNER);
        return ApiResponse.success("Đã hoàn tác",
                service.undo(id, date, taskKey, authentication.getName(), owner, canSeeFinance(authentication), workerEmail(authentication)));
    }

    @PostMapping("/api/cycles/{id}/routine-tasks")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.check')")
    public ApiResponse<BarnDayPlan> checkRoutine(@PathVariable Long id, @Valid @RequestBody RoutineTaskCheckRequest request, Authentication authentication) {
        requireAssigned(id, authentication);
        return ApiResponse.success("Đã xác nhận việc hằng ngày",
                service.checkRoutineTask(id, request, authentication.getName(), canSeeFinance(authentication), workerEmail(authentication)));
    }

    @DeleteMapping("/api/cycles/{id}/routine-tasks")
    @PreAuthorize("@rolePermissions.allowed(authentication, 'journal.check')")
    public ApiResponse<BarnDayPlan> uncheckRoutine(@PathVariable Long id, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                   @RequestParam String taskCode, Authentication authentication) {
        requireAssigned(id, authentication);
        boolean owner = hasRole(authentication, RoleNames.FARM_OWNER);
        return ApiResponse.success("Đã hoàn tác việc hằng ngày",
                service.uncheckRoutineTask(id, date, taskCode, authentication.getName(), owner, canSeeFinance(authentication), workerEmail(authentication)));
    }

    /** Công nhân chỉ xem và xác nhận phiếu việc của chuồng mình phụ trách. */
    private void requireAssigned(Long cycleId, Authentication authentication) {
        workAssignment.requireAssigned(authentication, service.barnIdOf(cycleId));
    }

    /** Email của công nhân đang đăng nhập; null với chủ trại và kế toán (xem toàn trại). */
    private static String workerEmail(Authentication authentication) {
        return hasRole(authentication, RoleNames.FARM_WORKER) ? authentication.getName() : null;
    }

    private boolean canSeeFinance(Authentication authentication) {
        return permissions.allowed(authentication, "expense.view");
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream().anyMatch(authority -> role.equals(authority.getAuthority()));
    }
}
