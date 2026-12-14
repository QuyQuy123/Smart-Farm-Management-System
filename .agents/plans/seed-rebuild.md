# Seed mới tháng 9–11/2026

Spec: .md/archived_specs/SEED_REBUILD_SPEC.md; nguồn: entity/runner/DailyPlanService/UsageMath, docs/database.md.
Thay generator và insert_data.txt hoàn toàn, không đổi business service/schema hoặc nạp DB đang dùng.

1. Tạo danh mục/account/đối tác mẫu, 2 khu/5 chuồng, 3 lứa active 90/4/1 ngày (1.000 con nhập mỗi lứa).
2. Ta 2 có lịch sử nhập gà 31 ngày tuổi ngày 01/09, đóng khi 90 ngày tuổi; Ta 3 chưa có lứa.
3. Mô phỏng Decimal theo ngày: hóa đơn/thanh toán, FIFO/transfer, cám nguyên bao/dư, movement/sales nhiều dòng, routine/cân/hao hụt.
4. Liều chưa biết NULL, không tạo completed task/tiêu thụ giả; ghi rõ giả định demo và ngày chốt.
5. Generator tự đối soát trước ghi; integration H2 riêng kiểm tra service thật, kế hoạch khớp done, undo/confirm, update sale và cân đối.
6. Kiểm tra PostgreSQL disposable nếu image/daemon sẵn có; chạy JUnit toàn bộ và đồng bộ docs/AGENTS theo kết quả thực tế.


Hoàn tất: generator/SQL/docs/test đã cập nhật. Backend 505/505 PASS (4 test seed),
PostgreSQL 16 nạp hai lần/đối soát JSONB + con/kg/tiền + sequence thành công.
Generator --check, tính xác định/actor scope và snapshot thay thế đều OK.
Không đổi hoặc nạp DB người dùng; không sửa frontend/AI/business service.
