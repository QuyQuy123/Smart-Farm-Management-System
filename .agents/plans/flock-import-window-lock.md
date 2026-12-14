# Kế hoạch thay đổi FarmShift

## 1. Phạm vi
Khóa nhập mua đàn khi hôm nay > firstImportDate + 3 ngày; tính cả đàn mua đã lưu trữ để không mở lại hạn. Giữ các thay đổi trước trên working tree.
## 2. Schema/dữ liệu
Không đổi schema/seed. Tận dụng metrics.firstImportDate/importDeadline hiện có.
## 3. Backend
FlockService kiểm tra ngày hiện tại trước mutation trong khóa chuồng hiện có; giữ kiểm tra cửa sổ ngày nhập cũ. Clock mặc định Asia/Bangkok, điều khiển clock chỉ trong fixture test lịch sử; test mới gọi API với thời gian thực để chặn backdate.
## 4. Frontend
BarnDetailView disable Nhập đàn + giải thích khi hết hạn; cập nhật khi qua ngày và chặn modal đã mở trước hạn khi lưu sau hạn. Giữ pending và phân quyền.
## 5. Kiểm chứng
Biên ngày +3 còn mở, +4 đóng, chưa có đàn còn mở; không lách ngày nhập cũ; rollback không thêm đàn/hóa đơn. Vitest toàn bộ, build, eslint file sửa, Maven toàn bộ, diff/audit. Hoàn tất triển khai và kiểm chứng trên mã nguồn.


## Kết quả kiểm chứng
- mvnw.cmd test: 513 tests, 0 failures/errors/skipped; profile test/H2, Java 25 target 21. Exit 0, BUILD SUCCESS; process đã đóng.
- Fixture lịch sử của CycleIntegration/DailyPlan/FlockPurchaseInvoice mô phỏng importClock đúng ngày nghiệp vụ rồi khôi phục clock ngay trong finally. Hai test mới gọi API trực tiếp với clock thật, xác minh +3 mở/+4 đóng và không nhập lùi sau hạn.
- Lần Vitest đầu có 1 failure locator quá rộng sau đổi fixture sang lứa trong hạn; đã sửa locator riêng lỗi ngày nhập và thêm regression form mở qua ngày. Chạy lại toàn bộ trên source cuối exit 0: 65 files, 539/539 tests pass, 0 failures (269,10 giây).
- ESLint BarnDetailView và barnDetail.test: exit 0, không warning/error.
- npm run build: EPERM dist/assets (exit 1). Build source cuối sang ../.agents/tmp/flock-lock-build: exit 0.
- audit_context --write/--check và git diff --check: exit 0.
- Không đổi schema, seed, quyền, cache prefixes hoặc chức năng chuyển đàn. Chưa kiểm tra trình duyệt, chưa khởi động lại ứng dụng đang dùng.

- Sau sửa câu thông báo hạn ngày cho rõ, chạy lại CycleIntegrationTest trên source cuối: exit 0, 17/17 tests pass. Không đổi backend sau lần kiểm tra này.

- Review cuối: khóa cả nút/handler/validation modal và API trong khóa chuồng; không đổi signed payload/AI, quyền, tiền hoặc chứng từ; ngày đầu+3 còn mở, +4 đóng, mốc đầu không mất khi đàn lưu trữ. Không còn bước code hoặc kiểm chứng trong phạm vi.

## Chỉnh giao diện theo phản hồi
Rút thông báo thành “Đã hết thời gian nhập thêm đàn.”, giảm cỡ chữ và thêm lề; nút khóa đổi nền/viền/chữ xám, không đổi màu khi hover. Kiểm chứng lại barnDetail.test 19/19 pass, ESLint exit 0; build chuẩn vẫn EPERM dist/assets. Không sửa logic khóa/backend.
