# Kho nhận hàng khi nhập hóa đơn

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

## 1. Phạm vi và nguồn tham chiếu
- Sửa lỗi nhập hàng không xác định kho ở form thủ công, OCR và xác nhận nhập kho.
- Theo `docs/database.md`, `docs/DESIGN.md`, rules 01–04 và pre-implementation checklist.
- Ảnh hưởng backend, frontend, tài liệu; không sửa AI microservice.

## 2. Database
- Dùng `purchase_invoice_items.warehouse_id` hiện có; không đổi schema hay seed.

## 3. Backend
- Cho phép chọn kho tồn tại cho cả hàng mới từ OCR; lưu kho trên dòng hóa đơn.
- Import nhận danh sách `{itemId, warehouseId}`, kiểm tra dòng thuộc hóa đơn, không trùng, kho tồn tại; khóa hóa đơn và ghi trong cùng transaction.
- Thiếu kho phải báo lỗi trước khi cộng tồn; bỏ đoán tên hàng, lấy kho đầu tiên và tự tạo kho.
- Giữ RBAC owner/accountant, BigDecimal, ngày Việt Nam, mỗi receipt một lô và idempotency.

## 4. Frontend
- Form hiển thị kho nhận từng dòng, OCR chọn kho hiện có; bắt buộc kho khi nhập ngay.
- Xác nhận hiển thị hàng, số lượng, kho nhận; khóa xác nhận khi thiếu kho/đang tải/đang gửi và cho thử tải lại.
- Dùng CSS Modules và endpoint cũ; ma trận cache `/purchases` đã bao phủ inventory/catalog/debts.

## 5. Kiểm chứng và tài liệu
- Regression backend: kho khác nhau, hàng OCR mới, thiếu/sai kho, item ngoài hóa đơn, gửi lặp không cộng lại.
- Frontend: chọn kho trước xác nhận, gửi đúng mapping, OCR kho nhận.
- Chạy backend, Vitest/build/lint, Python unittest, Docker config; đồng bộ hợp đồng API trong docs và references.

## Kết quả kiểm chứng
- Frontend: 63 files / 478 tests PASS (threads pool), build PASS với output tạm vì dist hiện có bị khóa; ESLint 0 errors, 8 warnings tồn tại.
- PurchaseIntegrationTest: 18/18 PASS. Backend toàn bộ: 463 tests, 0 failures, 1 error tại SeedDataIntegrityIntegrationTest (TIMESTAMPTZ không được H2 chấp nhận).
- Python: 49 tests, 1 failure do test kỳ vọng gpt-4o-mini nhưng cấu hình trả gpt-4.1; không sửa Python.
- Docker compose config -q PASS; git diff --check PASS.

