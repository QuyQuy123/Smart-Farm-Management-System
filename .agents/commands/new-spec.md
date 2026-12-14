# new-spec — Soạn đặc tả FarmShift

Đích `.md/<FEATURE>_SPEC.md`; đọc danh sách file thực thay vì tin một link cũ trong index. Giữ tên/file hiện có nếu người dùng yêu cầu cập nhật spec.

- Ghi vấn đề, phạm vi, hành vi hiện tại, hành vi cần đạt, các giả định chưa xác nhận và tiêu chí chấp nhận có thể kiểm tra.
- Đối chiếu entity/runner/controller/service với docs miền; schema mặc định ddl-auto=none nên bổ sung migration idempotent khi cần. Đếm cả bảng JDBC/collection/join.
- Ghi API role, scope chuồng, tài chính ẩn, cache/STOMP, transaction và cách hoàn tác. Nếu không đổi schema/API/UI thì ghi gọn, không ép điền phần không liên quan.
- Không phục hồi thành phần đã loại bỏ trong AGENTS. Không dùng dữ liệu seed cũ hoặc liều thuốc tự đặt làm căn cứ nghiệp vụ.
- Chia phần đã biết với điểm cần hỏi; tiếp tục việc độc lập khi chờ thông tin. Không tạo yêu cầu approval ngoài phạm vi đã được giao.
- Test dựa trên hành vi: số dư kho/đàn/tiền, quyền, failure/rollback và UI cần thiết; lệnh theo [verify-all](verify-all.md).
- Sau triển khai/kiểm chứng, chuyển spec hoàn tất vào .md/archived_specs và cập nhật index; spec pending không ghi thành hiện trạng đã có.
