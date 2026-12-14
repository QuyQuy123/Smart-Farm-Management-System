"""Offline supplemental checks. Does not call the model or change any OCR output."""
from collections import Counter
from decimal import Decimal, InvalidOperation
import hashlib
import json
from pathlib import Path

OUT = Path(__file__).resolve().parent
load = lambda name: json.loads((OUT / name).read_text(encoding="utf8"))
metrics, metadata = load("metrics.json"), load("metadata.json")
frontend = {row["id"]: row for row in load("frontend_sales_lines.json")["records"]}
rows_map = {"quantity": "quantity", "maleQuantity": "maleQuantity", "femaleQuantity": "femaleQuantity",
            "cages": "totalCages", "grossWeight": "totalGrossWeight", "tareWeight": "totalTareWeight", "netWeight": "totalWeight"}

def match(actual, expected, tolerance="0.001"):
    if actual is None:
        return False
    try:
        return abs(Decimal(str(actual)) - Decimal(str(expected))) <= Decimal(tolerance)
    except (InvalidOperation, ValueError, TypeError):
        return False


def total(lines, key):
    if not lines or any(row.get(key) is None or row.get(key) == "" for row in lines):
        return None
    return sum(Decimal(str(row[key])) for row in lines)


supplement, counts = [], Counter()
for record in metrics["invoices"]:
    comp, result = record["comparison"], record.get("result", {})
    row_checks = {row_key: match(comp["row_sums"][row_key], comp["fields"][field]["expected"],
                               "0" if row_key in ("quantity", "maleQuantity", "femaleQuantity", "cages") else "0.001")
                  for row_key, field in rows_map.items()}
    source = frontend.get(record["id"], {})
    lines = source.get("lines", [])
    try:
        amount = sum(Decimal(str(line["totalWeight"])) * Decimal(str(line["unitPrice"])) for line in lines) if lines and all(line.get("totalWeight") not in (None, "") and line.get("unitPrice") not in (None, "") for line in lines) else None
        form_checks = {key: match(total(lines, key), comp["fields"][key]["expected"], "0" if key != "totalWeight" else "0.001")
                       for key in ("quantity", "maleQuantity", "femaleQuantity", "totalWeight")}
        form_checks["totalAmount"] = match(amount, comp["fields"]["totalAmount"]["expected"], "0.01")
    except (InvalidOperation, ValueError, TypeError):
        form_checks = {key: False for key in ("quantity", "maleQuantity", "femaleQuantity", "totalWeight", "totalAmount")}
    verification_timeouts = sum(call.get("transport_error") in ("CancelledError", "TimeoutError", "ReadTimeout") for call in load("provider_calls/" + record["id"] + ".json"))
    counts["all_row_sums_match"] += all(row_checks.values())
    counts["has_numeric_reviews"] += bool(comp["numeric_review_fields"])
    counts["verification_interrupted_documents"] += verification_timeouts > 0
    counts["transport_retried_documents"] += len(record["attempts"]) > 1
    counts["form_numbers_match"] += all(form_checks.values())
    counts["form_numbers_and_phone_match"] += all(form_checks.values()) and comp["fields"]["phone"]["match"]
    supplement.append({"id": record["id"], "row_sums_match": row_checks, "form_checks": form_checks,
                       "numeric_reviews": comp["numeric_review_fields"], "verification_interruptions": verification_timeouts})

source = load("source_manifest.json")
assert hashlib.sha256(Path(source["workbook"]).read_bytes()).hexdigest() == source["golden_sha256"]
for name, digest in source["previous_results"].items():
    assert hashlib.sha256((Path(source["baseline_root"]) / name).read_bytes()).hexdigest() == digest
golden_consistent = all(all(value for key, value in row.items() if key != "id") for row in load("golden_consistency.json"))
assert golden_consistent
data = {"summary": dict(counts), "invoices": supplement, "source_and_previous_results_unchanged": True,
        "golden_summary_arithmetic_consistent": golden_consistent}
(OUT / "supplementary_checks.json").write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf8")

report = OUT / "bao_cao_danh_gia_ocr_ban_hang.md"
md = report.read_text(encoding="utf8").split("\n<!-- supplementary -->")[0]
metadata_block = (f"\n- Model: **{metadata['model']}**; provider: OpenAI.\n"
                  f"- Thực hiện: {metadata['started_at']} đến {metadata['finished_at']}.\n"
                  f"- Thời gian toàn bộ: {metadata['elapsed_seconds']:.1f} giây, {metadata['concurrency']} ảnh song song.\n"
                  f"- Cấu hình request theo production: `max_completion_tokens=8192`, `reasoning_effort=low`; không gửi `temperature`.\n")
if "- Model: **" not in md:
    md = md.replace("## Phạm vi và quy tắc\n", "## Phạm vi và quy tắc\n" + metadata_block, 1)
extra = ["", "<!-- supplementary -->", "## Kiểm tra bổ sung trên dữ liệu lượt cân và form", "",
         f"- Lần đọc chính của model khớp **{sum(metrics['raw_primary_field_matches'].values())}/300** trường; sau đối soát là **{metrics['matched_fields']}/300**. Đối soát có thể để trống trường đúng ở lượt đầu khi tổng dòng hoặc lượt kiểm tra không xác nhận được, nên đây không chỉ là điểm của riêng model.",
         f"- Tổng từng lượt khớp đủ 7 số tổng golden: **{counts['all_row_sums_match']}/30** (kiểm tra tổng, không phải chấm từng ô độc lập).",
         f"- Có cờ đối chiếu ở trường số liệu/SĐT: **{counts['has_numeric_reviews']}/30**; có thể khớp golden mà dịch vụ vẫn yêu cầu kiểm tra.",
         f"- Phiếu có lượt kiểm tra chữ viết tay bị ngắt/timeout: **{counts['verification_interrupted_documents']}/30**. Giữ nguyên timeout production, không nới để nâng điểm.",
         f"- Phiếu thử lại do lỗi chạy: **{counts['transport_retried_documents']}/30**; không thử lại vì đọc sai.",
         f"- Form frontend dựng được đúng tổng con/trống/mái/kg/thành tiền từ JSON cuối: **{counts['form_numbers_match']}/30**; nếu yêu cầu thêm SĐT đúng: **{counts['form_numbers_and_phone_match']}/30**.",
         "- Frontend được kiểm tra bằng hàm thật `buildOcrSalesLines` chạy offline trên kết quả đã lưu; không chọn đàn nguồn hoặc lưu đơn. Đây là chỉ số bổ sung, không thay điểm 10 trường OCR chính.", "",
         "| Phiếu | Tổng 7 trường từ lượt cân khớp | Số liệu dòng hàng frontend khớp | Số trường số liệu cần đối chiếu |", "|---|---|---|---:|"]
for entry in supplement:
    extra.append(f"| {entry['id']} | {'Có' if all(entry['row_sums_match'].values()) else 'Chưa'} | {'Có' if all(entry['form_checks'].values()) else 'Chưa'} | {len(entry['numeric_reviews'])} |")
extra += ["", "## Các lưu ý khi đọc điểm số", "",
          "- Điểm chính là so sánh máy với file golden đã cung cấp, không tự đổi đáp án sau khi nhìn ảnh. Vì thế chưa khớp golden chưa chắc đồng nghĩa mô hình đọc sai mực trên ảnh.",
          "- **BH00009 — SĐT:** quan sát ảnh gốc thấy dòng SĐT để trống, trong khi golden có `0987652431`. Trả null ở trường này phù hợp phần mực nhìn thấy, nhưng điểm đối chiếu golden vẫn tính chưa khớp.",
          "- **BH00009 — đơn giá:** chữ viết tay ở đầu phiếu có nét giống `83.000`, nhưng tổng tiền `25.009.000` với 281 kg tương ứng `89.000` đ/kg, cũng là đơn giá trong golden. Đây là điểm mơ hồ/mâu thuẫn của chứng từ cần người dùng xác nhận; không tự sửa ảnh hoặc golden, không tuyên bố chắc chắn OCR sai khi chỉ nhìn con số đầu phiếu.",
          "- **BH00013 — SĐT:** quan sát ảnh thấy `0968.241.573`, tương ứng kết quả `0968241573`; golden lại ghi `0968241753`. Cần kiểm tra đáp án SĐT của phiếu này. Không loại trường này khỏi điểm chính hay sửa golden.",
          "- **BH00024 — phân loại giới tính:** 13 lượt trên ảnh đều điền số con ở cột Trống, cột Mái là 0; cộng được 85 trống/0 mái, cũng là kết quả OCR. Golden lại là 45 trống/40 mái. Hai trường giới tính vẫn bị tính chưa khớp golden trong ma trận, nhưng không nên quy ngay thành lỗi nhận dạng của model.",
          "- **BH00025 — phân loại giới tính và lồng:** 14 lượt trên ảnh đều điền số con ở cột Mái, cột Trống là 0, tổng 100 mái; OCR trả 0 trống/100 mái. Golden lại là 45 trống/55 mái. Số lồng từng lượt có mâu thuẫn với tổng 15 lồng ở cuối phiếu, nên hệ thống yêu cầu đối chiếu số lồng. Cần kiểm tra lại nguồn ảnh/đáp án trước khi dùng để kết luận chất lượng phân loại trống/mái.",
          "- Các ảnh crop `review_numeric_headers.jpg` và `review_BH00009_BH00013.jpg` chỉ dùng xem lại bằng mắt sau OCR, không được gửi thêm cho model và không thay ảnh đầu vào của phép thử.",
          "- `review_gender_BH00024_BH00025.jpg` là ảnh crop đối chiếu riêng hai bảng phân loại trên, không dùng làm input bổ sung cho model.",
          "- Golden có các phép tính tổng trống+mái, cả bì−bì, kg×đơn giá, bì/lồng và kg/con đều nhất quán trên 30 dòng (`golden_consistency.json`). Điều đó không bảo đảm mọi chữ viết tay trên ảnh đều khớp golden.",
          "- 4 unit test của bộ chấm đều đạt: bỏ qua ngày/tên, null khác zero, lỗi API không bị chấm đúng giả, chuẩn hóa SĐT và dung sai số. Không chạy lại toàn bộ test backend/frontend vì không sửa ứng dụng trong tác vụ này.", ""]
report.write_text(md + "\n".join(extra), encoding="utf8")
(OUT / "execution_status.json").write_text(json.dumps({"status": "completed", "processed_images": len(metrics["invoices"]),
    "provider": metadata["provider"], "model": metadata["model"], "ignored_scoring_fields": ["date", "customer"],
    "source_and_previous_results_unchanged": True}, ensure_ascii=False, indent=2), encoding="utf8")
print(json.dumps(data["summary"], ensure_ascii=False))
