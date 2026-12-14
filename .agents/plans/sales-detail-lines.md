# Chi tiết xuất bán nhiều dòng

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

Giữ một lứa ở đầu đơn, thay bộ số liệu đơn bằng các dòng Đàn/Số con/Kg/Đơn giá/Thành tiền, thêm/xóa dòng như mua hàng. Mỗi dòng giữ lựa chọn cả lứa hoặc đàn cụ thể; số trống/mái OCR vẫn được đối soát ở từng dòng. Không tự suy kg theo giới từ phiếu.

API thêm items tùy chọn, giữ request cũ một dòng. Backend tính tổng số con/kg và tổng tiền từ dòng bằng BigDecimal; đơn giá tổng hợp chỉ để tương thích. Lưu items dưới JSONB trong sales_orders qua runner idempotent, không thêm bảng. Lập toàn bộ phân bổ dưới khóa chuồng/đàn trước khi ghi, kiểm tra tồn cộng dồn kể cả trùng đàn/cả lứa. Sửa đơn hoàn lại mọi phân bổ rồi áp dụng mới trong cùng transaction. Giá từng biến động bằng giá dòng. In hóa đơn hiển thị từng dòng.

Nâng total_weight thành NUMERIC(19,3), kiểm tra scale trong information_schema trước khi ALTER để không làm mất kg thập phân thứ ba và không ALTER lại DB đã đạt chuẩn. Đơn nhập tay không tự tạo phân loại ẩn chỉ vì người dùng chọn đàn một giới; đơn cũ chưa liên kết lứa vẫn sửa bằng request một dòng cũ.

Kiểm chứng: nhiều dòng giá khác nhau, chọn lặp đàn/cộng dồn quá tồn, trộn cả lứa với đàn cụ thể, rollback sửa đơn lỗi, persistence JSONB, thêm/xóa dòng UI, tất cả theo tồn còn lại, sửa/lưu và OCR cũ. Chạy backend/frontend toàn bộ, build/lint, AI regression và compose; ghi riêng lỗi seed IoT H2 có sẵn nếu còn.

Kết quả 29/11/2026 sau chỉnh sửa cuối:
- Frontend: 65 files, 519/519 Vitest PASS; build Vite thành công trong node_modules/.cache/sales-lines-final-build. ESLint 0 errors, 5 warnings có sẵn (SalesView/SalesInvoiceTemplate).
- Backend: toàn bộ 502 test, 0 failures, 1 error có sẵn ở SeedDataIntegrityIntegrationTest (seed IoT dùng TIMESTAMPTZ không tương thích H2); 501 test còn lại qua. Ba lớp bán hàng 40/40 PASS, gồm kiểm tra rollback ngoài transaction test, giữ chi tiết JSONB/giá dòng/kg ba số khi reload.
- AI regression: 60/60 unittest OK. docker compose config -q và git diff --check qua.
- Kiểm tra Chrome thật với component thực ở desktop 1440px và mobile 420px; mobile không có phần tử vượt viewport. Ảnh trong node_modules/.cache/sales-lines-desktop.png và sales-lines-mobile.png. Không sửa dữ liệu production.
- Kiểm tra SQL nâng scale 2->3 hai lần trên H2: giữ 12.55 thành 12.550, metadata scale=3; runner chỉ ALTER khi scale cũ <3.
