# Báo cáo đánh giá OCR hóa đơn nhập hàng

- Thời điểm: 2026-12-07T21:49:53+07:00 → 2026-12-07T21:57:31+07:00
- Model cấu hình: `gpt-4o-mini`; model provider trả về: gpt-4o-mini-2024-07-18.
- Dữ liệu: **50 ảnh / 621 dòng hàng**; golden: `../expected_ocr.json`.
- Chạy thật qua `OcrService.extract_invoice`: xử lý ảnh → OpenAI Vision → hậu xử lý OCR. Không mock, không gửi golden cho model, không sửa prompt/model/logic OCR để tăng điểm.
- Phạm vi: kiểm thử lõi dịch vụ OCR mà menu Hóa đơn nhập hàng sử dụng. Không chạy thao tác trình duyệt, xác thực Spring, ghép danh mục trong DB hoặc lưu hóa đơn. Tổng menu được đối chiếu bằng công thức backend hiện tại, không phải kết quả gọi endpoint Spring.
- Mỗi ảnh chạy một lượt; không tự retry lỗi. Các lần gọi thêm do xoay ảnh là hành vi sẵn có của OCR. Kết quả từng ảnh được lưu trong `results/`; phản hồi provider trước hậu xử lý được giữ để truy vết.

## Quy tắc chấm

- Ghép ảnh theo tiền tố số tên HTML trong golden: `01_*.html` ↔ `1.png`. Trước chạy kiểm tra đủ ảnh, mã duy nhất, công thức từng dòng và tổng golden.
- Chuẩn hóa Unicode NFC, chữ hoa/thường, khoảng trắng, dấu câu và khoảng cách số–đơn vị (`100g` ↔ `100 g`). Giữ dấu tiếng Việt; không coi 100 g và 500 g là bằng nhau.
- Ghép dòng một–một tối ưu toàn cục theo độ giống tên (SequenceMatcher ≥ 0,72), không dùng số lượng/giá/chiết khấu để ghép. Tên duy nhất ưu tiên độ giống tên; tên lặp ưu tiên thứ tự xuất hiện (điểm 100 + 0,1 × độ giống − khoảng cách vị trí / số dòng lớn nhất), tránh ghép chéo các lô chỉ vì sai một chữ/số trong tên. Dòng ghép được là TP nhận diện; một cặp có thể vẫn sai tên hoặc số liệu. File kết quả giữ toàn bộ ánh xạ.
- Dòng đúng hoàn toàn: cả 6 trường tên, đơn vị, số lượng, đơn giá, chiết khấu, thành tiền đều đúng. `amount` là thành tiền tính như menu (SL × đơn giá nguyên VNĐ − CK); `ocr_amount` chấm riêng cột thành tiền dịch vụ OCR trả về. So sánh số chính xác, không dung sai tiền. Dòng thiếu làm sai toàn bộ trường tương ứng; dòng thừa bị phạt trong Precision và tỷ lệ hóa đơn đúng hoàn toàn.
- TP/FP/FN dòng hàng = dòng ghép đúng / dòng OCR thừa / dòng golden thiếu. Precision = TP/(TP+FP); Recall = TP/(TP+FN); F1 = 2TP/(2TP+FP+FN). Mẫu số bằng 0 ghi N/A.
- Chiết khấu: TP = dòng có chiết khấu được phát hiện, FP = tự thêm chiết khấu, FN = bỏ sót chiết khấu. Phát hiện được chưa có nghĩa số tiền đúng; chấm riêng giá trị trên các dòng golden có chiết khấu.
- Hóa đơn đúng hoàn toàn: đủ/không thừa dòng, tất cả trường dòng và 3 trường đầu hóa đơn đúng, tổng trả về và tổng tính theo menu đều đúng. Tổng số lượng là chỉ số kiểm tra bổ sung.
- Ảnh lỗi vẫn giữ trong mẫu số 50 và tất cả dòng golden của ảnh tính FN. Sai lệch tiền chỉ tính trên ảnh xử lý thành công; không coi lỗi mạng là 0 đồng đã nhận diện.
- `customer/address/phone` không chấm vì chưa thuộc đầu ra OCR. Thuế/phí/chiết khấu toàn hóa đơn chưa được gán nhãn riêng trong golden nên không công bố độ chính xác riêng cho các trường này.

## Tổng hợp

| Chỉ số | Số lượng | Kết quả |
| --- | --- | --- |
| Xử lý thành công | 50/50 | 100.00% |
| TP / FP / FN dòng hàng | 609 / 3 / 12 | — |
| Precision dòng hàng | 609/612 | 99.51% |
| Recall dòng hàng | 609/621 | 98.07% |
| F1 dòng hàng | — | 98.78% |
| Dòng đúng hoàn toàn | 410/621 | 66.02% |
| Chiết khấu đúng giá trị (dòng có CK) | 81/95 | 85.26% |
| Tổng tiền OCR trả về đúng | 30/50 | 60.00% |
| Tổng tiền tính theo menu đúng | 30/50 | 60.00% |
| Hóa đơn đúng hoàn toàn | 1/50 | 2.00% |
| Hóa đơn cần kiểm tra/sửa hoặc chạy lại | 49/50 | 98.00% |

### Nhận xét chính

- F1 nhận diện dòng là 98.78%, nhưng chỉ 66.02% dòng đúng toàn bộ thông tin. F1 này không đại diện cho độ chính xác từng ô.
- Tên hàng đúng 443/621; các trường mã hóa đơn/ngày/nhà cung cấp đúng lần lượt 50/50, 50/50, 50/50.
- Có 20/50 hóa đơn sai tổng tiền theo công thức menu; 49/50 hóa đơn chưa đạt tiêu chí đúng hoàn toàn.
- Các hóa đơn cám có tên hàng lặp nhiều lần, không có STT trong đầu ra OCR. Khi đồng thời sai tên và thiếu dòng, việc định danh từng dòng có thể không duy nhất (đặc biệt ảnh 48). Điểm từng trường khi đó phụ thuộc quy tắc ghép theo tên/thứ tự đã công bố; số dòng thiếu/thừa và tổng tiền không phụ thuộc việc ghép này.

### Độ chính xác từng trường

| Trường | Đúng / Tổng | Tỷ lệ |
| --- | --- | --- |
| code | 50/50 | 100.00% |
| date | 50/50 | 100.00% |
| store_name | 50/50 | 100.00% |
| name | 443/621 | 71.34% |
| unit | 591/621 | 95.17% |
| quantity | 565/621 | 90.98% |
| unit_price | 578/621 | 93.08% |
| discount | 595/621 | 95.81% |
| amount | 554/621 | 89.21% |
| ocr_amount | 563/621 | 90.66% |
| total | 30/50 | 60.00% |
| total_quantity | 34/50 | 68.00% |

### Phát hiện chiết khấu

| TP | FP | FN | Precision | Recall | F1 |
| --- | --- | --- | --- | --- | --- |
| 88 | 2 | 7 | 97.78% | 92.63% | 95.14% |

### Theo nhóm

| Nhóm | Ảnh | Dòng đúng toàn bộ | F1 dòng | Tổng menu đúng | Hóa đơn đúng toàn bộ |
| --- | --- | --- | --- | --- | --- |
| cam_dabaco | 5 | 42.86% | 99.20% | 60.00% | 0.00% |
| thuoc_ga | 45 | 68.64% | 98.74% | 60.00% | 2.22% |
| Có chiết khấu | 16 | 65.74% | 98.83% | 31.25% | 0.00% |
| Không chiết khấu | 34 | 66.17% | 98.76% | 73.53% | 2.94% |

### Thời gian, token và sai lệch tiền

- Tổng thời gian chạy: 342.33 giây; song song tối đa 2 ảnh.
- Thời gian từng ảnh gồm tiền xử lý và API, không tính chờ slot: trung vị 13.20s; P95 16.07s; lớn nhất 16.29s.
- Ảnh thành công: 50; lỗi/timeout: 0. Số lần gọi provider được ghi nhận: 50.
- Token input/output: 1,942,100 / 51,867. Không quy đổi tiền vì chưa cố định bảng giá model tại thời điểm chạy.
- Sai lệch tuyệt đối tổng menu trên 50 ảnh thành công: trung bình 1,011,938.60 VNĐ; lớn nhất 28,100,000 VNĐ.

## Ma trận từng ảnh

| Ảnh | Nhóm | Trạng thái | Dòng chuẩn/OCR | TP/FP/FN | Dòng đúng toàn bộ | CK đúng/có CK | Tổng chuẩn | Tổng OCR | Tổng menu | Lệch menu | Giây | Đúng toàn bộ |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.png | thuoc_ga | OK | 10/10 | 10/0/0 | 7/10 | 0/0 | 13545000 | 13545000.0 | 13545000 | 0 | 12.59 | Không |
| 2.png | thuoc_ga | OK | 11/11 | 11/0/0 | 8/11 | 0/0 | 18995000 | 18995000.0 | 18995000 | 0 | 13.16 | Không |
| 3.png | thuoc_ga | OK | 12/12 | 12/0/0 | 8/12 | 3/3 | 14896120 | 14620120.0 | 14620120 | 276000 | 13.82 | Không |
| 4.png | thuoc_ga | OK | 13/13 | 13/0/0 | 7/13 | 0/0 | 10054000 | 9980000.0 | 9980000 | 74000 | 14.98 | Không |
| 5.png | thuoc_ga | OK | 14/14 | 14/0/0 | 11/14 | 0/0 | 22873000 | 22873000.0 | 22873000 | 0 | 15.36 | Không |
| 6.png | thuoc_ga | OK | 15/14 | 14/0/1 | 8/15 | 5/9 | 25124720 | 24040100.0 | 24040100 | 1084620 | 16.07 | Không |
| 7.png | thuoc_ga | OK | 10/10 | 10/0/0 | 7/10 | 0/0 | 10924000 | 10924000.0 | 10924000 | 0 | 11.59 | Không |
| 8.png | thuoc_ga | OK | 11/11 | 11/0/0 | 9/11 | 0/0 | 13804000 | 13804000.0 | 13804000 | 0 | 12.23 | Không |
| 9.png | thuoc_ga | OK | 12/12 | 12/0/0 | 10/12 | 3/3 | 16874950 | 16874950.0 | 16874950 | 0 | 13.01 | Không |
| 10.png | thuoc_ga | OK | 13/13 | 13/0/0 | 10/13 | 0/0 | 14380000 | 14380000.0 | 14380000 | 0 | 14.27 | Không |
| 11.png | thuoc_ga | OK | 14/13 | 13/0/1 | 9/14 | 0/0 | 17454000 | 16350000.0 | 16350000 | 1104000 | 15.89 | Không |
| 12.png | thuoc_ga | OK | 15/15 | 15/0/0 | 6/15 | 3/6 | 20688150 | 17033350.0 | 17033350 | 3654800 | 16.27 | Không |
| 13.png | thuoc_ga | OK | 10/10 | 10/0/0 | 8/10 | 0/0 | 11724000 | 11724000.0 | 11724000 | 0 | 11.49 | Không |
| 14.png | thuoc_ga | OK | 11/11 | 11/0/0 | 7/11 | 0/0 | 13758000 | 13758000.0 | 13758000 | 0 | 12.32 | Không |
| 15.png | thuoc_ga | OK | 12/12 | 12/0/0 | 10/12 | 2/2 | 16276550 | 16276550.0 | 16276550 | 0 | 12.31 | Không |
| 16.png | thuoc_ga | OK | 13/13 | 13/0/0 | 11/13 | 0/0 | 12282000 | 12282000.0 | 12282000 | 0 | 12.98 | Không |
| 17.png | thuoc_ga | OK | 14/13 | 13/0/1 | 7/14 | 0/0 | 17317000 | 17231000.0 | 17231000 | 86000 | 12.95 | Không |
| 18.png | thuoc_ga | OK | 15/15 | 15/0/0 | 9/15 | 10/10 | 21358660 | 21358660.0 | 21358660 | 0 | 15.30 | Không |
| 19.png | thuoc_ga | OK | 10/10 | 10/0/0 | 9/10 | 0/0 | 11714000 | 11714000.0 | 11714000 | 0 | 12.03 | Không |
| 20.png | thuoc_ga | OK | 11/11 | 11/0/0 | 6/11 | 0/0 | 11884000 | 13810000.0 | 13810000 | 1926000 | 12.28 | Không |
| 21.png | thuoc_ga | OK | 12/12 | 12/0/0 | 9/12 | 8/8 | 14435520 | 14215520.0 | 14215520 | 220000 | 13.08 | Không |
| 22.png | thuoc_ga | OK | 13/13 | 13/0/0 | 10/13 | 0/0 | 22012000 | 22012000.0 | 22012000 | 0 | 12.66 | Không |
| 23.png | thuoc_ga | OK | 14/13 | 13/0/1 | 6/14 | 0/0 | 25913000 | 24665000.0 | 24665000 | 1248000 | 12.52 | Không |
| 24.png | thuoc_ga | OK | 15/15 | 15/0/0 | 11/15 | 5/6 | 22437400 | 21981340.0 | 21981340 | 456060 | 14.96 | Không |
| 25.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 19326000 | 19326000.0 | 19326000 | 0 | 12.13 | Có |
| 26.png | thuoc_ga | OK | 11/11 | 11/0/0 | 6/11 | 0/0 | 15355000 | 15355000.0 | 15355000 | 0 | 13.26 | Không |
| 27.png | thuoc_ga | OK | 12/12 | 12/0/0 | 9/12 | 7/8 | 17344440 | 17344890.0 | 17344890 | 450 | 14.16 | Không |
| 28.png | thuoc_ga | OK | 13/13 | 13/0/0 | 8/13 | 0/0 | 16405000 | 16405000.0 | 16405000 | 0 | 14.82 | Không |
| 29.png | thuoc_ga | OK | 14/14 | 14/0/0 | 6/14 | 0/0 | 12829000 | 12829000.0 | 12829000 | 0 | 15.12 | Không |
| 30.png | thuoc_ga | OK | 15/15 | 15/0/0 | 13/15 | 7/7 | 17331170 | 17331170.0 | 17331170 | 0 | 14.78 | Không |
| 31.png | thuoc_ga | OK | 10/10 | 10/0/0 | 6/10 | 0/0 | 18961000 | 18961000.0 | 18961000 | 0 | 10.61 | Không |
| 32.png | thuoc_ga | OK | 11/11 | 10/1/1 | 6/11 | 0/0 | 15252000 | 15252000.0 | 15252000 | 0 | 11.58 | Không |
| 33.png | thuoc_ga | OK | 12/12 | 11/1/1 | 8/12 | 3/3 | 13932300 | 13932300.0 | 13932300 | 0 | 12.27 | Không |
| 34.png | thuoc_ga | OK | 13/13 | 12/1/1 | 9/13 | 0/0 | 18857000 | 18857000.0 | 18857000 | 0 | 13.44 | Không |
| 35.png | thuoc_ga | OK | 14/14 | 14/0/0 | 11/14 | 0/0 | 13388000 | 13388000.0 | 13388000 | 0 | 14.10 | Không |
| 36.png | thuoc_ga | OK | 15/15 | 15/0/0 | 12/15 | 7/8 | 14167140 | 14083940.0 | 14083940 | 83200 | 16.29 | Không |
| 37.png | thuoc_ga | OK | 10/10 | 10/0/0 | 9/10 | 0/0 | 6556000 | 6556000.0 | 6556000 | 0 | 12.05 | Không |
| 38.png | thuoc_ga | OK | 11/11 | 11/0/0 | 10/11 | 0/0 | 8291000 | 8291000.0 | 8291000 | 0 | 12.46 | Không |
| 39.png | thuoc_ga | OK | 12/12 | 12/0/0 | 8/12 | 4/5 | 16508770 | 16507970.0 | 16507970 | 800 | 13.20 | Không |
| 40.png | thuoc_ga | OK | 13/12 | 12/0/1 | 10/13 | 0/0 | 13199000 | 10130000.0 | 10130000 | 3069000 | 12.24 | Không |
| 41.png | thuoc_ga | OK | 14/13 | 13/0/1 | 7/14 | 0/0 | 19883000 | 19571000.0 | 19571000 | 312000 | 13.73 | Không |
| 42.png | thuoc_ga | OK | 15/14 | 14/0/1 | 8/15 | 6/6 | 16812300 | 13252300.0 | 13252300 | 3560000 | 14.43 | Không |
| 43.png | thuoc_ga | OK | 10/10 | 10/0/0 | 9/10 | 0/0 | 14875000 | 14875000.0 | 14875000 | 0 | 11.07 | Không |
| 44.png | thuoc_ga | OK | 11/10 | 10/0/1 | 5/11 | 0/0 | 18221000 | 17534000.0 | 17534000 | 687000 | 13.80 | Không |
| 45.png | thuoc_ga | OK | 12/12 | 12/0/0 | 10/12 | 3/3 | 20487080 | 22242080.0 | 22242080 | 1755000 | 15.45 | Không |
| 46.png | cam_dabaco | OK | 13/13 | 13/0/0 | 6/13 | 0/0 | 572370000 | 572370000.0 | 572370000 | 0 | 14.60 | Không |
| 47.png | cam_dabaco | OK | 14/14 | 14/0/0 | 5/14 | 0/0 | 650740000 | 650740000.0 | 650740000 | 0 | 15.58 | Không |
| 48.png | cam_dabaco | OK | 15/14 | 14/0/1 | 3/15 | 5/8 | 645198700 | 617098700.0 | 617098700 | 28100000 | 14.55 | Không |
| 49.png | cam_dabaco | OK | 10/10 | 10/0/0 | 7/10 | 0/0 | 433230000 | 433230000.0 | 433230000 | 0 | 10.80 | Không |
| 50.png | cam_dabaco | OK | 11/11 | 11/0/0 | 6/11 | 0/0 | 500190000 | 497290000.0 | 497290000 | 2900000 | 12.01 | Không |

## Chi tiết sai khác

### 1.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | name | Tylofos - 500 g | Tylfos - 500 g |
| 6 | name | Vimecox (SPE3) - 500 g | Vimec (SPE3) - 500 g |
| 8 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |

### 2.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Tylofos - 100 g | Tylfos - 100 g |
| 10 | name | Tylofos - 500 g | Tylfos - 500 g |
| 11 | name | Vimedox - 100 g | Vimed - 100 g |

### 3.png

- Cảnh báo OCR: ["Dòng hàng #8 (Tylo Doxy Nanovet - 100 g): thành tiền (349.600 đ) chưa khớp số lượng × đơn giá (73.600 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Tylofos - 100 g | Tylfos - 100 g |
| 4 | name | Tylofos - 500 g | Tylfos - 500 g |
| 8 | quantity | 4 | 1.0 |
| 8 | amount | 349600 | 73600 |
| 9 | name | Vicox Toltra (gà) - 500 ml | Vicox Toltra (g) - 500 ml |
| — | total | 14896120 | 14620120.0 |
| — | total_quantity | 66 | 63.0 |
| — | menu_computed_total | 14896120 | 14620120 |

### 4.png

- Cảnh báo OCR: ["Dòng hàng #7 (Genta-Tylо - 100 g): thành tiền (148.000 đ) chưa khớp số lượng × đơn giá (74.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Doxy Tylo - 100 g | Doxy Tylо - 100 g |
| 4 | name | Vicox Toltra (gà) - 100 ml | Vicox Toltra (ga) - 100 ml |
| 6 | name | Doxy Tylo - 500 g | Doxy Tylо - 500 g |
| 7 | name | Genta-Tylo - 100 g | Genta-Tylо - 100 g |
| 7 | quantity | 2 | 1.0 |
| 7 | amount | 148000 | 74000 |
| 8 | name | Genta-Tylo - 500 g | Genta-Tylо - 500 g |
| 10 | name | Tylo Doxy Nanovet - 100 g | Tylо Doxy Nanovet |
| — | total | 10054000 | 9980000.0 |
| — | total_quantity | 81 | 80.0 |
| — | menu_computed_total | 10054000 | 9980000 |

### 5.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |
| 6 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 10 | name | Tylo Doxy Nanovet - 500 g | Tyl Doxy Nanovet - 500 g |

### 6.png

- Cảnh báo OCR: ["Dòng hàng #9 (Vicox Toltra (gà) - 500 ml): thành tiền (4.302.640 đ) chưa khớp số lượng × đơn giá (3.824.000 đ).", "Dòng hàng #14 (Vimecox (SPE3) - 100 g): thành tiền (196.650 đ) chưa khớp số lượng × đơn giá (207.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 6 | name | Tylo Doxy Nanovet - 500 g | Tyl Doxy Nanovet - 500 g |
| 8 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 8 | discount | 38700 | 38370.0 |
| 8 | amount | 735300 | 735630 |
| 9 | ocr_amount | 4302000 | 4302640.0 |
| 9 | quantity | 9 | 8.0 |
| 9 | amount | 4302000 | 3824000 |
| 10 | name | Tylofos - 500 g | Tylfos - 500 g |
| 10 | unit | Hộp | Gói |
| 13 | discount | 35100 | 35000.0 |
| 13 | amount | 666900 | 667000 |
| 15 | discount | 10350 | 0.0 |
| 15 | amount | 196650 | 207000 |
| 12 | missing_row | Doxyt - 100 g | ∅ |
| — | total | 25124720 | 24040100.0 |
| — | total_quantity | 110 | 102.0 |
| — | menu_computed_total | 25124720 | 24040100 |

### 7.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Doxy Tylo - 100 g | Doxy Tylо - 100 g |
| 5 | name | Tylofos - 100 g | Tylfos - 100 g |
| 7 | name | Tylo Doxy Nanovet - 100 g | Tylо Doxy Nanovet - 100 g |

### 8.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | name | Tylo Doxy Nanovet - 500 g | Tylо Doxy Nanovet - 500 g |
| 11 | name | Vimedox - 100 g | Vimed - 100 g |

### 9.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 7 | name | Tylo Doxy Nanovet - 100 g | Tyl Doxy Nanovet - 100 g |
| 9 | name | Tylo Doxy Nanovet - 500 g | Tyl Doxy Nanovet - 500 g |

### 10.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Tylo Doxy Nanovet - 100 g | Tylо Doxy Nanоvet - 100 g |
| 4 | name | Doxy Tylo - 500 g | Doxy Tylо - 500 g |
| 11 | name | Tylofos - 100 g | Tylофos - 100 g |

### 11.png

- Cảnh báo OCR: ["Dòng hàng #8 (Vimegenco - 500 g): thành tiền (3.133.200 đ) chưa khớp số lượng × đơn giá (3.132.000 đ).", "Dòng hàng #12 (Vime Cipam - 500 g): thành tiền (760.000 đ) chưa khớp số lượng × đơn giá (880.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 14 | ocr_amount | 616000 | 3133200.0 |
| 14 | name | Vimegenco - 100 g | Vimegenco - 500 g |
| 14 | unit | Gói | Hộp |
| 14 | quantity | 11 | 12.0 |
| 14 | unit_price | 56000 | 261000.0 |
| 14 | amount | 616000 | 3132000 |
| 8 | ocr_amount | 3132000 | 832000.0 |
| 8 | unit | Hộp | Gói |
| 8 | quantity | 12 | 8.0 |
| 8 | unit_price | 261000 | 104000.0 |
| 8 | amount | 3132000 | 832000 |
| 12 | ocr_amount | 1760000 | 760000.0 |
| 12 | quantity | 8 | 4.0 |
| 12 | amount | 1760000 | 880000 |
| 13 | ocr_amount | 224000 | 616000.0 |
| 13 | quantity | 4 | 11.0 |
| 13 | amount | 224000 | 616000 |
| 9 | missing_row | Tylofos - 100 g | ∅ |
| — | total | 17454000 | 16350000.0 |
| — | total_quantity | 103 | 95.0 |
| — | menu_computed_total | 17454000 | 16350000 |

### 12.png

- Cảnh báo OCR: ["Dòng hàng #9 (Vime Cipam - 100 g): thành tiền (465.000 đ) chưa khớp số lượng × đơn giá (558.000 đ).", "Dòng hàng #12 (Doxy Tyl - 100 g): thành tiền (817.000 đ) chưa khớp số lượng × đơn giá (860.000 đ).", "Dòng hàng #13 (Tylfos - 100 g): thành tiền (782.800 đ) chưa khớp số lượng × đơn giá (824.000 đ).", "Dòng hàng #14 (Doxery - 500 g): thành tiền (2.812.950 đ) chưa khớp số lượng × đơn giá (180.950 đ).", "Dòng hàng #15 (Vicox Toltra (gà) - 100 ml): thành tiền (1.320.000 đ) chưa khớp số lượng × đơn giá (120.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | name | Tylo Doxy Nanovet - 500 g | Tylov Doxy Nanovet - 500 g |
| 9 | ocr_amount | 465000 | 530000.0 |
| 9 | name | Vimedox - 100 g | Doxyt - 100 g |
| 9 | quantity | 5 | 10.0 |
| 9 | unit_price | 93000 | 53000.0 |
| 9 | amount | 465000 | 530000 |
| 8 | ocr_amount | 530000 | 465000.0 |
| 8 | quantity | 10 | 6.0 |
| 8 | unit_price | 53000 | 93000.0 |
| 8 | amount | 530000 | 558000 |
| 11 | ocr_amount | 134000 | 421800.0 |
| 11 | name | Vimecox (SPE3) - 100 g | Vimedox - 100 g |
| 11 | quantity | 2 | 6.0 |
| 11 | unit_price | 67000 | 74000.0 |
| 11 | discount | 0 | 22200.0 |
| 11 | amount | 134000 | 421800 |
| 10 | ocr_amount | 421800 | 134000.0 |
| 10 | quantity | 6 | 2.0 |
| 10 | unit_price | 74000 | 67000.0 |
| 10 | discount | 22200 | 0.0 |
| 10 | amount | 421800 | 134000 |
| 12 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 12 | discount | 43000 | 0.0 |
| 12 | amount | 817000 | 860000 |
| 13 | name | Tylofos - 100 g | Tylfos - 100 g |
| 13 | discount | 41200 | 0.0 |
| 13 | amount | 782800 | 824000 |
| 14 | quantity | 9 | 1.0 |
| 14 | amount | 2812950 | 180950 |
| 15 | quantity | 11 | 1.0 |
| 15 | amount | 1320000 | 120000 |
| — | total | 20688150 | 17033350.0 |
| — | total_quantity | 109 | 92.0 |
| — | menu_computed_total | 20688150 | 17033350 |

### 13.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |
| 7 | name | Genta-Tylo - 500 g | Genta-Tyl - 500 g |

### 14.png

- Cảnh báo OCR: ["Dòng hàng #8 (Tylоfos - 500 g): thành tiền (2.945.400 đ) chưa khớp số lượng × đơn giá (2.954.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Tylo Doxy Nanovet - 100 g | Tylо Doxy Nanоvet - 100 g |
| 8 | ocr_amount | 2954000 | 2945400.0 |
| 8 | name | Tylofos - 500 g | Tylоfos - 500 g |
| 9 | name | Genta-Tylo - 500 g | Genta-Tylо - 500 g |
| 10 | name | Genta-Tylo - 100 g | Genta-Tylо - 100 g |

### 15.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 8 | name | Tylofos - 100 g | Tylfos - 100 g |

### 16.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 7 | name | Doxy 200 - 500 g | Doxy 200 - 100 g |
| 8 | name | Tylofos - 500 g | Tylfos - 500 g |

### 17.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Tylofos - 500 g | Tylfos - 500 g |
| 6 | ocr_amount | 60000 | 1436000.0 |
| 6 | unit | Gói | Hộp |
| 6 | quantity | 1 | 4.0 |
| 6 | unit_price | 60000 | 359000.0 |
| 6 | amount | 60000 | 1436000 |
| 8 | ocr_amount | 1105000 | 60000.0 |
| 8 | name | Vime Cipam - 500 g | Vime Cipam - 100 g |
| 8 | unit | Hộp | Gói |
| 8 | quantity | 5 | 1.0 |
| 8 | unit_price | 221000 | 60000.0 |
| 8 | amount | 1105000 | 60000 |
| 9 | ocr_amount | 86000 | 1105000.0 |
| 9 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 9 | unit | Gói | Hộp |
| 9 | quantity | 1 | 5.0 |
| 9 | unit_price | 86000 | 221000.0 |
| 9 | amount | 86000 | 1105000 |
| 10 | name | Tylo Doxy Nanovet - 100 g | Tyl Doxy Nanovet - 100 g |
| 13 | name | Genta-Tylo - 500 g | Genta-Tyl - 500 g |
| 5 | missing_row | Tylo Doxy Nanovet - 500 g | ∅ |
| — | total | 17317000 | 17231000.0 |
| — | total_quantity | 68 | 67.0 |
| — | menu_computed_total | 17317000 | 17231000 |

### 18.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Tylofos - 100 g | Tylfos - 100 g |
| 2 | name | Genta-Tylo - 500 g | Genta-Tylos - 500 g |
| 6 | ocr_amount | 2741700 | 2741900.0 |
| 7 | ocr_amount | 3288000 | 3288800.0 |
| 8 | name | Doxy Tylo - 100 g | Doxy Tylos - 100 g |
| 11 | name | Tylofos - 500 g | Tylfos - 500 g |
| 13 | name | Genta-Tylo - 100 g | Genta-Tylos - 100 g |
| 14 | name | Tylo Doxy Nanovet - 500 g | Tyl Doxy Nanovet - 500 g |

### 19.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 7 | name | Tylo Doxy Nanovet - 100 g | Tyl Doxy Nanovet - 100 g |

### 20.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 6 | name | Tylo Doxy Nanovet - 100 g | Tylо Doxy Nanovet - 100 g |
| 7 | ocr_amount | 582000 | 1998000.0 |
| 7 | quantity | 6 | 9.0 |
| 7 | unit_price | 97000 | 222000.0 |
| 7 | amount | 582000 | 1998000 |
| 8 | ocr_amount | 1998000 | 2508000.0 |
| 8 | quantity | 9 | 6.0 |
| 8 | unit_price | 222000 | 418000.0 |
| 8 | amount | 1998000 | 2508000 |
| 9 | name | Tylofos - 500 g | Tylоfos - 500 g |
| 11 | name | Vimedox - 500 g | Vimedx - 500 g |
| — | total | 11884000 | 13810000.0 |
| — | menu_computed_total | 11884000 | 13810000 |

### 21.png

- Cảnh báo OCR: ["Dòng hàng #4 (Vime Cipam - 500 g): thành tiền (440.000 đ) chưa khớp số lượng × đơn giá (220.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | quantity | 2 | 1.0 |
| 4 | amount | 440000 | 220000 |
| 9 | name | Tylo Doxy Nanovet - 500 g | Tylо Doxy Nanovet - 500 g |
| 10 | name | Tylo Doxy Nanovet - 100 g | Tylо Doxy Nanovet - 100 g |
| — | total | 14435520 | 14215520.0 |
| — | total_quantity | 82 | 81.0 |
| — | menu_computed_total | 14435520 | 14215520 |

### 22.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Tylo Doxy Nanovet - 100 g | Tyl Doxy Nanovet - 100 g |
| 5 | name | Tylo Doxy Nanovet - 500 g | Tyl Doxy Nanovet - 500 g |
| 7 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |

### 23.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Tylo Doxy Nanovet - 500 g | Tylо Dоxy Nanоvet - 500 g |
| 2 | name | Doxery - 500 g | Dоxery - 500 g |
| 4 | name | Genta-Tylo - 100 g | Genta-Tylо - 100 g |
| 5 | name | Genta-Tylo - 500 g | Genta-Tylо - 500 g |
| 6 | name | Doxy 200 - 500 g | Dоxy 200 - 500 g |
| 7 | name | Doxyt - 500 g | Dоxyt - 500 g |
| 11 | ocr_amount | 1248000 | 87000.0 |
| 11 | name | Tylofos - 100 g | Tylоfos - 100 g |
| 11 | quantity | 12 | 1.0 |
| 11 | unit_price | 104000 | 87000.0 |
| 11 | amount | 1248000 | 87000 |
| 12 | missing_row | Doxyt - 100 g | ∅ |
| — | total | 25913000 | 24665000.0 |
| — | total_quantity | 125 | 113.0 |
| — | menu_computed_total | 25913000 | 24665000 |

### 24.png

- Cảnh báo OCR: ["Dòng hàng #4 (Colenro - 100 ml): thành tiền (532.000 đ) chưa khớp số lượng × đơn giá (76.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | quantity | 7 | 1.0 |
| 4 | amount | 532000 | 76000 |
| 5 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 10 | name | Tylofos - 500 g | Tylolfos - 500 g |
| 13 | unit | Gói | Hộp |
| 13 | discount | 26800 | 26860.0 |
| 13 | amount | 509200 | 509140 |
| — | total | 22437400 | 21981340.0 |
| — | total_quantity | 106 | 100.0 |
| — | menu_computed_total | 22437400 | 21981340 |

### 26.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |
| 3 | name | Genta-Tylo - 500 g | Genta-Tyl - 500 g |
| 5 | name | Tylofos - 500 g | Tylfos - 500 g |
| 7 | name | Tylo Doxy Nanovet - 500 g | Tyl Doxy Nanovet - 500 g |
| 8 | name | Doxery - 100 g | Dockery - 100 g |

### 27.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |
| 4 | name | Tylo Doxy Nanovet - 500 g | Tyloc Doxy Nanovet - 500 g |
| 6 | discount | 47500 | 47050.0 |
| 6 | amount | 902500 | 902950 |
| — | total | 17344440 | 17344890.0 |
| — | menu_computed_total | 17344440 | 17344890 |

### 28.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Tylo Doxy Nanovet - 500 g | Tyló Doxy Nanovet - 500 g |
| 8 | name | Doxy Tylo - 100 g | Doxy Tyló - 100 g |
| 10 | name | Tylofos - 100 g | Tylófos - 100 g |
| 11 | name | Tylo Doxy Nanovet - 100 g | Tyló Doxy Nanovet - 100 g |
| 13 | name | Vimecox (SPE3) - 500 g | Vimexc (SPE3) - 500 g |

### 29.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 10 | ocr_amount | 1050000 | 890000.0 |
| 10 | name | Doxyt - 500 g | Doxyt - 100 g |
| 10 | unit | Hộp | Gói |
| 10 | quantity | 3 | 10.0 |
| 10 | unit_price | 350000 | 89000.0 |
| 10 | amount | 1050000 | 890000 |
| 6 | name | Tylo Doxy Nanovet - 100 g | Tyl Doxy Nanovet - 100 g |
| 5 | ocr_amount | 890000 | 420000.0 |
| 5 | name | Doxyt - 100 g | Doxy - 100 g |
| 5 | quantity | 10 | 6.0 |
| 5 | unit_price | 89000 | 70000.0 |
| 5 | amount | 890000 | 420000 |
| 11 | ocr_amount | 354000 | 1050000.0 |
| 11 | unit | Chai | Hộp |
| 11 | unit_price | 118000 | 350000.0 |
| 11 | amount | 354000 | 1050000 |
| 12 | ocr_amount | 249000 | 354000.0 |
| 12 | unit | Gói | Chai |
| 12 | unit_price | 83000 | 118000.0 |
| 12 | amount | 249000 | 354000 |
| 13 | ocr_amount | 2431000 | 249000.0 |
| 13 | unit | Hộp | Gói |
| 13 | quantity | 11 | 3.0 |
| 13 | unit_price | 221000 | 83000.0 |
| 13 | amount | 2431000 | 249000 |
| 9 | ocr_amount | 420000 | 2431000.0 |
| 9 | name | Genta-Tylo - 100 g | Genta-Tylo - 500 g |
| 9 | unit | Gói | Hộp |
| 9 | quantity | 6 | 11.0 |
| 9 | unit_price | 70000 | 221000.0 |
| 9 | amount | 420000 | 2431000 |
| 14 | name | Tylo Doxy Nanovet - 500 g | Tyl Doxy Nanovet - 500 g |

### 30.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 15 | name | Tylofos - 100 g | Tylfos - 100 g |

### 31.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | name | Tylofos - 500 g | Tylfos - 500 g |
| 6 | name | Colenro - 100 ml | Colerno - 100 ml |
| 8 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |
| 9 | name | Tylo Doxy Nanovet - 100 g | Tyl Doxy Nanovet - 100 g |

### 32.png

- Cảnh báo OCR: ["Dòng hàng #2 (Vicox Toltra (gà) - 500 ml): thành tiền (5.737.600 đ) chưa khớp số lượng × đơn giá (5.736.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | ocr_amount | 5736000 | 5737600.0 |
| 4 | name | Tylofos - 500 g | Tylfos - 500 g |
| 5 | name | Tylofos - 100 g | Tylfos - 100 g |
| 9 | name | Doxy Tylo - 100 g | Doxy Tyl - 100 g |
| 10 | name | Tylo Doxy Nanovet - 100 g | Tyl Doxy Nanovet - 100 g |
| 3 | missing_row | Tylo Doxy Nanovet - 500 g | ∅ |
| — | extra_row | ∅ | {"name": "Tylos - 500 g", "qty": 5.0, "unit": "Hộp", "unitPrice": 360000.0, "amount": 1800000.0, "discountAmount": 0.0, "vatRate": 0.0} |

### 33.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 9 | ocr_amount | 1352000 | 736000.0 |
| 9 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |
| 9 | unit | Hộp | Gói |
| 9 | quantity | 4 | 8.0 |
| 9 | unit_price | 338000 | 92000.0 |
| 9 | amount | 1352000 | 736000 |
| 10 | ocr_amount | 2070000 | 1352000.0 |
| 10 | quantity | 9 | 4.0 |
| 10 | unit_price | 230000 | 338000.0 |
| 10 | amount | 2070000 | 1352000 |
| 11 | ocr_amount | 1900000 | 2070000.0 |
| 11 | quantity | 5 | 9.0 |
| 11 | unit_price | 380000 | 230000.0 |
| 11 | amount | 1900000 | 2070000 |
| 8 | missing_row | Tylo Doxy Nanovet - 100 g | ∅ |
| — | extra_row | ∅ | {"name": "Vime Cipam - 500 g", "qty": 5.0, "unit": "Hộp", "unitPrice": 380000.0, "amount": 1900000.0, "discountAmount": 0.0, "vatRate": 0.0} |

### 34.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Tylofos - 500 g | Tylfos - 500 g |
| 9 | name | Colenro - 500 ml | Colerno - 500 ml |
| 13 | ocr_amount | 455000 | 103000.0 |
| 13 | quantity | 5 | 1.0 |
| 13 | unit_price | 91000 | 103000.0 |
| 13 | amount | 455000 | 103000 |
| 12 | missing_row | Tylofos - 100 g | ∅ |
| — | extra_row | ∅ | {"name": "Gói - 100 g", "qty": 5.0, "unit": "Gói", "unitPrice": 91000.0, "amount": 455000.0, "discountAmount": 0.0, "vatRate": 0.0} |

### 35.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 8 | name | Tylo Doxy Nanovet - 100 g | Tylodoxy Nanovet - 100 g |
| 9 | name | Tylofos - 100 g | Tylosfos - 100 g |
| 11 | name | Tylo Doxy Nanovet - 500 g | Tylodoxy Nanovet - 500 g |

### 36.png

- Cảnh báo OCR: ["Dòng hàng #7 (Vime Cipam - 500 g): thành tiền (1.090.500 đ) chưa khớp số lượng × đơn giá (1.095.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Tylofos - 100 g | Tylfos - 100 g |
| 7 | ocr_amount | 1095000 | 1090500.0 |
| 11 | ocr_amount | 167200 | 84000.0 |
| 11 | quantity | 2 | 1.0 |
| 11 | unit_price | 88000 | 84000.0 |
| 11 | discount | 8800 | 0.0 |
| 11 | amount | 167200 | 84000 |
| 14 | ocr_amount | 2479500 | 2479100.0 |
| 14 | name | Genta-Tylo - 500 g | Genta-Tylo - 100 g |
| 14 | unit | Hộp | Gói |
| — | total | 14167140 | 14083940.0 |
| — | total_quantity | 75 | 74.0 |
| — | menu_computed_total | 14167140 | 14083940 |

### 37.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 10 | name | Tylofos - 100 g | Tylfos - 100 g |

### 38.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 7 | name | Doxy 200 - 100 g | Doxy 200 - 200 g |

### 39.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Vicox Toltra (gà) - 500 ml | Vicox Toltra (ga) - 500 ml |
| 5 | discount | 10080 | 10880.0 |
| 5 | amount | 493920 | 493120 |
| 7 | name | Tylo Doxy Nanovet - 100 g | Tylodoxy Nanovet - 100 g |
| 10 | name | Tylo Doxy Nanovet - 500 g | Tylodoxy Nanovet - 500 g |
| — | total | 16508770 | 16507970.0 |
| — | menu_computed_total | 16508770 | 16507970 |

### 40.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Tylofos - 500 g | Tylfos - 500 g |
| 10 | ocr_amount | 3069000 | 67000.0 |
| 10 | unit | Hộp | Gói |
| 10 | quantity | 9 | 1.0 |
| 10 | unit_price | 341000 | 67000.0 |
| 10 | amount | 3069000 | 67000 |
| 9 | missing_row | Vimecox (SPE3) - 100 g | ∅ |
| — | total | 13199000 | 10130000.0 |
| — | total_quantity | 79 | 70.0 |
| — | menu_computed_total | 13199000 | 10130000 |

### 41.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 1 | name | Doxy Tylo - 100 g | Doxy Tylо - 100 g |
| 3 | name | Tylo Doxy Nanovet - 500 g | Tylо Doxy Nanоvet - 500 g |
| 8 | name | Genta-Tylo - 500 g | Genta-Tylо - 500 g |
| 9 | name | Genta-Tylo - 100 g | Genta-Tylо - 100 g |
| 11 | ocr_amount | 312000 | 2046000.0 |
| 11 | name | Tylofos - 100 g | Tylоfos - 100 g |
| 11 | unit | Gói | Hộp |
| 11 | quantity | 3 | 6.0 |
| 11 | unit_price | 104000 | 341000.0 |
| 11 | amount | 312000 | 2046000 |
| 13 | name | Tylofos - 500 g | Tylоfos - 500 g |
| 10 | missing_row | Doxy Tylo - 500 g | ∅ |
| — | total | 19883000 | 19571000.0 |
| — | total_quantity | 91 | 88.0 |
| — | menu_computed_total | 19883000 | 19571000 |

### 42.png

- Cảnh báo OCR: ["Dòng hàng #8 (Colenro - 500 ml): thành tiền (3.363.360 đ) chưa khớp số lượng × đơn giá (243.360 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Doxy Tylo - 500 g | Doxy Tyl - 500 g |
| 3 | name | Genta-Tylo - 500 g | Genta-Tyl - 500 g |
| 8 | quantity | 11 | 1.0 |
| 8 | amount | 3363360 | 243360 |
| 10 | name | Doxy Tylo - 100 g | Doxy Tyl - 500 g |
| 13 | ocr_amount | 440000 | 105000.0 |
| 13 | name | Tylo Doxy Nanovet - 100 g | Tylodoxy Nanovet - 100 g |
| 13 | quantity | 5 | 1.0 |
| 13 | unit_price | 88000 | 105000.0 |
| 13 | amount | 440000 | 105000 |
| 15 | name | Tylo Doxy Nanovet - 500 g | Tylodoxy Nanovet - 500 g |
| 12 | missing_row | Tylofos - 100 g | ∅ |
| — | total | 16812300 | 13252300.0 |
| — | total_quantity | 77 | 62.0 |
| — | menu_computed_total | 16812300 | 13252300 |

### 43.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 4 | name | Tylofos - 500 g | Tylfos - 500 g |

### 44.png

- Cảnh báo OCR: ["Dòng hàng #8 (Vime Cipam - 100 g): thành tiền (64.800 đ) chưa khớp số lượng × đơn giá (54.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 5 | ocr_amount | 259000 | 315000.0 |
| 5 | unit | Hộp | Gói |
| 5 | quantity | 1 | 5.0 |
| 5 | unit_price | 259000 | 63000.0 |
| 5 | amount | 259000 | 315000 |
| 6 | ocr_amount | 93000 | 259000.0 |
| 6 | unit | Gói | Hộp |
| 6 | unit_price | 93000 | 259000.0 |
| 6 | amount | 93000 | 259000 |
| 7 | name | Tylofos - 500 g | Tylfos - 500 g |
| 9 | ocr_amount | 648000 | 64800.0 |
| 9 | quantity | 12 | 1.0 |
| 9 | amount | 648000 | 54000 |
| 10 | name | Tylofos - 100 g | Tylfos - 100 g |
| 4 | missing_row | Doxy 200 - 100 g | ∅ |
| — | total | 18221000 | 17534000.0 |
| — | total_quantity | 75 | 63.0 |
| — | menu_computed_total | 18221000 | 17534000 |

### 45.png

- Cảnh báo OCR: ["Dòng hàng #8 (Vimecox (SPE3) - 100 g): thành tiền (335.000 đ) chưa khớp số lượng × đơn giá (402.000 đ).", "Dòng hàng #9 (Tylfos - 500 g): thành tiền (2.532.000 đ) chưa khớp số lượng × đơn giá (4.220.000 đ).", "Dòng hàng #11 (Doxy Tylo - 500 g): thành tiền (3.420.000 đ) chưa khớp số lượng × đơn giá (3.249.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 8 | quantity | 5 | 6.0 |
| 8 | amount | 335000 | 402000 |
| 9 | name | Tylofos - 500 g | Tylfos - 500 g |
| 9 | quantity | 6 | 10.0 |
| 9 | amount | 2532000 | 4220000 |
| 11 | ocr_amount | 3249000 | 3420000.0 |
| — | total | 20487080 | 22242080.0 |
| — | total_quantity | 85 | 90.0 |
| — | menu_computed_total | 20487080 | 22242080 |

### 46.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 2 - J3 |
| 5 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 2 - J1 |
| 6 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 2 - J3 |
| 8 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J3 |
| 9 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 1 - J1 |
| 10 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 2 - J3 |
| 11 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 2 - J1 |

### 47.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 1 - J2 |
| 7 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 2 - J1 |
| 8 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 1 - J1 |
| 9 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 2 - J2 |
| 10 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 3 - J2 |
| 11 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J1 |
| 12 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 1 - J1 |
| 13 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 2 - J2 |
| 14 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J2 |

### 48.png

- Cảnh báo OCR: ["Dòng hàng #6 (Cám gà Dabaco giai đoạn 2 - J3): thành tiền (38.900.000 đ) chưa khớp số lượng × đơn giá (38.090.000 đ).", "Dòng hàng #11 (Cám gà Dabaco giai đoạn 3 - J2): thành tiền (29.355.000 đ) chưa khớp số lượng × đơn giá (60.255.000 đ)."]

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 2 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 1 - J2 |
| 3 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 1 - J3 |
| 4 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 2 - J1 |
| 6 | ocr_amount | 38090000 | 38900000.0 |
| 6 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 2 - J3 |
| 7 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 3 - J1 |
| 8 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J2 |
| 10 | ocr_amount | 41150200 | 41150000.0 |
| 10 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 3 - J1 |
| 11 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J2 |
| 11 | quantity | 100 | 200.0 |
| 11 | amount | 29355000 | 60255000 |
| 12 | ocr_amount | 59000000 | 46597000.0 |
| 12 | quantity | 200 | 150.0 |
| 12 | unit_price | 295000 | 327000.0 |
| 12 | discount | 0 | 2452500.0 |
| 12 | amount | 59000000 | 46597500 |
| 13 | ocr_amount | 46597500 | 39494000.0 |
| 13 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 3 - J2 |
| 13 | quantity | 150 | 130.0 |
| 13 | unit_price | 327000 | 310000.0 |
| 13 | discount | 2452500 | 806000.0 |
| 13 | amount | 46597500 | 39494000 |
| 14 | ocr_amount | 39494000 | 28812000.0 |
| 14 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J3 |
| 14 | quantity | 130 | 100.0 |
| 14 | unit_price | 310000 | 294000.0 |
| 14 | discount | 806000 | 588000.0 |
| 14 | amount | 39494000 | 28812000 |
| 15 | missing_row | Cám gà Dabaco giai đoạn 3 - J3 | ∅ |
| — | total | 645198700 | 617098700.0 |
| — | total_quantity | 2120 | 2020.0 |
| — | menu_computed_total | 645198700 | 617098700 |

### 49.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 7 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 2 - J2 |
| 8 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J3 |
| 9 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 1 - J1 |

### 50.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 3 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 2 - J3 |
| 7 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 2 - J2 |
| 8 | name | Cám gà Dabaco giai đoạn 2 - J2 | Cám gà Dabaco giai đoạn 3 - J3 |
| 9 | ocr_amount | 29600000 | 59200000.0 |
| 9 | name | Cám gà Dabaco giai đoạn 3 - J3 | Cám gà Dabaco giai đoạn 1 - J1 |
| 9 | quantity | 100 | 200.0 |
| 9 | amount | 29600000 | 59200000 |
| 10 | ocr_amount | 65000000 | 32500000.0 |
| 10 | name | Cám gà Dabaco giai đoạn 1 - J1 | Cám gà Dabaco giai đoạn 2 - J2 |
| 10 | quantity | 200 | 100.0 |
| 10 | amount | 65000000 | 32500000 |
| — | total | 500190000 | 497290000.0 |
| — | menu_computed_total | 500190000 | 497290000 |

## Giới hạn diễn giải

- Đây là một lượt đo trên 50 hóa đơn giả lập, 45 hóa đơn thuốc và 5 hóa đơn cám. Không suy rộng thành độ chính xác cho ảnh chụp mờ, nghiêng, viết tay hay mẫu hóa đơn khác.
- Bộ ảnh đều là hóa đơn hợp lệ; chưa đo được tỷ lệ chấp nhận nhầm ảnh không phải hóa đơn.
- Điểm confidence do model tự báo không được dùng làm độ chính xác hoặc tiêu chí loại ảnh khó.
- Tổng OCR sau hậu xử lý và tổng tính theo menu có thể đúng nhờ phép tính dù model đọc cột tổng sai. Xem phản hồi provider gốc trong `results/*.json` khi phân tích nguyên nhân.
- Không dùng kết quả bộ này để chỉnh model/prompt rồi tiếp tục gọi nó là tập kiểm thử độc lập; nếu tối ưu trên bộ này cần một tập giữ lại khác.
