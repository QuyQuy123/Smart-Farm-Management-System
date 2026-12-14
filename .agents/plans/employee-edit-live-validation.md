# Kế hoạch thay đổi FarmShift

## 1. Yêu cầu và phạm vi
Form sửa nhân viên ở AccountView dùng cùng validateProfileField với hồ sơ cá nhân. Working tree đã có thay đổi các tác vụ trước, giữ nguyên. Chỉ sửa FE, không đổi API/schema/quyền.

## 4. Frontend/realtime
Field component cho ba ô có lỗi động, bộ đếm, aria-invalid/aria-describedby; pending khóa ô. Đổi nhân viên reset touched. Submit sai không upload/gọi API. Cache/realtime giữ nguyên.

## 5. Kiểm chứng và đồng bộ
Chạy test tương tác: nhập sai/sửa đúng, blur, submit trống, gửi hợp lệ, mở lại reset. Chạy các test account hiện có, ESLint, build. Kết quả ghi sau khi chạy.

Kết quả: 3 file Vitest liên quan 21/21 test đạt (exit 0); ESLint hai file JS exit 0, 0 lỗi/8 warning đã có sẵn (đã đối chiếu HEAD). git diff --check exit 0. npm run build exit 1 vì EPERM dist/assets; build outDir ../.agents/tmp/employee-edit-validation-build exit 0. Chưa kiểm tra trực tiếp bằng trình duyệt.

Đối chiếu hợp đồng: EmployeeUpdateRequest cho tên tối đa 255, phone 10–11 chữ số. FE dùng chung profile đang chặt hơn: tên 2–100 và phone bắt đầu bằng 0, đúng yêu cầu đồng nhất với hồ sơ; không sửa backend/schema.
