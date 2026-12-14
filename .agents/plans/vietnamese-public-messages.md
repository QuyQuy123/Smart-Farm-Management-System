# Thông báo tiếng Việt, ẩn mã nội bộ

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

## Phạm vi và tham chiếu
Theo yêu cầu người dùng, chuẩn hóa toàn bộ thông báo/lỗi hiển thị trong frontend và API backend; tham chiếu docs/SYSTEM_MESSAGES.md, docs/DESIGN.md và bốn rules. Giữ errorCode/messageCode và log kỹ thuật, không hiển thị mã MSG trong nội dung người dùng.

## Dữ liệu và backend
Không đổi schema, endpoint, RBAC hoặc cache prefix. Việt hóa chuỗi public trong controller, service và validation. Chuẩn hóa ApiResponse.message (kể cả builder), lỗi validation từng trường, lỗi Spring và lỗi bảo mật trước controller. Giữ thông tin chi tiết nghiệp vụ tiếng Việt; lỗi kỹ thuật chưa biết dùng lời nhắn tiếng Việt an toàn.

## Frontend
Hàm dùng chung cho thông báo, lỗi mạng/thư viện và bỏ mã trong ngoặc/prefix. Áp dụng tại API interceptor, cache đọc lại, toast, lịch sử thông báo, thông báo đẩy và những nơi hiển thị trực tiếp. Không sửa tên khách hàng/sản phẩm/nội dung người dùng. Việt hóa validation HTML native và màn hình lỗi render.

## Kiểm chứng và tài liệu
Test mã MSG đơn/lồng/multiple, giữ số liệu chi tiết, mã nội bộ còn nguyên, lỗi tiếng Anh và lỗi chưa biết, lỗi mạng/HTTP, lỗi từng trường, toast/lịch sử/push, validation native. Chạy backend, frontend, lint/build, AI unittest và compose. Đồng bộ quy tắc trong docs/SYSTEM_MESSAGES.md; ghi rõ lỗi baseline nếu có.

## Kết quả sau chỉnh sửa cuối
- Frontend: 64 file/503 test pass; gồm kiểm tra payload AI có chữ ký không thay đổi khi loại mã ở bản hiển thị.
- Backend: 485 test, 0 failures, 1 error ở SeedDataIntegrityIntegrationTest do TIMESTAMPTZ/H2 trong seed IoT có sẵn. 484 test còn lại pass, gồm unit/integration mới về nội dung public và toàn bộ auth/validation/kho/bán hàng.
- ESLint: 0 errors trên toàn bộ file JavaScript/JSX đã sửa, 31 warnings; production build thành công với outDir node_modules/.cache/messages-final-build vì dist/assets mặc định bị khóa.
- AI unittest: 49/49 pass với OPENAI_MODEL=gpt-4o-mini; docker compose config -q và git diff --check pass.
- Không đổi schema, endpoint, role, signature, messageCode/errorCode. Chỉ bổ sung nội dung JSON tiếng Việt cho security errors trước controller và xử lý status framework đúng loại lỗi.
