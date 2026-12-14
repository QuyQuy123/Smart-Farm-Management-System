# verify-all — Kiểm chứng đúng phạm vi và báo cáo trung thực

Số test không phải ngưỡng cứng. Kiểm kê file ở [source inventory](../references/source-inventory.md); case thực thi lấy từ runner. Kết quả lịch sử và lỗi baseline ở [sync status](../references/context-sync-status.md).

## Chọn kiểm tra theo thay đổi

| Thay đổi | Kiểm tra cần chạy |
| :--- | :--- |
| Backend/schema/seed | JUnit toàn bộ; seed thêm integration nạp SQL, gọi service và đối soát số dư |
| UI/JS/CSS/frontend config | Vitest, build, ESLint file sửa |
| AI Python/prompt/tool contract | unittest AI; thêm eval phù hợp nếu chạm STT/NLU/RAG |
| Compose/Nginx/Dockerfile | compose config; nginx -t nếu gateway phù hợp đang chạy |
| Chỉ hướng dẫn Markdown/skill | Đối chiếu nguồn, audit_context --check, validate skill; không cần chạy lại runtime suite không bị tác động |
| Đa tầng | Hợp các nhóm trên; không bỏ kiểm tra chỉ vì có lỗi baseline |

## Lệnh PowerShell

Backend, tại backendFarmShift:

```powershell
.\mvnw.cmd test
if ($LASTEXITCODE -ne 0) { throw 'Backend tests failed; inspect target/surefire-reports' }
```

Frontend, tại frontendFarmShift; giữ exit code riêng để ESLint thành công không che lỗi build:

```powershell
npm run test:run
if ($LASTEXITCODE -ne 0) { throw 'Vitest failed' }
npm run build
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
npx eslint <file-thuc-te-vua-sua>
if ($LASTEXITCODE -ne 0) { throw 'ESLint failed' }
```

Nếu dist/assets bị khóa EPERM, ghi lỗi lệnh chuẩn rồi có thể kiểm chứng build bằng `npm run build -- --outDir <thu-muc-tam-rieng>`. Không xóa dữ liệu/kill process khác để làm lệnh xanh, không báo lệnh chuẩn PASS chỉ từ build thư mục tạm.

AI, tại aiServiceFarmShift:

```powershell
.\venv\Scripts\python.exe -m unittest discover -s tests
if ($LASTEXITCODE -ne 0) { throw 'AI tests failed' }
```

Test hiện có kỳ vọng provider gpt-4o-mini trong test_voice_stt_pipeline; .env có thể override model. Báo lần chạy gốc. Nếu chạy lại để cô lập cấu hình, đặt OPENAI_MODEL chỉ trong process con/task shell và ghi rõ override, không sửa .env để giấu lỗi. Không cần API thật cho unit test có mock.

Hạ tầng, tại root:

```powershell
docker compose config -q
```

Hướng dẫn, tại root:

```powershell
python .agents/scripts/audit_context.py --write
python .agents/scripts/audit_context.py --check
```

Khi sửa SKILL.md, chạy quick_validate.py từ skill-creator cho từng thư mục skill; validator cần PyYAML và không chứng minh nội dung nghiệp vụ đúng. Dùng interpreter hiện có có dependency, không tự cài gói chỉ để sửa Markdown.

## Báo cáo

Ghi command, exit code, pass/fail/error/skipped, model/profile và giới hạn. Không dùng kết quả trước lần sửa cuối làm PASS mới; tài liệu chỉ đổi không biến kết quả cũ thành lần test mới. `git diff --check` không kiểm tra file ignored: AGENTS/.agents hiện bị ignore nên phải kiểm tra trực tiếp.
