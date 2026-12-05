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

## Các case không chạy trong bộ JUnit này

Trong bảng dưới, `04` là `UTCID04`. Mỗi lý do áp dụng cho các sheet và mã được ghi cùng dòng.

| Sheet | Mã case | Lý do |
| --- | --- | --- |
| `changePassword` | 08–10 | Xác nhận mật khẩu và kiểm tra trùng được xử lý ở form tài khoản. |
| `updateProfile` | 04, 06, 08, 14, 17, 20 | Giới hạn của ô nhập, quy tắc bắt buộc theo vai trò hoặc giới hạn tuổi nằm ở form. Case 20 có dữ liệu backend giống case 01. |
| `createEmployee`, `updateEmployee` | 02. Riêng update còn 04, 07 | Xử lý khoảng trắng và giới hạn ô nhập. Với giá trị dài đúng 255 ký tự, DTO update áp dụng giới hạn tối đa 255. |
| `updateCurrentFarm` | 07, 08 | Excel dùng chuỗi rút gọn và mô tả kết quả lưu qua form. DTO hiện giới hạn tên cơ sở 200 và người đại diện 100 ký tự. |
| `createBarn`, `updateBarn` | 10, 14, 17–21 | Diện tích có thể để trống ở backend. Số lẻ được xử lý ở ô số nguyên. Mục tiêu cân nặng không thuộc `BarnRequest`. |
| `importFlock` | 08, 12 | Số ngày tuổi lẻ là case ô nhập. Backend cho phép không có nhà cung cấp để hỗ trợ luồng nhập đàn không gắn hóa đơn mua. |
| `transferFlock`, `recordFlockLoss`, `harvestFlock`, `addWeightSample` | Lần lượt 06, 05, 04, 05 | Kiểm tra ô số nguyên tại form. DTO nhận kiểu số nguyên và cách Jackson ép số lẻ khác kỳ vọng của form. |
| `createFarmingProgram` | 06 | Form chặn ở 100 ký tự giống gà. Backend cũng giới hạn 100 ký tự. |
| `createWorkTask`, `updateWorkTask` | 07 | Backend chấp nhận ngày bắt đầu đã qua nếu công việc vẫn còn hiệu lực và khoảng ngày hợp lệ. |
| `updatePurchaseInvoice` | 07–09, 13, 15, 16 | DTO sửa hóa đơn không có trường thanh toán. Các ràng buộc nội dung ghi chú, ký tự chứng từ và giá trị chiết khấu khi sửa khác với luồng tạo. |
| `createPurchaseTag`, `updatePurchaseTag` | 05, 09 | Mẫu kiểm tra độ dài tối thiểu và màu theo form. DTO chỉ yêu cầu tên và màu khác rỗng, có giới hạn tối đa. |
| `createSalesOrder`, `updateSalesOrder` | 08. Riêng update còn 22 | Ô số lượng nguyên được xử lý ở form. Case 22 chỉ ghi lỗi validation, chưa nêu trường hoặc input khác case chuẩn. |
| `createCustomerContact`, `updateCustomerContact` | 04 | Kết quả lưu qua ô giới hạn tên. DTO giới hạn tên 200 ký tự. |
| `createInventoryItem`, `updateInventoryItem` | 04 | Case nhập quá dài rồi lưu sau khi ô nhập giới hạn tên. DTO giới hạn tên 150 ký tự. |
| `createMeasurementUnit`, `updateMeasurementUnit` | 14 | Mẫu kỳ vọng lỗi tại đúng 1.000 ký tự. DTO cho phép tối đa 1.000 ký tự mô tả. |
| `createBrand`, `updateBrand` | 04, 06 | Loại hàng có thể để trống ở backend. DTO cho phép tối đa 1.000 ký tự ghi chú. |
| `createProductType`, `updateProductType`, `createWarehouseCategory`, `updateWarehouseCategory` | 06 | Mẫu kỳ vọng lỗi tại đúng 1.000 ký tự. DTO cho phép tối đa 1.000 ký tự mô tả. |
| `createProductCategory`, `updateProductCategory` | 05–07, 09 | Đơn vị, nhãn hiệu và loại hàng là tùy chọn trong DTO. Độ dài 1.000 ký tự mô tả vẫn hợp lệ. |
| `addNewReason` | 10, 11 | Mẫu lưu thành công qua form. Payload thô 151 ký tự tên hoặc 1.001 ký tự mô tả vượt giới hạn backend. |
| `addDevice`, `updateDevice` | 01–09 ở mỗi sheet | Thêm và sửa cấu hình relay trên trình duyệt qua `IotView.jsx`. |

Riêng `updateProfile / UTCID09`, workbook ghi cập nhật thành công với số điện thoại của tài khoản khác. Backend hiện trả xung đột ở trường `phone`. Test mang mã này kiểm tra quy tắc hiện tại của backend.

Bộ JUnit này kiểm tra từng tầng. Một case có thể xuất hiện ở cả test validate request và test service. Số lượt JUnit có thể lớn hơn số mã case duy nhất.
