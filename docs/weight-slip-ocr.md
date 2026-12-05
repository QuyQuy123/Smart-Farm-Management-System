# OCR phiếu cân bán gà

## Luồng sử dụng

Trong Quản lý bán hàng → Tạo đơn bán hàng, bấm **Bóc tách phiếu cân**.
Chụp camera hoặc tải JPG/PNG/PDF (tối đa 10MB, PDF tối đa 4 trang).
Đối chiếu ảnh/PDF bên trái và sửa form bên phải. Bấm **Xác nhận và lưu đơn bán**.
Các lượt cân chỉ phục vụ đối chiếu; đơn bán lưu những trường được form hỗ trợ.
Số trống/mái đã xác nhận được lưu trên đơn và dùng để phân bổ đúng đàn; không lưu toàn bộ bảng lượt cân vào đơn.
Khối lượng điền vào form là **cân thực tế sau trừ bì**, không phải cân cả lồng.
Không tự chọn lứa nếu có nhiều lứa khớp khu/chuồng; người dùng cần chọn từ database.
Đối chiếu tên khu/chuồng chính xác sau chuẩn hóa tiền tố và dấu tiếng Việt; không coi Nhà A1 và Nhà B1 là cùng chuồng chỉ vì cùng số 1.
Nếu phiếu không ghi thanh toán, form chọn Nợ và nhắc người dùng kiểm tra.
Ngày xuất chuồng trên form bán hàng luôn hiển thị và cho nhập theo `dd/mm/yyyy`,
kể cả khi trình duyệt dùng định dạng tháng/ngày. `DateInput` giữ giá trị gửi API
là `YYYY-MM-DD`, đồng bộ lựa chọn từ lịch và chặn ngày không tồn tại.

## Đọc chữ viết tay và ảnh chụp

- Pipeline bán hàng giữ ảnh màu tối đa 3.200 px ở cạnh dài (giới hạn 25 MP và 10 MB vẫn giữ nguyên).
- Giữ ảnh toàn trang; chỉ nắn phối cảnh nếu phát hiện được biên giấy lớn, không cắt theo khung bảng bên trong.
- Cung cấp ảnh cắt riêng đầu phiếu, hai vùng bảng cân chồng lấn và tổng kết. Với ảnh có bóng/xiên, bổ sung bản cân bằng sáng giữ màu mực.
- Ảnh khó, trường chưa chắc chắn hoặc số con không khớp tổng dòng được đọc kiểm tra độc lập một lần. Lượt này không nhận kết quả lần đầu làm gợi ý.
- Không suy năm từ mã phiếu hay ngày hiện tại. Ngày/tên bất đồng được để trống; số con/khối lượng chỉ ưu tiên một kết quả khi có tổng dòng hỗ trợ, vẫn đánh dấu cần đối chiếu.
- Kết quả có `reviewFields` (tên các trường cần kiểm tra) và `warnings`. Form bán hàng hiển thị `MSG55`, làm nổi bật trường liên quan và không thay ngày OCR thiếu bằng ngày hôm nay.
- Giới hạn chờ gọi chính 45 giây; đọc kiểm tra tối đa 12 giây và trong ngân sách 60 giây từ lúc bắt đầu xử lý. Nếu lượt kiểm tra lỗi, giữ bản đọc đầu cùng cảnh báo cần kiểm tra, không trả dữ liệu mẫu.
- OCR vẫn chỉ tạo bản nháp. Chỉ người dùng xác nhận mới lưu đơn và file gốc.

## Cấu hình

- Cài dependencies AI: `pip install -r aiServiceFarmShift/requirements.txt` (thêm PyMuPDF để đọc PDF).
- AI service sử dụng `OPENAI_API_KEY`, `OPENAI_MODEL`, `OPENAI_API_URL` hiện có trong `.env`.
- Backend gọi AI qua `ai-service.url` / `AI_SERVICE_URL` hiện có.
- Backend lưu nguyên bản vào `frontendFarmShift/public/weigh-slips` mặc định.
  Có thể đặt `SALES_WEIGHT_SLIPS_DIRECTORY` thành đường dẫn tuyệt đối khác.
- Khi triển khai tách frontend/backend, mount thư mục lưu trữ bền vững để frontend phục vụ
  đúng URL `/weigh-slips/*`. Static build trên Vercel không tự nhận file backend ghi vào repo;
  môi trường đó cần cấu hình nơi lưu trữ/serve file có quyền ghi trước khi dùng chức năng lưu bản gốc.
- Camera cần HTTPS hoặc localhost và quyền truy cập camera từ trình duyệt.

Không lưu bản gốc trong bước OCR. Khi xác nhận, lưu đơn và liên kết bản gốc;
rollback database sẽ xóa file mới ghi. Request ID được dùng để tránh tạo trùng khi thử lại.
Các file trong public có thể được truy cập bằng URL, theo yêu cầu lưu vào frontend public.
Luồng này không dùng dữ liệu mẫu dự phòng nếu OpenAI không hoạt động.

## Mẫu `public/phieu_can/mau_ban.html` và phân bổ trống/mái

| Cột | Trường OCR | Cách hiểu |
| --- | --- | --- |
| Mã cân / Trọng lượng bì | `weighings[].code`, `tareWeight` | `3 / 12,5` là mã 3, bì 12,5 kg; bì là tổng của lượt cân, không nhân thêm số lồng. |
| Số lồng | `cages` | Số lồng, tuyệt đối không suy ra số con từ số lồng. |
| Cân cả lồng | `grossWeight` | Tổng kg gồm cả bì. |
| Cân thực tế | `netWeight` | Kg sau trừ bì, dùng làm khối lượng bán. |
| Số con | `quantity` | Tổng con của lượt cân. |
| Trống | `maleQuantity` | Số con trống trong tổng số con. |
| Mái | `femaleQuantity` | Số con mái trong tổng số con. |

- Hỗ trợ cả mẫu cũ có cột mã cân/bì riêng bằng cách đọc đúng tiêu đề cột. Các dòng 1–22 in sẵn và dấu chấm chưa điền không tạo lượt cân. Bỏ dòng trống nhưng tiếp tục tìm dòng đã điền phía dưới.
- Cộng và đối soát bằng `Decimal`: tổng lượt cân với tổng kết, trống + mái với số con, cân cả lồng − bì với cân thực tế. Đủ gross/bì thì có thể tính net; đủ hai số giới tính thì tính số con. Không đoán số con từ lồng, không làm tròn số con lẻ, không tự điền 0 vào ô không đọc được. Nếu toàn bộ số con đã được ghi là trống (hoặc mái), giới còn lại bằng 0 là hệ quả toán học.
- Bổ sung các trường OCR `hasGenderColumns`, `maleQuantity`, `femaleQuantity`, `totalCages`; trả thêm `totalGrossWeight` và `totalTareWeight` cho màn hình đối chiếu. Trường mâu thuẫn để trống/đánh dấu `reviewFields` và cảnh báo tiếng Việt; số liệu gốc từng dòng vẫn được hiển thị để đối chiếu.
- Đối soát OCR mở hộp thoại rộng như nhập hàng: ảnh gốc bên trái, bản nháp và các dòng chỉnh sửa bên phải. Banner nháp luôn hiển thị, footer xác nhận giữ trong hộp thoại; click nền không đóng mất bản nháp. Bảng 7 cột và tổng kết phiếu gốc nằm trong mục Chi tiết lượt cân gốc thu gọn, tách biệt số liệu người dùng đã chỉnh. Không tự chọn đàn chỉ dựa vào tên giống; phân loại đàn dùng enum `MALE`/`FEMALE`/`MIXED` từ database.
- Khi xác nhận OCR, phải có `cycleId` hoặc `flockId`. Xuất cả lứa bắt buộc có đủ cặp `maleQuantity`/`femaleQuantity` không âm và cộng đúng `quantity`; backend chỉ trừ các đàn ACTIVE tương ứng từng giới, theo ngày nhập/ID. Thiếu tồn giới tính trả lỗi và giữ nguyên bản nháp; không tự mượn tồn đàn xô.
- Nếu không đọc đủ phân loại (kể cả chứng từ cũ không có cột giới tính), yêu cầu chọn rõ đàn nguồn hoặc thêm từng dòng đàn rồi nhập số con/kg. Không hiển thị hai ô nhập Số con trống/Số con mái ở form chính. Có thể chọn rõ đàn xô nếu thực tế bắt từ đó; khi chưa biết phân loại thì lưu hai số giới tính NULL. Chọn đàn trống/mái thì số lượng phải tương thích giới tính dòng đã xác định.
- Khi sửa đơn OCR/đơn đã phân loại, không được xóa phân loại để âm thầm chuyển sang FIFO cả lứa: giữ đủ số trống/mái hoặc chọn rõ đàn. Backend hoàn trả từng phân bổ cũ trước khi ghi phân bổ mới trong cùng transaction.
- Nhập tay không phiếu cân giữ contract cũ: `flockId` cụ thể trừ đúng đàn; không có `flockId` và không nhập cặp giới tính thì xuất gộp cả lứa theo FIFO. Tổng kg phân bổ theo số con như trước, giữ tổng chính xác; không suy riêng trọng lượng trống/mái khi phiếu không có dữ liệu này.

## API

### Chi tiết xuất bán nhiều dòng

- Form dùng phần Chi tiết xuất bán với Thêm/Xóa dòng như hóa đơn nhập hàng. Lứa nuôi chọn một lần ở đầu đơn; mỗi dòng chọn đàn hoặc Cả lứa, số con, kg và đơn giá riêng, có thành tiền và nút Tất cả theo tồn còn lại sau các dòng khác.
- Request thêm `items` tùy chọn (1–100 dòng); thiếu `items` giữ nguyên hợp đồng một dòng cũ. Từng dòng gồm `flockId`, `quantity`, `totalWeight` (tối đa 3 chữ số thập phân), `unitPrice` (tối đa 2 chữ số thập phân), `maleQuantity`, `femaleQuantity`. Mọi đàn phải thuộc lứa của đơn.
- Backend bỏ qua các tổng phía client khi có `items`, tính tổng số con/kg và tổng tiền bằng `BigDecimal`; `unitPrice` cấp đơn là giá bình quân để tương thích. Giá thật giữ riêng ở từng dòng và biến động xuất bán. Không tính lại tổng tiền từ giá bình quân đã làm tròn.
- Khóa chuồng/đàn, lập kế hoạch phân bổ cho tất cả dòng theo thứ tự hiển thị trên cùng tồn dự kiến, rồi mới ghi. Chọn lặp đàn hoặc trộn Cả lứa với đàn cụ thể vẫn kiểm tra tồn cộng dồn. Một dòng lỗi làm giao dịch thất bại toàn bộ, không lưu một phần đơn/công nợ/biến động.
- `sales_orders.items` JSONB giữ nguyên chi tiết để tải lại, sửa và in. Tên đàn do backend lấy từ dữ liệu gốc, không tin tên gửi từ client. Hóa đơn in hiển thị giá và thành tiền từng dòng; tổng công nợ lấy tổng đã tính trên server.
- OCR gộp các lượt cân thành dòng Trống/Mái khi từng lượt đủ số con, đủ hai số giới tính (chỉ một giới >0), đủ net kg, không có cờ mơ hồ ở các trường quan trọng này, và tổng lượt khớp số con/kg cùng số tổng giới tính đọc được. Số 0 chỉ suy khi giới còn lại bằng tổng con của lượt. Cờ đối chiếu ở số tổng hoặc mã/lồng không hủy bằng chứng lượt cân khớp; net mâu thuẫn gross−tare hoặc cờ mơ hồ số con/giới/kg của lượt thì không tự lấy kg riêng. Cộng kg bằng số nguyên gram, không chia kg theo tỷ lệ số con. Ví dụ 6 lượt trong ảnh người dùng: 300 trống/560 kg và 300 mái/520 kg, tổng 600 con/1080 kg; không nhân đôi tổng kg cho hai đàn.
- Chỉ tự chọn đàn nếu có duy nhất đàn ACTIVE đúng giới còn tồn và đủ cho dòng đó. Nếu có nhiều đàn cùng giới thì giữ lựa chọn các đàn cùng giới trong lứa và phân bổ đúng số giới tính; không chọn bừa đàn đầu tiên, không lấy tồn đàn xô. Một dòng đã được chứng minh toàn trống/toàn mái hiện nhãn giới tính thay hai ô nhập lặp; sửa số con cập nhật đúng số cùng giới, không đổi giới theo dropdown đàn.
- Nút Tất cả của dòng OCR phân bổ theo giới chỉ lấy tổng tồn của các đàn đúng giới sau khi giữ chỗ các dòng khác, không điền tổng tồn cả lứa. Nếu chưa có danh sách đàn để xác định tồn theo giới thì không gợi ý một số tổng không xác định được.
- Nếu đọc đủ tổng con/trống/mái khớp nhau nhưng thiếu số kg từng lượt, lượt cân trộn hai giới, hoặc tổng kg lệch thì vẫn tạo dòng Trống/Mái với đúng số con; kg riêng để trống kèm yêu cầu nhập/đối soát, không tự suy từ tổng. Nếu chỉ có một giới chiếm toàn bộ số con, toàn bộ kg đã đọc của phiếu thuộc dòng đó. Chưa xác định đủ giới thì để dòng chưa phân loại, yêu cầu chọn đàn; không tự gán một giới hoặc hiện lại hai ô nhập dư. Có thể thêm/xóa/sửa dòng như nhập hàng. Cặp số giới tính được giữ nội bộ theo phân loại dòng để API trừ đúng đàn. Đổi phiếu thay toàn bộ dòng cũ, không giữ lẫn dữ liệu giữa hai phiếu.
- Lần đọc kiểm tra chữ viết tay yêu cầu cả từng lượt cân, không chỉ số tổng. Chỉ bổ sung phân loại thiếu khi tổng con/kg và các lượt đã biết khớp; không ghi đè cột giới tính đã đọc khác nhau ở hai lần mà đánh dấu đúng lượt để đối soát. Số tổng được lượt cân xác nhận không bị gắn lại cờ mâu thuẫn giả.

- `POST /api/sales/orders/ocr`: multipart `file`, trả bản nháp (chưa ghi database/file).
- `POST /api/sales/orders/weight-slip`: multipart `data` (JSON SalesOrderRequest) và `file`.
- Cả hai chỉ dành cho chủ trại/kế toán. Đơn trả về có `weightSlipUrl` để xem bản gốc từ danh sách.

## Tự chạy AI service khi mở backend local

Backend ở profile `local` tự chạy `python -m uvicorn main:app` trong thư mục AI,
ưu tiên Python của `venv`, sau đó `.venv`. Không cần mở terminal AI riêng.
Nếu `/health` đã xác nhận AI service hoạt động thì dùng lại tiến trình đó.
Backend chỉ dừng tiến trình mà nó tự tạo; không dừng service chạy bằng tay hoặc Docker.
Không chạy với profile `test` hoặc khi URL AI trỏ tới server từ xa.

- Tắt: `AI_SERVICE_AUTOSTART_ENABLED=false`.
- Chỉ định Python: `AI_SERVICE_PYTHON` (đường dẫn tới python.exe, không kèm tham số).
- Chỉ định thư mục: `AI_SERVICE_DIRECTORY`.
- Thời gian chờ: `AI_SERVICE_START_TIMEOUT=45` (giây).
- Log: `backendFarmShift/target/ai-service.log` nếu khởi động từ backendFarmShift.
- Vẫn cần cài dependencies trong venv một lần và cấu hình `.env` của AI service.
- Nếu AI khởi động lỗi, backend vẫn chạy và ghi cảnh báo kèm đường dẫn log.

### Nhóm đàn xuất bán

Mỗi dòng items có thể lưu `gender=MALE/FEMALE/MIXED`, cho phép cộng các đàn cùng loại trong lứa. UI chỉ hiện Cả lứa khi còn một loại; nhiều loại phải chọn Trống/Mái/Xô rõ ràng. OCR đã chứng minh giới tính giữ nhóm và kg từng dòng; thiếu phân loại cần người dùng chọn nhóm. Không lấy bù Xô cho Trống/Mái và không tự chia kg. JSONB cũ thiếu gender vẫn đọc được; sửa đơn hoàn lại từng phân bổ ID gốc.
