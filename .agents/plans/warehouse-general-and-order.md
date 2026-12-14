# Kho tổng và thứ tự kho

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

## 1. Phạm vi
- Theo yêu cầu: chỉ định một kho tổng ở danh mục, mặc định nhập vào kho tổng khi thiếu kho đích; kéo sắp xếp tab kho, lưu server và đồng bộ.
- Skills: spring-core-39entities, editorial-ui-messages, test-and-review-guard. Theo rules 01–04, docs/database.md, DESIGN.md, cache/RBAC references và pre-implementation.
## 2. Schema
- warehouse_categories: is_general nullable boolean UNIQUE (chỉ TRUE/null), sort_order integer mặc định 0; migration ApplicationRunner idempotent.
- Bảo toàn ID/FK/tồn kho. Chuyển kho tổng không di chuyển dữ liệu. Không xóa/bỏ chọn kho tổng hiện hành trước khi chọn kho khác.
## 3. Backend
- Owner sửa kho tổng; PUT /warehouse-categories/order lưu toàn bộ ID theo thứ tự, khóa và validate đầy đủ.
- Hóa đơn ưu tiên kho người dùng chọn; dòng chưa có kho nhận kho tổng đã cấu hình. Ghi kho nhận thực tế lên dòng hóa đơn trong transaction nhập kho.
## 4. Frontend
- Checkbox kho tổng trong create/edit, badge danh mục. Form nhập cho chọn mặc định kho tổng và hiển thị tên kho.
- Nút bút chì cuối dãy tab mở sắp xếp kéo thả + trái/phải, Lưu/Hủy; gắn theo ID, active tab giữ nguyên.
- Cache và STOMP dùng prefix warehouse-categories hiện có.
## 5. Kiểm chứng
- Backend: duy nhất kho tổng, chuyển vai trò kho tổng, không xóa, RBAC, thứ tự hợp lệ/sai, nhập thiếu kho vào tổng và explicit override.
- Frontend: badge/checkbox, kéo thả, hủy/lưu, dữ liệu vẫn theo ID; Vitest/build/ESLint.
- Đồng bộ docs/database.md, insert_data.txt, generator, AGENTS.md, references. Chạy backend/frontend/Python/Docker và nêu rõ lỗi có sẵn.

## Kết quả
- Frontend: 63 files, 482/482 tests PASS; build PASS; ESLint 0 errors, 11 warnings.
- Backend: 465 tests, 0 failures, 1 error có sẵn tại SeedDataIntegrityIntegrationTest (TIMESTAMPTZ của IoT seed không được H2 nhận). Purchase 19/19 và WarehouseCategory 6/6 PASS.
- Python: 49 tests, 1 failure có sẵn do kỳ vọng gpt-4o-mini so với provider gpt-4.1. Không sửa AI service.
- Generator tự kiểm chứng thành công, bao gồm duy nhất một Kho tổng và thứ tự mẫu không trùng; Docker Compose config và git diff --check PASS.
- Migration/schema/docs/seed và references đã đồng bộ. Không chạy migration trên database đang phục vụ người dùng; migration chạy ở lần backend khởi động kế tiếp.
