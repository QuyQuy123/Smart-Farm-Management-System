# OCR bán hàng cùng trải nghiệm nhập hàng

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

Đối chiếu PurchasesView: mở hộp thoại rộng, ảnh gốc trái và bản nháp chỉnh sửa phải, footer lưu cố định, cảnh báo nháp luôn có. Dòng chi tiết là nơi chính để sửa số con/kg/giá; lượt cân gốc thu gọn để đối chiếu khi cần. CSS theo kích thước pane, không chỉ viewport để không ép 5 cột vào nửa màn hình.

Từ weighings đã được OCR đọc, chỉ gộp theo giới tính nếu từng lượt đều đủ số con, trống/mái, net kg, chỉ một giới, không có reviewFields và tổng các lượt khớp số tổng của phiếu. Cộng kg bằng số nguyên gram; không phân kg theo tỉ lệ số con. Mỗi dòng chỉ tự chọn đàn nếu có duy nhất đàn ACTIVE đúng giới và đủ tồn. Dòng gộp/thiếu bằng chứng giữ nguyên để đối chiếu; không tự đoán đàn hay kg.

Giữ API items đã triển khai, ảnh gốc chỉ lưu khi xác nhận, lỗi/nháp/abort/idempotency giữ nguyên. Test mẫu 6 lượt = 300 trống/560kg + 300 mái/520kg, sửa lượng của dòng một giới giữ đúng phân loại, phiếu trộn giới hoặc lệch tổng không tự tách, modal nháp không đóng ngoài ý muốn, đổi phiếu không giữ dòng cũ. Chạy Vitest/build/lint, backend và AI regression, compose; kiểm tra Chrome desktop/mobile.

Kết quả thực chạy 29/11/2026:
- Vitest sau thay đổi cuối: 65 files, 527/527 PASS (toàn bộ suite, fileParallelism=true, maxWorkers=2); build Vite PASS trong node_modules/.cache/ocr-review-verified-build. Kiểm thử tập trung 33/33; ESLint các JS/JSX chạm tới 0 errors, 4 warnings có sẵn ở SalesView.
- Backend regression: 502 tests, 0 failures, 1 error có sẵn tại SeedDataIntegrityIntegrationTest do TIMESTAMPTZ seed IoT/H2; 501 ca còn lại qua, gồm toàn bộ 40 kiểm thử bán hàng. Backend/AI không đổi nguồn trong tác vụ này.
- AI regression 60/60 unittest OK, OPENAI_MODEL=gpt-4o-mini. Compose config và diff --check qua.
- Chrome thật: mở form thực và upload file qua capture với dịch vụ mock trong fixture bị gitignore; xác nhận modal, hai dòng 560kg/520kg, layout desktop 1600px và mobile 420px, footer nhìn thấy, nguồn/giá không bị ép cột. Bảng gốc có scroll ngang riêng, nằm trong details thu gọn. Không gọi Vision thật hoặc ghi dữ liệu production. Ảnh tại node_modules/.cache/ocr-review-desktop.png và ocr-review-mobile-lines.png.
- Tất cả ở dòng OCR tự phân bổ theo giới lấy đúng tồn cùng giới, không cộng tồn giới khác; ca này được bổ sung vào suite.
