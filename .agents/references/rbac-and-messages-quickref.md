# RBAC và thông báo — đối chiếu code hiện hành

Nguồn: [AppRouter](../../frontendFarmShift/src/router/AppRouter.jsx), [SecurityConfig](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SecurityConfig.java), [AiRbacPolicy](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AiRbacPolicy.java), controller/service từng miền. Route và API là hai hợp đồng riêng.

## Quyền route frontend

OWNER_ONLY = OWNER; FINANCE_ROLES = OWNER + ACCOUNTANT; FARM_ROLES = OWNER + WORKER; ALL_ROLES = cả ba. Vai trò đầy đủ ROLE_FARM_OWNER/ROLE_ACCOUNTANT/ROLE_FARM_WORKER.

| Route | Allowed roles/redirect hiện hành |
| :--- | :--- |
| / và /worker-dashboard | HomeRoute: worker về /today-tasks, vai trò khác Dashboard |
| /dashboard, /purchases, /sales, /reports | FINANCE_ROLES |
| /areas, /areas/:id, /barns, /today-tasks, /journal | FARM_ROLES; accountant không vào route này |
| /barns/:id, /cycles/history, /inventory, /transfers, /internal-stock | ALL_ROLES; worker thấy tài chính đã mask và dữ liệu theo scope API |
| /account, /catalog-settings, /breeding-settings, /general-settings, /iot | OWNER_ONLY |
| /notifications, /profile | ALL_ROLES; alias dùng GeneralSettingsView/AccountView, không suy quyền từ route OWNER khác cùng view |
| /work-assignments | Redirect /today-tasks?view=assign; route đích kiểm tra quyền |
| /phone-camera | Public publisher; API quản lý ghép cặp OWNER, PUT publish theo token công khai |

Alias còn lại xem AppRouter; sidebar ẩn không đồng nghĩa endpoint bị cấm. Demo không đăng nhập chỉ non-production; không biến demo thành quyền sản phẩm.

## Quyền API cần giữ

- SecurityConfig bắt JWT ngoài whitelist; annotation controller + service scope là căn cứ. GET không có annotation không tự đồng nghĩa public vì anyRequest.authenticated và có thể còn scope service.
- Worker: BarnService/WorkAssignmentService/BarnResponsibilityService kiểm tra chuồng được giao, BARN_NOT_ASSIGNED/MSG51; canSeeFinance=false → null ở DTO, không chỉ ẩn cột UI.
- API purchases/debts/sales/suppliers/customer contacts chủ yếu OWNER/ACCOUNTANT, đọc annotation từng method. Cấu trúc khu/chuồng và chương trình OWNER khi ghi; CycleController có endpoint đọc cho ba role nhưng worker phải scope.
- Internal stock: GET/voucher theo scope và mask finance; mutation OWNER/ACCOUNTANT. Inventory worker có route đọc; đừng chặn route chỉ vì quickref cũ từng viết không được vào.
- BarnCameraController GET authenticated + scope BarnService, PUT OWNER; IotEventController GET/POST authenticated + scope, 5 dòng/page.
- Phone-camera API ngoài PUT publish chỉ OWNER tại SecurityConfig. STOMP handshake whitelist, CONNECT vẫn xác thực JWT.
- Authentication entrypoint hiện **403 MSG06**; forbidden **403 MSG05**. api.js chỉ phát unauthorized/clear token khi **401**; lệch này là phát hiện chưa sửa, không cam kết auto-logout cho mọi expired JWT.

## AI action policy

AiRbacPolicy hiện có 34 action cấm WORKER và 32 action cấm ACCOUNTANT; đọc Set.of để có tên/alias đầy đủ, không chỉ chặn trên tên tool. create_area/create_barn chỉ OWNER qua FarmStructureCommandService và thẻ HMAC theo session. Accountant không có các lệnh nhật ký trực tiếp chỉ vì được xem tài chính.

Python agent_tools.py: 12 core tools, 6 read/6 write; OWNER 12, ACCOUNTANT 6 read, WORKER 9 (loại financial + create_area/create_barn). Java schema/executor phải cùng policy; role do server xác thực. Người dùng tự nói mình là chủ trại không thay quyền.

Mutation: requiresConfirmation, actionId/actionToken HMAC-SHA256, TTL 5 phút, chống replay, preflight + kiểm tra transaction thật. Tự gửi STT không phải xác nhận. Client auto-execute mặc định false; test legacy cấu hình khác không đổi chính sách sản phẩm.

## Nội dung public và mã máy

[systemMessages](../../frontendFarmShift/src/constants/systemMessages.js) và [SYSTEM_MESSAGES](../../docs/SYSTEM_MESSAGES.md) giữ MSG01–MSG60. Mã errorCode/messageCode giữ nguyên; câu người dùng thấy tiếng Việt và không có mã nội bộ.

- Backend: PublicMessages + ApiResponse và GlobalExceptionHandler chuẩn hóa message/validation, lỗi kỹ thuật dùng fallback an toàn.
- FE: userMessages.js (toUserMessage/stripMessageCodes/normalizeResponseMessages/normalizeApiError), vietnameseValidation.js, AppErrorBoundary; service worker dùng public/notificationMessages.js.
- Không normalize tên khách/sản phẩm/note kinh doanh hay pendingAction/actionContext/parameters/payload đã ký.
- MSG05 quyền; MSG06 phiên; MSG07 input; MSG22 cảm biến stale; MSG27 tồn; MSG30 nháp; MSG31 net/gross/tare; MSG34 ngưỡng IoT; MSG38 advisory thú y; MSG39 chứng từ quyết toán; MSG51 chuồng được giao; MSG55 cần đối chiếu; MSG60 catalog xác nhận và action RBAC worker có thông điệp riêng trong AiRbacPolicy.
- MSG28/MSG53 còn trong catalog lịch sử, không phục hồi expiry_date/lot_number để kích hoạt lại.

Không chép nguyên thông điệp vào nhiều bảng reference: nội dung chính xác/placeholder lấy từ catalog và hàm hiện hành, tránh một quickref sai làm đổi câu trả lời nghiệp vụ.
