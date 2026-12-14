# Kế hoạch thay đổi FarmShift

## 1. Phạm vi
Gộp lựa chọn theo giới tính và ghi rõ Trống/Mái/Xô. Giữ các thay đổi trước trên working tree.
## 2. Schema
Không đổi bảng/cột; SalesOrderLine record JSONB thêm gender optional, constructor legacy và đọc JSON cũ giữ tương thích. Đồng bộ database/weight-slip docs.
## 3. Backend
Lọc nhóm trước lập kế hoạch tồn cộng dồn; giữ khóa/hoàn 1:1 khi sửa. Canonical pair cho MALE/FEMALE, MIXED không bịa trống/mái. Không thay giá/kg/tiền/role.
## 4. Frontend
Chọn nhóm thay vì từng đàn khi tạo; chỉ 1 nhóm cho Cả lứa. Tồn/Tất cả cộng cùng nhóm, trừ dự trữ các dòng. Giữ lựa chọn riêng đàn cũ khi sửa. OCR cho chọn lại nhóm rõ ràng. Tái dựng số con đơn cũ khi sửa nhóm.
## 5. Kiểm chứng
Backend service thật nhiều đàn MALE+FEMALE+MIXED, không lấy nhầm loại, thiếu tồn/rollback, sửa/hoàn, JSON legacy. Vitest sales utilities/create/OCR và toàn bộ; Maven toàn bộ; build/lint/diff/audit. Hoàn tất thay đổi và kiểm chứng trong phạm vi.

## Kết quả hiện có
- Maven toàn bộ exit 0: 515 tests, 0 failures/errors/skipped, profile test/H2, Java 25 target 21 (2:20).
- Vitest tập trung ban đầu 40/40 pass; chạy lại 2 file sales trên source cuối (bao gồm reset gender khi OCR/cycle thay đổi) exit 0, 40/40 pass. Toàn bộ frontend exit 0: 65 files, 544/544 tests pass (245,11 giây).
- ESLint 6 file JS/JSX exit 0, 0 errors, 4 warnings có sẵn trong SalesView effects/dependencies.
- npm run build exit 1 vì EPERM dist/assets. Build source cuối --outDir ../.agents/tmp/sales-groups-build exit 0.
- audit_context --check và git diff --check exit 0. Chỉ đổi hợp đồng JSONB optional, không đổi schema hay seed, không nạp DB và không triển khai bản chạy.

- Review bổ sung bảo vệ khi sửa đơn đã chọn MIXED: không cho bỏ gender để đổi thành xuất cả lứa. Thêm negative test giữ phân loại và chạy lại Maven toàn bộ trên source cuối.

- Maven cuối sau chốt giữ phân loại MIXED: exit 0, 515/515 tests pass, 0 failures/errors/skipped (2:26).
- Sau tinh chỉnh hướng dẫn chọn nhóm trên UI: chạy lại salesCreatePage + salesOcr exit 0, 40/40 pass; build outDir riêng exit 0; ESLint exit 0 (4 warnings đã ghi). Toàn bộ Vitest 65 files/544 tests đã pass; không ghi là đã chạy lại toàn bộ sau thay đổi câu hướng dẫn.
- Review cuối: group gender optional giữ JSONB legacy; không suy giới tính từ tên; cộng tồn/giới hạn Tất cả theo loại; lấy đúng từng đàn gốc và lưu mọi sales_order_id; update hoàn lại toàn bộ phân bổ; enum MIXED không thay cặp giới tính bằng dữ liệu bịa. Không có bước code hoặc kiểm chứng còn lại. Chưa kiểm tra trình duyệt, chưa triển khai ứng dụng đang dùng.
