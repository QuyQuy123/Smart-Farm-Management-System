# Workflow, xác nhận và độ tin cậy AI

> Đồng bộ 29/11/2026. Phân biệt chức năng đã có trong service/core với mục tiêu thiết kế; không biến cơ chế test auto-execute thành mặc định runtime.

## 1. Khi thiếu dữ liệu

CLARIFICATION_REQUIRED nếu thiếu chuồng/vật tư/số lượng, nhiều thực thể cùng khớp hoặc chưa rõ phân loại. FarmStructureCommandService giữ nháp theo session và hỏi tên/khu/capacity; không đoán từ diện tích hoặc all.get(0).

## 2. Plan/verify bằng số học nghiệp vụ

LLM chỉ đề xuất; backend dùng BigDecimal/Decimal kiểm tra tổng, tồn, scope và trạng thái. OCR gross-tare/net và dòng/summary phải được đối chiếu; kg riêng trống/mái không suy tỷ lệ. Cám mở bao có cả kg lẫn giá trị, không tính giá mở bao hai lần.

## 3. Pending state và idempotency

Đọc PendingActionCard/AiSecurityGuard/controller confirm. Chữ ký HMAC-SHA256 TTL 5 phút, nonce chỉ dùng một lần; session/user/parameters không thay giữa tạo thẻ và xác nhận. Lưu file OCR sau xác nhận và dọn khi rollback. Không coi gửi lại request là an toàn nếu chưa chứng minh idempotency.

## 4. Fallback/circuit breaker

STT server Groq và Web Speech frontend fallback nếu hỗ trợ. Chat mặc định LLM-first với nhánh nhanh/local deterministic fallback; provider Groq/OpenAI/circuit breaker theo voice_service và app/core. Invoice OCR fallback theo engine; weight-slip provider lỗi phải lỗi rõ/không bịa. Nhánh fallback vẫn giữ RBAC và xác nhận.

## 5. Cache/context invalidation

FE dataCache 2 tầng là implementation riêng, không chứng minh AI có semantic cache 3 tầng. Đối chiếu context caches thực tế ở AiSecurityGuard/AiAssistantService, evict khi nghiệp vụ đổi; không cache lẫn user/role hoặc dùng ngữ cảnh cũ cho quyết định tồn kho.

## 6. Human review

STT autoSubmitEligible là điều kiện gửi transcript, không quyền tự ghi. OCR nháp MSG30/MSG55 và mutation confirm không được bỏ vì confidence cao. Không tuyên bố đã có routing 3 vùng confidence nếu code không có; ghi thiết kế đề xuất riêng khi thực sự được giao.

## 7. Feedback/flywheel

AiInteractionFlywheelService lưu interaction/feedback/export; render feedback khi có interactionId. Không gọi toàn bộ bảng này là immutable audit trail nếu chưa kiểm tra quyền cập nhật/retention/export. Không sinh dữ liệu huấn luyện giả trong seed hoặc ghi secret/PII/raw document vào log.
