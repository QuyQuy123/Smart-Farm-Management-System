---
name: spring-core-39entities
description: >
  Develop FarmShift Java/Spring backend, JPA/schema migrations, inventory, purchasing/debts, cycles/flocks, reports, camera and IoT persistence. Folder name is historical; use current source inventory for counts.
---

# Backend và nghiệp vụ FarmShift

Đọc [AGENTS](../../../AGENTS.md), bốn rules, [domain](../../references/domain-formulas-and-rules.md) và [source inventory](../../references/source-inventory.md) đúng phần cần dùng. Tên skill giữ tương thích, không khẳng định hệ thống còn 39 entity.

## Nguồn và bất biến

- Java target 21/Boot 3.4.1; PostgreSQL ddl-auto=none; test H2 create-drop/MODE=PostgreSQL. 46 entity + 2 collection + 5 join + 2 JDBC = 55 bảng hiện hành.
- BigDecimal/HALF_UP cho số tiền/kg/tồn/KPI, CycleService.VN_ZONE cho ngày nghiệp vụ; nạp batch/EntityGraph/JOIN FETCH và khóa hợp lý cho transaction ghi.
- takeStock nguyên tử/returnStock, allocation FIFO daily/disease 1:1. Cám mở nguyên bao giữ phần dư kg/giá trị trong CycleOpenedFeed; chi phí ăn khác giá trị bao mở.
- Khu–kho N-N; worker kế thừa từ khu trừ khi workers_override. DailyStockSources giải quyết kho theo khu, tên sản phẩm/UsageUnit, không chỉ quyền kho được gán thủ công.
- Kho tổng/thứ tự/soft delete: giữ ID/FIFO/giá/chứng từ khi chuyển nguyên lô, thay liên kết khu, idempotent delete. Không chuyển tồn khi chỉ đổi tổng/order.
- PurchaseService: kho đích từng dòng hoặc Kho tổng, lưu kho thực nhận; hóa đơn con giống liên kết Flock; hoàn tác/xóa phải giữ ràng buộc chứng từ.
- SalesOrderService: items JSONB 1–100 dòng cùng lứa, total_weight 19,3; tổng tiền/giá từng dòng, plan tồn cộng dồn trước khi ghi, sales_order_id trên mọi movement; update hoàn trả tất cả phân bổ. Giữ hợp đồng legacy và cặp trống/mái, không mượn MIXED ngầm.
- Lịch nuôi: FEED định mức g/con/ngày + cấu hình gốc bao/1.000 con/giai đoạn; DRINKING_MEDICINE/CARE_PROCEDURE, làm tròn theo service thật; không bịa liều thuốc còn thiếu.
- CycleDiseaseService: bệnh nhiều ngày, treatment allocation/expense và undo; CycleService.close còn xử lý cám dư/bệnh/ngày cuối. Xem hạn chế auto-close bán hàng ở [sync status](../../references/context-sync-status.md).
- IotEventSchemaUpgrade có 2 bảng JDBC, không bỏ khỏi kiểm kê/reset seed chỉ vì không có entity.

## Khi thay đổi

Đọc controller/service/test của luồng, kiểm tra role+scope+finance null; schema phải có runner idempotent và cập nhật docs/database.md/seed. Cập nhật cache/STOMP nếu thay hợp đồng. Kiểm tra service thật qua integration test (kho số dư, tiền, rollback, concurrent writes khi có rủi ro), chạy kiểm chứng theo [verify-all](../../commands/verify-all.md).
