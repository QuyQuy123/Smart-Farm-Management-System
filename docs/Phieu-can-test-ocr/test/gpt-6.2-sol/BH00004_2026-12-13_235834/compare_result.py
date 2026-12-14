"""Offline comparison of the saved real-provider results. Does not call OpenAI."""
import hashlib
import json
from decimal import Decimal
from pathlib import Path
import unicodedata

OUT = Path(__file__).resolve().parent
REPO = next(parent for parent in OUT.parents if (parent / "aiServiceFarmShift").is_dir())
load = lambda path: json.loads(path.read_text(encoding="utf-8"))
baseline_manifest = load(OUT / "baseline_manifest.json")
OLD = Path(baseline_manifest["path"])
for name, digest in baseline_manifest["files"].items():
    assert hashlib.sha256((OLD / name).read_bytes()).hexdigest() == digest, f"Baseline changed: {name}"
source_manifest = load(OUT / "source_manifest.json")
assert hashlib.sha256((REPO / "docs/Phieu-can-test-ocr/BH00004.jpg").read_bytes()).hexdigest() == source_manifest["image_sha256"]
assert hashlib.sha256((REPO / "docs/Phieu-can-test-ocr/bang_doi_soat_30_phieu_ban-v2.xlsx").read_bytes()).hexdigest() == source_manifest["golden_sha256"]
golden = load(OUT / "golden.json")
expected = golden["values"]
current = load(OUT / "ocr_result.json")
old = load(OLD / "ocr_result.json")
metadata = load(OUT / "metadata.json")
old_metadata = load(OLD / "metadata.json")
baseline = load(OLD / "comparison.json")
calls = load(OUT / "provider_calls.json")
raw = [json.loads(call["response"]["choices"][0]["message"]["content"].strip().removeprefix("```json").removeprefix("```").removesuffix("```").strip()) for call in calls]

def equivalent(value, target):
    if value is None:
        return False
    if isinstance(target, (int, float)):
        return abs(Decimal(str(value)) - Decimal(str(target))) <= Decimal("0.001")
    return unicodedata.normalize("NFC", str(value)).strip().casefold() == unicodedata.normalize("NFC", str(target)).strip().casefold()

def display(value):
    return "null" if value is None else str(value).replace("|", "\\|").replace("\n", " ")

fields = []
for field in baseline["comparison"]:
    key, target = field["key"], field["expected"]
    fields.append({"field": field["field"], "key": key, "expected": target,
                   "4o_mini_final": old.get(key), "raw_first": raw[0].get(key),
                   "raw_verification": raw[1].get(key), "final": current.get(key),
                   "final_match": equivalent(current.get(key), target)})
strict = sum(row["final_match"] for row in fields)
normalized = sum(equivalent("".join(str(row["final"]).split()), "".join(str(row["expected"]).split()))
                 if row["key"] == "referenceCode" and row["final"] is not None else row["final_match"] for row in fields)
weighings = current["weighings"]
totals = {key: sum(Decimal(str(row[key])) for row in weighings) for key in
          ["quantity", "maleQuantity", "femaleQuantity", "cages", "grossWeight", "tareWeight", "netWeight"]}
checks = {
    "10_weighings": len(weighings) == expected["Số mã cân"],
    "quantity_total": totals["quantity"] == expected["Tổng số con"] == current["quantity"],
    "male_total": totals["maleQuantity"] == expected["Trống (con)"] == current["maleQuantity"],
    "female_total": totals["femaleQuantity"] == expected["Mái (con)"] == current["femaleQuantity"],
    "cages_total": totals["cages"] == expected["Tổng lồng"] == current["totalCages"],
    "gross_total": totals["grossWeight"] == expected["Tổng cân cả bì (kg)"] == current["totalGrossWeight"],
    "tare_total": totals["tareWeight"] == expected["Tổng bì (kg)"] == current["totalTareWeight"],
    "net_total": totals["netWeight"] == expected["Cân thực tế (kg)"] == current["totalWeight"],
    "row_weights": all(Decimal(str(row["grossWeight"])) - Decimal(str(row["tareWeight"])) == Decimal(str(row["netWeight"])) for row in weighings),
    "row_gender": all(row["maleQuantity"] + row["femaleQuantity"] == row["quantity"] for row in weighings),
    "amount": Decimal(str(current["totalWeight"])) * Decimal(str(current["unitPrice"])) == current["totalAmount"] == expected["Tổng thành tiền (VNĐ)"],
}
assert all(checks.values())
summary = {"direct_fields_match": strict, "direct_fields_total": len(fields),
           "reference_whitespace_normalized_matches": normalized, "baseline_matches": baseline["direct_fields_match"],
           "fields": fields, "checks": checks, "baseline_and_golden_unchanged": True}
(OUT / "comparison.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")

report = ["# OCR bán hàng BH00004 — gpt-6.2-sol", "",
          f"- Thời gian: {metadata['started_at']}.",
          f"- Model cấu hình và phản hồi: `{metadata['configured_model']}` / `{calls[0]['response'].get('model')}`.",
          f"- Luồng thành công: {metadata['elapsed_seconds']} giây; {metadata['provider_calls']} lần gọi (đọc chính và kiểm tra chữ viết tay).",
          "- Dùng hàm production `extract_weight_slip`, cùng ảnh/prompt/tiền xử lý/đối soát. Không gửi golden cho mô hình. Không qua HTTP Java hoặc UI trình duyệt, không tạo hóa đơn và không ghi database.",
          "- Lần đầu gặp HTTP 400 vì `max_tokens` không được model hỗ trợ. Đã bổ sung tiền tố `gpt-6` vào nhánh reasoning hiện có để dùng `max_completion_tokens=8192`, `reasoning_effort=low`, không gửi `temperature`. Prompt và logic đối soát không đổi. Đây là khác biệt cấu hình request so với baseline 4o-mini (`max_tokens=4096`, `temperature=0`).",
          "- Phản hồi lỗi được giữ riêng trong `provider_calls.http400.json` và `metadata.http400.json`; không trộn vào kết quả thành công.",
          "- Bộ kiểm thử tương thích model và luồng OCR bán hàng/chữ viết tay: 24 tests đạt. Cần khởi động lại AI service đang chạy để nạp bản sửa nếu không có auto-reload.",
          f"- Golden: `{Path(golden['source']).name}`, sheet `{golden['sheet']}`, vùng `{golden['range']}`. Hash ảnh, workbook và toàn bộ file baseline 4o-mini đã xác minh không đổi.", "",
          "## So sánh nhanh", "", "| Chỉ số | gpt-4o-mini | gpt-6.2-sol |", "|---|---|---|",
          f"| Khớp nghiêm ngặt 15 trường trực tiếp | {baseline['direct_fields_match']}/15 | {strict}/15 |",
          f"| Khớp khi chỉ bỏ khoảng trắng trong mã phiếu | 9/15 | {normalized}/15 |",
          f"| Trường yêu cầu đối chiếu trong JSON cuối | {len(old['reviewFields'])} | {len(current['reviewFields'])} |",
          f"| Thời gian chạy toàn luồng | {old_metadata['elapsed_seconds']} giây | {metadata['elapsed_seconds']} giây |",
          "| Tổng con / kg / đơn giá / thành tiền | Khớp | Khớp |", "",
          "Điểm khớp tính theo cùng tập trường và quy tắc so sánh baseline: số sai lệch tối đa 0,001; chuỗi bỏ khoảng trắng ở hai đầu và không phân biệt hoa/thường, không bỏ dấu hoặc tự thay tên khách. Null được tính chưa khớp. Chỉ số bổ sung chỉ bỏ khoảng trắng trong mã phiếu, không áp dụng cho tên hay ngày. Một ảnh không đủ kết luận chất lượng toàn bộ model.", "",
          "## Đối chiếu từng trường", "",
          "| Trường | Golden | 4o-mini cuối | 6.2 lần 1 | 6.2 kiểm tra | 6.2 cuối | Khớp nghiêm ngặt |",
          "|---|---|---|---|---|---|---|"]
for row in fields:
    report.append("| " + " | ".join(display(value) for value in [row["field"], row["expected"], row["4o_mini_final"], row["raw_first"], row["raw_verification"], row["final"], "Có" if row["final_match"] else "Chưa khớp"]) + " |")
report += ["", "## Những khác biệt cần hiểu đúng", "",
    "1. **SĐT, khu nuôi, chuồng và số trống:** model mới đọc đúng `0987652431`, `Khu Gà Mía`, `Mía 1`, `115` trống; kết quả cuối giữ được cả bốn trường. 4o-mini để trống SĐT/khu/số trống và đọc chuồng thành `Mái 1`.",
    "2. **Ngày cân:** model mới đọc `2026-10-05` ở cả hai lượt, phù hợp ảnh `05/10/2026` khi đọc ngày/tháng/năm. Golden chứa `2026-05-10`, nên phép so sánh nghiêm ngặt vẫn chưa khớp. Cần xác nhận ngày trong golden; không tự sửa file đáp án.",
    "3. **Mã phiếu:** model trả `BH 00004`, golden là `BH00004`. Khác một khoảng trắng, không khác các chữ/số. JSON gốc được giữ nguyên; chỉ số bổ sung cho phép chuẩn hóa khoảng trắng để nhìn rõ khác biệt này.",
    "4. **Tên khách:** lượt chính đọc `Anh Hải` ở dòng Người mua; lượt kiểm tra đọc `Nguyễn Văn Hải` từ tên đầy đủ có trên ảnh/golden. Cả hai có thể chỉ cùng người nhưng hàm đối soát chưa nhận biết quan hệ tên gọi/tên đầy đủ nên đặt `customer=null` và yêu cầu kiểm tra. Đây là hạn chế hậu xử lý, không thể nói model mới không đọc được tên.",
    "5. **Chữ tiền bằng chữ:** lượt chính đọc `Ba mươi triệu sáu trăm hai mươi tư nghìn đồng chẵn`, khớp nội dung golden nếu bỏ dấu chấm cuối câu. Field này dùng nội bộ, không xuất ra JSON cuối; không tính trong 15 trường trực tiếp.",
    "6. **Cảnh báo cuối:** chỉ còn `customer`; các trường ngày, điện thoại, khu, số trống không còn cờ đối chiếu ở kết quả mới. Không sửa thêm quy tắc tên khách hoặc chuẩn hóa mã để tăng điểm trong lần thử này.",
    "", "## Mười lượt cân", "",
    "Golden workbook cung cấp số tổng, không có đáp án từng ô cho từng lượt. Bảng sau là kết quả cuối; xác minh tổng và công thức nội bộ, không coi đó là chứng minh 100% độ chính xác từng ô so với golden.", "",
    "| Mã cân | Số lồng | Cả bì kg | Bì kg | Thực tế kg | Số con | Trống | Mái |",
    "|---|---|---|---|---|---|---|---|"]
for row in weighings:
    report.append("| " + " | ".join(display(row.get(key)) for key in ["code", "cages", "grossWeight", "tareWeight", "netWeight", "quantity", "maleQuantity", "femaleQuantity"]) + " |")
report += ["| Tổng | 15 | 408 | 60 | 348 | 115 | 115 | 0 |", "",
    "Tổng 10 lượt khớp golden; gross − tare = net và trống + mái = số con ở mọi lượt. 348 × 88.000 = 30.624.000 đ. Bì/lồng suy ra 60/15 = 4 kg; bình quân 348/115 ≈ 3,03 kg/con. Các giá trị suy ra không được cộng vào điểm trích xuất trực tiếp.",
    "Tuổi gà, tên công nhân, tên chủ trại/kế toán không thuộc contract đầu ra OCR hiện tại, nên không bị tính là lỗi model. Loại xuất Trống được xác nhận từ các lượt cân và tổng trống/mái.", "",
    "## Bản nháp frontend", "",
    "Hàm `buildOcrSalesLines` với JSON cuối tạo một dòng MALE: 115 con, 348 kg, đơn giá 88.000 đ/kg. Chưa chọn đàn nguồn từ database và chưa lưu đơn. Khách hàng còn để trống cần người dùng xác nhận.", "",
    "## Tệp kết quả", "",
    "- `provider_calls.json`: phản hồi gốc của cả hai lần gọi thành công, không có API key.",
    "- `ocr_result.json`: kết quả cuối sau đối soát.",
    "- `frontend_sales_lines.json`: dòng hàng do frontend dựng từ kết quả cuối.",
    "- `comparison.json`: kết quả so từng trường và các kiểm tra tổng.",
    "- `golden.json`, `source_manifest.json`, `baseline_manifest.json`: snapshot nguồn và hash bảo toàn dữ liệu.",
    "- `metadata.json`: thời gian, model và hash code của lần thành công; các tệp `.http400.json` giữ lỗi ban đầu.", "",
    "Không ghi đè hoặc thay đổi bất kỳ tệp kết quả gpt-4o-mini nào.", ""]
(OUT / "bao_cao_BH00004.md").write_text("\n".join(report), encoding="utf-8")
print(json.dumps({"strict": f"{strict}/15", "reference_whitespace_normalized": f"{normalized}/15", "all_checks_pass": all(checks.values()), "report": str(OUT / "bao_cao_BH00004.md")}, ensure_ascii=False))
