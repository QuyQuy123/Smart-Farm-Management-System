# post-implementation — Kiểm tra trước khi kết thúc

- Kiểm tra đúng phạm vi, không đụng dữ liệu người dùng/secret hoặc vô tình phục hồi module/cột đã bỏ.
- Kiểm chứng hành vi bị tác động theo [verify-all](../commands/verify-all.md). Báo exit code/failure/error/skipped trung thực; không đổi model/profile ngầm hoặc bỏ test để có PASS.
- Schema/seed: đối soát khóa ngoại/sequence/tổng tiền/tồn/đàn và nạp SQL bằng môi trường test cô lập; cập nhật docs/schema tương ứng. Không coi H2 thay cho chứng cứ PostgreSQL với câu SQL đặc thù.
- UI: phân quyền/finance, cache/realtime, pending/dirty form, message Việt hóa và payload ký số giữ nguyên.
- Đổi cấu trúc nguồn → regenerate inventory/cache map, audit_context --check. Đổi skill → quick_validate.py và review nội dung nghiệp vụ.
- Docs-only: kiểm tra link, số liệu, nguồn và tình trạng lịch sử; runtime suite không chạy phải nói rõ không chạy lại. Không tạo PASS mới từ log review trước.
- Lỗi baseline còn lại ghi ở context-sync-status/plans phù hợp; không nói đã sửa khi chỉ cập nhật tài liệu.
- Không tự commit/merge/push hoặc force-add file hướng dẫn ignored. Final nêu điều đã thay đổi, cách kiểm tra và giới hạn quan trọng.
