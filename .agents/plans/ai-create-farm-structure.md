# AI tạo khu và nhà/chuồng — chỉ Chủ trại

> **Tài liệu kế hoạch/lần kiểm chứng lịch sử.** Được rà soát ngữ cảnh ngày 29/11/2026; nội dung và số test bên dưới được giữ theo lần triển khai gốc, không phải trạng thái runtime/test mới. Xem [AGENTS](../../AGENTS.md), [kiểm kê nguồn](../references/source-inventory.md) và [trạng thái hiện hành](../references/context-sync-status.md) trước khi thực hiện tiếp. Không tự mở lại công việc từ kế hoạch này.

- Yêu cầu: hiểu các câu tạo khu/nhà/chuồng, gồm "tạo 1 khu mới", chỉ ROLE_FARM_OWNER.
- Tham chiếu: actionable-ai-rbac, agentic-ai-engineering, docs/database.md, MSG05/MSG60.
- Không đổi schema/API CRUD; dùng FarmAreaService/BarnService và cơ chế HMAC PendingActionCard hiện có.
- Định tuyến câu rõ ràng trước LLM, hỏi tên/khu/sức chứa còn thiếu; giữ bản nháp theo session ở máy chủ. Không tự chọn khu đầu tiên, không suy sức chứa từ diện tích.
- Bổ sung create_area/create_barn đồng nhất Java/Python tool schema và ví dụ golden/training; chặn kế toán/công nhân trước khi đọc danh mục và khi xác nhận.
- Tên và dữ liệu đầu vào phải kiểm tra lại; diện tích BigDecimal, sức chứa nguyên dương; chống trùng qua domain service.
- Kiểm thử: thiếu tham số, nhiều lượt, HMAC confirm/replay/tamper, cả ba vai trò, bật LLM-first và không gọi LLM cho lệnh tạo rõ; tool schema parity, dataset/eval/training dry-run, verify-all.
- Giữ nguyên các sửa OCR và DateInput đã được người dùng yêu cầu ở các lượt trước.
