---
name: editorial-ui-messages
description: >
  Build FarmShift React UI, CSS Modules, forms, sales/OCR review, printing, Vietnamese public messages, cache and realtime refresh.
---

# UI và thông báo FarmShift

Nguồn: [DESIGN](../../../docs/DESIGN.md), [SYSTEM_MESSAGES](../../../docs/SYSTEM_MESSAGES.md), [rules](../../rules/02-architecture-conventions.md), package.json và component hiện có.

- CSS Modules + biến CSS + lucide-react; không Tailwind. Giữ responsive/print có nghĩa, không đưa chi tiết triển khai vào luồng sản phẩm.
- Tiền dùng CurrencyInput (phân tách nghìn, suffix, hint đọc tiền), lượng/kg/con dùng QuantityInput. Dropdown barn/stock dùng selectFormatters. Không raw number input trong form nghiệp vụ; nút submit disabled/loading lúc pending, dirty modal không đóng bởi click nền.
- Cache GET dùng peek/useCachedQuery khi hợp lý, useRealtimeRefresh cho prefix phụ thuộc; [cache map](../../references/cache-invalidation-map.md) đối chiếu api/dataCache/realtimeSocket.
- SalesView phối hợp SalesDetailLines, salesLines, salesOcr, WeightSlipDetails/Preview/Capture; không tự chia kg theo số trống/mái khi phiếu không chứng minh được. Hỗ trợ sửa phân loại OCR và đơn cũ; xem hạn chế hiện tại ở [sync status](../../references/context-sync-status.md).
- SalesInvoiceTemplate in từng dòng/giá và tổng; PrintablePurchaseVoucher cho nhập hàng. Không lấy đơn giá bình quân thay cho giá từng dòng.
- AppErrorBoundary ở App; vietnameseValidation xử lý thông báo validation native.

## Chính sách nội dung public

MSG01–MSG60 là catalog/mã máy, không phải văn bản mã nội bộ để lộ trên UI. Dùng getSystemMessage cho mã có sẵn; thông báo nghiệp vụ chi tiết vẫn được phép qua chuẩn hóa tiếng Việt.

userMessages.js có toUserMessage, stripMessageCodes, normalizeResponseMessages, normalizeApiError. Áp dụng cho api interceptor, cached responses, toast và notification; public/notificationMessages.js dùng trong sw.js. Backend PublicMessages/ApiResponse cùng giữ errorCode và log kỹ thuật.

Không truyền tên khách/sản phẩm, note kinh doanh, ID hoặc pendingAction/actionContext/parameters/payload có chữ ký qua bộ lọc văn bản thông báo. Kiểm tra bảo toàn payload ký số và dữ liệu người dùng khi sửa normalizer.

Các kênh: inline/empty, input error, toast (4,5s), advisory MSG30/55/38, confirm, critical push MSG34. /general-settings chỉ OWNER; /notifications cho ALL_ROLES và dùng cùng view, không suy quyền từ một alias.

Chạy Vitest và build khi đổi UI; ESLint file sửa. Chỉ sửa tài liệu thì kiểm tra liên kết/nội dung theo verify-all, không ghi lại số test cũ như lần chạy mới.
