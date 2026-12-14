---
name: actionable-ai-rbac
description: >
  Implement FarmShift voice/STT, assistant intent/navigation, role-scoped AI tools, farm structure creation and signed pending actions.
---

# Trợ lý AI, STT và RBAC

Đọc [security rule](../../rules/03-security-rbac.md) và [RBAC reference](../../references/rbac-and-messages-quickref.md); hiện trạng/giới hạn ở [sync status](../../references/context-sync-status.md).

## Luồng hiện hành

AiAssistantService mặc định ai-service.llm-first-enabled=true. Có nhánh nhanh FarmStructureCommandService/điều hướng trước LLM; native tool calling chạy ngoài DB transaction, deterministic dispatcher là tầng fallback. Dispatcher sắp theo getOrder(): Navigation 10, CompoundJournal 20, InternalStockAndBatch 30, ProcurementAndDebt 40, IoTTelemetry 50, StructuredLlmToolFallback 100.

Python agent_tools.py có 12 core tools (6 đọc/6 ghi); OWNER thấy 12, ACCOUNTANT 6 đọc, WORKER 9 (5 đọc, 4 thao tác nhật ký/việc). Schema tool phải khớp Java buildCoreLlmFirstToolSchemas/executor, kể cả alias và required slot. Thiếu dữ liệu trả CLARIFICATION_REQUIRED, không gán số mẫu hoặc thực thể đầu danh sách.

## Quyền và xác nhận

- AiRbacPolicy chặn 34 action worker, 32 accountant; kiểm tra cả lúc tạo thẻ và thực thi. Worker chỉ phạm vi WorkAssignmentService, tài chính bị cắt trước LLM và null ở DTO.
- create_area/create_barn chỉ OWNER, nháp theo session ở FarmStructureCommandService, hỏi tên/khu/sức chứa; không tự chọn khu theo vị trí.
- Mutation yêu cầu PendingActionCard có actionId/actionToken ký HMAC-SHA256 TTL 5 phút chống replay, xác nhận qua controller/service; preflight tồn là kiểm tra thêm, không thay takeStock nguyên tử khi ghi.
- Mặc định AI_ALLOW_CLIENT_AUTO_EXECUTE=false; profile test bật legacy auto-execute. Không dùng giá trị test để thay chính sách xác nhận sản phẩm.
- AiSecurityGuard kiểm tra injection/scope, sanitized context, output và chữ ký; X-Internal-AI-Token ở ranh giới FastAPI. Không sửa parameters/payload/pendingAction qua bộ chuẩn hóa public messages.

## STT và giao diện

Groq whisper-large-v3 + context_prompt/entities_json, guard segment/audio và phonetic_postprocess; Web Speech là fallback trình duyệt khi có hỗ trợ. VoiceContextPromptBuilder giới hạn 650 ký tự; không chép toàn DB.

Giữ rawText/normalizedText/confidence/autoSubmitEligible/rejectedReason/corrections/segmentsFiltered; autoSubmitEligible chỉ gửi transcript, không xác nhận ghi DB. Không làm mất chữ số mã chuồng/hàng khi sửa âm.

AIChatbot giữ phiên/trạng thái qua route, hủy speechSynthesis khi truy vấn mới/đóng/confirm/cancel/đổi session. Nội dung hiển thị tiếng Việt, không lộ mã kỹ thuật; giữ feedback theo interactionId.

RAG FarmKnowledgeRagService và telemetry IotTelemetryRegistry lấy dữ liệu thật; thiếu/stale trả trạng thái rõ, không bịa. Test role, scope, schema parity, multi-turn, expired/tampered/replayed confirm, provider fallback và cancellation.
