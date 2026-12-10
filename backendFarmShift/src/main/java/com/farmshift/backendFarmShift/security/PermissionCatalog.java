package com.farmshift.backendFarmShift.security;

import java.util.*;

/** Stable permission identifiers; defaults mirror the existing API rules. */
public final class PermissionCatalog {
    public record Permission(String key, String group, String label, List<String> defaultRoles, List<String> requires) {}
    private static final List<Permission> DEFINITIONS = new ArrayList<>();
    private static final String O = RoleNames.FARM_OWNER, A = RoleNames.ACCOUNTANT, W = RoleNames.FARM_WORKER;
    private static void add(String key, String group, String label, List<String> roles, String... requires) {
        DEFINITIONS.add(new Permission(key, group, label, roles, List.of(requires)));
    }
    static {
        String g = "Khu nuôi, Chuồng & Lứa nuôi";
        add("dashboard.view", g, "Xem bảng tin tổng quan", List.of(O,A));
        add("farm.access", g, "Mở danh sách khu nuôi và chuồng", List.of(O,W), "farm.view");
        add("farm.view", g, "Xem khu nuôi, chuồng và lứa nuôi", List.of(O,A,W));
        add("farm.manage", g, "Thêm, sửa, xóa khu nuôi và chuồng", List.of(O), "farm.access");
        add("cycle.manage", g, "Mở, kết thúc lứa; quản lý và điều chuyển đàn", List.of(O), "farm.view");
        add("cycle.harvest", g, "Ghi nhận xuất bán đàn", List.of(O,A), "farm.view");
        g = "Việc hôm nay & Ghi nhật ký";
        add("journal.access", g, "Mở trang việc hôm nay và ghi nhật ký", List.of(O,W), "journal.view");
        add("journal.view", g, "Xem kế hoạch và nhật ký", List.of(O,A,W), "farm.view");
        add("journal.write", g, "Ghi cám, cân mẫu và hao hụt", List.of(O,W), "journal.access");
        add("journal.check", g, "Xác nhận và bỏ xác nhận công việc", List.of(O,W), "journal.view");
        add("journal.undo", g, "Xóa, hoàn tác bản ghi cám và cân mẫu", List.of(O), "journal.view");
        add("disease.write", g, "Ghi bệnh và điều trị", List.of(O,W), "farm.view");
        add("disease.delete", g, "Xóa đợt bệnh", List.of(O), "farm.view");
        add("expense.view", g, "Xem chi phí và giá trị lứa nuôi", List.of(O,A), "farm.view");
        add("expense.manage", g, "Ghi, xóa chi phí và cập nhật tiền điều trị", List.of(O,A), "expense.view");
        g = "Kho hàng hóa & Xuất nhập nội bộ";
        add("inventory.view", g, "Xem số lượng tồn kho", List.of(O,A,W));
        add("inventory.finance", g, "Xem giá và giá trị tồn kho", List.of(O,A), "inventory.view");
        add("inventory.manage", g, "Thêm, sửa, xóa hàng hóa", List.of(O), "inventory.view", "inventory.finance");
        add("stock.view", g, "Xem phiếu xuất nhập nội bộ", List.of(O,A,W));
        add("stock.create", g, "Tạo phiếu xuất nhập trong phạm vi được phép", List.of(O,A,W), "stock.view", "inventory.view");
        add("stock.categories", g, "Quản lý danh mục phiếu xuất nhập", List.of(O,A), "stock.view");
        add("stock.cancel", g, "Hủy phiếu xuất nhập nội bộ", List.of(O,A), "stock.view");
        g = "Hóa đơn nhập, Xuất bán & Công nợ";
        add("purchase.view", g, "Xem hóa đơn nhập hàng", List.of(O,A));
        add("purchase.create", g, "Tạo hóa đơn nhập hàng", List.of(O,A), "purchase.view");
        add("purchase.edit", g, "Sửa hóa đơn nhập hàng", List.of(O,A), "purchase.view");
        add("purchase.cancel", g, "Hủy và xóa hóa đơn nhập hàng", List.of(O,A), "purchase.view");
        add("purchase.import", g, "Xác nhận nhập kho từ hóa đơn", List.of(O,A), "purchase.view");
        add("purchase.pay", g, "Thanh toán hóa đơn nhập hàng", List.of(O,A), "purchase.view");
        add("sales.view", g, "Xem đơn bán hàng", List.of(O,A));
        add("sales.create", g, "Tạo đơn bán hàng", List.of(O,A), "sales.view");
        add("sales.edit", g, "Sửa đơn bán hàng", List.of(O,A), "sales.view");
        add("sales.pay", g, "Ghi nhận thanh toán đơn bán", List.of(O,A), "sales.view");
        add("supplier.edit", g, "Thêm và sửa nhà cung cấp", List.of(O,A), "purchase.view");
        add("supplier.delete", g, "Xóa nhà cung cấp", List.of(O), "purchase.view");
        add("tags.manage", g, "Quản lý thẻ tag hóa đơn", List.of(O), "purchase.view");
        add("debt.view", g, "Xem công nợ nhà cung cấp", List.of(O,A));
        g = "Thiết bị IoT & Camera chuồng";
        add("iot.access", g, "Mở trang quản lý thiết bị IoT", List.of(O), "iot.access");
        add("iot.view", g, "Xem dữ liệu IoT", List.of(O,W), "farm.view");
        add("iot.publish", g, "Gửi dữ liệu thiết bị IoT", List.of(O,W), "iot.view");
        add("iot.manage", g, "Điều khiển thiết bị và cấu hình IoT", List.of(O), "iot.access");
        add("camera.view", g, "Xem camera chuồng", List.of(O,A,W), "farm.view");
        add("camera.manage", g, "Cấu hình camera chuồng", List.of(O), "camera.view");
        g = "Báo cáo & Phân tích";
        add("reports.view", g, "Xem báo cáo tổng hợp trang trại", List.of(O,A));
        add("reports.export", g, "Xuất dữ liệu báo cáo", List.of(O,A), "reports.view");
        g = "Trợ lý AI, Giọng nói & OCR";
        add("ai.use", g, "Sử dụng Trợ lý AI (theo quyền nghiệp vụ)", List.of(O,A,W));
        add("ai.finance", g, "Dùng AI cho nghiệp vụ tài chính (vẫn kiểm tra từng quyền)", List.of(O,A), "ai.use");
        add("ai.stock", g, "Lập phiếu kho qua AI", List.of(O,A), "ai.use", "stock.create");
        add("ai.harvest", g, "Xuất bán đàn qua AI", List.of(O), "ai.use", "cycle.harvest");
        add("ai.voice", g, "Nhập yêu cầu bằng giọng nói", List.of(O,A,W), "ai.use");
        add("purchase.ocr", g, "Bóc tách hóa đơn nhập bằng OCR", List.of(O,A), "purchase.create");
        add("sales.ocr", g, "Bóc tách phiếu cân bằng OCR", List.of(O,A), "sales.create");
    }
    public static List<Permission> all() { return List.copyOf(DEFINITIONS); }
    public static Permission get(String key) { return DEFINITIONS.stream().filter(p -> p.key().equals(key)).findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown permission: " + key)); }
    public static Map<String, Boolean> defaults(String role) {
        Map<String, Boolean> result = new LinkedHashMap<>();
        all().forEach(p -> result.put(p.key(), p.defaultRoles().contains(role)));
        return result;
    }
    private PermissionCatalog() {}
}
