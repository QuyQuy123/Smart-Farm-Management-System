---
name: code-review
description: >
  Review FarmShift changes or current project for concrete correctness, RBAC, transaction/stock/finance, performance and regression defects. Keep review read-only unless fixes are requested.
---

# Review FarmShift

## Phạm vi và bằng chứng

Đọc AGENTS/rules rồi xác định branch/base/diff hoặc phạm vi audit người dùng yêu cầu. Review thuần đọc không sửa mã; nếu workspace đổi trong lúc review, ghi snapshot đã đối chiếu. [Inventory](../../references/source-inventory.md) cho số lượng hiện hành, không chép số test/entity cũ.

Ưu tiên lỗi có trigger, đường thực thi và hậu quả cụ thể. Đọc đủ repository annotation/lock, transaction, callers và test trước khi kết luận thiếu quyền/khóa. Phân biệt lỗi hiện tại với hồi quy của diff; không báo suy đoán hoặc style như bug.

## Những chốt dễ sai

- Kho: takeStock nguyên tử, FIFO allocation/undo 1:1, cám mở/kg/giá trị/chi phí không nhân đôi, lô chuyển giữ nguồn gốc.
- Bán hàng: nhiều dòng cộng dồn (kể cả cùng đàn/cả lứa), cycleId/flockId không bị mất khi normalize, mọi allocation liên kết sales_order_id, hoàn hết khi sửa, giá/kg ba số lẻ đúng.
- Đóng lứa: không bỏ qua xử lý cám dư/bệnh/ngày cuối chỉ vì bán hết; phân biệt CLOSED do bán và close workflow.
- RBAC API và route khác nhau; worker scope và tài chính null, AiRbacPolicy đủ role, HMAC/TTL/replay, không lấy role do client tự khai.
- OCR: cặp trống/mái/null/0, kg riêng có chứng cứ, form cho sửa lỗi nhận dạng, nháp MSG30/55; provider failure không tạo số giả.
- Message normalization không đụng dữ liệu kinh doanh/payload ký số. 403 MSG06 hiện khác FE unauthorized 401; đọc hợp đồng thực tế.
- N+1, batch, pagination khi dataset lớn; không khẳng định mọi list đã paginated hoặc tất cả @PreAuthorize chỉ từ tài liệu.

## Báo cáo

Mở đầu bằng verdict APPROVE/REQUEST_CHANGES/COMMENT và snapshot/phạm vi thực tế. Findings xếp theo P1/P2/P3, kèm file:dòng, trigger, hậu quả, căn cứ tái hiện và cách sửa ngắn. Không cần mục severity rỗng hoặc code sửa dài khi chưa được yêu cầu.

Ghi lệnh đã chạy, kết quả, phần chưa kiểm tra và lỗi baseline. Bằng chứng cũ trong plans/tmp không phải lần test mới. Với review toàn project, nói rõ phần đã đọc thay vì tuyên bố audit tất cả bằng việc chỉ xem diff.
