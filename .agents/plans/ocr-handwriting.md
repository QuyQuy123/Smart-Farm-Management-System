# OCR chữ viết tay trên phiếu cân bán hàng

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

- Yêu cầu: cải thiện ảnh chụp có bóng, xiên phối cảnh và chữ viết tay; không suy đoán năm hoặc người mua.
- Tham chiếu: docs/weight-slip-ocr.md, docs/SYSTEM_MESSAGES.md (MSG55), docs/DESIGN.md.
- Phạm vi: AI OCR bán hàng, hiển thị cảnh báo trong SalesView, kiểm thử và tài liệu. Giữ thay đổi DateInput hiện có.
- Không đổi schema, API ghi đơn, RBAC hoặc cache. OCR tiếp tục chỉ trả bản nháp.
- Xử lý ảnh: giữ màu mực, sửa phối cảnh khi tìm thấy biên giấy đủ chắc chắn, crop riêng đầu phiếu/tổng kết/bảng cân; giữ ảnh gốc để đối chiếu.
- Đọc kiểm tra: thêm một lượt đọc độc lập có giới hạn thời gian cho ảnh chụp khó hoặc trường mâu thuẫn; không truyền đáp án lần đầu vào lượt kiểm tra.
- Hậu kiểm: Decimal cho tổng dòng; không tự thay năm hoặc tên. Trường bất đồng không có bằng chứng đối chiếu được để trống và đánh dấu reviewFields.
- Frontend: MSG55 và highlight trường cần kiểm tra, không thay ngày thiếu bằng ngày hiện tại.
- Kiểm chứng: unit test hình học, hợp đồng ảnh nhiều trang, đọc độc lập và mâu thuẫn; frontend test cảnh báo/ngày; benchmark lại ZIP, thêm ảnh biến dạng mô phỏng (không coi là ảnh chụp thật), verify-all phù hợp phạm vi.
- Giới hạn: chưa có file ảnh chụp gốc trong screenshot để chấm độ chính xác đúng trường hợp người dùng.
