# sync-docs — Đồng bộ ngữ cảnh từ mã nguồn

## Căn cứ

Đọc [AGENTS](../../AGENTS.md) và bốn rules. Dùng code/schema/config làm căn cứ mô tả hiện trạng, giữ nguyên yêu cầu sản phẩm và ghi hạn chế riêng. Chỉ sửa tài liệu không đồng nghĩa được thay schema/seed/live DB để khớp mô tả.

## Thực hiện

1. Chạy `python .agents/scripts/audit_context.py --write`; kiểm tra [source inventory](../references/source-inventory.md). Đếm 46 entity riêng với collection/join/JDBC; không đếm @RestControllerAdvice thành controller hoặc file Specifications thành JpaRepository. Service file gồm cả interface/helper, không gọi tất cả là bean.
2. Đối chiếu package.json/pom/config/Compose; không đọc/in giá trị bí mật local. Cấu hình test không thay mặc định sản phẩm; model/settings override phải ghi riêng.
3. Rà controller/service/repository và AppRouter; tách API role, worker scope và frontend route. Cập nhật [API map](../references/architecture-endpoints-inventory.md), [domain](../references/domain-formulas-and-rules.md), [RBAC](../references/rbac-and-messages-quickref.md), [cache](../references/cache-invalidation-map.md).
4. Cập nhật 7 skill và reference AI theo code thực, không khẳng định SLO/OTel/PSI hoặc deterministic-first đã có khi chưa triển khai/đo. Giữ tên skill tương thích.
5. Plans/tmp cũ giữ lịch sử với banner dẫn nguồn hiện hành; không tự đánh dấu bug đã sửa hoặc test đã pass. Ghi trạng thái hiện tại ở [context-sync-status](../references/context-sync-status.md).
6. Chạy audit_context --check, quick_validate.py khi đổi skill. Với code/schema thực sự thay đổi, chạy thêm verify-all theo tầng ảnh hưởng.

## Đồng bộ ngoài .agents khi có yêu cầu tương ứng

Schema → docs/database.md + generator/insert_data.txt + sequence; messages → SYSTEM_MESSAGES.md/systemMessages.js; UI → DESIGN; OCR → weight-slip-ocr.md. Trong tác vụ chỉ đồng bộ AGENTS/.agents trước seed, ghi sai lệch của docs/database.md nhưng chưa sửa/nạp data.

Đường dẫn Markdown dùng tương đối để dùng được ở checkout khác. Không tự đổi .gitignore/force-add AGENTS/.agents; user quyết định việc đưa hướng dẫn local vào Git.
