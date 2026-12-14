# OCR bán hàng theo mẫu cân 7 cột

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

## 1. Phạm vi
Theo yêu cầu người dùng và câu trả lời: trừ đúng số trống/mái vào các đàn tương ứng; chưa xác định được phải chọn lại. Tham chiếu public/phieu_can/mau_ban.html, docs/weight-slip-ocr.md, docs/database.md và bốn rules.

## 2. Schema
Bổ sung sales_orders.male_quantity/female_quantity nullable qua SalesOrderSchemaUpgrade hiện có để lưu lựa chọn khi sửa đơn. Giữ movement_id và sales_order_id của các phân bổ cũ. Đồng bộ docs/database.md và insert_data.txt; không thêm endpoint/role/bảng.

## 3. AI và backend
- Nhận đúng thứ tự Mã cân/Bì, Số lồng, Cân cả lồng, Cân thực tế, Số con, Trống, Mái. Tách mã/bì, không đếm mã in sẵn hoặc suy số con từ số lồng.
- Bổ sung maleQuantity/femaleQuantity, hasGenderColumns; đối soát số con = trống + mái, gross - tare = net, tổng từng lượt/khối tổng kết bằng Decimal. Chỉ suy giá trị khi đủ dữ kiện toán học, không đoán chữ viết tay hoặc số còn thiếu; giữ null/reviewFields/cảnh báo tiếng Việt.
- API đơn bán bổ sung counts tùy chọn (cặp đầy đủ, >=0, cộng đúng quantity). Xuất gộp có counts chỉ lấy các đàn ACTIVE MALE/FEMALE tương ứng, theo ngày nhập/ID; không tự lấy đàn MIXED. Người dùng có thể chọn rõ một đàn MIXED; chọn MALE/FEMALE phải tương thích counts. Khóa và preflight đủ tồn trước khi trừ, giữ hoàn trả các phân bổ khi sửa.

## 4. Frontend
Hiển thị bảng lượt cân 7 cột đối chiếu mẫu, tổng kg/số lồng/trống/mái và ô sửa số trống/mái dùng QuantityInput. Lứa phải khớp duy nhất, không tự lấy chuồng/lứa đầu tiên. Nếu OCR mẫu mới thiếu phân loại thì yêu cầu điền/đối chiếu hoặc chọn đàn cụ thể. Giữ nhập tay, OCR bản nháp, bản gốc, idempotency và các prefix cache/STOMP cũ.

## 5. Kiểm chứng
AI: mã/bì ghép, 22 dòng trống, dấu phẩy/chấm, đủ/thiếu/sai số giới tính, net/summary, không tự bịa dữ kiện, ảnh/PDF. Backend: nhiều đàn cùng giới, vượt tồn giới tính dù tổng đủ, MIXED không tự trừ, chọn đàn và sửa đơn. Frontend: bảng đối chiếu, counts gửi đúng, thiếu/sai tổng bị chặn, lứa mơ hồ cần chọn, giữ luồng cũ. Chạy toàn bộ các suite/build/lint, compose và eval liên quan; không gọi Vision thật/tốn phí khi không có ảnh phiếu đã điền do người dùng cung cấp.

## 6. Kết quả thực chạy 29/11/2026
- Backend tập trung: 34/34 PASS (SalesOrderServiceTest, SalesInvoiceIntegrationTest, SalesWeightSlipIntegrationTest). Toàn bộ: 496 test, 0 failures, 1 error có sẵn tại SeedDataIntegrityIntegrationTest do H2 không parse TIMESTAMPTZ của seed IoT; 495 test còn lại qua.
- Frontend sau chỉnh sửa cuối: 65 files, 513/513 PASS; build Vite thành công tại node_modules/.cache/ocr-template-final-build (dist mặc định bị khóa bởi tiến trình Windows). ESLint các JS/JSX của tác vụ: 0 errors, 4 warnings có sẵn ở SalesView.
- AI sau chỉnh sửa cuối: 60/60 unittest OK, OPENAI_MODEL=gpt-4o-mini. Offline eval --strict PASS (STT/RAG hiện hành; không phải đánh giá độ chính xác OCR ảnh thật).
- docker compose config -q và git diff --check qua. Chưa gọi Vision thật/đánh giá phiếu viết tay đã điền; không có ảnh mẫu thực tế từ người dùng.
