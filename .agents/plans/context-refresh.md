# Đồng bộ hướng dẫn agent theo mã nguồn hiện tại

Ngày đối chiếu: 29/11/2026; mã nguồn nền: `2294e29`.

## Phạm vi

Cập nhật AGENTS.md và toàn bộ tài liệu .agents; giữ nguyên mã ứng dụng,
docs/database.md, docs/insert_data.txt và script seed trong bước này.
Yêu cầu xây lại seed được giữ lại để thực hiện sau khi đồng bộ ngữ cảnh.

## Căn cứ và cách làm

- Đếm từ annotation/entity, CollectionTable, JoinTable và DDL runner;
  phân biệt số file thư mục với số repository/service bean.
- Đọc manifest, properties, SecurityConfig, AppRouter, dataCache, các luồng
  kho/lứa/bệnh/OCR/AI/IoT thực tế; không dùng tài liệu cũ để khẳng định code.
- Ghi rõ chính sách cần giữ khác với hạn chế đang tồn tại và mục tiêu thiết kế.
- Giữ kế hoạch cũ làm lịch sử, chỉ rõ nguồn hiện hành và trạng thái chưa xác minh.
- Thêm công cụ kiểm kê nguồn và kiểm tra liên kết nội bộ, chạy kiểm tra 7 skill.

## Kiểm chứng

Chạy công cụ kiểm kê/kiểm tra liên kết và quick_validate.py cho 7 SKILL.md.
Đây là thay đổi hướng dẫn: không chạy lại bộ test ứng dụng không bị tác động;
kết quả chạy ở lượt review được ghi thành bằng chứng lịch sử, không phải PASS mới.
Không đổi .gitignore hoặc tự force-add các file hướng dẫn đang bị ignore.


## Kết quả hoàn tất bước hướng dẫn

- Đã cập nhật AGENTS, 4 rules, 4 references miền, 7 skills và 3 references AI,
  4 commands, 2 hooks, template; gắn nhãn lịch sử cho 11 plans và audit tmp.
- Bổ sung source-inventory.md, context-sync-status.md và audit_context.py;
  cache map sinh đủ 39 trigger prefixes trực tiếp từ INVALIDATION_MATRIX.
- audit_context --check: PASS (snapshot nguồn/cache và đường dẫn Markdown).
- quick_validate.py: 7/7 skill hợp lệ. Python mặc định thiếu PyYAML;
  dùng AI virtualenv sẵn có với -X utf8, không cài dependency mới.
- Kiểm tra AST script, UTF-8 và whitespace; source counts đã đối chiếu riêng
  với annotation @RestController/JpaRepository và Set role thực tế.
- docs/database.md và docs/insert_data.txt khớp HEAD sau chuẩn hóa newline;
  generator seed không thay. git status sạch vì toàn bộ hướng dẫn này bị ignore.
- Không chạy lại runtime suites cho thay đổi hướng dẫn; bằng chứng review cũ
  giữ riêng trong context-sync-status, không báo thành PASS mới.
