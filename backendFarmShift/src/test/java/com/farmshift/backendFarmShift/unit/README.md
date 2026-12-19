# JUnit 5 theo Report 5.1

Tìm bằng **tên sheet và mã case**, ví dụ `transferFlock / UTCID17`. Mã `UTCID` bắt đầu lại ở mỗi sheet. IntelliJ hiển thị cặp này trong cây kết quả test. Trong mã nguồn, test đơn dùng `@DisplayName` và test tham số ghi mã trong `@CsvSource` hoặc `scenarios()`.

Chạy từ thư mục `backendFarmShift` bằng Java 21.

```powershell
.\mvnw.cmd '-Dtest=*UnitTest' test
```

Surefire ghi kết quả vào `target/surefire-reports`. Các test gọi DTO hoặc service thật của backend. Mockito thay thế repository và các dịch vụ bên ngoài, ví dụ gửi email hoặc lưu tệp. Với lỗi nghiệp vụ, ưu tiên kiểm tra trường lỗi, mã lỗi và việc có ghi dữ liệu hay không.

## Vị trí theo module

| Thư mục | Nghiệp vụ | Ví dụ |
| --- | --- | --- |
| `authentication` | Đăng nhập, yêu cầu đặt lại mật khẩu, đổi mật khẩu, hồ sơ, nhân viên | `AuthenticationUnitTest`, `AccountBusinessRulesUnitTest` |
| `farmmanagement` | Thông tin trại, khu, chuồng, phân công công nhân | `FarmStructureBusinessRulesUnitTest`, `AreaWorkerAssignmentUnitTest` |
| `farmingoperations` | Lứa, đàn, chương trình nuôi, công việc, nhật ký và chi phí lứa | `CycleLifecycleUnitTest`, `FlockBusinessRulesUnitTest`, `BreedingSettingsUnitTest` |
| `inventory` | Hàng hóa, xuất nhập nội bộ và thiết lập danh mục | `InternalStockVoucherBusinessUnitTest`, `CatalogBusinessRulesUnitTest` |
| `finance` | Hóa đơn nhập, thẻ phân loại và đơn bán | `PurchaseBusinessRulesUnitTest`, `SalesOrderBusinessRulesUnitTest` |

Sheet `createInternalTransferCategory` mô tả việc lập phiếu **chuyển kho**. Các case của sheet này gọi `InternalStockService.create` với loại `TRANSFER`. Sheet `addNewReason` kiểm tra việc tạo lý do xuất hoặc chuyển kho.

## Đối chiếu với Report 5.1

Report 5.1 có **563 mã** ở **55 sheet chức năng**. JUnit kiểm tra backend và có test gắn với **519 mã**. Các dòng dưới đây dùng `08` để chỉ `UTCID08`. Bảng đối chiếu áp dụng cho mã nguồn ở `95e8e93` cùng bộ test trong thư mục này.

### 44 mã chưa có JUnit backend tương ứng

| Sheet | Mã case | Lý do |
| --- | --- | --- |
| `changePassword` | 08–10 | Xác nhận mật khẩu và kiểm tra trùng nằm ở form tài khoản. |
| `createBarn`, `updateBarn` | 14, 17–21 mỗi sheet | Ô sức chứa từ chối số lẻ ở giao diện. Mục tiêu cân nặng không thuộc `BarnRequest`. |
| `importFlock`, `transferFlock`, `recordFlockLoss`, `harvestFlock`, `addWeightSample` | Lần lượt 08, 06, 05, 04, 05 | Giao diện kiểm tra số lẻ trong các ô số nguyên. Kiểu dữ liệu backend là số nguyên và Jackson có thể ép kiểu. |
| `updatePurchaseInvoice` | 07, 08, 15 | Trạng thái thanh toán và số tiền trả trước không có trong payload sửa hóa đơn. |
| `createSalesOrder`, `updateSalesOrder` | 08 mỗi sheet | Case từ chối số lẻ thuộc ô nhập số lượng trên giao diện. |
| `updateSalesOrder` | 22 | Workbook chỉ ghi lỗi validation. Dữ liệu mô tả chưa phân biệt được với case hợp lệ. |
| `addDevice`, `updateDevice` | 01–09 mỗi sheet | Quản lý cấu hình thiết bị được triển khai trong `IotView.jsx` ở frontend. API Java tiếp nhận dữ liệu thiết bị có mục đích khác. |

### Những mã kiểm tra quy tắc thực tế của backend

| Sheet | Mã case | Hành vi được kiểm tra |
| --- | --- | --- |
| `createEmployee` | 02 | Service chuẩn hóa khoảng trắng ở hai đầu tên trước khi lưu. |
| `updateEmployee` | 02, 04, 07 | DTO cho phép khoảng trắng quanh tên và chấp nhận tên, email ở đúng biên 255 ký tự. |
| `updateProfile` | 04, 06, 08, 09, 14, 17, 20 | Kiểm tra dữ liệu thô theo giới hạn DTO, khả năng bỏ qua email, ngày sinh quá khứ và xung đột điện thoại. Case 20 cập nhật hồ sơ đã có và giữ lại số điện thoại của chính tài khoản. |
| `updateCurrentFarm` | 07, 08 | Kiểm tra biên 200 ký tự của tên cơ sở và 100 ký tự của người đại diện. |
| `createBarn`, `updateBarn` | 10 mỗi sheet | DTO cho phép diện tích để trống. |
| `importFlock` | 12 | Có thể nhập đàn khi bỏ trống nhà cung cấp. Service lưu số lượng và không tạo hóa đơn mua. |
| `createFarmingProgram` | 06 | DTO từ chối tên giống 101 ký tự. |
| `createWorkTask`, `updateWorkTask` | 07 mỗi sheet | Service từ chối khoảng lặp kết thúc trước ngày hiện tại. |
| `updatePurchaseInvoice` | 09, 13, 16 | Service giữ ghi chú dạng số, giữ mã chứng từ có ký tự `@` và tính tổng tiền tối thiểu 0 khi chiết khấu vượt tiền hàng. |
| `createPurchaseTag`, `updatePurchaseTag` | 05, 09 mỗi sheet | DTO nhận tên một ký tự và giá trị màu khác rỗng trong giới hạn độ dài. |
| `createCustomerContact`, `updateCustomerContact` | 04 mỗi sheet | Tên chấp nhận tối đa 200 ký tự. |
| `createInventoryItem`, `updateInventoryItem` | 04 mỗi sheet | Tên chấp nhận tối đa 150 ký tự. |
| `createMeasurementUnit`, `updateMeasurementUnit` | 14 mỗi sheet | Mô tả chấp nhận đúng 1.000 ký tự và từ chối 1.001. |
| `createBrand`, `updateBrand` | 04, 06 mỗi sheet | Loại hàng có thể để trống. Ghi chú chấp nhận tối đa 1.000 ký tự. |
| `createProductType`, `updateProductType`, `createWarehouseCategory`, `updateWarehouseCategory` | 06 mỗi sheet | Mô tả chấp nhận tối đa 1.000 ký tự. |
| `createProductCategory`, `updateProductCategory` | 05–07, 09 mỗi sheet | Các thuộc tính quy cách, nhãn hiệu và loại hàng có thể để trống. Mô tả chấp nhận tối đa 1.000 ký tự. |
| `addNewReason` | 10, 11 | Tên chấp nhận tối đa 150 ký tự và mô tả tối đa 1.000 ký tự. |

Một mã có thể được chạy ở cả tầng DTO và tầng service. Các test xác minh OTP và hoàn tất đặt lại mật khẩu được giữ lại như kiểm thử bổ sung. Toàn bộ dữ liệu chuẩn bị trong bộ unit là fixture trong bộ nhớ.
