# OCR bán hàng BH00004 — gpt-6.2-sol

- Thời gian: 2026-12-14T00:00:03.956309+07:00.
- Model cấu hình và phản hồi: `gpt-6.2-sol` / `gpt-6.2-sol`.
- Luồng thành công: 29.178 giây; 2 lần gọi (đọc chính và kiểm tra chữ viết tay).
- Dùng hàm production `extract_weight_slip`, cùng ảnh/prompt/tiền xử lý/đối soát. Không gửi golden cho mô hình. Không qua HTTP Java hoặc UI trình duyệt, không tạo hóa đơn và không ghi database.
- Lần đầu gặp HTTP 400 vì `max_tokens` không được model hỗ trợ. Đã bổ sung tiền tố `gpt-6` vào nhánh reasoning hiện có để dùng `max_completion_tokens=8192`, `reasoning_effort=low`, không gửi `temperature`. Prompt và logic đối soát không đổi. Đây là khác biệt cấu hình request so với baseline 4o-mini (`max_tokens=4096`, `temperature=0`).
- Phản hồi lỗi được giữ riêng trong `provider_calls.http400.json` và `metadata.http400.json`; không trộn vào kết quả thành công.
- Bộ kiểm thử tương thích model và luồng OCR bán hàng/chữ viết tay: 24 tests đạt. Cần khởi động lại AI service đang chạy để nạp bản sửa nếu không có auto-reload.
- Golden: `bang_doi_soat_30_phieu_ban-v2.xlsx`, sheet `Tong_Hop_30_Phieu`, vùng `A5:W5`. Hash ảnh, workbook và toàn bộ file baseline 4o-mini đã xác minh không đổi.

## So sánh nhanh

| Chỉ số | gpt-4o-mini | gpt-6.2-sol |
|---|---|---|
| Khớp nghiêm ngặt 15 trường trực tiếp | 9/15 | 12/15 |
| Khớp khi chỉ bỏ khoảng trắng trong mã phiếu | 9/15 | 13/15 |
| Trường yêu cầu đối chiếu trong JSON cuối | 5 | 1 |
| Thời gian chạy toàn luồng | 29.803 giây | 29.178 giây |
| Tổng con / kg / đơn giá / thành tiền | Khớp | Khớp |

Điểm khớp tính theo cùng tập trường và quy tắc so sánh baseline: số sai lệch tối đa 0,001; chuỗi bỏ khoảng trắng ở hai đầu và không phân biệt hoa/thường, không bỏ dấu hoặc tự thay tên khách. Null được tính chưa khớp. Chỉ số bổ sung chỉ bỏ khoảng trắng trong mã phiếu, không áp dụng cho tên hay ngày. Một ảnh không đủ kết luận chất lượng toàn bộ model.

## Đối chiếu từng trường

| Trường | Golden | 4o-mini cuối | 6.2 lần 1 | 6.2 kiểm tra | 6.2 cuối | Khớp nghiêm ngặt |
|---|---|---|---|---|---|---|
| Mã phiếu | BH00004 | BH00004 | BH 00004 | BH 00004 | BH 00004 | Chưa khớp |
| Ngày cân | 2026-05-10 | null | 2026-10-05 | 2026-10-05 | 2026-10-05 | Chưa khớp |
| Khu vực nuôi | Khu Gà Mía | null | Khu Gà Mía | Khu Gà Mía | Khu Gà Mía | Có |
| Chuồng | Mía 1 | Mái 1 | Mía 1 | Mía 1 | Mía 1 | Có |
| Khách hàng | Nguyễn Văn Hải | Anh Hải | Anh Hải | Nguyễn Văn Hải | null | Chưa khớp |
| SĐT khách | 0987652431 | null | 0987652431 | 0987652431 | 0987652431 | Có |
| Tổng số con | 115 | 115 | 115 | 115 | 115 | Có |
| Trống (con) | 115 | null | 115 | 115 | 115 | Có |
| Mái (con) | 0 | 0 | 0 | 0 | 0 | Có |
| Tổng lồng | 15 | 15 | 15 | 15 | 15 | Có |
| Tổng cân cả bì (kg) | 408 | 408.0 | 408 | null | 408.0 | Có |
| Tổng bì (kg) | 60 | 60.0 | 60 | null | 60.0 | Có |
| Cân thực tế (kg) | 348 | 348.0 | 348 | 348 | 348.0 | Có |
| Đơn giá (đ/kg) | 88000 | 88000.0 | 88000 | 88000 | 88000.0 | Có |
| Tổng thành tiền (VNĐ) | 30624000 | 30624000.0 | 30624000 | 30624000 | 30624000.0 | Có |

## Những khác biệt cần hiểu đúng

1. **SĐT, khu nuôi, chuồng và số trống:** model mới đọc đúng `0987652431`, `Khu Gà Mía`, `Mía 1`, `115` trống; kết quả cuối giữ được cả bốn trường. 4o-mini để trống SĐT/khu/số trống và đọc chuồng thành `Mái 1`.
2. **Ngày cân:** model mới đọc `2026-10-05` ở cả hai lượt, phù hợp ảnh `05/10/2026` khi đọc ngày/tháng/năm. Golden chứa `2026-05-10`, nên phép so sánh nghiêm ngặt vẫn chưa khớp. Cần xác nhận ngày trong golden; không tự sửa file đáp án.
3. **Mã phiếu:** model trả `BH 00004`, golden là `BH00004`. Khác một khoảng trắng, không khác các chữ/số. JSON gốc được giữ nguyên; chỉ số bổ sung cho phép chuẩn hóa khoảng trắng để nhìn rõ khác biệt này.
4. **Tên khách:** lượt chính đọc `Anh Hải` ở dòng Người mua; lượt kiểm tra đọc `Nguyễn Văn Hải` từ tên đầy đủ có trên ảnh/golden. Cả hai có thể chỉ cùng người nhưng hàm đối soát chưa nhận biết quan hệ tên gọi/tên đầy đủ nên đặt `customer=null` và yêu cầu kiểm tra. Đây là hạn chế hậu xử lý, không thể nói model mới không đọc được tên.
5. **Chữ tiền bằng chữ:** lượt chính đọc `Ba mươi triệu sáu trăm hai mươi tư nghìn đồng chẵn`, khớp nội dung golden nếu bỏ dấu chấm cuối câu. Field này dùng nội bộ, không xuất ra JSON cuối; không tính trong 15 trường trực tiếp.
6. **Cảnh báo cuối:** chỉ còn `customer`; các trường ngày, điện thoại, khu, số trống không còn cờ đối chiếu ở kết quả mới. Không sửa thêm quy tắc tên khách hoặc chuẩn hóa mã để tăng điểm trong lần thử này.

## Mười lượt cân

Golden workbook cung cấp số tổng, không có đáp án từng ô cho từng lượt. Bảng sau là kết quả cuối; xác minh tổng và công thức nội bộ, không coi đó là chứng minh 100% độ chính xác từng ô so với golden.

| Mã cân | Số lồng | Cả bì kg | Bì kg | Thực tế kg | Số con | Trống | Mái |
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

Tổng 10 lượt khớp golden; gross − tare = net và trống + mái = số con ở mọi lượt. 348 × 88.000 = 30.624.000 đ. Bì/lồng suy ra 60/15 = 4 kg; bình quân 348/115 ≈ 3,03 kg/con. Các giá trị suy ra không được cộng vào điểm trích xuất trực tiếp.
Tuổi gà, tên công nhân, tên chủ trại/kế toán không thuộc contract đầu ra OCR hiện tại, nên không bị tính là lỗi model. Loại xuất Trống được xác nhận từ các lượt cân và tổng trống/mái.

## Bản nháp frontend

Hàm `buildOcrSalesLines` với JSON cuối tạo một dòng MALE: 115 con, 348 kg, đơn giá 88.000 đ/kg. Chưa chọn đàn nguồn từ database và chưa lưu đơn. Khách hàng còn để trống cần người dùng xác nhận.

## Tệp kết quả

- `provider_calls.json`: phản hồi gốc của cả hai lần gọi thành công, không có API key.
- `ocr_result.json`: kết quả cuối sau đối soát.
- `frontend_sales_lines.json`: dòng hàng do frontend dựng từ kết quả cuối.
- `comparison.json`: kết quả so từng trường và các kiểm tra tổng.
- `golden.json`, `source_manifest.json`, `baseline_manifest.json`: snapshot nguồn và hash bảo toàn dữ liệu.
- `metadata.json`: thời gian, model và hash code của lần thành công; các tệp `.http400.json` giữ lỗi ban đầu.

Không ghi đè hoặc thay đổi bất kỳ tệp kết quả gpt-4o-mini nào.
