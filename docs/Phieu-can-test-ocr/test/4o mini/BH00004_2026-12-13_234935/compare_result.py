"""Compare saved real OCR responses with a read-only golden snapshot; makes no API calls."""
from pathlib import Path
from decimal import Decimal, ROUND_HALF_UP
import hashlib
import json
import unicodedata

OUT = Path(__file__).resolve().parent
REPO = OUT.parents[3]
read = lambda name: json.loads((OUT / name).read_text(encoding="utf-8"))
gold = read("golden.json")
expected = gold["values"]
result = read("ocr_result.json")
metadata = read("metadata.json")
calls = read("provider_calls.json")
raw = [json.loads(call["response"]["choices"][0]["message"]["content"].strip().removeprefix("```json").removeprefix("```").removesuffix("```").strip()) for call in calls]
lines = read("frontend_sales_lines.json")
manifest = read("source_manifest.json")
assert hashlib.sha256((REPO / "docs/Phieu-can-test-ocr/BH00004.jpg").read_bytes()).hexdigest() == manifest["image_sha256"]
assert hashlib.sha256(Path(gold["source"]).read_bytes()).hexdigest() == manifest["golden_sha256"]

fields = [
    ("Mã phiếu", "referenceCode"), ("Ngày cân", "date"), ("Khu vực nuôi", "areaName"),
    ("Chuồng", "barnName"), ("Khách hàng", "customer"), ("SĐT khách", "phone"),
    ("Tổng số con", "quantity"), ("Trống (con)", "maleQuantity"), ("Mái (con)", "femaleQuantity"),
    ("Tổng lồng", "totalCages"), ("Tổng cân cả bì (kg)", "totalGrossWeight"),
    ("Tổng bì (kg)", "totalTareWeight"), ("Cân thực tế (kg)", "totalWeight"),
    ("Đơn giá (đ/kg)", "unitPrice"), ("Tổng thành tiền (VNĐ)", "totalAmount"),
]

def equal(value, target):
    if value is None:
        return False
    if isinstance(target, (int, float)):
        return abs(Decimal(str(value)) - Decimal(str(target))) <= Decimal("0.001")
    return unicodedata.normalize("NFC", str(value)).strip().casefold() == unicodedata.normalize("NFC", str(target)).strip().casefold()

def cell(value):
    return "null" if value is None else str(value).replace("|", "\\|").replace("\n", " ")

comparison = []
for name, key in fields:
    target = expected[name][:10] if key == "date" else expected[name]
    comparison.append({"field": name, "key": key, "expected": target,
                       "raw_first": raw[0].get(key), "raw_verification": raw[1].get(key),
                       "final": result.get(key), "final_match": equal(result.get(key), target)})
matches = sum(row["final_match"] for row in comparison)
weighings = result["weighings"]
totals = {field: sum(Decimal(str(row[field])) for row in weighings) for field in
          ("quantity", "cages", "maleQuantity", "femaleQuantity", "grossWeight", "tareWeight", "netWeight")}
checks = {
    "weighing_count": len(weighings) == expected["Số mã cân"],
    "birds": totals["quantity"] == expected["Tổng số con"],
    "male_birds_from_rows": totals["maleQuantity"] == expected["Trống (con)"],
    "female_birds_from_rows": totals["femaleQuantity"] == expected["Mái (con)"],
    "cages": totals["cages"] == expected["Tổng lồng"],
    "gross_kg": totals["grossWeight"] == expected["Tổng cân cả bì (kg)"],
    "tare_kg": totals["tareWeight"] == expected["Tổng bì (kg)"],
    "net_kg": totals["netWeight"] == expected["Cân thực tế (kg)"],
    "all_row_weight_equations": all(Decimal(str(row["grossWeight"])) - Decimal(str(row["tareWeight"])) == Decimal(str(row["netWeight"])) for row in weighings),
    "all_row_gender_equations": all(row["maleQuantity"] + row["femaleQuantity"] == row["quantity"] for row in weighings),
    "amount_equation": Decimal(str(result["totalWeight"])) * Decimal(str(result["unitPrice"])) == Decimal(str(result["totalAmount"])),
}
assert all(checks.values())
summary = {"direct_fields_match": matches, "direct_fields_total": len(fields), "comparison": comparison,
           "checks": checks, "row_totals": {key: str(value) for key, value in totals.items()},
           "source_files_unchanged": True, "golden_caveats": ["Ngày cân trong golden là 2026-05-10; ảnh thể hiện 05/10/2026.", "Tên người mua trên ảnh là Anh Hải; golden dùng Nguyễn Văn Hải."]}
(OUT / "comparison.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")

report = [
    "# Thử nghiệm OCR bán hàng — BH00004", "",
    f"- Thời gian: {metadata['started_at']}",
    f"- Model cấu hình: `{metadata['configured_model']}`; model trong phản hồi: `{calls[0]['response'].get('model')}`.",
    f"- Thời gian chạy toàn luồng: {metadata['elapsed_seconds']} giây; {len(calls)} lần gọi OpenAI (đọc chính và kiểm tra chữ viết tay).",
    "- Chạy hàm production `extract_weight_slip` của AI service, cùng xử lý ảnh/prompt/đối soát với menu bán hàng. Không qua HTTP Java hoặc phiên đăng nhập trình duyệt; không lưu đơn, không trừ tồn, không ghi database.",
    "- Chỉ ảnh được gửi cho mô hình; không đưa golden dataset vào prompt; không thay đổi model, prompt hoặc code nghiệp vụ.",
    f"- Golden: `{Path(gold['source']).name}`, sheet `{gold['sheet']}`, vùng `{gold['range']}`. SHA-256 ảnh và workbook khớp trước/sau khi chạy.",
    "", "## Kết quả đối chiếu các trường trực tiếp", "",
    f"Khớp {matches}/{len(fields)} trường đầu ra trực tiếp theo phép so sánh nghiêm ngặt với golden. Đây không phải đánh giá chất lượng toàn bộ OCR từ một ảnh; tên người mua và ngày có lưu ý nguồn dữ liệu bên dưới. Các trường null được tính chưa khớp, không coi là sai số 0.", "",
    "| Trường | Golden | Mô hình lần 1 | Mô hình kiểm tra | Kết quả sau xử lý | Khớp golden |",
    "|---|---|---|---|---|---|",
]
for row in comparison:
    report.append("| " + " | ".join(cell(value) for value in [row["field"], row["expected"], row["raw_first"], row["raw_verification"], row["final"], "Có" if row["final_match"] else "Chưa khớp"]) + " |")
report += ["", "## Các trường còn lại trong golden", "",
    "| Trường | Golden | Kết quả / phạm vi đánh giá |", "|---|---|---|",
    f"| Số mã cân | 10 | {len(weighings)} lượt trong kết quả; khớp số lượt, không phải chứng minh mọi ô của từng lượt đúng. |",
    "| Bì/lồng (kg) | 4 | Suy từ tổng bì/tổng lồng: 60/15 = 4; không phải trường trích xuất độc lập. |",
    "| Bình quân (kg/con) | 3,03 | Suy từ 348/115, làm tròn 2 chữ số = 3,03; không phải trường trích xuất độc lập. |",
    "| Loại xuất | Trống | Hàm frontend `buildOcrSalesLines` tạo một dòng MALE: 115 con, 348 kg, 88.000 đ/kg từ bằng chứng 10 lượt cân. |",
    "| Tuổi gà (ngày) | 91 | Không có trường riêng trong contract OCR hiện tại; không đưa vào điểm OCR. |",
    "| Công nhân bắt cân | Nguyễn Văn Tuấn | Contract OCR hiện tại không xuất tên người ký; không đưa vào điểm OCR. |",
    "| Chủ trại / Kế toán | Miền Bính | Contract OCR hiện tại không xuất tên người ký; không đưa vào điểm OCR. |",
    f"| Số tiền viết bằng chữ | {cell(expected['Số tiền viết bằng chữ'])} | Lần 1: {cell(raw[0].get('totalAmountInWords'))}. Không khớp. Trường này được xử lý nội bộ và không xuất trong JSON cuối. |",
    "", "## Mười lượt cân sau xử lý", "",
    "Golden workbook chỉ có số tổng, không có nhãn đáp án cho từng lượt. Bảng dưới là dữ liệu OCR; chỉ kiểm tra được số lượt, tổng và tính nhất quán, không chấm độ chính xác từng ô so với golden.", "",
    "| Mã cân | Số lồng | Cân cả bì (kg) | Bì (kg) | Cân thực tế (kg) | Số con | Trống | Mái |",
    "|---|---|---|---|---|---|---|---|",
]
for row in weighings:
    report.append("| " + " | ".join(cell(row.get(key)) for key in ["code", "cages", "grossWeight", "tareWeight", "netWeight", "quantity", "maleQuantity", "femaleQuantity"]) + " |")
report += ["| Tổng | 15 | 408 | 60 | 348 | 115 | 115 | 0 |", "",
    "Các tổng trên khớp golden; từng lượt khớp gross − tare = net và trống + mái = số con. 348 × 88.000 = 30.624.000 đ.", "",
    "## Những điểm cần đối chiếu", "",
    "1. **Ngày cân:** lần 1 đọc `2025-10-05`, lần kiểm tra đọc `2023-10-05`; hậu xử lý đặt `date=null` vì không thống nhất. Trên ảnh thấy `05/10/2026`; theo định dạng ngày/tháng/năm là 05-10-2026. Golden chứa `2026-05-10` (10-05-2026). Cần xác nhận ngày trong golden, không tự sửa workbook. Hai lần mô hình đều đọc khác năm 2026 dù hiểu ngày/tháng theo cách nào.",
    "2. **Tên khách:** cả hai lần đọc `Anh Hải`, đúng dòng Người mua nhìn thấy trên ảnh nhưng không khớp đầy đủ `Nguyễn Văn Hải` trong golden. Ảnh có tên đầy đủ ở phần chữ ký. Đây là khác biệt vị trí/độ đầy đủ của tên, không tự quy thành lỗi nhận dạng chữ tại ô Người mua.",
    "3. **SĐT:** lần 1 đọc `0989652431` thay vì `0987652431`; lần kiểm tra đọc đúng. Hậu xử lý không chọn một lần mà để null và yêu cầu người dùng đối chiếu.",
    "4. **Khu nuôi:** lần 1 đọc `Khu Gà Mào`, lần kiểm tra đọc `Khu vực nuôi: 16 chuồng Gà Mái`; đầu ra cuối để null, trong khi golden là `Khu Gà Mía`.",
    "5. **Chuồng:** cả hai lần đọc `Mái 1` thay vì `Mía 1`, nên lỗi này vẫn còn trong kết quả cuối và không có cờ đối chiếu riêng ở barnName.",
    "6. **Số trống tổng:** lần 1 trả 0, mâu thuẫn tổng 115 trống của các lượt; hậu xử lý xóa tổng này và giữ cờ đối chiếu. Lần kiểm tra trả 115 nhưng không được phục hồi vào tổng cuối. Không phải không đọc được giới tính ở cả 10 lượt: dữ liệu từng lượt cuối vẫn là 115 trống, 0 mái.",
    "7. **Lần kiểm tra không luôn tốt hơn:** trả tổng cân thực tế 409 kg và nhầm số lồng thành số con ở các lượt; dòng 3 net=48,5 và dòng 5 net=41,5 cũng khác lần đầu. Luồng cuối giữ 10 lượt từ lần đầu và giữ đúng tổng 348 kg nhờ đối soát. Không trộn raw lần 2 với các lượt cuối khi chấm kết quả.",
    "8. **Đầu vào form bán hàng:** chạy hàm frontend hiện tại với JSON cuối tạo được dòng trống 115 con/348 kg/88.000 đ/kg. Chưa thể coi là đơn sẵn sàng lưu vì ngày/khu/khách/chuồng vẫn cần kiểm tra, và chưa chọn đàn nguồn từ database.",
    "", "## Cảnh báo và trường cần kiểm tra từ hệ thống", "",
    "Trường cần kiểm tra: " + ", ".join(f"`{key}`" for key in result["reviewFields"]) + ".", "",
]
report += ["- " + warning for warning in result["warnings"]]
report += ["", "## Tệp lưu lại", "",
    "- `provider_calls.json`: phản hồi nguyên bản của cả hai lần gọi mô hình (không chứa API key).",
    "- `ocr_result.json`: JSON cuối mà dịch vụ OCR trả ra.",
    "- `frontend_sales_lines.json`: dòng hàng tạo từ JSON cuối bằng hàm frontend hiện tại; không ghi đơn.",
    "- `comparison.json`: đối chiếu từng trường và các kiểm tra tổng.",
    "- `golden.json`, `source_manifest.json`: snapshot dòng golden và hash nguồn.",
    "- `metadata.json`: model, thời gian và hash service; `metadata.connection_error.json` giữ lần kết nối sandbox thất bại trước khi người dùng cho phép gửi ảnh.", "",
]
(OUT / "bao_cao_BH00004.md").write_text("\n".join(report), encoding="utf-8")
print(json.dumps({"direct_matches": f"{matches}/{len(fields)}", "all_reconciliation_checks_pass": all(checks.values()), "report": str(OUT / "bao_cao_BH00004.md")}, ensure_ascii=False))
