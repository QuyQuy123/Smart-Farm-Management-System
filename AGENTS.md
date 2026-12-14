# FarmShift — Master AI Router & Ground-Truth Architecture


## 1. Nguồn chuẩn và cách đọc

- Yêu cầu hiện tại của người dùng xác định phạm vi và thứ tự công việc.
- Hành vi hiện hành phải đối chiếu entity, repository, service/controller, cấu hình và test thực tế. Nếu tài liệu mâu thuẫn code, ghi rõ sai lệch; không tự đổi code để khớp tài liệu cũ.
- [docs/database.md](docs/database.md), [docs/DESIGN.md](docs/DESIGN.md), [docs/SYSTEM_MESSAGES.md](docs/SYSTEM_MESSAGES.md) và rules mô tả hợp đồng cần giữ. Các hạn chế đã phát hiện nằm ở [context-sync-status](.agents/references/context-sync-status.md).
- `.md/archived_specs/`, `.agents/plans/` cũ và `.agents/tmp/` là bằng chứng lịch sử. Số test/nhận định trong đó không thay thế kiểm chứng hiện tại.
Generator [scripts/generate_seed_data.py](scripts/generate_seed_data.py) dùng Decimal, --as-of/--check; liều chưa xác nhận để NULL. Chi tiết/giả định tại PHẦN 12 docs/database.md; tài liệu tra cứu bảo vệ tại [docs/defense-guide/index.html](docs/defense-guide/index.html). Không nạp seed vào DB đang dùng chỉ vì chỉnh script.

## 2. Bản đồ kiến trúc hiện hành

| Tầng | Nguồn chuẩn | Công nghệ và quy mô kiểm kê |
| :--- | :--- | :--- |
| Gateway | [nginx.conf](nginx/nginx.conf), [compose](docker-compose.yml) | Nginx 1.27 Alpine, cổng public 5173, rate limit auth/api/asset, SPA micro-cache 2s, STOMP upgrade |
| Frontend | [package.json](frontendFarmShift/package.json), [AppRouter](frontendFarmShift/src/router/AppRouter.jsx) | React 19.2.8, Vite 8.3.0, Router 7.18.4; 36 file service JS, 17 utils JS, 17 thư mục component; 67 file Vitest |
| Backend | [pom.xml](backendFarmShift/pom.xml) | Java target 21, Spring Boot 3.4.1; 40 REST controllers, 83 file Java trong service (gồm helper/interface/handler), 46 interface JpaRepository, 31 file config, 21 ApplicationRunner; 124 file có annotation test |
| AI | [main.py](aiServiceFarmShift/main.py), [config.py](aiServiceFarmShift/app/core/config.py) | FastAPI, 2 router OCR/voice; 9 module service Python; 10 file unittest/80 test methods. Model qua settings, không lấy model trong .env làm mặc định chung |
| Database | Entity + runner + [database.md](docs/database.md) | PostgreSQL 16; **55 bảng vật lý = 46 entity + 2 collection + 5 N-N + 2 JDBC**. JDBC: `iot_activation_events`, `barn_cameras`. `SalesOrderLine` là record JSONB, không phải bảng |

[Kiểm kê chi tiết sinh từ nguồn](.agents/references/source-inventory.md) liệt kê đủ bảng, controller/base mapping, runner và file theo module.

```powershell
python .agents/scripts/audit_context.py --write
python .agents/scripts/audit_context.py --check
```

`application.properties` đặt `ddl-auto=none`; profile test đặt `create-drop` trên H2 `MODE=PostgreSQL`. Không đọc/in bí mật trong local properties hoặc .env để viết tài liệu.

## 3. Điều phối tác vụ

| Tác vụ | References | Skill/nguồn triển khai |
| :--- | :--- | :--- |
| Kho, mua, công nợ, Kho tổng, thứ tự/xóa kho | [domain](.agents/references/domain-formulas-and-rules.md), [cache](.agents/references/cache-invalidation-map.md), [API](.agents/references/architecture-endpoints-inventory.md) | [spring-core-39entities](.agents/skills/spring-core-39entities/SKILL.md) — tên thư mục lịch sử, không phải số entity hiện hành |
| Khu/chuồng/lứa/đàn, cám mở, bệnh án, báo cáo | [domain](.agents/references/domain-formulas-and-rules.md), [RBAC](.agents/references/rbac-and-messages-quickref.md), [cache](.agents/references/cache-invalidation-map.md) | [backend](.agents/skills/spring-core-39entities/SKILL.md), [database](docs/database.md) |
| Xuất bán nhiều dòng và OCR phiếu cân | [API](.agents/references/architecture-endpoints-inventory.md), [domain](.agents/references/domain-formulas-and-rules.md) | [OCR](.agents/skills/ocr-vision-pipeline/SKILL.md), [weight-slip-ocr](docs/weight-slip-ocr.md), [UI](.agents/skills/editorial-ui-messages/SKILL.md) |
| AI, STT, lệnh tạo khu/chuồng, xác nhận | [RBAC](.agents/references/rbac-and-messages-quickref.md) | [actionable-ai-rbac](.agents/skills/actionable-ai-rbac/SKILL.md), [agentic-ai-engineering](.agents/skills/agentic-ai-engineering/SKILL.md) chỉ khi chạm AI/context/prompt/RAG/guardrails/eval |
| UI, form, thông báo tiếng Việt | [cache](.agents/references/cache-invalidation-map.md), [RBAC/messages](.agents/references/rbac-and-messages-quickref.md) | [editorial-ui-messages](.agents/skills/editorial-ui-messages/SKILL.md), [DESIGN](docs/DESIGN.md), [SYSTEM_MESSAGES](docs/SYSTEM_MESSAGES.md) |
| MQTT/STOMP/push, camera, lịch sử bật thiết bị | [rule 04](.agents/rules/04-realtime-iot-and-push.md), [cache](.agents/references/cache-invalidation-map.md) | Backend/UI skill theo tầng thay đổi; phân biệt telemetry RAM và 2 bảng JDBC |
| Review, test, đồng bộ tài liệu, seed | [API](.agents/references/architecture-endpoints-inventory.md), [trạng thái](.agents/references/context-sync-status.md) | [code-review](.agents/skills/code-review/SKILL.md), [test guard](.agents/skills/test-and-review-guard/SKILL.md), [sync-docs](.agents/commands/sync-docs.md) |

## 4. Bất biến cần giữ

1. **Số học/ngày giờ:** tiền, tồn, sinh khối/FCR/ADG dùng BigDecimal/Decimal và HALF_UP; ngày nghiệp vụ theo Asia/Bangkok (`CycleService.VN_ZONE`). Nhiệt độ cảm biến Double là dữ liệu telemetry, không phải ngoại lệ cho tiền/tồn.
2. **DB và hiệu năng:** migration idempotent trong config; không dựa vào Hibernate update ở runtime. Nạp batch/EntityGraph/JOIN FETCH, tránh repository trong stream/map. Đồng bộ schema docs và seed khi thực sự đổi schema.
3. **Kho:** giảm tồn qua takeStock nguyên tử, không âm; lưu FIFO từng lô để hoàn tác đúng 1:1. Cám nguyên bao đã mở giữ kg/giá trị ở cycle_opened_feeds, không tính cả giá mở bao lẫn giá ăn thành hai chi phí.
4. **Kho tổng:** một is_general=TRUE (kho khác NULL), uk_warehouse_general; sort_order lưu toàn trại. Đổi tổng/kéo tab không chuyển hàng. Xóa kho chuyển nguyên lô về tổng, giữ ID/FIFO/giá/chứng từ rồi deleted=TRUE; xóa tổng cần replacementWarehouseId. Nhập hóa đơn dùng kho từng dòng, thiếu thì Kho tổng, lưu ID kho thực nhận.
5. **Bán hàng:** items 1–100 dòng cùng lứa, JSONB; kg NUMERIC(19,3), tiền tính từng dòng; đơn giá bình quân chỉ tương thích. Khóa/lập kế hoạch tồn cộng dồn, ghi tất cả flock_movements.sales_order_id; sửa phải hoàn tất cả phân bổ. Cặp trống/mái không mượn MIXED khi thiếu; OCR thiếu phân loại cần chọn rõ đàn. Giữ tương thích đơn cũ.
6. **RBAC:** chỉ OWNER/ACCOUNTANT/WORKER; worker phải qua phạm vi WorkAssignmentService và nhận tài chính null. Route frontend không thay thế quyền backend. AiRbacPolicy hiện chặn 34 action worker và 32 action accountant; tạo khu/chuồng qua FarmStructureCommandService chỉ OWNER.
7. **AI/OCR:** xác nhận ghi dữ liệu bằng PendingActionCard HMAC-SHA256, TTL 5 phút, chống replay. Tự gửi transcript không đồng nghĩa xác nhận mutation. OCR nhập vào nháp MSG30/MSG55; không bịa số khi provider lỗi. Runtime default LLM-first=true; deterministic dispatcher là fallback sau các nhánh nhanh, không mặc định 5 handler luôn chạy trước LLM.
8. **UI:** CSS Modules + biến DESIGN + lucide-react; không Tailwind. Tiền dùng CurrencyInput, lượng/kg/con dùng QuantityInput; không raw number input. Dropdown dùng selectFormatters khi có formatter phù hợp. Khóa nút lúc pending, giữ dirty modal khi click nền.
9. **Thông báo:** giữ MSG01–MSG60 là mã cấu trúc; nội dung hiển thị tiếng Việt, không lộ mã/chẩn đoán kỹ thuật. Dùng PublicMessages/ApiResponse ở backend, userMessages/vietnameseValidation và notificationMessages ở frontend; không sửa tên/ghi chú kinh doanh hoặc payload AI có chữ ký.
10. **Không phục hồi:** Cashbook, expiry_date/lot_number/min_stock, uq_inventory_warehouse_product, phiếu kho nội bộ IMPORT; ELECTRICITY/WATER/LABOR không cộng vào chi phí trực tiếp lứa.

## 5. Thay đổi và kiểm chứng

Đọc [4 rules](.agents/rules/01-sdd-workflow.md) theo thứ tự 01–04. Dùng [PLAN_TEMPLATE](.agents/plans/PLAN_TEMPLATE.md) cho thay đổi nhiều tầng; [pre hook](.agents/hooks/pre-implementation.md), [post hook](.agents/hooks/post-implementation.md) và [verify-all](.agents/commands/verify-all.md) quy định kiểm tra theo phạm vi. Không ghi PASS khi chưa chạy hoặc khi chỉ có kết quả cũ.

- Backend: `backendFarmShift/` → `.\mvnw.cmd test`.
- Frontend: `frontendFarmShift/` → `npm run test:run`, `npm run build`, `npx eslint <files thay đổi>`; kiểm tra exit code từng lệnh.
- AI: `aiServiceFarmShift/` → `.\venv\Scripts\python.exe -m unittest discover -s tests`; nêu cấu hình model khi test phụ thuộc mặc định.
- Hạ tầng: `docker compose config -q` khi chạm Compose/Nginx.
- Chỉ hướng dẫn: audit_context --check, xác minh nội dung/liên kết/skill; không biến một thay đổi Markdown thành yêu cầu sửa lỗi ứng dụng ngoài phạm vi.

Biến cấu hình lấy tên từ `application.properties`, `app/core/config.py`, `vite.config.js`, Compose: DB_*, JWT_*, STORAGE_*/R2_*, MAIL_*/RESEND_*, VAPID_*, CORS_*, AI_SERVICE_*/AI_INTERNAL_TOKEN, AI_LLM_FIRST_ENABLED, AI_ALLOW_CLIENT_AUTO_EXECUTE; AI có OPENAI_MODEL/OPENAI_API_URL/GROQ_STT_MODEL/GROQ_CHAT_MODEL/DEBUG; FE có VITE_API_URL/VITE_WS_URL/VITE_PROXY_TARGET/VITE_USE_POLLING. Giá trị mặc định có trong mã cấu hình; không sao chép secret từ môi trường.

Không commit .env/local properties, media upload, target/dist/node_modules/venv, crash log. Hiện `.agents/`, `AGENTS.md`, `.md/`, `scripts/` bị .gitignore: sửa trên đĩa vẫn có hiệu lực nhưng git status/diff không liệt kê; không tự force-add hoặc sửa ignore để xuất bản.
