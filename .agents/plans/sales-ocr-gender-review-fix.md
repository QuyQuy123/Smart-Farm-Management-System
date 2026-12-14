# Sửa OCR còn gộp và dư hai ô trống/mái

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

Nguyên nhân mã nguồn: buildOcrSalesLines từ chối tách khi có bất cứ reviewFields ở số tổng hoặc bất cứ reviewFields ở dòng, kể cả số tổng được xác nhận bởi lượt cân và cờ không liên quan (mã/lồng). _merge_handwriting_check vẫn gắn cờ cần đối chiếu ngay cả khi row_sum xác nhận giá trị.

Sửa phân loại theo bằng chứng dòng: kiểm tra các trường quan trọng (quantity/maleQuantity/femaleQuantity/netWeight), suy số 0 chỉ khi giới còn lại bằng tổng, kiểm tra net với gross-tare nếu đủ và tổng kg/con. Không bỏ qua cảnh báo mâu thuẫn thực tế. Cờ tổng đơn lẻ không vô hiệu bằng chứng dòng khớp. Đầu ra thiếu kg riêng nhưng tổng số giới hợp lệ vẫn tạo dòng Trống/Mái, kg riêng để trống yêu cầu người dùng điền; không chia tổng kg theo tỷ lệ.

Bỏ hoàn toàn hai input Số con trống/Số con mái trên SalesDetailLines. Phân loại nằm ở từng dòng; sửa số con cập nhật cặp giới nội bộ. Dữ liệu thiếu hoặc trái nhau không có nguồn xác định phải chọn đàn hoặc thêm dòng và sửa; bản gốc giữ trong khu đối chiếu.

AI: giá trị có bằng chứng dòng độc lập hỗ trợ không còn bị gắn cờ mâu thuẫn giả. Kiểm thử cả response có reviewFields như ảnh (không chỉ fixture sạch), thiếu số 0/cột phụ mờ, thiếu kg, dòng mixed, chọn sai đàn, số con chỉnh, regression toàn bộ frontend/backend/AI và build/lint.

Kết quả thực chạy 29/11/2026:
- Frontend: 65 files, 529/529 Vitest PASS sau thay đổi cuối (2 workers); 35 kiểm thử tập trung PASS; build Vite PASS tại node_modules/.cache/ocr-gender-final-build. ESLint các file sửa 0 errors, 4 warnings có sẵn ở SalesView.
- AI: 65/65 unittest OK; thêm kiểm thử row corroboration gỡ cờ giả, phục hồi giới từ lượt cân đọc lại qua đường _verify_handwriting thật (provider mock), giữ nguyên và đánh dấu khi hai lần đọc khác giới, không phục hồi nếu kg không khớp. Offline STT/RAG eval --strict PASS, không phải benchmark độ chính xác ảnh OCR.
- Backend regression: 502 tests, 501 PASS, 1 error seed IoT TIMESTAMPTZ/H2 có sẵn, không sửa backend trong tác vụ này. Compose config/diff --check PASS.
- Chrome fixture sử dụng SalesView thực + response có reviewFields giống ảnh: vẫn 2 dòng đúng 300/560kg và 300/520kg, không còn hai input trống/mái. Đã kiểm tra desktop/mobile, không gọi Vision thật/ghi dữ liệu production. Không tìm thấy AI service local lắng nghe port 8000 để khởi động lại; cần chạy bản AI mới và quét lại phiếu ở môi trường người dùng.
