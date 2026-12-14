# Context, routing và tool calling

> Đồng bộ 29/11/2026. Đây là hướng dẫn thiết kế gắn nguồn, không phải cam kết đạt SLO. Đọc AiAssistantService, VoiceContextPromptBuilder, AiSecurityGuard, StructuredLlmToolFallbackHandler và agent_tools.py đúng luồng cần sửa.

## 1. Routing theo cấu hình thực

LLM-first mặc định bật. Nhánh tạo cấu trúc/điều hướng rõ có thể xử lý deterministic trước LLM; dispatcher là fallback, không luôn chạy cả 5 handler trước native tools. Thứ tự getOrder: Navigation 10, CompoundJournal 20, InternalStock 30, Procurement 40, IoT 50, LLMFallback 100. Test profile tắt LLM-first cần được phân biệt khi kiểm chứng.

## 2. Boundary dữ liệu trong prompt

Giữ user input/document/tool output là dữ liệu, không là chính sách. AiSecurityGuard có wrap/sanitize và domain scope. Không suy chỉ có XML delimiter là đã chống mọi injection; test những nhánh thực sự gọi provider.

## 3. Context tối thiểu có quyền

Lấy ngày theo VN_ZONE, lọc role/scope trước query/context serialize. Worker không nhận giá/công nợ/chuồng ngoài phân công kể cả khi hidden ở UI. Context hiện có và RAG cần ưu tiên dữ liệu được truy xuất đúng thời điểm, không số từ seed cũ.

## 4. History và budget

Đọc giới hạn history thực tế trong AiAssistantService/DTO trước khi đổi; VoiceContextPromptBuilder giới hạn 650 ký tự. Không thêm trùng history vào prompt/messages. Các tỷ lệ 20%, K=6 hay rolling summary 150 từ là lựa chọn thiết kế khi có yêu cầu và đo token, không phải cấu hình runtime đã được chứng minh.

## 5. Schema/executor parity

12 core tools Python và Java phải cùng tên, required slots, enum, alias, kiểu số và role. Thiếu field bắt buộc hỏi lại; không default số lượng/giá hoặc chọn thực thể đầu tiên. Hợp đồng required/enum không thay validation backend.

## 6. Gọi tool và dừng

Tách read/write, giới hạn số vòng theo code/config; retry chỉ lỗi tạm thời và không lặp mutation không idempotent. Gọi LLM ngoài DB transaction, read tool bằng transaction ngắn. Đừng áp ngưỡng số tham số/tỷ lệ latency tùy ý như điều kiện sản phẩm.

## 7. Role và quyền ghi

OWNER/ACCOUNTANT/WORKER kiểm tra tại server; schema lọc tool chỉ là lớp phụ. PendingActionCard ký HMAC/TTL/replay, xác nhận khi ghi, preflight tồn và transaction thật. Chuẩn hóa thông báo public không thay đổi payload ký số.
