# Kế hoạch thay đổi FarmShift

## 1. Phạm vi
Sửa hàng hết tồn không xóa được và giá trung bình gồm lô đã hết. Giữ toàn bộ thay đổi tác vụ trước trên working tree.

## 2. Schema/dữ liệu
Thêm inventory_items.deleted boolean NOT NULL DEFAULT FALSE qua InventoryLotSchemaUpgrade idempotent. Đồng bộ docs/database.md và generator/insert_data.txt; không chạy seed vào DB đang dùng.

## 3. Backend
DELETE chỉ soft-delete khi stock=0 nguyên tử, giữ mọi FK. returnStock tái hiện lô. List/get thông thường ẩn lô xóa. Tạo lại danh mục không bị chặn bởi lô đã xóa; purchase không tái dùng lô này. Giá TB tính BigDecimal theo tồn còn lại theo kho/sản phẩm/đơn vị, worker null.

## 4. Frontend
Hiển thị averagePrice server, fallback chính xác theo fixed decimal BigInt với dữ liệu cache cũ. Cập nhật công thức giải thích và regression UI. Giữ API/cache invalidation /inventory-items hiện có.

## 5. Kiểm chứng
Migration chạy hai lần không mất hàng; service thật tạo/xuất hết/xóa/hoàn kho đúng ID, giữ chứng từ và giá; chặn xóa còn tồn. Vitest toàn bộ, Maven toàn bộ, build, eslint file sửa, audit/seed --check. Trạng thái: hoàn tất triển khai và kiểm chứng trên mã nguồn.

Kết quả hiện có:
- Maven toàn bộ lần đầu exit 0: 509 tests, 0 failures/errors/skipped. Sau review bổ sung lọc lô đã xóa khỏi legacy product lookup và compatible transfer lot, thêm test undo cám/tạo hóa đơn từ catalog đã xóa; đã chạy lại toàn bộ trên source cuối: mvnw.cmd test exit 0, 511/511 tests pass, 0 failures/errors/skipped, profile test/H2, Java 25 compile target 21; 2 phút 56 giây.
- PostgreSQL 16-alpine trong container tạm --network none, không publish cổng: kiểm tra đúng câu SQL migration hai lần, giữ FK lịch sử, xóa có điều kiện, hoàn lại đúng lô và bình quân HALF_UP. Exit 0, container đã dừng và tự xóa. Không chạm DB ứng dụng.
- npm run build exit 1 EPERM dist/assets. npm run build -- --outDir ../.agents/tmp/inventory-fixes-build exit 0.
- ESLint 4 file JS/JSX sửa exit 0, 0 errors, 2 warnings có sẵn InventoryView (setState effect và dependency lastWarehouseId).
- generator + --check exit 0, giữ snapshot 29/11/2026/2266 rows/55 tables, chỉ thêm deleted=false cho seed lô; không nạp seed đang dùng.
- audit_context --write/--check và git diff --check exit 0.
- Chưa kiểm tra trình duyệt và chưa chạy lại ứng dụng đang dùng. Migration chạy lúc backend khởi động.

- npm run test:run exit 0: 65 files, 536/536 tests, 0 failures; 313,02 giây. Không đổi frontend sau lần chạy này.

- Review cuối: không xóa vật lý lô/chứng từ, vẫn OWNER-only khi ghi, worker averagePrice null, BigDecimal HALF_UP và fallback fixed decimal, FIFO/undo ID giữ nguyên, cache invalidation hiện có đủ. Không commit hoặc triển khai ứng dụng đang dùng.
