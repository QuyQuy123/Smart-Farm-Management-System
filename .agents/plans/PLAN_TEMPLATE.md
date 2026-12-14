# Kế hoạch thay đổi FarmShift

## 1. Yêu cầu và phạm vi

- Vấn đề/hành vi cần đạt; yêu cầu mới nhất và phần không thuộc tác vụ.
- Nguồn code/docs/spec cần đối chiếu; giả định còn thiếu; trạng thái working tree.
- Các tầng bị tác động. Chỉ ghi phần thiết kế dưới đây khi liên quan, không điền phần mẫu thành khẳng định đã có.

## 2. Schema, dữ liệu và migration

- Bảng/cột/index/constraint thay đổi; runner idempotent; rollback/compatibility.
- Entity/collection/join/JDBC tương ứng; seed/generator/TRUNCATE/sequence cần đồng bộ.
- Cách kiểm chứng cô lập, không nạp database đang dùng ngoài phạm vi được giao.

## 3. Backend/AI

- API/method, role, scope worker/finance null; transaction/khóa/batch.
- Số học BigDecimal/Decimal/HALF_UP, VN_ZONE, FIFO/undo, cám mở/phân bổ bán hàng.
- AI/OCR nếu liên quan: schema/executor, context, HMAC/TTL/replay, provider/fallback, nháp review.

## 4. Frontend/realtime

- Route/component, shared inputs/formatters, CSS Modules, pending/dirty modal.
- Nội dung public tiếng Việt nhưng giữ dữ liệu/payload có chữ ký.
- INVALIDATION_MATRIX, hook realtime, broadcast/ngoại lệ và tương thích dữ liệu cũ.

## 5. Kiểm chứng và đồng bộ

- Happy path và negative/rollback/quyền phù hợp với rủi ro; không test chỉ khớp câu chữ.
- Các lệnh verify-all thực sự áp dụng; đối chiếu nguồn/link/skill cho docs-only.
- Kết quả sau lần sửa cuối: command/exit code/pass-fail/config, phần chưa kiểm tra và lỗi baseline.
- Tài liệu cần đồng bộ; trạng thái hoàn tất/pending. Không ghi hoàn thành hoặc archive spec khi còn tiêu chí bắt buộc chưa đạt.
