# Guardrails, observability và evaluation

> Đồng bộ 29/11/2026. Mọi tỷ lệ pass/P95/SLO phải kèm bộ đo/kết quả. Hướng dẫn này không chứng nhận OTel GenAI/PSI dashboard hoặc tỷ lệ chống tấn công đã triển khai.

## 1. Phòng vệ nhiều lớp

AiSecurityGuard và AiRbacPolicy kiểm tra input/scope/context/output/chữ ký. Worker có 34 action cấm, accountant 32; kiểm tra role khi sinh và khi confirm. Không lưu input bị chặn vào memory làm lịch sử đáng tin ở lượt sau.

## 2. Domain scope và dữ liệu nhạy cảm

Giữ khả năng tư vấn gia cầm, từ chối y tế người, social engineering và prompt injection. Worker bị loại tài chính/chuồng ngoài quyền trước LLM. Test cả bypass và false-positive tiếng Việt, không suy số lượng keyword đồng nghĩa độ an toàn.

## 3. STT/OCR grounding

voice_hallucination_guard.py kiểm tra audio/magic bytes, no_speech_prob/avg_logprob/compression_ratio, lặp và hallucination blacklist. Ngưỡng lấy từ constant trong file, không copy công thức confidence cũ như hợp đồng bất biến. phonetic_postprocess giữ mã/số thực thể.

weight_slip_images/weight_slip_ocr kiểm tra chữ viết tay nhiều view/lần đọc, null/0, gross-tare/net, giới tính và summary. Không làm sạch cờ review chỉ để dữ liệu có vẻ hoàn chỉnh.

## 4. Logging và tracing

FastAPI correlation middleware/app/core/observability và clients backend có X-Request-ID; kiểm tra propagation nhánh cụ thể. Structured AI log có token usage/duration theo helper hiện hành. OTel spans/exporter và immutable audit là việc phải kiểm chứng riêng, không suy từ tên header. Không log token/raw base64 hoặc dữ liệu nhạy cảm.

## 5. Hiệu năng/cost/drift

P95 chat 2,5s/STT 3s/OCR 8s, availability 99,5%, PSI hay chi phí/token là ví dụ mục tiêu thiết kế, chưa có bằng chứng đo đạt trong bản kiểm kê. Nếu được giao tối ưu, xác định workload, provider/model/config, sample size và cách đo trước khi áp mục tiêu; timeout 45/60s OCR không phải P95.

## 6. Eval theo task thực

Dùng eval/run_eval.py và golden dataset hiện có cho STT/RAG; đọc --help và chính assertions trước khi ghi ngưỡng. Đối chiếu JUnit AI, test_voice_stt_pipeline và OCR unittest với role/route/ngôn ngữ/ambiguous input. Tool-selection accuracy và parameter accuracy cần tách rõ; không nói composite 0,7/0,3 đã là gate mặc định nếu script không có.

## 7. Regression/adversarial

Test permission escalation, hidden finance, unassigned barn, token tamper/expiry/replay, injection qua document/tool/history, missing/invalid slots, provider timeout/circuit fallback. Có negative hợp lệ để bắt overblocking. Chạy suite theo tầng thay đổi và ghi bằng chứng thật; một nhóm ca đã pass không chứng minh chống được mọi tấn công.
