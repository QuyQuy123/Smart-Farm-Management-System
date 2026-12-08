# Báo cáo đánh giá OCR hóa đơn nhập hàng

- Thời điểm: 2026-12-08T21:33:23+07:00 → 2026-12-08T21:39:18+07:00
- Model cấu hình: `gpt-6.2-sol`; model provider trả về: gpt-6.2-sol.
- Dữ liệu: **50 ảnh / 621 dòng hàng**; golden: `../../expected_ocr.json`.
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
| TP / FP / FN dòng hàng | 621 / 0 / 0 | — |
| Precision dòng hàng | 621/621 | 100.00% |
| Recall dòng hàng | 621/621 | 100.00% |
| F1 dòng hàng | — | 100.00% |
| Dòng đúng hoàn toàn | 620/621 | 99.84% |
| Chiết khấu đúng giá trị (dòng có CK) | 95/95 | 100.00% |
| Tổng tiền OCR trả về đúng | 50/50 | 100.00% |
| Tổng tiền tính theo menu đúng | 50/50 | 100.00% |
| Hóa đơn đúng hoàn toàn | 49/50 | 98.00% |
| Hóa đơn cần kiểm tra/sửa hoặc chạy lại | 1/50 | 2.00% |

### Nhận xét chính

- F1 nhận diện dòng là 100.00%, nhưng chỉ 99.84% dòng đúng toàn bộ thông tin. F1 này không đại diện cho độ chính xác từng ô.
- Tên hàng đúng 620/621; các trường mã hóa đơn/ngày/nhà cung cấp đúng lần lượt 50/50, 50/50, 50/50.
- Có 0/50 hóa đơn sai tổng tiền theo công thức menu; 1/50 hóa đơn chưa đạt tiêu chí đúng hoàn toàn.
- Các hóa đơn cám có tên hàng lặp nhiều lần, không có STT trong đầu ra OCR. Khi đồng thời sai tên và thiếu dòng, việc định danh từng dòng có thể không duy nhất (đặc biệt ảnh 48). Điểm từng trường khi đó phụ thuộc quy tắc ghép theo tên/thứ tự đã công bố; số dòng thiếu/thừa và tổng tiền không phụ thuộc việc ghép này.

### Độ chính xác từng trường

| Trường | Đúng / Tổng | Tỷ lệ |
| --- | --- | --- |
| code | 50/50 | 100.00% |
| date | 50/50 | 100.00% |
| store_name | 50/50 | 100.00% |
| name | 620/621 | 99.84% |
| unit | 621/621 | 100.00% |
| quantity | 621/621 | 100.00% |
| unit_price | 621/621 | 100.00% |
| discount | 621/621 | 100.00% |
| amount | 621/621 | 100.00% |
| ocr_amount | 621/621 | 100.00% |
| total | 50/50 | 100.00% |
| total_quantity | 50/50 | 100.00% |

### Phát hiện chiết khấu

| TP | FP | FN | Precision | Recall | F1 |
| --- | --- | --- | --- | --- | --- |
| 95 | 0 | 0 | 100.00% | 100.00% | 100.00% |

### Theo nhóm

| Nhóm | Ảnh | Dòng đúng toàn bộ | F1 dòng | Tổng menu đúng | Hóa đơn đúng toàn bộ |
| --- | --- | --- | --- | --- | --- |
| cam_dabaco | 5 | 100.00% | 100.00% | 100.00% | 100.00% |
| thuoc_ga | 45 | 99.82% | 100.00% | 100.00% | 97.78% |
| Có chiết khấu | 16 | 99.54% | 100.00% | 100.00% | 93.75% |
| Không chiết khấu | 34 | 100.00% | 100.00% | 100.00% | 100.00% |

### Thời gian, token và sai lệch tiền

- Tổng thời gian chạy: 354.79 giây; song song tối đa 2 ảnh.
- Thời gian từng ảnh gồm tiền xử lý và API, không tính chờ slot: trung vị 14.81s; P95 18.65s; lớn nhất 19.07s.
- Ảnh thành công: 50; lỗi/timeout: 0. Số lần gọi provider được ghi nhận: 50.
- Token input/output: 164,918 / 39,969. Không quy đổi tiền vì chưa cố định bảng giá model tại thời điểm chạy.
- Sai lệch tuyệt đối tổng menu trên 50 ảnh thành công: trung bình 0.00 VNĐ; lớn nhất 0 VNĐ.

## Ma trận từng ảnh

| Ảnh | Nhóm | Trạng thái | Dòng chuẩn/OCR | TP/FP/FN | Dòng đúng toàn bộ | CK đúng/có CK | Tổng chuẩn | Tổng OCR | Tổng menu | Lệch menu | Giây | Đúng toàn bộ |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 13545000 | 13545000.0 | 13545000 | 0 | 16.56 | Có |
| 2.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 18995000 | 18995000.0 | 18995000 | 0 | 13.60 | Có |
| 3.png | thuoc_ga | OK | 12/12 | 12/0/0 | 12/12 | 3/3 | 14896120 | 14896120.0 | 14896120 | 0 | 15.88 | Có |
| 4.png | thuoc_ga | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 10054000 | 10054000.0 | 10054000 | 0 | 15.20 | Có |
| 5.png | thuoc_ga | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 22873000 | 22873000.0 | 22873000 | 0 | 15.70 | Có |
| 6.png | thuoc_ga | OK | 15/15 | 15/0/0 | 15/15 | 9/9 | 25124720 | 25124720.0 | 25124720 | 0 | 17.00 | Có |
| 7.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 10924000 | 10924000.0 | 10924000 | 0 | 9.74 | Có |
| 8.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 13804000 | 13804000.0 | 13804000 | 0 | 11.51 | Có |
| 9.png | thuoc_ga | OK | 12/12 | 12/0/0 | 11/12 | 3/3 | 16874950 | 16874950.0 | 16874950 | 0 | 15.31 | Không |
| 10.png | thuoc_ga | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 14380000 | 14380000.0 | 14380000 | 0 | 14.90 | Có |
| 11.png | thuoc_ga | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 17454000 | 17454000.0 | 17454000 | 0 | 15.34 | Có |
| 12.png | thuoc_ga | OK | 15/15 | 15/0/0 | 15/15 | 6/6 | 20688150 | 20688150.0 | 20688150 | 0 | 19.07 | Có |
| 13.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 11724000 | 11724000.0 | 11724000 | 0 | 13.80 | Có |
| 14.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 13758000 | 13758000.0 | 13758000 | 0 | 10.43 | Có |
| 15.png | thuoc_ga | OK | 12/12 | 12/0/0 | 12/12 | 2/2 | 16276550 | 16276550.0 | 16276550 | 0 | 14.88 | Có |
| 16.png | thuoc_ga | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 12282000 | 12282000.0 | 12282000 | 0 | 14.72 | Có |
| 17.png | thuoc_ga | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 17317000 | 17317000.0 | 17317000 | 0 | 18.58 | Có |
| 18.png | thuoc_ga | OK | 15/15 | 15/0/0 | 15/15 | 10/10 | 21358660 | 21358660.0 | 21358660 | 0 | 17.24 | Có |
| 19.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 11714000 | 11714000.0 | 11714000 | 0 | 10.21 | Có |
| 20.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 11884000 | 11884000.0 | 11884000 | 0 | 10.64 | Có |
| 21.png | thuoc_ga | OK | 12/12 | 12/0/0 | 12/12 | 8/8 | 14435520 | 14435520.0 | 14435520 | 0 | 9.68 | Có |
| 22.png | thuoc_ga | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 22012000 | 22012000.0 | 22012000 | 0 | 14.81 | Có |
| 23.png | thuoc_ga | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 25913000 | 25913000.0 | 25913000 | 0 | 12.48 | Có |
| 24.png | thuoc_ga | OK | 15/15 | 15/0/0 | 15/15 | 6/6 | 22437400 | 22437400.0 | 22437400 | 0 | 18.78 | Có |
| 25.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 19326000 | 19326000.0 | 19326000 | 0 | 13.75 | Có |
| 26.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 15355000 | 15355000.0 | 15355000 | 0 | 13.78 | Có |
| 27.png | thuoc_ga | OK | 12/12 | 12/0/0 | 12/12 | 8/8 | 17344440 | 17344440.0 | 17344440 | 0 | 16.28 | Có |
| 28.png | thuoc_ga | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 16405000 | 16405000.0 | 16405000 | 0 | 16.51 | Có |
| 29.png | thuoc_ga | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 12829000 | 12829000.0 | 12829000 | 0 | 10.62 | Có |
| 30.png | thuoc_ga | OK | 15/15 | 15/0/0 | 15/15 | 7/7 | 17331170 | 17331170.0 | 17331170 | 0 | 15.60 | Có |
| 31.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 18961000 | 18961000.0 | 18961000 | 0 | 13.69 | Có |
| 32.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 15252000 | 15252000.0 | 15252000 | 0 | 10.45 | Có |
| 33.png | thuoc_ga | OK | 12/12 | 12/0/0 | 12/12 | 3/3 | 13932300 | 13932300.0 | 13932300 | 0 | 15.76 | Có |
| 34.png | thuoc_ga | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 18857000 | 18857000.0 | 18857000 | 0 | 11.68 | Có |
| 35.png | thuoc_ga | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 13388000 | 13388000.0 | 13388000 | 0 | 11.21 | Có |
| 36.png | thuoc_ga | OK | 15/15 | 15/0/0 | 15/15 | 8/8 | 14167140 | 14167140.0 | 14167140 | 0 | 16.90 | Có |
| 37.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 6556000 | 6556000.0 | 6556000 | 0 | 9.23 | Có |
| 38.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 8291000 | 8291000.0 | 8291000 | 0 | 10.09 | Có |
| 39.png | thuoc_ga | OK | 12/12 | 12/0/0 | 12/12 | 5/5 | 16508770 | 16508770.0 | 16508770 | 0 | 10.89 | Có |
| 40.png | thuoc_ga | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 13199000 | 13199000.0 | 13199000 | 0 | 11.62 | Có |
| 41.png | thuoc_ga | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 19883000 | 19883000.0 | 19883000 | 0 | 15.36 | Có |
| 42.png | thuoc_ga | OK | 15/15 | 15/0/0 | 15/15 | 6/6 | 16812300 | 16812300.0 | 16812300 | 0 | 11.09 | Có |
| 43.png | thuoc_ga | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 14875000 | 14875000.0 | 14875000 | 0 | 9.51 | Có |
| 44.png | thuoc_ga | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 18221000 | 18221000.0 | 18221000 | 0 | 11.95 | Có |
| 45.png | thuoc_ga | OK | 12/12 | 12/0/0 | 12/12 | 3/3 | 20487080 | 20487080.0 | 20487080 | 0 | 15.65 | Có |
| 46.png | cam_dabaco | OK | 13/13 | 13/0/0 | 13/13 | 0/0 | 572370000 | 572370000.0 | 572370000 | 0 | 18.65 | Có |
| 47.png | cam_dabaco | OK | 14/14 | 14/0/0 | 14/14 | 0/0 | 650740000 | 650740000.0 | 650740000 | 0 | 17.08 | Có |
| 48.png | cam_dabaco | OK | 15/15 | 15/0/0 | 15/15 | 8/8 | 645198700 | 645198700.0 | 645198700 | 0 | 17.75 | Có |
| 49.png | cam_dabaco | OK | 10/10 | 10/0/0 | 10/10 | 0/0 | 433230000 | 433230000.0 | 433230000 | 0 | 15.70 | Có |
| 50.png | cam_dabaco | OK | 11/11 | 11/0/0 | 11/11 | 0/0 | 500190000 | 500190000.0 | 500190000 | 0 | 13.80 | Có |

## Chi tiết sai khác

### 9.png

| Dòng chuẩn | Trường | Golden | OCR |
| --- | --- | --- | --- |
| 5 | name | Vicox Toltra (gà) - 100 ml | Vicoх Toltra (gà) - 100 ml |

### 36.png

- Cảnh báo OCR: ["Chứng từ không ghi nợ cũ, số tiền đã thanh toán hoặc số tiền còn nợ."]

### 42.png

- Cảnh báo OCR: ["Chứng từ không ghi nợ cũ, số tiền đã thanh toán hoặc số tiền còn nợ."]

## Giới hạn diễn giải

- Đây là một lượt đo trên 50 hóa đơn giả lập, 45 hóa đơn thuốc và 5 hóa đơn cám. Không suy rộng thành độ chính xác cho ảnh chụp mờ, nghiêng, viết tay hay mẫu hóa đơn khác.
- Bộ ảnh đều là hóa đơn hợp lệ; chưa đo được tỷ lệ chấp nhận nhầm ảnh không phải hóa đơn.
- Điểm confidence do model tự báo không được dùng làm độ chính xác hoặc tiêu chí loại ảnh khó.
- Tổng OCR sau hậu xử lý và tổng tính theo menu có thể đúng nhờ phép tính dù model đọc cột tổng sai. Xem phản hồi provider gốc trong `results/*.json` khi phân tích nguyên nhân.
- Không dùng kết quả bộ này để chỉnh model/prompt rồi tiếp tục gọi nó là tập kiểm thử độc lập; nếu tối ưu trên bộ này cần một tập giữ lại khác.

## Đối chiếu với báo cáo 4o-mini được giữ nguyên

- Báo cáo gốc: [4o-mini](../gpt%204o%20mini/bao_cao_danh_gia_ocr.md). Không ghi đè báo cáo, metrics hoặc phản hồi provider của lần trước.
- Cùng 50 ảnh và cùng quy tắc chấm. Golden và prompt được kiểm tra bằng SHA-256.
- Luồng hậu xử lý đã thay đổi sau lượt 4o-mini: giữ tổng chứng từ khi trùng công nợ, cảnh báo mâu thuẫn và đối chiếu tổng trên giao diện. Model reasoning mới dùng max_completion_tokens/reasoning_effort thay cho tham số cũ.
- Vì vậy đây là so sánh hai cấu hình hệ thống qua hai thời điểm, chưa cô lập hoàn toàn tác động riêng của model. Cột tổng trước hậu xử lý giúp phân biệt khả năng đọc tổng của model và kết quả sau xử lý.
- Những hóa đơn có tên hàng lặp và thiếu dòng vẫn có giới hạn định danh dòng như trong báo cáo gốc.

| Chỉ số | gpt-4o-mini (báo cáo gốc) | gpt-6.2-sol (lượt mới) |
| --- | --- | --- |
| Xử lý thành công | 50/50 | 50/50 |
| TP/FP/FN dòng hàng | 609/3/12 | 621/0/0 |
| Precision dòng hàng | 99.51% | 100.00% |
| Recall dòng hàng | 98.07% | 100.00% |
| F1 dòng hàng | 98.78% | 100.00% |
| Dòng đúng toàn bộ | 410/621 (66.02%) | 620/621 (99.84%) |
| Chiết khấu đúng giá trị (dòng có CK) | 81/95 (85.26%) | 95/95 (100.00%) |
| Tổng model trả về trước hậu xử lý đúng | 49/50 | 50/50 |
| Tổng sau dịch vụ OCR đúng | 30/50 | 50/50 |
| Tổng tính theo menu đúng | 30/50 | 50/50 |
| Hóa đơn đúng hoàn toàn | 1/50 | 49/50 |
| Thời gian chạy toàn bộ | 342.33s | 354.79s |

### Cấu hình và tính tái lập

- Request thực tế: `[{"model": "gpt-6.2-sol", "max_completion_tokens": 8192, "reasoning_effort": "low", "response_format": {"type": "json_object"}}]`.
- Golden SHA-256: `09846fdfd1911df6845b5ceb4d5a7284f192b5578acb29fd06b1c52dae94ae8f`.
- Prompt SHA-256: `4845ea1cc07bb5e4116039b8a6bb0789fe1202a6bc961a48db7cdd14eeba7785`.
- Mã OCR SHA-256: `c4f2e23981be4336fe923c9d0f45ad269646c4d71341d447ffc36058878080d6`.
- Bộ chấm SHA-256: `106216a590a10cc6ea3f3df4c405ba112cf0bfabddc4be8ee888116b2ae5b539`.
- Có bản chụp mã OCR và bộ chấm ở các file `*_snapshot.py.txt`; cấu hình API key không được lưu.
