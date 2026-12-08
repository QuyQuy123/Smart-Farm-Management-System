"""Live purchase OCR evaluation. Run with aiServiceFarmShift/venv Python.

Uses the production OcrService; never supplies golden labels to the model.
Each completed image is checkpointed. --resume reuses only matching inputs/config.
"""
from __future__ import annotations

import argparse
import asyncio
from collections import Counter
from datetime import datetime, timedelta, timezone
from decimal import Decimal, ROUND_HALF_UP
from difflib import SequenceMatcher
import hashlib
import json
import logging
import math
from pathlib import Path
import re
import sys
import time
import unicodedata

BANGKOK = timezone(timedelta(hours=7), "Asia/Bangkok")

HERE = Path(__file__).resolve().parent
DATASET = HERE.parent
REPO = HERE.parents[2]
sys.path.insert(0, str(REPO / "aiServiceFarmShift"))
ROW_FIELDS = {"name": "name", "unit": "unit", "quantity": "qty",
              "unit_price": "unitPrice", "discount": "discountAmount", "amount": "amount"}
HEAD_FIELDS = {"code": "referenceCode", "date": "invoiceDate", "store_name": "supplierName"}


def digest(data):
    return hashlib.sha256(data).hexdigest()


def norm(value):
    value = unicodedata.normalize("NFC", str(value or "")).casefold()
    value = re.sub(r"(?<=\d)(?=[a-z])", " ", value)
    return " ".join(re.sub(r"[^\w]+", " ", value).split())


def equal(field, expected, actual):
    if actual is None:
        return False
    if field in ("name", "unit", "store_name"):
        return norm(expected) == norm(actual)
    if field == "code":
        return re.sub(r"\s", "", str(expected)).casefold() == re.sub(r"\s", "", str(actual)).casefold()
    if field == "date":
        return str(expected) == str(actual)
    try:
        return Decimal(str(expected)) == Decimal(str(actual))
    except Exception:
        return False


def assignment(weights):
    """Maximum weight square assignment (Hungarian); no scientific dependency."""
    n = len(weights)
    if not n:
        return []
    u, v, p, way = [0.] * (n + 1), [0.] * (n + 1), [0] * (n + 1), [0] * (n + 1)
    for i in range(1, n + 1):
        p[0] = i
        j0, best, used = 0, [float("inf")] * (n + 1), [False] * (n + 1)
        while True:
            used[j0] = True
            i0, delta, j1 = p[j0], float("inf"), 0
            for j in range(1, n + 1):
                if not used[j]:
                    cur = -weights[i0 - 1][j - 1] - u[i0] - v[j]
                    if cur < best[j]:
                        best[j], way[j] = cur, j0
                    if best[j] < delta:
                        delta, j1 = best[j], j
            for j in range(n + 1):
                if used[j]:
                    u[p[j]] += delta
                    v[j] -= delta
                else:
                    best[j] -= delta
            j0 = j1
            if not p[j0]:
                break
        while j0:
            p[j0] = p[way[j0]]
            j0 = way[j0]
    return [(p[j] - 1, j - 1) for j in range(1, n + 1)]


def match_rows(gold, actual):
    n = max(len(gold), len(actual))
    weights = [[0.] * n for _ in range(n)]
    gold_names = Counter(norm(g['name']) for g in gold)
    actual_names = Counter(norm(a.get('name')) for a in actual)
    for i, g in enumerate(gold):
        for j, a in enumerate(actual):
            similarity = SequenceMatcher(None, norm(g["name"]), norm(a.get("name"))).ratio()
            if similarity >= .72:
                # Prioritize the number of valid pairs, then name similarity.
                # Never use price/quantity/discount to choose a match.
                repeated = gold_names[norm(g['name'])] > 1 or actual_names[norm(a.get('name'))] > 1
                # Repeated product labels have no unique identifier. Prefer
                # occurrence order so a small name typo cannot permute all lots.
                weights[i][j] = (100 + .1 * similarity - abs(i - j) / max(n, 1)
                                 if repeated else 100 + similarity)
    pairs = [(i, j) for i, j in assignment(weights)
             if i < len(gold) and j < len(actual) and weights[i][j] > 0]
    return pairs, sorted(set(range(len(gold))) - {i for i, _ in pairs}), sorted(set(range(len(actual))) - {j for _, j in pairs})


def number(value):
    try:
        return Decimal(str(value or 0))
    except Exception:
        return Decimal(0)


def rounded(value):
    return int(number(value).quantize(Decimal(1), rounding=ROUND_HALF_UP))


def menu_line_amount(item):
    return max(0, rounded(number(item.get('qty')) * rounded(item.get('unitPrice')))
               - rounded(item.get('discountAmount')))


def score(gold, record):
    out = record.get("output") or {}
    actual = out.get("items", []) if record.get("success") else []
    pairs, missing, extra = match_rows(gold["items"], actual)
    correct, errors, mapping = Counter(), [], []
    strict = discount_tp = discount_fp = discount_fn = discount_exact = 0
    def error(row, field, expected, found):
        errors.append({"row": row, "field": field, "expected": expected, "actual": found})
    for field, key in HEAD_FIELDS.items():
        correct[field] = int(equal(field, gold[field], out.get(key)))
        if not correct[field]:
            error("—", field, gold[field], out.get(key))
    for i, j in pairs:
        g, a = gold["items"][i], actual[j]
        matches = {f: equal(f, g[f], a.get(key)) for f, key in ROW_FIELDS.items()}
        correct['ocr_amount'] += int(matches['amount'])
        if not matches['amount']:
            error(i + 1, 'ocr_amount', g['amount'], a.get('amount'))
        matches['amount'] = equal('amount', g['amount'], menu_line_amount(a))
        correct.update({f: int(ok) for f, ok in matches.items()})
        strict += int(all(matches.values()))
        mapping.append({"gold_row": i + 1, "ocr_row": j + 1, "exact": all(matches.values())})
        for f, ok in matches.items():
            if not ok:
                error(i + 1, f, g[f], menu_line_amount(a) if f == 'amount' else a.get(ROW_FIELDS[f]))
        gd, ad = g["discount"] > 0, number(a.get("discountAmount")) > 0
        discount_tp += int(gd and ad)
        discount_fp += int(not gd and ad)
        discount_fn += int(gd and not ad)
        discount_exact += int(gd and matches["discount"])
    for i in missing:
        error(i + 1, "missing_row", gold["items"][i]["name"], None)
        discount_fn += int(gold["items"][i]["discount"] > 0)
    for j in extra:
        error("—", "extra_row", None, actual[j])
        discount_fp += int(number(actual[j].get("discountAmount")) > 0)
    # Explicitly separate the returned invoice total from the total the menu
    # recomputes using quantity, whole-VND unit price and per-line discount.
    computed_total = max(0, sum(number(a.get("qty")) * rounded(a.get("unitPrice"))
                                - rounded(a.get("discountAmount")) for a in actual)
                         - rounded(out.get("discountAmount"))
                         + rounded(out.get("vatAmount")) + rounded(out.get("otherCost")))
    computed_total = rounded(computed_total)
    for f, expected, found in (("total", gold["total"], out.get("totalAmount")),
                               ("total_quantity", gold["total_quantity"], sum(number(a.get("qty")) for a in actual))):
        correct[f] = int(bool(record.get("success")) and equal(f, expected, found))
        if not correct[f]:
            error("—", f, expected, str(found) if isinstance(found, Decimal) else found)
    menu_total_ok = bool(record.get("success")) and equal("total", gold["total"], computed_total)
    if not menu_total_ok:
        error("—", "menu_computed_total", gold["total"], computed_total)
    perfect = bool(record.get("success")) and strict == len(gold["items"]) and not extra and all(correct[f] for f in HEAD_FIELDS) and correct["total"] and menu_total_ok
    return {"id": record["id"], "category": gold["category"], "success": bool(record.get("success")),
            "gold_rows": len(gold["items"]), "ocr_rows": len(actual), "tp": len(pairs),
            "fp": len(extra), "fn": len(missing), "strict_rows": strict,
            "discount_rows": sum(g["discount"] > 0 for g in gold["items"]),
            "discount_tp": discount_tp, "discount_fp": discount_fp, "discount_fn": discount_fn,
            "discount_exact": discount_exact, "correct": dict(correct), "perfect": bool(perfect),
            "expected_total": gold["total"], "actual_total": out.get("totalAmount"),
            "menu_total": computed_total, "menu_total_ok": menu_total_ok,
            "absolute_error": abs(computed_total - gold["total"]) if record.get("success") else None,
            "seconds": record.get("seconds", 0), "error": record.get("error"),
            "warnings": out.get("warnings", []), "matches": mapping, "errors": errors}


def pct(n, d):
    return f"{100 * n / d:.2f}%" if d else "N/A"


def prf(tp, fp, fn):
    return [pct(tp, tp + fp), pct(tp, tp + fn), pct(2 * tp, 2 * tp + fp + fn)]


def cell(value):
    if isinstance(value, (dict, list)):
        value = json.dumps(value, ensure_ascii=False)
    return str(value if value is not None else "∅").replace("|", "\\|").replace("\n", " ")


def table(headers, rows):
    return ["| " + " | ".join(headers) + " |", "| " + " | ".join("---" for _ in headers) + " |"] + ["| " + " | ".join(cell(v) for v in row) + " |" for row in rows]


def report(golden, records, metadata, path):
    scored = [score(g, r) for g, r in zip(golden, records)]
    n, rows = len(scored), sum(s["gold_rows"] for s in scored)
    sums = Counter()
    fields = Counter()
    for s in scored:
        sums.update({k: int(s[k]) for k in ("success", "tp", "fp", "fn", "strict_rows", "perfect", "discount_rows", "discount_tp", "discount_fp", "discount_fn", "discount_exact", "menu_total_ok")})
        fields.update(s["correct"])
    p, r, f = prf(sums["tp"], sums["fp"], sums["fn"])
    all_times = sorted(s["seconds"] for s in scored)
    successful_times = sorted(s["seconds"] for s in scored if s["success"])
    errors = [s["absolute_error"] for s in scored if s["absolute_error"] is not None]
    calls = [c for rec in records for c in rec.get("calls", [])]
    tokens_in = sum(c.get("usage", {}).get("prompt_tokens", 0) for c in calls)
    tokens_out = sum(c.get("usage", {}).get("completion_tokens", 0) for c in calls)
    md = ["# Báo cáo đánh giá OCR hóa đơn nhập hàng", "", f"- Thời điểm: {metadata['started_at']} → {datetime.now(BANGKOK).isoformat(timespec='seconds')}",
          f"- Model cấu hình: `{metadata['model']}`; model provider trả về: {', '.join(sorted({c.get('model', '?') for c in calls})) or 'N/A'}.",
          f"- Dữ liệu: **{n} ảnh / {rows} dòng hàng**; golden: `../expected_ocr.json`.",
          f"- Chạy thật qua `OcrService.extract_invoice`: xử lý ảnh → OpenAI Vision → hậu xử lý OCR. Không mock, không gửi golden cho model, không sửa prompt/model/logic OCR để tăng điểm.",
          "- Phạm vi: kiểm thử lõi dịch vụ OCR mà menu Hóa đơn nhập hàng sử dụng. Không chạy thao tác trình duyệt, xác thực Spring, ghép danh mục trong DB hoặc lưu hóa đơn. Tổng menu được đối chiếu bằng công thức backend hiện tại, không phải kết quả gọi endpoint Spring.",
          "- Mỗi ảnh chạy một lượt; không tự retry lỗi. Các lần gọi thêm do xoay ảnh là hành vi sẵn có của OCR. Kết quả từng ảnh được lưu trong `results/`; phản hồi provider trước hậu xử lý được giữ để truy vết.",
          "", "## Quy tắc chấm", "",
          "- Ghép ảnh theo tiền tố số tên HTML trong golden: `01_*.html` ↔ `1.png`. Trước chạy kiểm tra đủ ảnh, mã duy nhất, công thức từng dòng và tổng golden.",
          "- Chuẩn hóa Unicode NFC, chữ hoa/thường, khoảng trắng, dấu câu và khoảng cách số–đơn vị (`100g` ↔ `100 g`). Giữ dấu tiếng Việt; không coi 100 g và 500 g là bằng nhau.",
          "- Ghép dòng một–một tối ưu toàn cục theo độ giống tên (SequenceMatcher ≥ 0,72), không dùng số lượng/giá/chiết khấu để ghép. Tên duy nhất ưu tiên độ giống tên; tên lặp ưu tiên thứ tự xuất hiện (điểm 100 + 0,1 × độ giống − khoảng cách vị trí / số dòng lớn nhất), tránh ghép chéo các lô chỉ vì sai một chữ/số trong tên. Dòng ghép được là TP nhận diện; một cặp có thể vẫn sai tên hoặc số liệu. File kết quả giữ toàn bộ ánh xạ.",
          "- Dòng đúng hoàn toàn: cả 6 trường tên, đơn vị, số lượng, đơn giá, chiết khấu, thành tiền đều đúng. `amount` là thành tiền tính như menu (SL × đơn giá nguyên VNĐ − CK); `ocr_amount` chấm riêng cột thành tiền dịch vụ OCR trả về. So sánh số chính xác, không dung sai tiền. Dòng thiếu làm sai toàn bộ trường tương ứng; dòng thừa bị phạt trong Precision và tỷ lệ hóa đơn đúng hoàn toàn.",
          "- TP/FP/FN dòng hàng = dòng ghép đúng / dòng OCR thừa / dòng golden thiếu. Precision = TP/(TP+FP); Recall = TP/(TP+FN); F1 = 2TP/(2TP+FP+FN). Mẫu số bằng 0 ghi N/A.",
          "- Chiết khấu: TP = dòng có chiết khấu được phát hiện, FP = tự thêm chiết khấu, FN = bỏ sót chiết khấu. Phát hiện được chưa có nghĩa số tiền đúng; chấm riêng giá trị trên các dòng golden có chiết khấu.",
          "- Hóa đơn đúng hoàn toàn: đủ/không thừa dòng, tất cả trường dòng và 3 trường đầu hóa đơn đúng, tổng trả về và tổng tính theo menu đều đúng. Tổng số lượng là chỉ số kiểm tra bổ sung.",
          "- Ảnh lỗi vẫn giữ trong mẫu số 50 và tất cả dòng golden của ảnh tính FN. Sai lệch tiền chỉ tính trên ảnh xử lý thành công; không coi lỗi mạng là 0 đồng đã nhận diện.",
          "- `customer/address/phone` không chấm vì chưa thuộc đầu ra OCR. Thuế/phí/chiết khấu toàn hóa đơn chưa được gán nhãn riêng trong golden nên không công bố độ chính xác riêng cho các trường này.",
          "", "## Tổng hợp", ""]
    metrics = [("Xử lý thành công", f"{sums['success']}/{n}", pct(sums['success'], n)),
               ("TP / FP / FN dòng hàng", f"{sums['tp']} / {sums['fp']} / {sums['fn']}", "—"),
               ("Precision dòng hàng", f"{sums['tp']}/{sums['tp']+sums['fp']}", p),
               ("Recall dòng hàng", f"{sums['tp']}/{rows}", r), ("F1 dòng hàng", "—", f),
               ("Dòng đúng hoàn toàn", f"{sums['strict_rows']}/{rows}", pct(sums['strict_rows'], rows)),
               ("Chiết khấu đúng giá trị (dòng có CK)", f"{sums['discount_exact']}/{sums['discount_rows']}", pct(sums['discount_exact'], sums['discount_rows'])),
               ("Tổng tiền OCR trả về đúng", f"{fields['total']}/{n}", pct(fields['total'], n)),
               ("Tổng tiền tính theo menu đúng", f"{sums['menu_total_ok']}/{n}", pct(sums['menu_total_ok'], n)),
               ("Hóa đơn đúng hoàn toàn", f"{sums['perfect']}/{n}", pct(sums['perfect'], n)),
               ("Hóa đơn cần kiểm tra/sửa hoặc chạy lại", f"{n-sums['perfect']}/{n}", pct(n-sums['perfect'], n))]
    md += table(["Chỉ số", "Số lượng", "Kết quả"], metrics)
    md += ["", "### Nhận xét chính", "",
           f"- F1 nhận diện dòng là {f}, nhưng chỉ {pct(sums['strict_rows'], rows)} dòng đúng toàn bộ thông tin. F1 này không đại diện cho độ chính xác từng ô.",
           f"- Tên hàng đúng {fields['name']}/{rows}; các trường mã hóa đơn/ngày/nhà cung cấp đúng lần lượt {fields['code']}/{n}, {fields['date']}/{n}, {fields['store_name']}/{n}.",
           f"- Có {n-sums['menu_total_ok']}/{n} hóa đơn sai tổng tiền theo công thức menu; {n-sums['perfect']}/{n} hóa đơn chưa đạt tiêu chí đúng hoàn toàn.",
           "- Các hóa đơn cám có tên hàng lặp nhiều lần, không có STT trong đầu ra OCR. Khi đồng thời sai tên và thiếu dòng, việc định danh từng dòng có thể không duy nhất (đặc biệt ảnh 48). Điểm từng trường khi đó phụ thuộc quy tắc ghép theo tên/thứ tự đã công bố; số dòng thiếu/thừa và tổng tiền không phụ thuộc việc ghép này."]
    md += ["", "### Độ chính xác từng trường", ""]
    md += table(["Trường", "Đúng / Tổng", "Tỷ lệ"], [(f, f"{fields[f]}/{n if f in HEAD_FIELDS or f in ('total', 'total_quantity') else rows}", pct(fields[f], n if f in HEAD_FIELDS or f in ('total', 'total_quantity') else rows)) for f in (*HEAD_FIELDS, *ROW_FIELDS, "ocr_amount", "total", "total_quantity")])
    md += ["", "### Phát hiện chiết khấu", ""]
    md += table(["TP", "FP", "FN", "Precision", "Recall", "F1"], [(sums["discount_tp"], sums["discount_fp"], sums["discount_fn"], *prf(sums["discount_tp"], sums["discount_fp"], sums["discount_fn"]))])
    md += ["", "### Theo nhóm", ""]
    groups = [(c, [s for s in scored if s["category"] == c]) for c in sorted({s["category"] for s in scored})]
    groups += [("Có chiết khấu", [s for s in scored if s["discount_rows"]]), ("Không chiết khấu", [s for s in scored if not s["discount_rows"]])]
    md += table(["Nhóm", "Ảnh", "Dòng đúng toàn bộ", "F1 dòng", "Tổng menu đúng", "Hóa đơn đúng toàn bộ"], [(name, len(g), pct(sum(s['strict_rows'] for s in g), sum(s['gold_rows'] for s in g)), prf(sum(s['tp'] for s in g), sum(s['fp'] for s in g), sum(s['fn'] for s in g))[2], pct(sum(s['menu_total_ok'] for s in g), len(g)), pct(sum(s['perfect'] for s in g), len(g))) for name, g in groups])
    md += ["", "### Thời gian, token và sai lệch tiền", "",
           f"- Tổng thời gian chạy: {metadata.get('elapsed_seconds', 0):.2f} giây; song song tối đa {metadata['concurrency']} ảnh.",
           f"- Thời gian từng ảnh gồm tiền xử lý và API, không tính chờ slot: trung vị {all_times[len(all_times)//2]:.2f}s; P95 {all_times[max(0, math.ceil(.95*len(all_times))-1)]:.2f}s; lớn nhất {max(all_times):.2f}s.",
           f"- Ảnh thành công: {len(successful_times)}; lỗi/timeout: {n-len(successful_times)}. Số lần gọi provider được ghi nhận: {len(calls)}.",
           f"- Token input/output: {tokens_in:,} / {tokens_out:,}. Không quy đổi tiền vì chưa cố định bảng giá model tại thời điểm chạy.",
           f"- Sai lệch tuyệt đối tổng menu trên {len(errors)} ảnh thành công: trung bình {sum(errors)/len(errors) if errors else 0:,.2f} VNĐ; lớn nhất {max(errors) if errors else 0:,} VNĐ.",
           "", "## Ma trận từng ảnh", ""]
    md += table(["Ảnh", "Nhóm", "Trạng thái", "Dòng chuẩn/OCR", "TP/FP/FN", "Dòng đúng toàn bộ", "CK đúng/có CK", "Tổng chuẩn", "Tổng OCR", "Tổng menu", "Lệch menu", "Giây", "Đúng toàn bộ"], [(f"{s['id']}.png", s['category'], "OK" if s['success'] else "LỖI", f"{s['gold_rows']}/{s['ocr_rows']}", f"{s['tp']}/{s['fp']}/{s['fn']}", f"{s['strict_rows']}/{s['gold_rows']}", f"{s['discount_exact']}/{s['discount_rows']}", s['expected_total'], s['actual_total'], s['menu_total'] if s['success'] else None, s['absolute_error'], f"{s['seconds']:.2f}", "Có" if s['perfect'] else "Không") for s in scored])
    md += ["", "## Chi tiết sai khác", ""]
    for s in scored:
        if not s['errors'] and not s['warnings'] and not s['error']:
            continue
        md += [f"### {s['id']}.png", ""]
        if s['error']:
            md += [f"- Lỗi xử lý: {cell(s['error'])}", ""]
        if s['warnings']:
            md += [f"- Cảnh báo OCR: {cell(s['warnings'])}", ""]
        if s['errors']:
            md += table(["Dòng chuẩn", "Trường", "Golden", "OCR"], [(e['row'], e['field'], e['expected'], e['actual']) for e in s['errors']]) + [""]
    md += ["## Giới hạn diễn giải", "", "- Đây là một lượt đo trên 50 hóa đơn giả lập, 45 hóa đơn thuốc và 5 hóa đơn cám. Không suy rộng thành độ chính xác cho ảnh chụp mờ, nghiêng, viết tay hay mẫu hóa đơn khác.", "- Bộ ảnh đều là hóa đơn hợp lệ; chưa đo được tỷ lệ chấp nhận nhầm ảnh không phải hóa đơn.", "- Điểm confidence do model tự báo không được dùng làm độ chính xác hoặc tiêu chí loại ảnh khó.", "- Tổng OCR sau hậu xử lý và tổng tính theo menu có thể đúng nhờ phép tính dù model đọc cột tổng sai. Xem phản hồi provider gốc trong `results/*.json` khi phân tích nguyên nhân.", "- Không dùng kết quả bộ này để chỉnh model/prompt rồi tiếp tục gọi nó là tập kiểm thử độc lập; nếu tối ưu trên bộ này cần một tập giữ lại khác.", ""]
    path.write_text("\n".join(md), encoding="utf-8")
    (path.parent / "metrics.json").write_text(json.dumps({"metadata": metadata, "sums": dict(sums), "fields": dict(fields), "invoices": scored}, ensure_ascii=False, indent=2), encoding="utf-8")


async def run(args):
    # Load the same .env regardless of the caller's current directory.
    from app.core.config import Settings, settings
    from app.core.http_client import init_http_client, close_http_client
    from app.services.ocr_service import OcrService, INVOICE_VISION_PROMPT
    configured = Settings(_env_file=REPO / "aiServiceFarmShift" / ".env")
    for field in ("OPENAI_API_KEY", "OPENAI_MODEL", "OPENAI_API_URL", "OCR_ENGINE"):
        setattr(settings, field, getattr(configured, field))
    if not settings.OPENAI_API_KEY.strip():
        raise RuntimeError("OPENAI_API_KEY chưa được cấu hình; không chạy kết quả giả lập.")
    golden_bytes = (DATASET / "expected_ocr.json").read_bytes()
    golden = json.loads(golden_bytes)["invoices"]
    images = next(DATASET.glob("image*"))
    ids = [int(g['filename'].split('_')[0]) for g in golden]
    assert len(ids) == len(set(ids)) == 50, "Golden phải có 50 mã ảnh duy nhất"
    for ident, g in zip(ids, golden):
        assert (images / f"{ident}.png").is_file(), f"Thiếu ảnh {ident}"
        assert all(number(r['quantity']) * number(r['unit_price']) - number(r['discount']) == number(r['amount']) for r in g['items']), f"Golden sai phép tính dòng: {ident}"
        assert sum(r['amount'] for r in g['items']) == g['total'], f"Golden sai tổng: {ident}"
        assert sum(r['quantity'] for r in g['items']) == g['total_quantity'], f"Golden sai tổng SL: {ident}"
    metadata = {"started_at": datetime.now(BANGKOK).isoformat(timespec='seconds'), "model": settings.OPENAI_MODEL,
                "golden_sha256": digest(golden_bytes), "prompt_sha256": digest(INVOICE_VISION_PROMPT.encode()),
                "service_sha256": digest((REPO / 'aiServiceFarmShift/app/services/ocr_service.py').read_bytes()),
                "concurrency": args.concurrency}
    results = HERE / "results"
    results.mkdir(exist_ok=True)
    sem, records = asyncio.Semaphore(args.concurrency), [None] * len(golden)
    class ObservedOcr(OcrService):
        def __init__(self):
            super().__init__()
            self.calls = []
        async def _post_openai(self, payload):
            response = await super()._post_openai(payload)
            entry = {"status": response.status_code}
            if response.is_success:
                body = response.json()
                entry.update({"model": body.get('model'), "usage": body.get('usage', {}),
                              "choices": body.get('choices', [])})
            self.calls.append(entry)
            return response
    async def one(index, ident):
        image_path, dest = images / f"{ident}.png", results / f"{ident:02d}.json"
        fingerprint = {k: metadata[k] for k in ('model', 'golden_sha256', 'prompt_sha256', 'service_sha256')}
        fingerprint['image_sha256'] = digest(image_path.read_bytes())
        if args.resume and dest.exists():
            cached = json.loads(dest.read_text(encoding='utf-8'))
            if cached.get('fingerprint') == fingerprint:
                records[index] = cached
                print(f"[{ident:02d}/50] cached", flush=True)
                return
        async with sem:
            service, started = ObservedOcr(), time.perf_counter()
            rec = {"id": ident, "fingerprint": fingerprint, "success": False}
            try:
                out = await asyncio.wait_for(service.extract_invoice(image_path.read_bytes(), image_path.name, "image/png"), timeout=190)
                rec.update({"output": out.model_dump(), "success": out.isInvoice})
                if not out.isInvoice:
                    rec['error'] = 'OCR từ chối ảnh: không nhận diện là hóa đơn nhập hàng'
            except Exception as exc:
                rec['error'] = f"{type(exc).__name__}: {getattr(exc, 'detail', str(exc))}"
            rec.update({"seconds": round(time.perf_counter()-started, 3), "calls": service.calls})
            dest.write_text(json.dumps(rec, ensure_ascii=False, indent=2), encoding='utf-8')
            records[index] = rec
            s = score(golden[index], rec)
            print(f"[{ident:02d}/50] {'OK' if rec['success'] else 'ERROR'} {rec['seconds']:.1f}s rows={s['ocr_rows']}/{s['gold_rows']} exact={s['strict_rows']} total={'OK' if s['menu_total_ok'] else 'WRONG'}", flush=True)
    init_http_client()
    started = time.perf_counter()
    try:
        await asyncio.gather(*(one(i, ident) for i, ident in enumerate(ids)))
    finally:
        await close_http_client()
    metadata['elapsed_seconds'] = round(time.perf_counter()-started, 3)
    report(golden, records, metadata, HERE / "bao_cao_danh_gia_ocr.md")
    print("REPORT: " + str(HERE / "bao_cao_danh_gia_ocr.md"), flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--resume', action='store_true')
    parser.add_argument('--concurrency', type=int, choices=range(1, 5), default=2)
    args = parser.parse_args()
    logging.basicConfig(level=logging.WARNING)
    asyncio.run(run(args))
