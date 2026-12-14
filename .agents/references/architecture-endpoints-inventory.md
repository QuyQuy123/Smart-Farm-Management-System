# Kiến trúc và điều phối endpoint hiện hành

Đối chiếu 29/11/2026. [Source inventory](source-inventory.md) sinh tự động từ entity/annotation/DDL và liệt kê đầy đủ **40 controllers, 83 file Java service, 46 JpaRepository, 21 runners, 55 bảng**. Không dùng số file service như số bean; Specifications không phải repository. Không đếm RestControllerAdvice thành controller.

## Database/runner

- 46 bảng entity, 2 CollectionTable (daily_stock_allocations, disease_treatment_stock_allocations), 5 JoinTable, 2 bảng JDBC: iot_activation_events và barn_cameras.
- SalesOrderLine là record JSONB thuộc sales_orders.items, không thêm bảng; sales_orders.total_weight 19,3, flock_id/male_quantity/female_quantity; flock_movements.sales_order_id có index.
- 21 runners đầy đủ ở source inventory. Phần thường cần mở: SalesOrderSchemaUpgrade (bán hàng/JSONB/scale), WarehousePreferencesSchemaUpgrade (tổng/order/deleted), OpenedFeedSchemaUpgrade, BarnRoutineTaskSchemaUpgrade, DiseaseRecordSchemaUpgrade, IotEventSchemaUpgrade (cả events và camera).
- application.properties ddl-auto=none, test create-drop/H2 PostgreSQL. Runner không phải bộ bootstrap đầy đủ database trắng. docs/database.md đã đồng bộ tổng 55/none và mô tả barn_cameras khi xây lại seed 01/09–29/11/2026; không thay schema ứng dụng.

## API theo miền

Các path dưới đã có /api trừ khi ghi rõ; quyền cụ thể đọc controller/service và [RBAC](rbac-and-messages-quickref.md). Class không có base mapping được liệt kê là mapping theo method trong source inventory.

| Miền | Điểm vào và luồng cần đối chiếu |
| :--- | :--- |
| Auth/user/employee | /auth login/forgot-password/verify-otp/reset-password; /user profile/all/password/avatar; /employees list/detail/summary/create/update |
| Farm/health/files | /farm và /meal-schedule; /health, /api/health; /files/upload qua FileUploadServiceImpl hoặc LocalFileUploadService |
| Khu/chuồng | /farm-areas alias /areas; /barns; /barn-responsibilities, /work-assignments, /work-tasks và /checks; workers override/kế thừa và kho theo khu |
| Lứa/đàn | /barns/{barnId}/cycles; /cycles/{id}, /cycles/history, /close-preview, /close, /flocks, /program, feed-records/weight-samples/expenses; /flocks/{id}/transfer, /program, /losses, /harvests |
| Bệnh | /cycles/{cycleId}/diseases; medicine-sources, treatments, cập nhật cost/hoàn thuốc; CycleDiseaseService |
| Việc/ngữ cảnh chương trình | /daily-plan, /cycles/{id}/daily-plan, /daily-plan/tasks; /farming-programs CRUD, excel-template/export-excel/import-excel mode=preview hoặc commit |
| Kho/danh mục | /warehouse-categories CRUD/order/generalWarehouse/replacementWarehouseId; /inventory-items; /product-categories, /product-types, /measurement-units, /brands, /specifications, /transfer-categories |
| Nội bộ | /internal-stock/categories, /vouchers, /vouchers/{id}/cancel; EXPORT/TRANSFER, giá bị ẩn theo role, kế hoạch tồn/nguyên tử |
| Mua/công nợ | /suppliers và debt-history; /purchase-tags; /purchases CRUD/import-stock/pay/cancel/ocr; /debts/summary và suppliers/{id}; kho đích theo dòng |
| Bán | /sales/customers; /customer-contacts; /sales/orders list/create/update/payments/invoice; weight-slip/preview, ocr, weight-slip confirm; items JSONB và mọi allocation gắn sales_order_id |
| Báo cáo | /dashboard, /reports/summary; ReportService batch dữ liệu 8 tab, backtest theo thời gian |
| AI | /ai suggestions, transcribe/voice/transcribe, assistant/chat/confirm, feedback, flywheel/stats/export, assistant/stream; FarmStructureCommandService tạo khu/chuồng chỉ OWNER |
| Telemetry/phone camera/push | /iot/telemetry; /phone-camera ghép cặp/publish/frame; /push vapid-public-key/subscribe/unsubscribe/status/preferences/test/iot-alert |
| Camera stream cấu hình | GET/PUT /barns/{barnId}/camera; BarnCameraController + barn_cameras JDBC; PUT OWNER, GET scope qua BarnService |
| Nhật ký bật thiết bị | GET/POST /barns/{barnId}/iot-events; IotEventController + iot_activation_events JDBC; UUID idempotency, GET 5 dòng/page |

## Các điểm mới cần dùng thay tài liệu cũ

- BarnRoutineTaskCatalog và CycleOpenedFeed nằm trong DailyPlan/Cycle lifecycle, không thuộc chương trình WORK cũ.
- FarmStructureCommandService là service AI bổ sung, không phải handler thứ bảy của dispatcher. Thứ tự dispatcher theo getOrder; LLM-first mặc định bật.
- PublicMessages/ApiResponse ở backend; userMessages/vietnameseValidation/notificationMessages/AppErrorBoundary ở frontend. Lọc public text không thay payload AI đã ký hoặc note/tên kinh doanh.
- FE 36 file service, 17 util JS, 17 thư mục component; 65 test files. AI 9 service modules (có weight_slip_images.py), 2 router OCR/voice và 7 unittest files.

Nguồn model AI là app/core/config.py: gpt-4o-mini/whisper-large-v3/llama-3.3-70b-versatile mặc định, env có thể override. API AI nội bộ bảo vệ token, DEBUG=false thiếu token fail-closed.

Các phát hiện chưa sửa và bằng chứng test cũ ở [context-sync-status](context-sync-status.md). Bản đồ này là điều phối đọc code, không bảo đảm mọi endpoint không còn lỗi.
