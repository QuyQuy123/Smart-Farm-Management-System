# pre-implementation — Kiểm tra trước khi sửa

- Xác định yêu cầu mới nhất/phạm vi đã giao; ghi trạng thái working tree. Review thuần đọc không sửa code. AGENTS/.agents/.md/scripts đang ignored nên git status không liệt kê đủ thay đổi local.
- Đọc bốn rules, reference và skill đúng miền. Kiểm kê nguồn có annotation boundary; tính cả JDBC iot_activation_events/barn_cameras, JSONB SalesOrderLine không phải entity.
- Schema mới/cột/index có runner idempotent và kế hoạch đồng bộ docs/seed. Không chạy reset seed vào DB đang dùng để thử.
- Kho: takeStock, FIFO từng lô, hoàn trả 1:1, cám mở kg/giá trị; Kho tổng và xóa kho không làm mất ID/chứng từ.
- Xuất bán: cùng lứa, plan cộng dồn nhiều dòng, cặp trống/mái/MIXED, mọi movement có sales_order_id và hoàn hết khi sửa; cycleId không được rơi mất khi normalize.
- Chốt lứa: kiểm tra ngày cuối, cám dư, bệnh đang mở và chuồng/lứa kế tiếp; không chỉ đổi status CLOSED.
- Quyền: đọc controller/service/AppRouter, worker scope và finance null; AI kiểm tra cả worker/accountant, tool executor/signature/TTL/replay.
- UI: shared inputs/contextual formatters, pending lock/dirty modal; messages không thay payload có chữ ký hoặc note/tên kinh doanh.
- Xác định cache prefix/realtime thật (đặc biệt /api/barns/{id}/iot-events và /camera so với /api/iot/), import-excel preview khác commit.
- Chọn kiểm tra phù hợp [verify-all](../commands/verify-all.md); docs-only kiểm tra nguồn/link/skill, không sửa bug ngoài phạm vi để đạt xanh.
