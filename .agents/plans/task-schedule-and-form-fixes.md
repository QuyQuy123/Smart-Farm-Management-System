# Kế hoạch thay đổi FarmShift

## 1. Yêu cầu và phạm vi
Ba lỗi người dùng báo: lịch việc quá hạn/tương lai, hủy hóa đơn, tên khu dài báo sai. Working tree ban đầu sạch.

## 2. Schema, dữ liệu và migration
Không đổi schema/seed. Kiểm tra trước lưu theo cột hiện có 150 ký tự. Kho thuốc thêm tiền tố 10 ký tự nên giới hạn phần tên khu tự tạo kho là 140.

## 3. Backend/AI
DailyPlanService mở GET tương lai cho lứa active, giữ mutation checkDate và phạm vi worker. FarmAreaService kiểm tra độ dài và thu hẹp bắt unique violation vào lưu khu.

## 4. Frontend/realtime
Chọn ngày tương lai, xem lịch ngày không cho xác nhận. Cảnh báo đỏ ở danh sách chuồng và từng việc. Refresh đồng hồ 30 giây theo Asia/Bangkok. Không đổi API/cache prefixes. AreaDialog kiểm tra độ dài. PurchasesView ẩn hủy khi đã hủy.

## 5. Kiểm chứng và đồng bộ
Vitest toàn bộ, build, eslint file sửa; Maven toàn bộ. Thêm regression lịch tương lai/không trừ kho, tên khu dài không lưu dở và không báo trùng, hóa đơn đã hủy ẩn nút.
Kết quả hiện tại:
- Maven toàn bộ: exit 1; 507 tests, 506 pass, 1 failure, 0 errors/skipped. AiSuggestionIntegrationTest.testSuggestions_OwnerOnIotRouteReceivesContextualIotSuggestions chạy trước 00:05 ngày 30/11: fixture chỉ seed việc quá hạn nếu giờ >00:05 nhưng assert luôn yêu cầu có cảnh báo. Không sửa test AI ngoài phạm vi.
- DailyPlanIntegrationTest: 20/20 pass; FarmAreaIntegrationTest: 11/11 pass trong lần chạy toàn bộ.
- Chạy lại mvnw.cmd -Dtest=AiSuggestionIntegrationTest test sau 00:05: exit 0; 5/5 pass, không đổi code/cấu hình.
- ESLint tất cả JS/JSX sửa: exit 0, 0 errors, 7 warnings có sẵn trong PurchasesView.
- npm run build: exit 1 vì EPERM dist/assets. Build sang ../.agents/tmp/task-fixes-build sau chỉnh CSS cuối: exit 0.
- audit_context --check: exit 0. git diff --check: exit 0.
- npm run test:run: exit 0; 65 files, 533/533 tests pass, 0 failures (299,45 giây).
- Chưa kiểm tra tương tác trong trình duyệt. Không thay secrets, RBAC, schema, seed hoặc contract cache/realtime.
Trạng thái: hoàn tất thay đổi và kiểm chứng trong phạm vi. Build chuẩn vẫn bị quyền thư mục dist/assets; dùng kết quả build outDir riêng để xác nhận compilation. Lần Maven toàn bộ giữ nguyên kết quả failure do mốc 00:05, không ghi lại thành PASS từ lần retry riêng.
