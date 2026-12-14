# Xóa kho và chuyển hàng về Kho tổng

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

## 1. Phạm vi
- Owner được xóa kho có hàng; cảnh báo tên kho nhận trước xác nhận, toast sau thành công.
- Xóa Kho tổng cần chọn kho thay thế; không xóa kho duy nhất khi không có nơi nhận.
- Theo rules 01–04, spring-core-39entities, editorial-ui-messages, test-and-review-guard; docs/database.md, cache/RBAC references.
## 2. Schema và lịch sử
- Thêm warehouse_categories.deleted BOOLEAN NOT NULL DEFAULT FALSE qua WarehousePreferencesSchemaUpgrade idempotent.
- Gỡ kho khỏi danh sách hoạt động, giữ bản ghi cho FK chứng từ/lịch sử. Giải phóng name_key để tạo lại tên kho.
- Chuyển warehouse_id của inventory_items và mặc định product_categories; không đổi ID lô, tồn, đơn giá, receipt hoặc FIFO allocation. Không sửa kho ghi trên chứng từ đã hoàn tất.
## 3. Giao dịch và phân quyền
- Khóa kho theo ID, chuyển hàng và liên kết khu rồi đánh dấu xóa trong một transaction; giữ duy nhất một Kho tổng.
- Cùng cơ chế khóa tại các đường tạo/sửa hàng, nhập hóa đơn và tạo phiếu nội bộ để không ghi thêm hàng vào kho vừa xóa.
- Endpoint DELETE owner-only nhận replacementWarehouseId tùy chọn, dùng khi xóa Kho tổng; danh sách/query nghiệp vụ chỉ trả kho hoạt động, lịch sử vẫn đọc kho cũ.
## 4. Frontend và cache
- Cảnh báo trước khi xóa, chỉ rõ tên kho nhận, giữ nguyên số lượng/giá/lịch sử. Kho tổng chọn thay thế bắt buộc, khóa nút pending.
- Dùng prefix warehouse-categories hiện có; đồng bộ thêm farm-areas/work assignments khi liên kết khu đổi.
## 5. Kiểm chứng
- Tests nhiều lô trùng sản phẩm ở nguồn/đích, bảo toàn giá/tồn/ID/undo, lịch sử hóa đơn/phiếu cũ; thay Kho tổng, không có nơi nhận, gửi lại, RBAC.
- UI cảnh báo trước API, lựa chọn thay thế, pending và thông báo hoàn tất.
- Backend/frontend/build/lint/Python/Docker; docs/schema/seed/references đồng bộ, ghi rõ lỗi cũ.

- Kiểm tra bổ sung: nguồn hàng tại Kho tổng không bị chặn theo kind FEED/MEDICINE cũ sau khi hợp nhất; giữ kiểm tra khu và đơn vị. DailyStockSourcesTest bao phủ nguồn tổng, ngoài khu, sai đơn vị, kho đã xóa.

## Kết quả kiểm chứng sau chỉnh sửa cuối
- Frontend: 63 files / 485 tests PASS; build PASS; ESLint file sửa 0 errors, 1 warning cũ.
- Backend: 468 tests, 0 failures, 1 error cũ tại SeedDataIntegrityIntegrationTest do TIMESTAMPTZ IoT seed/H2. 41 tests liên quan (Purchase 20, WarehouseCategory 7, InventoryItem 7, ProductCategory 6, DailyStockSources 1) PASS.
- Python: 49 tests, 1 failure cũ do model gpt-4o-mini/gpt-4.1; không sửa AI service.
- Generator tự kiểm chứng seed thành công; Docker compose config -q và git diff --check PASS.
- Chưa chạy migration trên database đang phục vụ người dùng; backend khởi động lại sẽ bổ sung cột deleted idempotent.
