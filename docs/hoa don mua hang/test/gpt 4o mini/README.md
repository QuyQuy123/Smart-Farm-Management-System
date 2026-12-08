# Đánh giá OCR hóa đơn nhập hàng

Kết quả của lần chạy nằm trong [bao_cao_danh_gia_ocr.md](bao_cao_danh_gia_ocr.md).
`metrics.json` chứa số liệu có cấu trúc; `results/01.json` đến `results/50.json`
chứa đầu ra OCR, phản hồi provider trước hậu xử lý, token, thời gian và hash đầu vào.

Bộ chạy gọi trực tiếp `OcrService.extract_invoice` của ứng dụng với model và khóa
đã cấu hình trong `aiServiceFarmShift/.env`. Chỉ ảnh được gửi cho model; golden
dataset chỉ được dùng cục bộ khi chấm. Chạy lại sẽ phát sinh các lượt gọi API thật.
Không tạo hóa đơn, không thay đổi dữ liệu nghiệp vụ.

Chạy từ thư mục gốc repository bằng PowerShell:

```powershell
.\aiServiceFarmShift\venv\Scripts\python.exe 'docs/hoa don mua hang/test/evaluate_ocr.py' --concurrency 2
```

Tiếp tục một lượt bị ngắt, giữ nguyên kết quả đã có (kể cả ảnh thất bại):

```powershell
.\aiServiceFarmShift\venv\Scripts\python.exe 'docs/hoa don mua hang/test/evaluate_ocr.py' --concurrency 2 --resume
```

Cache chỉ được dùng khi hash ảnh, golden, prompt, mã dịch vụ và model khớp nhau.
Hãy sao lưu thư mục kết quả trước khi chủ động chạy một lượt mới để so sánh.

Kiểm tra bộ chấm ngoại tuyến, không gọi API:

```powershell
.\aiServiceFarmShift\venv\Scripts\python.exe -m unittest discover -s 'docs/hoa don mua hang/test' -p test_evaluate_ocr.py -v
```

Phạm vi là lõi OCR và đối chiếu công thức tính tổng của menu. Không bao gồm trình
duyệt, xác thực endpoint Spring, ghép nhà cung cấp/danh mục trong cơ sở dữ liệu,
hoặc lưu hóa đơn. Quy tắc chuẩn hóa, ghép dòng và mẫu số nằm trong báo cáo.
