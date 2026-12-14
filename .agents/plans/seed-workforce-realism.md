# Bổ sung công nhân và thông tin seed tự nhiên hơn

Yêu cầu: thêm 2 công nhân (tổng 5), email farmshift.com, tên/liên hệ/địa chỉ tự nhiên.
Giữ cấu trúc 2 khu/5 chuồng, đàn/tiền/kho và lịch chăm sóc hiện hành. Dữ liệu vẫn
là mô phỏng, không phải thông tin đã xác minh hoặc email đã gửi.

- Chỉnh generator: 7 tài khoản gồm OWNER/ACCOUNTANT/5 WORKER, tên người và
  đối tác có nghĩa, không lặp nhãn mẫu trong các trường hiển thị; giữ provenance ở header.
- Thêm 1 công nhân mỗi khu, Mía 2 có đội riêng gồm 2 người; luân phiên người
  ghi nhật ký đúng phạm vi và thêm việc giao cho công nhân mới.
- Đồng bộ mọi actor/email, profile/assignment, SQL và phần tài liệu seed hiện hành.
- Kiểm tra generator/khả năng tái lập, test quyền cho 5 worker và toàn bộ JUnit;
  không nạp DB đang sử dụng, không thay auth initializer/service thật.

Đã hoàn thành: sinh lại SQL 2.266 dòng; generator --check, tái lập SQL và kiểm tra lịch sử cả 5 worker pass. Backend mvnw.cmd test: 505 tests, 0 failures/errors/skipped, BUILD SUCCESS. Đồng bộ docs/database.md và context-sync-status; audit_context --check, git diff --check pass. Không nạp database đang sử dụng.
