# Rule 02 — Backend, Frontend và AI service

## Backend/DB

- Java target 21, Spring Boot 3.4.1, PostgreSQL 16. application.properties đặt ddl-auto=none; H2 test dùng create-drop/MODE=PostgreSQL. Chỉ số hiện hành ở [inventory](../references/source-inventory.md).
- Dùng BigDecimal/HALF_UP cho tiền, tồn, kg và KPI. Các scale khác nhau theo entity/DTO: tồn 19,6; sales total_weight 19,3; tiền/đơn giá giữ scale theo hợp đồng service. Report tiền thường làm tròn 0; không ép mọi cột tiền về cùng scale.
- LocalDate/LocalDateTime theo CycleService.VN_ZONE; Instant/OffsetDateTime phù hợp cho sự kiện IoT. Nhiệt độ telemetry Double không dùng để tính tồn/tiền.
- Mutation nằm trong transaction, nạp batch/EntityGraph/JOIN FETCH tránh N+1; không giữ transaction DB trong lúc chờ LLM/HTTP.
- Schema qua runner idempotent; không coi runner là bootstrap đầy đủ mọi bảng JPA trên PostgreSQL trắng. Đối chiếu 46 entity, 2 collection, 5 join và 2 JDBC.
- Giảm tồn takeStock nguyên tử; hoàn tác returnStock theo từng allocation. Cám mở nguyên bao được giữ kg/giá trị tại cycle_opened_feeds, dùng dần theo cữ.
- Tên NFC + strip/lowercase ROOT; Brand/Supplier có khóa SHA-256 theo phạm vi, không dùng trực tiếp name_key của danh mục khác.
- Kho tổng, soft-delete kho và bán hàng nhiều dòng theo [domain](../references/domain-formulas-and-rules.md); giữ ID lô/chứng từ/FIFO khi chuyển kho.

## Frontend

- React/Vite/Router theo package.json/lockfile. CSS Modules + biến docs/DESIGN.md + lucide-react, không Tailwind.
- CurrencyInput cho tiền, QuantityInput cho số lượng/kg/con; dropdown dùng selectFormatters. Khóa nút và trạng thái pending, dirty modal không đóng bởi click nền.
- GET cache RAM/sessionStorage, 5 phút mặc định, scope theo user và dedup promise tách AbortSignal. Dùng peek/useCachedQuery khi phù hợp, useRealtimeRefresh cho prefix phụ thuộc.
- API/public messages qua normalizeResponseMessages/normalizeApiError, backend PublicMessages. Không normalize tên khách hàng, note kinh doanh hoặc pendingAction/actionContext/parameters/payload có chữ ký.
- Widget AI được giữ ở App và không mất session khi chuyển route. Error boundary là AppErrorBoundary; validation native tiếng Việt qua vietnameseValidation.

## AI/OCR

- Hai router OCR/voice có X-Internal-AI-Token; thiếu token fail-closed khi DEBUG=false. Model lấy từ settings, default OPENAI_MODEL=gpt-4o-mini, Groq whisper-large-v3/llama-3.3-70b-versatile, có thể override.
- Hóa đơn nhập dùng document_loader/ocr_service, OpenCV deskew/CLAHE và fallback an toàn; phiếu cân dùng weight_slip_images giữ ảnh gốc và các view hỗ trợ đọc chữ viết tay, không áp enhancement làm nguồn sự thật thay mực gốc.
- Nháp OCR phải duyệt thủ công MSG30/MSG55, tính gross-tare/net, không tự bịa số khi provider lỗi. Xem [OCR skill](../skills/ocr-vision-pipeline/SKILL.md).
- LLM-first mặc định bật, nhánh nhanh tạo khu/chuồng/điều hướng và deterministic fallback phải được kiểm tra riêng. Auto-submit STT không phải quyền auto-execute.
