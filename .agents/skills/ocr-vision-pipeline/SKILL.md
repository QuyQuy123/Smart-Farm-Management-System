---
name: ocr-vision-pipeline
description: >
  Maintain FarmShift purchase invoice and sales weight-slip OCR, document preprocessing, handwriting cross-checks, review UI and confirmed stock/sales contracts.
---

# OCR hóa đơn và phiếu cân

Nguồn: [weight-slip-ocr](../../../docs/weight-slip-ocr.md), [database](../../../docs/database.md), document_loader.py, ocr_service.py, weight_slip_images.py, weight_slip_ocr.py, PurchaseOcrService, AiServiceVisionClient, SalesWeightVisionClient, WeightSlipStorage.

## Nhập hàng

Tiền xử lý invoice bằng deskew/CLAHE qua document_loader; Vision/hybrid/rule-based tùy pipeline/config. Lỗi provider phải có fallback an toàn/lỗi rõ, không bịa dữ liệu demo. Nháp ở PurchasesView có MSG30/MSG55, chọn kho từng dòng hoặc Kho tổng khi nhập, không đoán kho theo tên. Tạo mới NCC/hàng/đơn vị cần giữ cache invalidation rộng của /purchases.

## Xuất bán

- POST /api/sales/orders/weight-slip/preview, /ocr và /weight-slip chỉ OWNER/ACCOUNTANT; FastAPI POST /api/ocr/extract-weight-slip qua token nội bộ.
- JPG/PNG/PDF <=10MB, PDF tối đa 4 trang; validate magic bytes, preview PDFBox/PyMuPDF. Chỉ lưu file gốc khi xác nhận đơn, rollback dọn file khi transaction thất bại.
- weight_slip_images tạo view ảnh gốc/chỉnh phối cảnh/crop/hỗ trợ chữ viết tay; giữ mực gốc là căn cứ. Không ép pipeline phiếu chụp qua CLAHE thay ảnh gốc như hóa đơn nhập.
- Mẫu 7 cột: mã/bì chung ô; số lồng; cân cả lồng; cân thực tế; số con; trống; mái. Mã dòng không phải số con, số lồng không phải số con. Ô chưa đọc được là null, không tự cho 0.
- Gross - tare = net, cặp trống/mái là phân loại trong tổng con; kiểm tra tổng các dòng và tiền. Unknown/conflict phải giữ reviewFields/warnings. Đọc kiểm tra chữ viết tay độc lập không được xóa cờ nghi ngờ khi thiếu chứng cứ từng dòng.
- FE buildOcrSalesLines chỉ tách kg trống/mái từ các lượt cân đối chứng được; thiếu kg riêng thì bắt người dùng nhập, không chia tỷ lệ số con.
- Lưu items 1–100 dòng cùng lứa, giữ giá từng dòng và FIFO/phân bổ theo đàn, cặp giới tính không lấy bù MIXED. Nếu OCR thiếu cặp cần chọn đàn rõ; update giữ phân loại hoặc nguồn đàn rõ.
- OPENAI_MODEL mặc định gpt-4o-mini nhưng settings có thể override; không coi model local gpt-4.1 là mặc định chung. Model reasoning có nhánh payload riêng trong _build_openai_payload.

## Kiểm chứng

Regression cho mẫu 7 cột, null/0, ngày/năm viết tay, gross/tare/net, provider timeout/429, hàng trống/cancel, conflict giữa lần đọc, kg 3 số lẻ, các giá khác nhau, quá tồn cộng dồn và rollback. Chạy unittest AI nếu sửa Python; backend test cho contract/persistence; Vitest/build cho form. Không dùng ảnh thật hoặc khóa provider để tạo test ngầm.
