# Xuất bán theo lứa và đàn

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

## 1. Phạm vi và tham chiếu
Sửa SalesOrderService và SalesView theo yêu cầu người dùng; tham chiếu docs/database.md, docs/DESIGN.md, docs/weight-slip-ocr.md và bốn rules. Giữ API cycleId (nhận thêm alias batchId), bổ sung flockId tùy chọn. Không đổi endpoint, RBAC hoặc OCR.

## 2. Dữ liệu
Lưu sales_order_id trên từng FlockMovement để hoàn trả đầy đủ khi sửa đơn; giữ movement_id cũ làm liên kết biến động đầu tiên, tương thích dữ liệu cũ. Mở rộng SalesOrderSchemaUpgrade idempotent và đồng bộ docs/database.md, docs/insert_data.txt.

## 3. Backend
Khóa chuồng và các đàn theo thứ tự nhập/ID; kiểm tra tổng tồn ACTIVE trước khi trừ. Có flockId thì chỉ chọn đúng đàn trong lứa. Phân bổ số con và khối lượng bằng BigDecimal, phần dư làm tròn ở biến động cuối để giữ tổng kg/doanh thu. Hết tồn thì đóng lứa; hoàn trả khi sửa đơn mở lại lứa. Không tạo đàn giả để bù tồn.

## 4. Frontend
Chọn lứa rồi chọn đàn hoặc xuất gộp, lấy đàn từ GET /cycles/{id} hiện có. QuantityInput dùng tồn của phạm vi đang chọn. Nhập tay kg/giá và lưu không cần phiếu cân; OCR mặc định xuất gộp. Giữ cache/STOMP theo các prefix hiện có.

## 5. Kiểm chứng
Unit test bán hết nhiều đàn, vượt tổng tồn, chỉ bán một đàn, vượt tồn đàn, sai lứa, phân bổ khối lượng và hoàn trả khi sửa đơn. Frontend test chọn đàn/Tất cả/lưu tay và xuất gộp; chạy toàn bộ backend, frontend test/build/lint, AI unittest và compose config theo AGENTS.md.

## Kết quả
- Backend tập trung sau lần sửa cuối: 23/23 (SalesOrderServiceTest, SalesInvoiceIntegrationTest, SalesWeightSlipIntegrationTest).
- Backend toàn bộ: 477 test, 0 failures, 1 error tại SeedDataIntegrityIntegrationTest do cú pháp TIMESTAMPTZ trong seed IoT có sẵn; SQL của seed không thay đổi, chỉ thêm comment mô tả cột mới.
- Frontend toàn bộ: 63 file/486 test pass; chạy lại 10 test form sau chỉnh sửa cuối đều pass. ESLint 0 errors, 4 warnings có sẵn.
- Build qua với outDir node_modules/.cache/sales-allocation-build; outDir mặc định lỗi EPERM vì dist/assets bị khóa.
- AI: 49 test pass khi OPENAI_MODEL=gpt-4o-mini (môi trường mặc định gpt-4.1 làm một test kỳ vọng model mặc định thất bại). Docker compose config -q pass.
