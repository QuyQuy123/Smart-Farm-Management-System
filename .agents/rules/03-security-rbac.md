# Rule 03 — JWT, RBAC và dữ liệu AI

## Nguồn kiểm tra

SecurityConfig + JwtAuthFilter + AccountAuthStateService, annotation controller/service và AppRouter.jsx. [RBAC quickref](../references/rbac-and-messages-quickref.md) tách quyền route khỏi quyền API; không suy quyền API từ sidebar.

## Quy tắc cần giữ

- Ba role duy nhất OWNER/ACCOUNTANT/WORKER (ROLE_FARM_*). JWT stateless, BCrypt 12. AccountAuthStateService có thể thu hồi/cập nhật quyền sau khi token được cấp.
- Worker thao tác chuồng phải qua WorkAssignmentService/BarnResponsibilityService, ngoài phân công trả BARN_NOT_ASSIGNED/MSG51; tài chính canSeeFinance=false → null, cả list/detail/report/AI context.
- Bảo vệ endpoint theo vai trò rõ ràng; một số GET hiện dùng authenticated + scope service thay annotation. Phải đọc cả hai lớp khi review.
- Whitelist hiện tại: /api/auth/**, PUT /api/phone-camera/publish/*, /api/health, /health, /actuator/health và handshake /api/ws/**. STOMP CONNECT vẫn phải JWT; phần còn lại phone-camera chỉ OWNER.
- Hiện authenticationEntryPoint trả 403/MSG06; access denied trả 403/MSG05. FE api interceptor chỉ xử lý unauthorized khi 401. Đây là lệch hợp đồng đã biết, không mô tả auto-logout là đã hoạt động với mọi JWT hết hạn.
- Hóa đơn nhập kho/thanh toán và hóa đơn con giống gắn đàn có bảo vệ MSG39/PURCHASE_FLOCK_LINKED; không xóa lẻ feed/expense từ daily task.

## AI

- AiRbacPolicy có 34 action cấm worker và 32 action cấm accountant; đọc Set hiện hành thay chép danh sách cũ. Kiểm tra cả role khi sinh thẻ lẫn khi thực thi.
- create_area/create_barn qua FarmStructureCommandService chỉ OWNER; lưu nháp theo session, hỏi tên/khu/sức chứa thiếu, không đoán all.get(0).
- AiSecurityGuard: input firewall/scope, context sanitizer trước LLM, output check, HMAC-SHA256 actionToken TTL 5 phút chống replay. Ghi DB cần PendingActionCard và xác nhận; client auto-execute mặc định false và không được dùng như lối tắt bỏ quyền.
- Tách rõ autoSubmitEligible của STT với xác nhận mutation. Tool schemas Python/Java và executor phải đồng bộ; không bịa mặc định số lượng/giá.
- FastAPI dùng X-Internal-AI-Token; DEBUG=true cho phép token cấu hình rỗng, DEBUG=false từ chối. Không đưa secret hoặc dữ liệu tài chính worker vào prompt/log.

## Public messages và tệp

ApiResponse/PublicMessages và userMessages giữ errorCode nhưng hiển thị tiếng Việt không mã MSG/stack trace. Không thay đổi dữ liệu kinh doanh hoặc payload ký số. Upload tối đa 10MB, request 12MB; đường dẫn/storage theo service và quyền tài liệu. Không commit env/local properties/token/media upload.
