# Thử nghiệm OCR bán hàng — BH00004

- Thời gian: 2026-12-13T23:51:29.428204+07:00
- Model cấu hình: `gpt-4o-mini`; model trong phản hồi: `gpt-4o-mini-2024-07-18`.
- Thời gian chạy toàn luồng: 29.803 giây; 2 lần gọi OpenAI (đọc chính và kiểm tra chữ viết tay).
- Chạy hàm production `extract_weight_slip` của AI service, cùng xử lý ảnh/prompt/đối soát với menu bán hàng. Không qua HTTP Java hoặc phiên đăng nhập trình duyệt; không lưu đơn, không trừ tồn, không ghi database.
- Chỉ ảnh được gửi cho mô hình; không đưa golden dataset vào prompt; không thay đổi model, prompt hoặc code nghiệp vụ.
- Golden: `bang_doi_soat_30_phieu_ban-v2.xlsx`, sheet `Tong_Hop_30_Phieu`, vùng `A5:W5`. SHA-256 ảnh và workbook khớp trước/sau khi chạy.

## Kết quả đối chiếu các trường trực tiếp

Khớp 9/15 trường đầu ra trực tiếp theo phép so sánh nghiêm ngặt với golden. Đây không phải đánh giá chất lượng toàn bộ OCR từ một ảnh; tên người mua và ngày có lưu ý nguồn dữ liệu bên dưới. Các trường null được tính chưa khớp, không coi là sai số 0.

| Trường | Golden | Mô hình lần 1 | Mô hình kiểm tra | Kết quả sau xử lý | Khớp golden |
|---|---|---|---|---|---|
| Mã phiếu | BH00004 | BH00004 | BH00004 | BH00004 | Có |
| Ngày cân | 2026-05-10 | 2025-10-05 | 2023-10-05 | null | Chưa khớp |
| Khu vực nuôi | Khu Gà Mía | Khu Gà Mào | Khu vực nuôi: 16 chuồng Gà Mái | null | Chưa khớp |
| Chuồng | Mía 1 | Mái 1 | Mái 1 | Mái 1 | Chưa khớp |
| Khách hàng | Nguyễn Văn Hải | Anh Hải | Anh Hải | Anh Hải | Chưa khớp |
| SĐT khách | 0987652431 | 0989652431 | 0987652431 | null | Chưa khớp |
| Tổng số con | 115 | 115 | 115 | 115 | Có |
| Trống (con) | 115 | 0 | 115 | null | Chưa khớp |
| Mái (con) | 0 | 0 | 0 | 0 | Có |
| Tổng lồng | 15 | 15 | 15 | 15 | Có |
| Tổng cân cả bì (kg) | 408 | 408 | null | 408.0 | Có |
| Tổng bì (kg) | 60 | 60 | null | 60.0 | Có |
| Cân thực tế (kg) | 348 | 348 | 409 | 348.0 | Có |
| Đơn giá (đ/kg) | 88000 | 88000 | 88000 | 88000.0 | Có |
| Tổng thành tiền (VNĐ) | 30624000 | 30624000 | 30624000 | 30624000.0 | Có |

## Các trường còn lại trong golden

| Trường | Golden | Kết quả / phạm vi đánh giá |
|---|---|---|
| Số mã cân | 10 | 10 lượt trong kết quả; khớp số lượt, không phải chứng minh mọi ô của từng lượt đúng. |
| Bì/lồng (kg) | 4 | Suy từ tổng bì/tổng lồng: 60/15 = 4; không phải trường trích xuất độc lập. |
| Bình quân (kg/con) | 3,03 | Suy từ 348/115, làm tròn 2 chữ số = 3,03; không phải trường trích xuất độc lập. |
| Loại xuất | Trống | Hàm frontend `buildOcrSalesLines` tạo một dòng MALE: 115 con, 348 kg, 88.000 đ/kg từ bằng chứng 10 lượt cân. |
| Tuổi gà (ngày) | 91 | Không có trường riêng trong contract OCR hiện tại; không đưa vào điểm OCR. |
| Công nhân bắt cân | Nguyễn Văn Tuấn | Contract OCR hiện tại không xuất tên người ký; không đưa vào điểm OCR. |
| Chủ trại / Kế toán | Miền Bính | Contract OCR hiện tại không xuất tên người ký; không đưa vào điểm OCR. |
| Số tiền viết bằng chữ | Ba mươi triệu sáu trăm hai mươi tư nghìn đồng chẵn. | Lần 1: Ba mươi sáu triệu hai trăm bốn mươi nghìn đồng. Không khớp. Trường này được xử lý nội bộ và không xuất trong JSON cuối. |

## Mười lượt cân sau xử lý

Golden workbook chỉ có số tổng, không có nhãn đáp án cho từng lượt. Bảng dưới là dữ liệu OCR; chỉ kiểm tra được số lượt, tổng và tính nhất quán, không chấm độ chính xác từng ô so với golden.

| Mã cân | Số lồng | Cân cả bì (kg) | Bì (kg) | Cân thực tế (kg) | Số con | Trống | Mái |
|---|---|---|---|---|---|---|---|
| 1 | 2 | 56.5 | 8.0 | 48.5 | 16 | 16 | 0 |
| 2 | 1 | 25.5 | 4.0 | 21.5 | 7 | 7 | 0 |
| 3 | 2 | 53.5 | 8.0 | 45.5 | 15 | 15 | 0 |
| 4 | 2 | 56.5 | 8.0 | 48.5 | 16 | 16 | 0 |
| 5 | 2 | 56.5 | 8.0 | 48.5 | 16 | 16 | 0 |
| 6 | 1 | 22.0 | 4.0 | 18.0 | 6 | 6 | 0 |
| 7 | 2 | 56.0 | 8.0 | 48.0 | 16 | 16 | 0 |
| 8 | 1 | 25.0 | 4.0 | 21.0 | 7 | 7 | 0 |
| 9 | 1 | 25.5 | 4.0 | 21.5 | 7 | 7 | 0 |
| 10 | 1 | 31.0 | 4.0 | 27.0 | 9 | 9 | 0 |
| Tổng | 15 | 408 | 60 | 348 | 115 | 115 | 0 |

Các tổng trên khớp golden; từng lượt khớp gross − tare = net và trống + mái = số con. 348 × 88.000 = 30.624.000 đ.

## Những điểm cần đối chiếu

1. **Ngày cân:** lần 1 đọc `2025-10-05`, lần kiểm tra đọc `2023-10-05`; hậu xử lý đặt `date=null` vì không thống nhất. Trên ảnh thấy `05/10/2026`; theo định dạng ngày/tháng/năm là 05-10-2026. Golden chứa `2026-05-10` (10-05-2026). Cần xác nhận ngày trong golden, không tự sửa workbook. Hai lần mô hình đều đọc khác năm 2026 dù hiểu ngày/tháng theo cách nào.
2. **Tên khách:** cả hai lần đọc `Anh Hải`, đúng dòng Người mua nhìn thấy trên ảnh nhưng không khớp đầy đủ `Nguyễn Văn Hải` trong golden. Ảnh có tên đầy đủ ở phần chữ ký. Đây là khác biệt vị trí/độ đầy đủ của tên, không tự quy thành lỗi nhận dạng chữ tại ô Người mua.
3. **SĐT:** lần 1 đọc `0989652431` thay vì `0987652431`; lần kiểm tra đọc đúng. Hậu xử lý không chọn một lần mà để null và yêu cầu người dùng đối chiếu.
4. **Khu nuôi:** lần 1 đọc `Khu Gà Mào`, lần kiểm tra đọc `Khu vực nuôi: 16 chuồng Gà Mái`; đầu ra cuối để null, trong khi golden là `Khu Gà Mía`.
5. **Chuồng:** cả hai lần đọc `Mái 1` thay vì `Mía 1`, nên lỗi này vẫn còn trong kết quả cuối và không có cờ đối chiếu riêng ở barnName.
6. **Số trống tổng:** lần 1 trả 0, mâu thuẫn tổng 115 trống của các lượt; hậu xử lý xóa tổng này và giữ cờ đối chiếu. Lần kiểm tra trả 115 nhưng không được phục hồi vào tổng cuối. Không phải không đọc được giới tính ở cả 10 lượt: dữ liệu từng lượt cuối vẫn là 115 trống, 0 mái.
7. **Lần kiểm tra không luôn tốt hơn:** trả tổng cân thực tế 409 kg và nhầm số lồng thành số con ở các lượt; dòng 3 net=48,5 và dòng 5 net=41,5 cũng khác lần đầu. Luồng cuối giữ 10 lượt từ lần đầu và giữ đúng tổng 348 kg nhờ đối soát. Không trộn raw lần 2 với các lượt cuối khi chấm kết quả.
8. **Đầu vào form bán hàng:** chạy hàm frontend hiện tại với JSON cuối tạo được dòng trống 115 con/348 kg/88.000 đ/kg. Chưa thể coi là đơn sẵn sàng lưu vì ngày/khu/khách/chuồng vẫn cần kiểm tra, và chưa chọn đàn nguồn từ database.

## Cảnh báo và trường cần kiểm tra từ hệ thống

Trường cần kiểm tra: `maleQuantity`, `phone`, `date`, `areaName`, `femaleQuantity`.

- Số con trống tổng kết chưa khớp các lượt cân. Vui lòng đối chiếu.
- Chưa xác định đủ số trống/mái. Vui lòng đối chiếu hai cột này hoặc chọn rõ đàn xuất bán.
- Số điện thoại: các lần đọc chữ viết tay chưa thống nhất. Vui lòng đối chiếu phiếu gốc.
- Ngày cân: các lần đọc chữ viết tay chưa thống nhất. Vui lòng đối chiếu phiếu gốc.
- Khu nuôi: các lần đọc chữ viết tay chưa thống nhất. Vui lòng đối chiếu phiếu gốc.

## Tệp lưu lại

- `provider_calls.json`: phản hồi nguyên bản của cả hai lần gọi mô hình (không chứa API key).
- `ocr_result.json`: JSON cuối mà dịch vụ OCR trả ra.
- `frontend_sales_lines.json`: dòng hàng tạo từ JSON cuối bằng hàm frontend hiện tại; không ghi đơn.
- `comparison.json`: đối chiếu từng trường và các kiểm tra tổng.
- `golden.json`, `source_manifest.json`: snapshot dòng golden và hash nguồn.
- `metadata.json`: model, thời gian và hash service; `metadata.connection_error.json` giữ lần kết nối sandbox thất bại trước khi người dùng cho phép gửi ảnh.
