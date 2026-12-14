---
name: test-and-review-guard
description: >
  Verify FarmShift changes using relevant backend/frontend/AI/infrastructure checks and review the final diff. Distinguish static documentation validation from application regression tests.
---

# Kiểm thử và kiểm tra cuối

Áp dụng sau feature/bugfix/refactor; dùng [verify-all](../../commands/verify-all.md) làm nguồn lệnh và cách báo. Không giữ ngưỡng cứng 405/415/38 test: số case do runner hiện tại quyết định.

- Backend: mvnw.cmd test, H2 profile test. Schema/seed phải kiểm tra bằng service thật, balance tiền/tồn/đàn và rollback; mocks đơn thuần không chứng minh persistence.
- Frontend: npm run test:run + npm run build; ESLint file thay đổi. Lỗi EPERM dist/assets phải ghi là lỗi build ở môi trường; có thể build outDir riêng để kiểm chứng compilation nhưng không gọi lệnh build chuẩn PASS.
- AI: venv Python unittest khi sửa Python/prompt/contract; ghi OPENAI_MODEL, cấu hình provider/DEBUG có ảnh hưởng test. Không sửa môi trường/global hoặc đọc/in secret để làm test qua.
- Eval/training chỉ khi chạm NLU/STT/RAG hoặc script training; đối chiếu eval/run_eval.py --help, dataset/script hiện hành trước khi dùng ngưỡng hoặc dry-run cũ.
- Infra: docker compose config -q khi thay Compose/Nginx, nginx -t nếu có gateway phù hợp đang chạy.
- Chỉ tài liệu: kiểm tra nội dung với nguồn, audit_context --check, quick_validate.py với skill thay đổi; không chạy lại toàn bộ runtime suite nếu không có code/config/schema/seed bị ảnh hưởng.

Kiểm tra diff/source bí mật, cache/realtime, scope RBAC, bất biến tiền/tồn. Không tự commit/merge/publish hay force-add file ignored. Báo đúng failure/error/skipped, không bỏ test để có số đẹp. Lỗi baseline ngoài phạm vi ghi rõ, không giấu và không mở rộng nhiệm vụ tự sửa.
