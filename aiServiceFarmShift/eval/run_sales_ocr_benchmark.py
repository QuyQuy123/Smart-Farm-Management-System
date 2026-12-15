"""Explicit real-provider sales OCR evaluation. Never saves invoices or edits golden files."""
from __future__ import annotations

import argparse
import asyncio
from collections import Counter
from contextvars import ContextVar
from datetime import datetime, timedelta, timezone
from decimal import Decimal, InvalidOperation
import hashlib
import json
from pathlib import Path
import re
import sys
import time

REPO = Path(__file__).resolve().parents[2]
BANGKOK = timezone(timedelta(hours=7))
FIELDS = {
    "phone": ("SĐT khách", None),
    "quantity": ("Tổng số con", Decimal(0)),
    "maleQuantity": ("Trống (con)", Decimal(0)),
    "femaleQuantity": ("Mái (con)", Decimal(0)),
    "totalCages": ("Tổng lồng", Decimal(0)),
    "totalGrossWeight": ("Tổng cân cả bì (kg)", Decimal("0.001")),
    "totalTareWeight": ("Tổng bì (kg)", Decimal("0.001")),
    "totalWeight": ("Cân thực tế (kg)", Decimal("0.001")),
    "unitPrice": ("Đơn giá (đ/kg)", Decimal("0.01")),
    "totalAmount": ("Tổng thành tiền (VNĐ)", Decimal("0.01")),
}
CORE = ("phone", "quantity", "totalWeight", "unitPrice", "totalAmount")


def load(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


def save(path, data):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def sha(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def phone_key(value):
    digits = re.sub(r"\D", "", str(value))
    return "0" + digits[2:] if len(digits) == 11 and digits.startswith("84") else digits


def equal(key, actual, expected):
    if actual is None or actual == "" or isinstance(actual, bool):
        return False
    if key == "phone":
        return phone_key(actual) == phone_key(expected)
    try:
        number, target = Decimal(str(actual)), Decimal(str(expected))
        return number.is_finite() and target.is_finite() and abs(number - target) <= FIELDS[key][1]
    except (InvalidOperation, TypeError, ValueError):
        return False


def compare_record(expected, record):
    result = record.get("result") if record.get("success") else None
    result = result or {}
    fields = {
        key: {"label": label, "expected": expected[label], "actual": result.get(key),
              "match": equal(key, result.get(key), expected[label]),
              "review": key in result.get("reviewFields", [])}
        for key, (label, _) in FIELDS.items()
    }
    rows = result.get("weighings", [])
    row_count_match = bool(record.get("success")) and len(rows) == expected["Số mã cân"]
    sums = {}
    for key in ("quantity", "maleQuantity", "femaleQuantity", "cages", "grossWeight", "tareWeight", "netWeight"):
        try:
            sums[key] = str(sum(Decimal(str(row[key])) for row in rows)) if rows and all(row.get(key) is not None for row in rows) else None
        except (InvalidOperation, ValueError, KeyError):
            sums[key] = None
    return {"fields": fields, "matched_fields": sum(field["match"] for field in fields.values()),
            "all_numeric_phone_match": all(field["match"] for field in fields.values()),
            "core_match": all(fields[key]["match"] for key in CORE),
            "weighing_count": len(rows) if record.get("success") else None,
            "expected_weighing_count": expected["Số mã cân"], "weighing_count_match": row_count_match,
            "row_sums": sums, "numeric_review_fields": [key for key in FIELDS if key in result.get("reviewFields", [])]}


def verify_sources(out):
    manifest = load(out / "source_manifest.json")
    assert sha(manifest["workbook"]) == manifest["golden_sha256"], "Golden changed"
    for name, digest in manifest["images"].items():
        assert sha(REPO / "docs/Phieu-can-test-ocr" / name) == digest, f"Image changed: {name}"
    for name, digest in manifest["previous_results"].items():
        assert sha(Path(manifest["baseline_root"]) / name) == digest, f"Previous result changed: {name}"


async def run(out, concurrency):
    sys.path.insert(0, str(REPO / "aiServiceFarmShift"))
    from app.core.config import settings
    from app.services import weight_slip_ocr as service
    from urllib.parse import urlsplit
    url = urlsplit(settings.OPENAI_API_URL)
    assert url.scheme == "https" and url.hostname == "api.openai.com"
    assert settings.OPENAI_MODEL == "gpt-6.2-sol", "Configuration changed; start a separately named run"
    verify_sources(out)
    golden = load(out / "golden.json")["invoices"]
    assert len(golden) == 30
    metadata = {"started_at": datetime.now(BANGKOK).isoformat(), "model": settings.OPENAI_MODEL,
                "provider": url.scheme + "://" + url.netloc + url.path, "concurrency": concurrency,
                "ignored_scoring_fields": ["date", "customer"], "expected_documents": len(golden),
                "service_sha256": sha(service.__file__), "prompt_sha256": hashlib.sha256(service.PROMPT.encode()).hexdigest(),
                "execution": "Production extract_weight_slip with unchanged request, image processing and reconciliation; no Java/HTTP/UI/DB mutation"}
    save(out / "metadata.json", metadata)
    (out / "weight_slip_ocr_snapshot.py.txt").write_text(Path(service.__file__).read_text(encoding="utf-8"), encoding="utf-8")
    context = ContextVar("sales_ocr_benchmark_call")
    original = service._post_openai

    async def captured(payload):
        ctx = context.get()
        call = {"attempt": ctx["attempt"], "request_options": {key: value for key, value in payload.items() if key != "messages"},
                "started_at": datetime.now(BANGKOK).isoformat()}
        ctx["calls"].append(call)
        started = time.perf_counter()
        try:
            response = await original(payload)
            call["http_status"] = response.status_code
            try:
                call["response"] = response.json()
            except ValueError:
                call["response"] = {"non_json_response": response.text[:2000]}
            return response
        except BaseException as error:
            call["transport_error"] = type(error).__name__
            raise
        finally:
            call["elapsed_seconds"] = round(time.perf_counter() - started, 3)
            save(out / "provider_calls" / (ctx["id"] + ".json"), ctx["calls"])

    service._post_openai = captured
    started = time.perf_counter()
    completed = 0
    semaphore = asyncio.Semaphore(concurrency)

    async def one(entry):
        nonlocal completed
        async with semaphore:
            ident = entry["id"]
            target = out / "results" / (ident + ".json")
            if target.exists():
                completed += 1
                print(f"RESUME {completed}/30 {ident}", flush=True)
                return
            ctx = {"id": ident, "attempt": 0, "calls": []}
            token = context.set(ctx)
            record = {"id": ident, "attempts": [], "success": False}
            begin = time.perf_counter()
            try:
                for attempt in (1, 2):
                    ctx["attempt"] = attempt
                    attempt_start = time.perf_counter()
                    try:
                        result = await service.extract_weight_slip((REPO / "docs/Phieu-can-test-ocr" / (ident + ".jpg")).read_bytes(), "image/jpeg")
                        record.update(success=True, result=result)
                        record["attempts"].append({"attempt": attempt, "success": True, "elapsed_seconds": round(time.perf_counter() - attempt_start, 3)})
                        break
                    except Exception as error:
                        status = getattr(error, "status_code", None)
                        detail = getattr(error, "detail", type(error).__name__)
                        record["attempts"].append({"attempt": attempt, "success": False, "status": status, "detail": detail,
                                                   "elapsed_seconds": round(time.perf_counter() - attempt_start, 3)})
                        if attempt == 2 or status not in (429, 500, 502, 503, 504):
                            break
                        # Retry transport/provider failures only, never successful-but-inaccurate reads.
                        await asyncio.sleep(31 if status == 503 else 5)
            finally:
                context.reset(token)
            record["elapsed_seconds"] = round(time.perf_counter() - begin, 3)
            record["comparison"] = compare_record(entry["values"], record)
            save(target, record)
            completed += 1
            print(f"DONE {completed}/30 {ident} success={record['success']} fields={record['comparison']['matched_fields']}/10 elapsed={record['elapsed_seconds']}s", flush=True)
    try:
        await asyncio.gather(*(one(entry) for entry in golden))
    finally:
        service._post_openai = original
        metadata.update(elapsed_seconds=round(time.perf_counter() - started, 3), completed_documents=completed,
                        finished_at=datetime.now(BANGKOK).isoformat())
        save(out / "metadata.json", metadata)
    verify_sources(out)
    report(out)


def text(value):
    return "null" if value is None else str(value).replace("|", "\\|").replace("\n", " ")


def report(out):
    golden = load(out / "golden.json")["invoices"]
    records = []
    for entry in golden:
        target = out / "results" / (entry["id"] + ".json")
        rec = load(target) if target.exists() else {"id": entry["id"], "success": False, "attempts": []}
        rec["comparison"] = compare_record(entry["values"], rec)
        records.append(rec)
    totals = Counter()
    raw_totals = Counter()
    for rec in records:
        for key, field in rec["comparison"]["fields"].items():
            totals[key] += int(field["match"])
        call_path = out / "provider_calls" / (rec["id"] + ".json")
        calls = load(call_path) if call_path.exists() else []
        good = [call for call in calls if call.get("http_status") == 200 and call.get("response", {}).get("choices")]
        primary = next((call for call in good if call["attempt"] == rec.get("attempts", [{}])[-1].get("attempt")), None) if rec.get("attempts") else None
        if primary:
            try:
                raw = json.loads(primary["response"]["choices"][0]["message"]["content"].strip().removeprefix("```json").removeprefix("```").removesuffix("```").strip())
                for key, field in rec["comparison"]["fields"].items():
                    raw_totals[key] += int(equal(key, raw.get(key), field["expected"]))
            except (ValueError, TypeError, KeyError):
                pass
    n = len(records)
    metrics = {"documents": n, "success": sum(rec["success"] for rec in records),
               "all_10_fields_correct": sum(rec["comparison"]["all_numeric_phone_match"] for rec in records),
               "core_5_fields_correct": sum(rec["comparison"]["core_match"] for rec in records),
               "matched_fields": sum(totals.values()), "evaluated_fields": n * len(FIELDS),
               "field_matches": dict(totals), "raw_primary_field_matches": dict(raw_totals),
               "weighing_count_correct": sum(rec["comparison"]["weighing_count_match"] for rec in records),
               "ignored_fields": ["date", "customer"], "invoices": records}
    save(out / "metrics.json", metrics)
    md = ["# Đánh giá OCR 30 phiếu cân bán hàng — ưu tiên số liệu", "",
          "## Phạm vi và quy tắc", "",
          "- 30 ảnh BH00004–BH00033; golden từ sheet `Tong_Hop_30_Phieu`, A5:W34 của `bang_doi_soat_30_phieu_ban-v2.xlsx`.",
          "- Bỏ qua ngày và tên khách hàng trong mọi điểm số/điều kiện đạt. Không sửa golden, prompt, model hay logic đối soát để nâng điểm.",
          "- Chạy hàm production của AI service giống luồng trích xuất phía sau menu bán hàng; không đăng nhập UI, không gọi lưu đơn, không trừ tồn hoặc ghi DB.",
          "- 10 trường chính: SĐT và 9 trường số ở bảng dưới. Số con/trống/mái/lồng phải đúng tuyệt đối; kg cho sai lệch tối đa 0,001; tiền và đơn giá tối đa 0,01 đồng. Null/thiếu không được coi là 0. SĐT bỏ dấu cách/dấu phân cách, quy +84 về 0, phải khớp đầy đủ chữ số.",
          "- 5 trường trọng tâm: SĐT, tổng số con, kg thực tế, đơn giá, tổng tiền. Mã phiếu dùng định danh ảnh để nối golden, không chấm khoảng trắng trong mã.",
          "- Lỗi provider/timeout được thử lại tối đa một lần; giữ mọi phản hồi và lỗi. Không thử lại bản đọc thành công chỉ vì chưa khớp golden. Tỷ lệ tính trên đủ 30 ảnh, không loại ảnh lỗi API khỏi mẫu số.",
          "- Golden chỉ có số tổng: không thể chấm chính xác từng ô lượt cân; chỉ đối chiếu số lượt và các tổng. Bì/lồng và kg/con suy ra không được cộng thành trường OCR độc lập. Tuổi gà/người ký không nằm trong contract hiện tại.", "",
          "## Tổng kết", "",
          f"- OCR trả kết quả thành công: **{metrics['success']}/{n}**.",
          f"- Đúng cả 5 trường trọng tâm: **{metrics['core_5_fields_correct']}/{n}**.",
          f"- Đúng cả 10 trường chính: **{metrics['all_10_fields_correct']}/{n}**.",
          f"- Tổng trường chính khớp sau đối soát: **{metrics['matched_fields']}/{metrics['evaluated_fields']} ({metrics['matched_fields']/metrics['evaluated_fields']*100:.2f}%)**.",
          f"- Đúng số lượt cân: **{metrics['weighing_count_correct']}/{n}** (chỉ kiểm tra bổ sung, không cộng vào 10 trường chính).", "",
          "## Ma trận theo trường", "", "| Trường | Lần đọc chính của model | Kết quả cuối sau đối soát | Tổng phiếu |", "|---|---:|---:|---:|"]
    for key, (label, _) in FIELDS.items():
        md.append(f"| {label} | {raw_totals[key]} | {totals[key]} | {n} |")
    md += ["", "## Kết quả từng phiếu", "", "| Phiếu | OCR | Khớp /10 | Đạt 5 trường trọng tâm | Số lượt | Sai/thiếu số liệu |", "|---|---|---:|---|---|---|"]
    for rec in records:
        comp = rec["comparison"]
        bad = [field["label"] for field in comp["fields"].values() if not field["match"]]
        md.append(f"| {rec['id']} | {'Có' if rec['success'] else 'Lỗi'} | {comp['matched_fields']} | {'Có' if comp['core_match'] else 'Chưa'} | {text(comp['weighing_count'])}/{comp['expected_weighing_count']} | {', '.join(bad) or 'Không'} |")
    md += ["", "## Sai khác cụ thể", ""]
    for rec in records:
        bad = [(key, field) for key, field in rec["comparison"]["fields"].items() if not field["match"]]
        if not bad and rec["comparison"]["weighing_count_match"]:
            continue
        md += [f"### {rec['id']}", ""]
        if not rec["success"]:
            md.append("- Lỗi chạy: " + text(rec.get("attempts", [])[-1].get("detail")) if rec.get("attempts") else "- Chưa có kết quả chạy.")
        md += [f"- {field['label']}: golden **{text(field['expected'])}**, kết quả **{text(field['actual'])}**." for _, field in bad]
        if not rec["comparison"]["weighing_count_match"]:
            md.append(f"- Số lượt: golden {rec['comparison']['expected_weighing_count']}, kết quả {text(rec['comparison']['weighing_count'])}.")
        reviews = rec["comparison"]["numeric_review_fields"]
        if reviews:
            md.append("- Cờ cần kiểm tra số liệu: " + ", ".join(reviews) + ".")
        md.append("")
    md += ["## Giới hạn và bằng chứng", "",
           "- Điểm đánh giá số liệu tách khỏi cảnh báo tên/ngày. Trường khớp nhưng bị đánh dấu review vẫn giữ cờ, không coi là đã xác nhận nghiệp vụ.",
           "- `provider_calls/`: phản hồi model từng lần gọi, các lựa chọn request không chứa API key. `results/`: kết quả cuối, thời gian, từng lần thử và so sánh từng trường.",
           "- `golden.json`, `source_manifest.json`, `metadata.json`: nguồn, hash, model và cấu hình đánh giá. Báo cáo cũ không bị ghi đè.",
           "- Đây là kiểm thử chất lượng trích xuất trên bộ 30 ảnh, không chứng minh luồng lưu đơn/FIFO hoặc độ đúng trên dữ liệu ngoài bộ này.", ""]
    (out / "bao_cao_danh_gia_ocr_ban_hang.md").write_text("\n".join(md), encoding="utf-8")
    print(json.dumps({key: value for key, value in metrics.items() if key != "invoices"}, ensure_ascii=False), flush=True)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--concurrency", type=int, choices=(1, 2), default=2)
    parser.add_argument("--report-only", action="store_true")
    args = parser.parse_args()
    if args.report_only:
        verify_sources(args.output)
        report(args.output)
    else:
        asyncio.run(run(args.output.resolve(), args.concurrency))
