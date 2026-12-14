# implement-spec — Triển khai đặc tả theo hiện trạng

1. Đọc yêu cầu/spec mục tiêu, AGENTS và bốn rules; đối chiếu code với docs miền. Không lấy spec archived/plans cũ làm công việc mới. Nếu phạm vi thay đổi giữa chừng, cập nhật kế hoạch.
2. Ghi kế hoạch đủ để review theo [template](../plans/PLAN_TEMPLATE.md), kiểm tra [pre hook](../hooks/pre-implementation.md). Không tạo bước chờ duyệt mới cho thao tác đã được giao/có thể hoàn tác.
3. Triển khai đúng miền: transaction/BigDecimal/VN_ZONE, runner idempotent khi đổi schema, RBAC role+scope+finance, FIFO/undo; AI xác nhận HMAC và OCR nháp. Cấu hình/table count theo source inventory.
4. UI dùng CSS Modules/shared inputs/formatters, nút pending và dirty modal, messages tiếng Việt giữ payload nghiệp vụ; cache và STOMP đúng prefix endpoint thực.
5. Test hành vi/rollback/lỗi quan trọng, không tạo test chỉ phản chiếu implementation. Áp dụng [verify-all](verify-all.md) theo phạm vi, [sync-docs](sync-docs.md), [post hook](../hooks/post-implementation.md).
6. Báo kết quả thực tế và phần hạn chế; không tự commit/merge/publish/nạp database. Chỉ archive spec khi công việc yêu cầu đã hoàn tất và kiểm chứng tương ứng đạt.
