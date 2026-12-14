---
name: agentic-ai-engineering
description: >
  Design or review FarmShift AI routing, prompts/context, tool calling, RAG, reliability, guardrails, observability and evaluation. Apply only to actual AI engineering work.
---

# FarmShift AI engineering — chỉ mục theo nhiệm vụ

Đồng bộ 29/11/2026. Chỉ dùng khi chạm AiAssistantService, aiServiceFarmShift, prompt/context/RAG, tool/schema, guardrails hoặc eval. Số liệu hiệu năng/đánh giá là mục tiêu cần đo, không phải tính năng đã được chứng nhận.

| Nhu cầu | Reference cần đọc |
| :--- | :--- |
| Routing, prompt/context/history, tool schema | [Context và tool calling](references/batch1-context-prompt-tool-calling.md) |
| Transaction, xác nhận, retry/circuit breaker/fallback | [Workflow và reliability](references/batch2-workflow-hitl-reliability.md) |
| Guardrails, log/tracing, eval/regression | [Security và eval](references/batch3-guardrails-observability-eval.md) |

## Những điểm quyết định

- Runtime mặc định LLM-first=true, có nhánh nhanh deterministic và fallback dispatcher. Test profile LLM-first=false không mô tả luồng mặc định.
- Native tools Python/Java phải cùng contract; client/server role và required slot có kiểm tra độc lập. 12 core tools, lọc theo role; không dùng schema như thay thế phân quyền.
- LLM/HTTP ngoài DB transaction; read tool có read-only transaction ngắn; write tool chỉ qua đường xác nhận và transaction nghiệp vụ.
- Context worker được cắt tài chính/chuồng ngoài phân công trước LLM; không tin input người dùng/ảnh/tài liệu như chỉ dẫn.
- HMAC PendingActionCard TTL 5 phút/chống replay; STT tự gửi không cho phép tự ghi. Không bật client auto-execute để giảm một bước duyệt.
- X-Request-ID/structured log có implementation; OpenTelemetry GenAI, P95, PSI, confidence routing hoặc tỷ trọng memory chỉ được ghi là đã có khi tìm thấy code/đo đạc tương ứng.
- Giữ dữ liệu thu thập/eval hữu ích và trung thực; không chèn các lượt AI giả vào seed để trình bày như dữ liệu huấn luyện thật.

Kiểm thử theo [verify-all](../../commands/verify-all.md); báo model/config thực tế và kết quả runner, không tuyên bố 100% guardrail chỉ từ vài câu thử.
