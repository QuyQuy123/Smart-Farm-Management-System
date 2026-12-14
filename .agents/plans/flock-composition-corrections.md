# Kế hoạch thay đổi FarmShift

## 1. Phạm vi
Nhập tối đa một đàn/giới tính, Xô độc lập. Sửa/xóa khai báo trước chương trình, bảo toàn số con/chứng từ. Giữ working tree các tác vụ trước.
## 2. Schema
Không đổi schema. Không tự gộp/xóa dữ liệu cũ vi phạm. Seed lịch sử giữ nguyên; kiểm tra chặn thêm theo dữ liệu hiện có.
## 3. Backend
FlockService kiểm tra cả flocks archived/transfer dưới khóa chuồng. Correction OWNER trước chương trình toàn lứa, pristine PURCHASE, không phát sinh. Lock order Barn -> flocks -> invoice để đồng bộ import/assign/correct và tránh race. Invoice unpaid giữ ID/code khi sửa, invoice đã trả bị chặn; rollback số con/movements/invoice cùng transaction.
## 4. Frontend
Agent frontend phụ trách UI/service/test, gray disabled/options theo composition/window; sửa/xóa trước chương trình và hiển thị server validation.
## 5. Kiểm chứng
Agent test phụ trách backend tests, trường hợp giới tính/race/role/phát sinh/công nợ. Root chạy Maven toàn bộ sau hợp nhất; frontend toàn bộ, build, lint; docs/API/cache/audit/diff. Hoàn tất triển khai và kiểm chứng trong phạm vi.


## Kết quả cuối
- Backend mvnw.cmd test exit 0: 547 tests, 0 failures/errors/skipped, profile test/H2, Java 25 compile target 21; 2:19. New FlockCompositionCorrectionIntegrationTest 30 cases pass, CycleIntegration 17, FlockPurchaseInvoice 5.
- Frontend npm run test:run exit 0: 65 files, 557/557 tests (308,30 giây). Sau chỉnh thông báo empty-state archived-only, targeted barnDetail + supplier 35/35 pass, build alternate và ESLint pass.
- ESLint 5 file con + dataCache của root exit 0, không error/warning.
- npm run build chuẩn exit 1: EPERM dist/assets. npm run build -- --outDir ../.agents/tmp/flock-rules-frontend-build exit 0 trên source cuối.
- audit_context --write/--check + git diff --check exit 0. Source inventory ghi 74 backend test files, schema giữ 55 bảng.
- Review độc lập: đã xử lý race chương trình/trạng thái lứa và nhật ký bằng cùng khóa chuồng (journal/disease requireActiveForBarnWrite). Mutation flocks invalidate thêm purchases/debts/suppliers. Không thay tài chính finalized, không xóa dữ liệu đang dùng, không commit/triển khai.
- Chưa kiểm tra tương tác trình duyệt thực tế; chưa khởi động lại ứng dụng đang dùng. Các file hướng dẫn .agents/.md vẫn ignored, không force-add.
