package com.farmshift.backendFarmShift.service.ai;

import com.farmshift.backendFarmShift.dto.AiAssistantResponse;

import java.util.Set;

/**
 * Enforces Role-Based Access Control (RBAC) policies across AI actions.
 * Protects financial records, prices, and entity deletions from unauthorized roles.
 */
public final class AiRbacPolicy {

    public static final String MSG60 = "Tài khoản Công nhân không có quyền thực hiện thao tác tài chính hoặc xóa dữ liệu này.";
    public static final String MSG_ACCOUNTANT_FORBIDDEN = "Tài khoản Kế toán không có quyền quản trị tài khoản nhân sự, thay đổi cấu hình hệ thống, quản trị chuồng trại/lứa nuôi hoặc ghi nhật ký trực tiếp này. Vui lòng liên hệ Chủ trang trại.";

    private static final Set<String> FORBIDDEN_FOR_WORKER = Set.of(
            "LOG_EXPENSE",
            "LOG_OR_UPDATE_EXPENSE",
            "UPDATE_CYCLE_EXPENSE",
            "UPDATE_EXPENSE",
            "DELETE_CYCLE_EXPENSE",
            "PAY_PURCHASE_DEBT",
            "PAY_PURCHASE_INVOICE",
            "CANCEL_PURCHASE_INVOICE",
            "UPDATE_INVENTORY_PRICE",
            "UPDATE_INVENTORY_ITEM",
            "UPDATE_SUPPLIER_INFO",
            "CREATE_SUPPLIER",
            "CREATE_BARN",
            "CREATE_BARN_OR_AREA",
            "CREATE_AREA",
            "DELETE_BARN",
            "UPDATE_BARN_CAPACITY",
            "UPDATE_BARN_INFO",
            "INTERNAL_STOCK_IMPORT_OPENING",
            "INTERNAL_STOCK_DISPOSAL",
            "START_CYCLE",
            "CLOSE_CYCLE",
            "START_OR_CLOSE_CYCLE",
            "TRANSFER_FLOCK",
            "IMPORT_PURCHASE_STOCK",
            "INTERNAL_STOCK_VOUCHER",
            "CREATE_INTERNAL_VOUCHER",
            "HARVEST_FLOCK",
            "HARVEST",
            "DELETE_ACCOUNT",
            "MANAGE_ACCOUNT",
            "UPDATE_SYSTEM_SETTINGS",
            "GET_FINANCIAL_AND_DEBTS",
            "QUERY_FINANCIAL_DEBTS"
    );

    private static final Set<String> FORBIDDEN_FOR_ACCOUNTANT = Set.of(
            "CREATE_BARN",
            "CREATE_BARN_OR_AREA",
            "CREATE_AREA",
            "DELETE_BARN",
            "UPDATE_BARN_CAPACITY",
            "UPDATE_BARN_INFO",
            "START_CYCLE",
            "CLOSE_CYCLE",
            "START_OR_CLOSE_CYCLE",
            "TRANSFER_FLOCK",
            "HARVEST",
            "HARVEST_FLOCK",
            "COMPLETE_DAILY_TASKS",
            "COMPLETE_DAILY_TASK",
            "LOG_FEED",
            "LOG_FEED_CONSUMPTION",
            "COMPOUND_LOG_FEED",
            "UPDATE_FEED",
            "LOG_OR_UPDATE_FEED",
            "LOG_WEIGHT",
            "LOG_WEIGHT_SAMPLE",
            "COMPOUND_LOG_WEIGHT",
            "UPDATE_WEIGHT",
            "LOG_OR_UPDATE_WEIGHT",
            "LOG_MORTALITY",
            "LOG_FLOCK_LOSS",
            "COMPOUND_LOG_MORTALITY",
            "UPDATE_MORTALITY",
            "LOG_OR_UPDATE_MORTALITY",
            "DELETE_ACCOUNT",
            "MANAGE_ACCOUNT",
            "UPDATE_SYSTEM_SETTINGS"
    );

    private AiRbacPolicy() {
    }

    /** Uses permission claims resolved by the server for this request, including SSE worker threads. */
    public static boolean hasDynamicPermissions() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "PERMISSIONS_LOADED".equals(a.getAuthority()));
    }
    public static boolean hasPermission(String key, boolean legacyDefault) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities().stream().noneMatch(a -> "PERMISSIONS_LOADED".equals(a.getAuthority()))) return legacyDefault;
        return auth.getAuthorities().stream().anyMatch(a -> ("PERM_" + key).equals(a.getAuthority()));
    }
    private static String permissionForAction(String action) {
        if (action == null) return null;
        return switch (action.toUpperCase(java.util.Locale.ROOT)) {
            case "CREATE_BARN", "CREATE_BARN_OR_AREA", "CREATE_AREA", "DELETE_BARN", "UPDATE_BARN_CAPACITY", "UPDATE_BARN_INFO" -> "farm.manage";
            case "START_CYCLE", "CLOSE_CYCLE", "START_OR_CLOSE_CYCLE", "TRANSFER_FLOCK", "IMPORT_FLOCK" -> "cycle.manage";
            case "HARVEST", "HARVEST_FLOCK" -> "ai.harvest";
            case "LOG_FEED", "LOG_FEED_CONSUMPTION", "COMPOUND_LOG_FEED", "UPDATE_FEED", "LOG_OR_UPDATE_FEED", "LOG_WEIGHT", "LOG_WEIGHT_SAMPLE", "COMPOUND_LOG_WEIGHT", "UPDATE_WEIGHT", "LOG_OR_UPDATE_WEIGHT", "LOG_MORTALITY", "LOG_FLOCK_LOSS", "COMPOUND_LOG_MORTALITY", "UPDATE_MORTALITY", "LOG_OR_UPDATE_MORTALITY" -> "journal.write";
            case "COMPLETE_DAILY_TASK", "COMPLETE_DAILY_TASKS" -> "journal.check";
            case "LOG_EXPENSE", "LOG_OR_UPDATE_EXPENSE", "UPDATE_CYCLE_EXPENSE", "UPDATE_EXPENSE", "DELETE_CYCLE_EXPENSE" -> "expense.manage";
            case "UPDATE_SUPPLIER_INFO", "CREATE_SUPPLIER" -> "supplier.edit";
            case "DELETE_SUPPLIER" -> "supplier.delete";
            case "QUERY_REPORT", "GET_REPORT_SUMMARY", "QUERY_REPORTS" -> "reports.view";
            case "UPDATE_INVENTORY_PRICE", "UPDATE_INVENTORY_ITEM" -> "inventory.manage";
            case "GET_INVENTORY", "QUERY_INVENTORY", "GET_INVENTORY_STOCK" -> "inventory.view";
            case "QUERY_FARM_STATUS", "GET_BARN_STATUS", "GET_DASHBOARD_SUMMARY" -> "farm.view";
            case "GET_TODAY_TASKS" -> "journal.view";
            case "PAY_PURCHASE_DEBT", "PAY_PURCHASE_INVOICE" -> "purchase.pay";
            case "CANCEL_PURCHASE_INVOICE" -> "purchase.cancel";
            case "IMPORT_PURCHASE_STOCK" -> "purchase.import";
            case "CREATE_PURCHASE_INVOICE" -> "purchase.create";
            case "UPDATE_PURCHASE_INVOICE" -> "purchase.edit";
            case "INTERNAL_STOCK_VOUCHER", "CREATE_INTERNAL_VOUCHER", "INTERNAL_STOCK_IMPORT_OPENING", "INTERNAL_STOCK_DISPOSAL" -> "ai.stock";
            case "GET_FINANCIAL_AND_DEBTS" -> "ai.finance";
            case "QUERY_FINANCIAL_DEBTS" -> "debt.view";
            default -> null;
        };
    }
    private static boolean financialPermission(String key) {
        return key.startsWith("purchase.") || key.startsWith("expense.") || key.equals("debt.view") || key.equals("inventory.manage") || key.equals("ai.harvest");
    }
    public static boolean isAllowed(boolean isWorker, String actionType) {
        String permission = permissionForAction(actionType);
        if (permission != null) return hasPermission(permission, !isWorker || actionType == null || !FORBIDDEN_FOR_WORKER.contains(actionType.toUpperCase())) && (!financialPermission(permission) || hasPermission("ai.finance", !isWorker));
        if (!isWorker) {
            return true;
        }
        if (actionType == null) {
            return true;
        }
        return !FORBIDDEN_FOR_WORKER.contains(actionType.toUpperCase());
    }

    public static boolean isAllowedForRole(String role, String actionType) {
        String permission = permissionForAction(actionType);
        var current = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (permission != null && current != null && current.getAuthorities().stream().anyMatch(a -> "PERMISSIONS_LOADED".equals(a.getAuthority()))) return hasPermission(permission, false) && (!financialPermission(permission) || hasPermission("ai.finance", false));
        if (actionType == null) {
            return true;
        }
        String upperAction = actionType.toUpperCase();
        if (Set.of("CREATE_AREA", "CREATE_BARN", "CREATE_BARN_OR_AREA").contains(upperAction)) {
            return "ROLE_FARM_OWNER".equalsIgnoreCase(role);
        }
        if ("ROLE_FARM_WORKER".equalsIgnoreCase(role)) {
            return !FORBIDDEN_FOR_WORKER.contains(upperAction);
        }
        if ("ROLE_ACCOUNTANT".equalsIgnoreCase(role)) {
            return !FORBIDDEN_FOR_ACCOUNTANT.contains(upperAction);
        }
        return true;
    }

    public static AiAssistantResponse createForbiddenResponse() {
        return AiAssistantResponse.builder()
                .reply(MSG60)
                .actionType("RBAC_BLOCKED")
                .executed(false)
                .build();
    }

    public static AiAssistantResponse createAccountantForbiddenResponse() {
        return AiAssistantResponse.builder()
                .reply(MSG_ACCOUNTANT_FORBIDDEN)
                .actionType("RBAC_BLOCKED")
                .executed(false)
                .build();
    }
}

