# Đánh giá OCR 30 phiếu cân bán hàng — ưu tiên số liệu

## Phạm vi và quy tắc

- Model: **gpt-6.2-sol**; provider: OpenAI.
- Thực hiện: 2026-12-15T01:00:27.228768+07:00 đến 2026-12-15T01:07:46.976983+07:00.
- Thời gian toàn bộ: 439.7 giây, 2 ảnh song song.
- Cấu hình request theo production: `max_completion_tokens=8192`, `reasoning_effort=low`; không gửi `temperature`.

- 30 ảnh BH00004–BH00033; golden từ sheet `Tong_Hop_30_Phieu`, A5:W34 của `bang_doi_soat_30_phieu_ban-v2.xlsx`.
- Bỏ qua ngày và tên khách hàng trong mọi điểm số/điều kiện đạt. Không sửa golden, prompt, model hay logic đối soát để nâng điểm.
- Chạy hàm production của AI service giống luồng trích xuất phía sau menu bán hàng; không đăng nhập UI, không gọi lưu đơn, không trừ tồn hoặc ghi DB.
- 10 trường chính: SĐT và 9 trường số ở bảng dưới. Số con/trống/mái/lồng phải đúng tuyệt đối; kg cho sai lệch tối đa 0,001; tiền và đơn giá tối đa 0,01 đồng. Null/thiếu không được coi là 0. SĐT bỏ dấu cách/dấu phân cách, quy +84 về 0, phải khớp đầy đủ chữ số.
- 5 trường trọng tâm: SĐT, tổng số con, kg thực tế, đơn giá, tổng tiền. Mã phiếu dùng định danh ảnh để nối golden, không chấm khoảng trắng trong mã.
- Lỗi provider/timeout được thử lại tối đa một lần; giữ mọi phản hồi và lỗi. Không thử lại bản đọc thành công chỉ vì chưa khớp golden. Tỷ lệ tính trên đủ 30 ảnh, không loại ảnh lỗi API khỏi mẫu số.
- Golden chỉ có số tổng: không thể chấm chính xác từng ô lượt cân; chỉ đối chiếu số lượt và các tổng. Bì/lồng và kg/con suy ra không được cộng thành trường OCR độc lập. Tuổi gà/người ký không nằm trong contract hiện tại.

## Tổng kết

- OCR trả kết quả thành công: **30/30**.
- Đúng cả 5 trường trọng tâm: **16/30**.
- Đúng cả 10 trường chính: **15/30**.
- Tổng trường chính khớp sau đối soát: **276/300 (92.00%)**.
- Đúng số lượt cân: **30/30** (chỉ kiểm tra bổ sung, không cộng vào 10 trường chính).

## Ma trận theo trường

| Trường | Lần đọc chính của model | Kết quả cuối sau đối soát | Tổng phiếu |
|---|---:|---:|---:|
| SĐT khách | 22 | 22 | 30 |
| Tổng số con | 30 | 28 | 30 |
| Trống (con) | 27 | 26 | 30 |
| Mái (con) | 28 | 26 | 30 |
| Tổng lồng | 30 | 29 | 30 |
| Tổng cân cả bì (kg) | 30 | 30 | 30 |
| Tổng bì (kg) | 30 | 30 | 30 |
| Cân thực tế (kg) | 30 | 30 | 30 |
| Đơn giá (đ/kg) | 28 | 28 | 30 |
| Tổng thành tiền (VNĐ) | 27 | 27 | 30 |

## Kết quả từng phiếu

| Phiếu | OCR | Khớp /10 | Đạt 5 trường trọng tâm | Số lượt | Sai/thiếu số liệu |
|---|---|---:|---|---|---|
| BH00004 | Có | 10 | Có | 10/10 | Không |
| BH00005 | Có | 10 | Có | 13/13 | Không |
| BH00006 | Có | 10 | Có | 10/10 | Không |
| BH00007 | Có | 9 | Chưa | 15/15 | SĐT khách |
| BH00008 | Có | 10 | Có | 11/11 | Không |
| BH00009 | Có | 8 | Chưa | 12/12 | SĐT khách, Đơn giá (đ/kg) |
| BH00010 | Có | 10 | Có | 14/14 | Không |
| BH00011 | Có | 10 | Có | 10/10 | Không |
| BH00012 | Có | 9 | Chưa | 11/11 | SĐT khách |
| BH00013 | Có | 9 | Chưa | 12/12 | SĐT khách |
| BH00014 | Có | 10 | Có | 11/11 | Không |
| BH00015 | Có | 10 | Có | 10/10 | Không |
| BH00016 | Có | 9 | Chưa | 11/11 | SĐT khách |
| BH00017 | Có | 9 | Chưa | 10/10 | SĐT khách |
| BH00018 | Có | 10 | Có | 11/11 | Không |
| BH00019 | Có | 10 | Có | 13/13 | Không |
| BH00020 | Có | 9 | Chưa | 12/12 | Tổng thành tiền (VNĐ) |
| BH00021 | Có | 7 | Chưa | 13/13 | Tổng số con, Trống (con), Mái (con) |
| BH00022 | Có | 10 | Có | 12/12 | Không |
| BH00023 | Có | 9 | Chưa | 12/12 | Đơn giá (đ/kg) |
| BH00024 | Có | 8 | Có | 13/13 | Trống (con), Mái (con) |
| BH00025 | Có | 6 | Chưa | 14/14 | SĐT khách, Trống (con), Mái (con), Tổng lồng |
| BH00026 | Có | 9 | Chưa | 13/13 | SĐT khách |
| BH00027 | Có | 9 | Chưa | 15/15 | Tổng thành tiền (VNĐ) |
| BH00028 | Có | 7 | Chưa | 14/14 | Tổng số con, Trống (con), Mái (con) |
| BH00029 | Có | 10 | Có | 15/15 | Không |
| BH00030 | Có | 10 | Có | 14/14 | Không |
| BH00031 | Có | 9 | Chưa | 15/15 | Tổng thành tiền (VNĐ) |
| BH00032 | Có | 10 | Có | 14/14 | Không |
| BH00033 | Có | 10 | Có | 15/15 | Không |

## Sai khác cụ thể

### BH00007

- SĐT khách: golden **0974328615**, kết quả **0974328645**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00009

- SĐT khách: golden **0987652431**, kết quả **null**.
- Đơn giá (đ/kg): golden **89000**, kết quả **83000.0**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00012

- SĐT khách: golden **0987652431**, kết quả **null**.
- Cờ cần kiểm tra số liệu: phone.

### BH00013

- SĐT khách: golden **0968241753**, kết quả **0968241573**.

### BH00016

- SĐT khách: golden **0987652431**, kết quả **null**.
- Cờ cần kiểm tra số liệu: phone.

### BH00017

- SĐT khách: golden **0974328615**, kết quả **0974328619**.

### BH00020

- Tổng thành tiền (VNĐ): golden **19167500**, kết quả **null**.
- Cờ cần kiểm tra số liệu: totalWeight.

### BH00021

- Tổng số con: golden **85**, kết quả **null**.
- Trống (con): golden **85**, kết quả **null**.
- Mái (con): golden **0**, kết quả **null**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00023

- Đơn giá (đ/kg): golden **83000**, kết quả **null**.
- Cờ cần kiểm tra số liệu: unitPrice.

### BH00024

- Trống (con): golden **45**, kết quả **85**.
- Mái (con): golden **40**, kết quả **0**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00025

- SĐT khách: golden **0968241753**, kết quả **0988241753**.
- Trống (con): golden **45**, kết quả **0**.
- Mái (con): golden **55**, kết quả **100**.
- Tổng lồng: golden **15**, kết quả **null**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00026

- SĐT khách: golden **0968241753**, kết quả **null**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00027

- Tổng thành tiền (VNĐ): golden **30616000**, kết quả **30616009.0**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00028

- Tổng số con: golden **90**, kết quả **null**.
- Trống (con): golden **40**, kết quả **null**.
- Mái (con): golden **50**, kết quả **null**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

### BH00031

- Tổng thành tiền (VNĐ): golden **24705000**, kết quả **24705008.0**.
- Cờ cần kiểm tra số liệu: phone, quantity, maleQuantity, femaleQuantity, totalCages, totalWeight, unitPrice, totalAmount.

## Giới hạn và bằng chứng

- Điểm đánh giá số liệu tách khỏi cảnh báo tên/ngày. Trường khớp nhưng bị đánh dấu review vẫn giữ cờ, không coi là đã xác nhận nghiệp vụ.
- `provider_calls/`: phản hồi model từng lần gọi, các lựa chọn request không chứa API key. `results/`: kết quả cuối, thời gian, từng lần thử và so sánh từng trường.
- `golden.json`, `source_manifest.json`, `metadata.json`: nguồn, hash, model và cấu hình đánh giá. Báo cáo cũ không bị ghi đè.
- Đây là kiểm thử chất lượng trích xuất trên bộ 30 ảnh, không chứng minh luồng lưu đơn/FIFO hoặc độ đúng trên dữ liệu ngoài bộ này.

<!-- supplementary -->
## Kiểm tra bổ sung trên dữ liệu lượt cân và form

- Lần đọc chính của model khớp **282/300** trường; sau đối soát là **276/300**. Đối soát có thể để trống trường đúng ở lượt đầu khi tổng dòng hoặc lượt kiểm tra không xác nhận được, nên đây không chỉ là điểm của riêng model.
- Tổng từng lượt khớp đủ 7 số tổng golden: **25/30** (kiểm tra tổng, không phải chấm từng ô độc lập).
- Có cờ đối chiếu ở trường số liệu/SĐT: **22/30**; có thể khớp golden mà dịch vụ vẫn yêu cầu kiểm tra.
- Phiếu có lượt kiểm tra chữ viết tay bị ngắt/timeout: **18/30**. Giữ nguyên timeout production, không nới để nâng điểm.
- Phiếu thử lại do lỗi chạy: **0/30**; không thử lại vì đọc sai.
- Form frontend dựng được đúng tổng con/trống/mái/kg/thành tiền từ JSON cuối: **20/30**; nếu yêu cầu thêm SĐT đúng: **14/30**.
- Frontend được kiểm tra bằng hàm thật `buildOcrSalesLines` chạy offline trên kết quả đã lưu; không chọn đàn nguồn hoặc lưu đơn. Đây là chỉ số bổ sung, không thay điểm 10 trường OCR chính.

| Phiếu | Tổng 7 trường từ lượt cân khớp | Số liệu dòng hàng frontend khớp | Số trường số liệu cần đối chiếu |
|---|---|---|---:|
| BH00004 | Có | Có | 8 |
| BH00005 | Có | Có | 8 |
| BH00006 | Có | Chưa | 0 |
| BH00007 | Có | Có | 8 |
| BH00008 | Có | Có | 0 |
| BH00009 | Có | Chưa | 8 |
| BH00010 | Có | Có | 8 |
| BH00011 | Có | Có | 0 |
| BH00012 | Có | Có | 1 |
| BH00013 | Có | Có | 0 |
| BH00014 | Có | Có | 0 |
| BH00015 | Có | Có | 0 |
| BH00016 | Có | Có | 1 |
| BH00017 | Có | Có | 0 |
| BH00018 | Có | Có | 0 |
| BH00019 | Có | Chưa | 8 |
| BH00020 | Chưa | Chưa | 1 |
| BH00021 | Chưa | Chưa | 8 |
| BH00022 | Có | Có | 8 |
| BH00023 | Có | Chưa | 1 |
| BH00024 | Chưa | Chưa | 8 |
| BH00025 | Chưa | Chưa | 8 |
| BH00026 | Có | Có | 8 |
| BH00027 | Có | Có | 8 |
| BH00028 | Chưa | Chưa | 8 |
| BH00029 | Có | Có | 8 |
| BH00030 | Có | Chưa | 8 |
| BH00031 | Có | Có | 8 |
| BH00032 | Có | Có | 8 |
| BH00033 | Có | Có | 8 |

## Các lưu ý khi đọc điểm số

- Điểm chính là so sánh máy với file golden đã cung cấp, không tự đổi đáp án sau khi nhìn ảnh. Vì thế chưa khớp golden chưa chắc đồng nghĩa mô hình đọc sai mực trên ảnh.
- **BH00009 — SĐT:** quan sát ảnh gốc thấy dòng SĐT để trống, trong khi golden có `0987652431`. Trả null ở trường này phù hợp phần mực nhìn thấy, nhưng điểm đối chiếu golden vẫn tính chưa khớp.
- **BH00009 — đơn giá:** chữ viết tay ở đầu phiếu có nét giống `83.000`, nhưng tổng tiền `25.009.000` với 281 kg tương ứng `89.000` đ/kg, cũng là đơn giá trong golden. Đây là điểm mơ hồ/mâu thuẫn của chứng từ cần người dùng xác nhận; không tự sửa ảnh hoặc golden, không tuyên bố chắc chắn OCR sai khi chỉ nhìn con số đầu phiếu.
- **BH00013 — SĐT:** quan sát ảnh thấy `0968.241.573`, tương ứng kết quả `0968241573`; golden lại ghi `0968241753`. Cần kiểm tra đáp án SĐT của phiếu này. Không loại trường này khỏi điểm chính hay sửa golden.
- **BH00024 — phân loại giới tính:** 13 lượt trên ảnh đều điền số con ở cột Trống, cột Mái là 0; cộng được 85 trống/0 mái, cũng là kết quả OCR. Golden lại là 45 trống/40 mái. Hai trường giới tính vẫn bị tính chưa khớp golden trong ma trận, nhưng không nên quy ngay thành lỗi nhận dạng của model.
- **BH00025 — phân loại giới tính và lồng:** 14 lượt trên ảnh đều điền số con ở cột Mái, cột Trống là 0, tổng 100 mái; OCR trả 0 trống/100 mái. Golden lại là 45 trống/55 mái. Số lồng từng lượt có mâu thuẫn với tổng 15 lồng ở cuối phiếu, nên hệ thống yêu cầu đối chiếu số lồng. Cần kiểm tra lại nguồn ảnh/đáp án trước khi dùng để kết luận chất lượng phân loại trống/mái.
- Các ảnh crop `review_numeric_headers.jpg` và `review_BH00009_BH00013.jpg` chỉ dùng xem lại bằng mắt sau OCR, không được gửi thêm cho model và không thay ảnh đầu vào của phép thử.
- `review_gender_BH00024_BH00025.jpg` là ảnh crop đối chiếu riêng hai bảng phân loại trên, không dùng làm input bổ sung cho model.
- Golden có các phép tính tổng trống+mái, cả bì−bì, kg×đơn giá, bì/lồng và kg/con đều nhất quán trên 30 dòng (`golden_consistency.json`). Điều đó không bảo đảm mọi chữ viết tay trên ảnh đều khớp golden.
- 4 unit test của bộ chấm đều đạt: bỏ qua ngày/tên, null khác zero, lỗi API không bị chấm đúng giả, chuẩn hóa SĐT và dung sai số. Không chạy lại toàn bộ test backend/frontend vì không sửa ứng dụng trong tác vụ này.
