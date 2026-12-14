# Rule 01 — SDD, nguồn chuẩn và kiểm chứng

Đồng bộ 29/11/2026. Điểm vào là [AGENTS.md](../../AGENTS.md).

## Trước khi làm

1. Xác định yêu cầu mới nhất, phạm vi đã được giao và trạng thái working tree. Đọc đủ bốn rules rồi chỉ mở reference/skill đúng miền.
2. Đối chiếu schema/entity/service/cấu hình hiện tại với [database](../../docs/database.md), [messages](../../docs/SYSTEM_MESSAGES.md), [design](../../docs/DESIGN.md). Tài liệu cũ không chứng minh hành vi đã triển khai.
3. Với tính năng hoặc thay đổi nhiều tầng, có spec trong .md và kế hoạch theo [template](../plans/PLAN_TEMPLATE.md). Với review thuần đọc hoặc sửa tài liệu nhỏ, không tạo spec giả hay test phản chiếu câu chữ.
4. Đọc [pre hook](../hooks/pre-implementation.md) trước khi sửa. Thực hiện tiếp trong phạm vi người dùng đã giao, không tự tạo vòng xin duyệt cho công việc có thể hoàn tác.

## Phân biệt hiện trạng và hợp đồng

- [source inventory](../references/source-inventory.md) đếm tĩnh từ nguồn; [sync status](../references/context-sync-status.md) ghi hạn chế và bằng chứng chạy trước đó.
- .md/archived_specs, plans cũ và tmp là lịch sử, không phải TODO đang mở. Chỉ đánh dấu hoàn tất khi kết quả thực tế hỗ trợ.
- Khi code có lỗi so với bất biến, ghi lỗi rõ; không mô tả lỗi như tính năng được bảo đảm và không âm thầm sửa ứng dụng trong tác vụ tài liệu.
- Seed hiện hành đã xây lại snapshot 01/09–29/11/2026, 2 khu/5 chuồng; các giả định và liều còn thiếu ghi trong docs/database.md PHẦN 12. Khi đổi snapshot phải đối soát lại generator/service, không nạp vào DB đang dùng chỉ vì chỉnh script/tài liệu.

## Đồng bộ cùng thay đổi

- Schema: ApplicationRunner idempotent + docs/database.md + generator/insert_data.txt + kiểm kê bảng/sequence. Tính cả CollectionTable, JoinTable và JDBC; hiện 55 bảng, không chỉ 46 entity.
- API/quan hệ: INVALIDATION_MATRIX, hook realtime và ngoại lệ broadcast; đọc [cache map](../references/cache-invalidation-map.md).
- Nội dung public: systemMessages.js + SYSTEM_MESSAGES.md; giữ mã máy, payload ký số và dữ liệu người dùng.
- Sau thay đổi cấu trúc, chạy `python .agents/scripts/audit_context.py --write` và `--check`.

## Kết thúc

Áp dụng [post hook](../hooks/post-implementation.md) và [verify-all](../commands/verify-all.md) theo tầng bị tác động. Ghi lệnh, exit code, số pass/fail/error, cấu hình cần thiết và hạn chế; không dùng số test trong tài liệu làm ngưỡng cứng. Spec chỉ chuyển vào .md/archived_specs sau khi kiểm chứng yêu cầu hoàn tất; lỗi baseline chưa giải quyết phải ghi rõ.

Không phục hồi Cashbook, cột tồn kho lịch sử, unique kho-sản phẩm, IMPORT nội bộ hoặc chi phí ELECTRICITY/WATER/LABOR vào giá thành lứa.
