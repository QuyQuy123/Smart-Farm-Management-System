# Trạng thái đồng bộ ngữ cảnh và công việc chờ

Ngày đối chiếu **14/12/2026**, mã nền `5bb1fc2`. Kiểm kê tĩnh đồng bộ lại từ nguồn qua `audit_context.py --write`, bổ sung tài liệu bảo vệ `docs/defense-guide/index.html`, và cập nhật seed `docs/insert_data.txt` đến `2026-12-14` (nạp vào PostgreSQL Docker `farmshift-postgres-1`).

## Những sai lệch tài liệu đã chỉnh trong AGENTS/.agents

- 55 bảng = 46 entity + 2 collection + 5 join + 2 JDBC. IotEventSchemaUpgrade tạo cả iot_activation_events lẫn barn_cameras; snapshot telemetry/khung điện thoại vẫn RAM.
- 40 controllers (không gồm RestControllerAdvice), 46 JpaRepository (không gồm hai file Specifications), 83 file Java trong service, 31 config và 21 runners.
- 124 file backend có annotation test; 67 file Vitest, 36 FE services/17 utils/17 thư mục component; 9 AI service modules, 10 unittest files/80 test methods.
- LLM-first=true là mặc định; test profile tắt. 12 core tools, RBAC worker/accountant; PublicMessages và public text normalization, sales items JSONB/cặp trống-mái, kho tổng/order/soft-delete.
- Các mục SLO/OTel/PSI/memory budget trong playbook AI trước đây được viết như đã bảo đảm: nay phân biệt mục tiêu thiết kế và hiện trạng có bằng chứng.
- docs/database.md đã đồng bộ 55 bảng/ddl-auto=none, barn_cameras và kịch bản seed tháng 9–11 khi hoàn tất seed rebuild; không có migration schema mới.

## Phát hiện từ review chưa được sửa trong bước tài liệu

| Ưu tiên | Vị trí | Tình huống cần kiểm tra/sửa |
| :--- | :--- | :--- |
| P1 | SalesOrderService.save | items nhiều dòng + cycleId null + flockId cấp đơn: normalize xóa flockId, có thể resolveCycle=null rồi lưu đơn không lập kế hoạch/trừ đàn. Đã tái hiện bằng service với mocks ở lượt review: 1.999.998 con được lưu, không gọi flock/movement/barn repository. Cần test integration trước khi vá |
| P1 | SalesOrderService.applyHarvest | Bán hết trực tiếp đặt CLOSED/endDate, bỏ qua xử lý cám mở/bệnh/ngày cuối trong CycleService.close |
| P2 | SalesDetailLines/salesOcr | Đổi đàn sau OCR sai giới tính chỉ đổi flockId, giữ cặp trống/mái/ocrGender; form chưa có ô sửa cặp, resolveSaleGender chặn lưu |
| P2 | SecurityConfig/api.js | Authentication entrypoint 403 MSG06 nhưng FE chỉ logout khi 401 |
| Đã xử lý khi rebuild seed | insert_data.txt/SeedDataIntegrityIntegrationTest | Dùng TIMESTAMP WITH TIME ZONE/JSON literal; test seed mới H2 riêng và PostgreSQL 16. Backend mới 505/505 pass, lỗi seed H2 cũ đã hết |

Đây là danh sách tình trạng từ review, không phải lệnh tự sửa ngoài tác vụ. Các audit cũ trong tmp có phần xử lý riêng, không gộp nhầm trạng thái VERIFIED cũ với phát hiện ở đây.

## Bằng chứng chạy ở lượt review trước cập nhật hướng dẫn

- Backend mvnw.cmd test: 502 case, 0 failures/1 error, BUILD FAILURE ở seed H2; 501 case còn lại không lỗi.
- Vitest: 65 files, 529/529 pass. Build chuẩn EPERM dist/assets; build outDir tạm riêng thành công. ESLint bốn file mới đã kiểm tra pass, không khẳng định toàn repo lint sạch.
- AI unittest: 65 case, 1 failure do provider gpt-4.1 trong môi trường khác kỳ vọng gpt-4o-mini; chạy shell con OPENAI_MODEL=gpt-4o-mini → 65/65 OK. Model mặc định trong config vẫn gpt-4o-mini.
- docker compose config -q: pass.

Các kết quả này là lịch sử đã quan sát, **không phải test chạy lại sau cập nhật hướng dẫn**. Kiểm chứng docs hiện tại theo audit_context --check và validator skill; không cần chạy toàn suite cho nội dung hướng dẫn không tác động runtime.

## Seed đã xây lại

Snapshot **01/09–14/12/2026**, `Trang trại Miền Bính`, 2 khu (`Khu Gà Mía`, `Khu Gà Hồ`)/5 chuồng: `Mía 1` (90 ngày, còn 790 con), `Mía 2` (4 ngày, 1.000 con), `Hồ 1` (1 ngày, 1.000 con), `Hồ 2` trống sau lứa lịch sử (nhập 31 ngày tuổi 01/09, đóng 30/10), `Hồ 3` chưa có lứa. Mỗi lứa nhập 1.000 con, chia trống/mái.

2.251 dòng SQL, **5 tài khoản** (1 OWNER `admin@farmshift.com` — Miền Bính, 1 ACCOUNTANT `ketoan@farmshift.com`, 3 WORKER `tuannguyen@farmshift.com`, `binhle@farmshift.com`, `huongpham@farmshift.com` — đã bỏ dấu `.` ở phần tên email). Reset rõ 55 bảng, 45 sequence; đã xóa toàn bộ text kiểu demo/giả định/minh họa/cần xác nhận khỏi script sinh và dữ liệu SQL. Liều men/bổ/sâm/vắc-xin chưa xác nhận vẫn NULL, không có completed task/thuốc giả.

Generator `scripts/generate_seed_data.py` dùng thư viện chuẩn/Decimal, `--check` pass (2.251 dòng) và đã nạp trực tiếp vào PostgreSQL Docker `farmshift-postgres-1` (`farmshift_db`, `COMMIT` thành công, không lỗi đối soát gà/cám/kho/công nợ). Frontend chạy kiểm tra ngày 14/12/2026: `npm.cmd run build` PASS, `npm.cmd run test:run` đạt 66/67 file (584/585 test, 1 fail baseline ở `responsiveShell.test.jsx:311`); `docker compose config -q` PASS; `audit_context.py --check` PASS.

## Lưu trữ hướng dẫn

.gitignore hiện ignore AGENTS.md, .agents/, .md/ và scripts/. Các chỉnh sửa vẫn có hiệu lực local nhưng không xuất hiện trong git diff/status thông thường. Không tự force-add hay đổi .gitignore trong tác vụ đồng bộ này.


## Kiểm chứng của chính bước cập nhật hướng dẫn

`python .agents/scripts/audit_context.py --check`: PASS, kiểm kê nguồn và bảng
cache 39 trigger khớp code; mọi đường dẫn Markdown local trong AGENTS/.agents tồn tại.
7/7 SKILL.md pass quick_validate.py bằng Python virtualenv AI với -X utf8
(vì Python mặc định thiếu PyYAML). Không cài thêm gói. Đã kiểm tra cú pháp Python,
UTF-8, whitespace và đối chiếu hai file docs với HEAD; không sửa dữ liệu ứng dụng.

Bổ sung nhân sự và dữ liệu tự nhiên: 7 tài khoản/5 công nhân, 2.266 dòng; generator --check và tái lập SQL pass, cả 5 công nhân có nhật ký đúng phạm vi. Backend chạy lại sau thay đổi: **505 tests, 0 failures/errors/skipped, BUILD SUCCESS**; 4 integration test seed kiểm tra thêm hai công nhân mới và quyền xem lứa. audit_context --check và git diff --check pass. PostgreSQL hai lần nạp ở trên là mốc 2.253 dòng trước bổ sung, không phải xác nhận nạp lại bản 2.266 dòng.
