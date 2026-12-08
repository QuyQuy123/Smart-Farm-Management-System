"""Run the existing purchase OCR evaluator in a NEW, isolated result directory.

Never overwrites the frozen 4o-mini benchmark or any previous run. Actual API
calls use production OcrService and the model configured in aiServiceFarmShift/.env.
"""
from __future__ import annotations

import argparse
import asyncio
from datetime import datetime, timedelta, timezone
import hashlib
import importlib.util
import json
import logging
from pathlib import Path
import re
import sys
from unittest.mock import patch

REPO = Path(__file__).resolve().parents[2]
TEST_ROOT = REPO / 'docs' / 'hoa don mua hang' / 'test'
sys.path.insert(0, str(REPO / 'aiServiceFarmShift'))
sys.dont_write_bytecode = True
BANGKOK = timezone(timedelta(hours=7), 'Asia/Bangkok')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def freeze_manifest():
    return {str(p.relative_to(TEST_ROOT)): sha(p) for p in sorted(TEST_ROOT.rglob('*'))
            if p.is_file() and '__pycache__' not in p.parts}


def load_evaluator():
    spec = importlib.util.spec_from_file_location('frozen_purchase_evaluator', TEST_ROOT / 'evaluate_ocr.py')
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def raw_total_hits(evaluator, golden, run_dir):
    hits = 0
    for g in golden:
        ident = int(g['filename'].split('_')[0])
        record_path = run_dir / 'results' / f'{ident:02d}.json'
        if not record_path.exists():
            continue
        rec = json.loads(record_path.read_text(encoding='utf-8'))
        calls = [c for c in rec.get('calls', []) if c.get('choices')]
        if not calls:
            continue
        try:
            raw = calls[-1]['choices'][0]['message']['content'].strip()
            if raw.startswith('```'):
                raw = raw.removeprefix('```json').removeprefix('```').removesuffix('```').strip()
            raw = json.loads(raw)
            hits += int(evaluator.equal('total', g['total'], raw.get('totalAmount')))
        except (ValueError, KeyError, TypeError, AttributeError, IndexError):
            pass
    return hits


def comparison(evaluator, old, new, old_dir, new_dir, golden):
    def entries(data, directory):
        s, fields = data['sums'], data['fields']
        n, rows = len(data['invoices']), sum(i['gold_rows'] for i in data['invoices'])
        p, r, f = evaluator.prf(s['tp'], s['fp'], s['fn'])
        return [f"{s['success']}/{n}", f"{s['tp']}/{s['fp']}/{s['fn']}", p, r, f,
                f"{s['strict_rows']}/{rows} ({evaluator.pct(s['strict_rows'], rows)})",
                f"{s['discount_exact']}/{s['discount_rows']} ({evaluator.pct(s['discount_exact'], s['discount_rows'])})",
                f"{raw_total_hits(evaluator, golden, directory)}/{n}",
                f"{fields['total']}/{n}", f"{s['menu_total_ok']}/{n}", f"{s['perfect']}/{n}",
                f"{data['metadata']['elapsed_seconds']:.2f}s"]
    labels = ['Xử lý thành công', 'TP/FP/FN dòng hàng', 'Precision dòng hàng', 'Recall dòng hàng',
              'F1 dòng hàng', 'Dòng đúng toàn bộ', 'Chiết khấu đúng giá trị (dòng có CK)',
              'Tổng model trả về trước hậu xử lý đúng', 'Tổng sau dịch vụ OCR đúng',
              'Tổng tính theo menu đúng', 'Hóa đơn đúng hoàn toàn', 'Thời gian chạy toàn bộ']
    left, right = entries(old, old_dir), entries(new, new_dir)
    return evaluator.table(['Chỉ số', old['metadata']['model'] + ' (báo cáo gốc)',
                            new['metadata']['model'] + ' (lượt mới)'], zip(labels, left, right))


async def run(args):
    from app.core.config import Settings
    from app.services.ocr_service import OcrService

    configured = Settings(_env_file=REPO / 'aiServiceFarmShift' / '.env')
    if not configured.OPENAI_API_KEY.strip():
        raise RuntimeError('Chưa cấu hình API key; không tạo báo cáo giả lập.')
    before = freeze_manifest()
    baseline = json.loads((TEST_ROOT / 'metrics.json').read_text(encoding='utf-8'))
    evaluator = load_evaluator()
    slug = re.sub(r'[^a-zA-Z0-9._-]', '_', configured.OPENAI_MODEL)
    stamp = datetime.now(BANGKOK).strftime('%Y-%m-%d_%H%M%S')
    output = (TEST_ROOT / f'{slug}_{stamp}').resolve()
    if TEST_ROOT.resolve() not in output.parents:
        raise ValueError('Thư mục kết quả phải nằm trong thư mục test.')
    output.mkdir(exist_ok=False)  # Refuse any existing run directory.
    evaluator.HERE = output  # DATASET/REPO still point to the original inputs.
    (output / 'baseline_manifest_before.json').write_text(json.dumps(before, indent=2), encoding='utf-8')
    (output / 'evaluator_snapshot.py.txt').write_bytes((TEST_ROOT / 'evaluate_ocr.py').read_bytes())
    (output / 'ocr_service_snapshot.py.txt').write_bytes(
        (REPO / 'aiServiceFarmShift/app/services/ocr_service.py').read_bytes())
    print('MODEL: ' + configured.OPENAI_MODEL, flush=True)
    print('OUTPUT: ' + str(output), flush=True)
    print(f'PROTECTED: {len(before)} existing files', flush=True)

    actual_request_options = []
    real_post = OcrService._post_openai

    async def capture_options(self, payload):
        # Metadata only: no credentials, image bytes or business data here.
        options = {k: payload[k] for k in ('model', 'max_tokens', 'max_completion_tokens',
                                          'temperature', 'reasoning_effort', 'response_format') if k in payload}
        actual_request_options.append(options)
        return await real_post(self, payload)

    try:
        with patch.object(OcrService, '_post_openai', new=capture_options):
            await evaluator.run(argparse.Namespace(concurrency=args.concurrency, resume=False))

        metrics_path = output / 'metrics.json'
        new = json.loads(metrics_path.read_text(encoding='utf-8'))
        new['metadata']['evaluator_sha256'] = sha(TEST_ROOT / 'evaluate_ocr.py')
        new['metadata']['request_options'] = list({json.dumps(o, sort_keys=True): o for o in actual_request_options}.values())
        new['metadata']['baseline_report_sha256'] = before['bao_cao_danh_gia_ocr.md']
        new['metadata']['baseline_preserved'] = True
        metrics_path.write_text(json.dumps(new, ensure_ascii=False, indent=2), encoding='utf-8')

        report_path = output / 'bao_cao_danh_gia_ocr.md'
        text = report_path.read_text(encoding='utf-8').replace('`../expected_ocr.json`', '`../../expected_ocr.json`')
        golden = json.loads((TEST_ROOT.parent / 'expected_ocr.json').read_text(encoding='utf-8'))['invoices']
        appendix = ['', '## Đối chiếu với báo cáo 4o-mini được giữ nguyên', '',
                    '- Báo cáo gốc: [4o-mini](../bao_cao_danh_gia_ocr.md). Không ghi đè báo cáo, metrics hoặc phản hồi provider của lần trước.',
                    '- Cùng 50 ảnh và cùng quy tắc chấm. Golden và prompt được kiểm tra bằng SHA-256.',
                    '- Luồng hậu xử lý đã thay đổi sau lượt 4o-mini: giữ tổng chứng từ khi trùng công nợ, cảnh báo mâu thuẫn và đối chiếu tổng trên giao diện. Model reasoning mới dùng max_completion_tokens/reasoning_effort thay cho tham số cũ.',
                    '- Vì vậy đây là so sánh hai cấu hình hệ thống qua hai thời điểm, chưa cô lập hoàn toàn tác động riêng của model. Cột tổng trước hậu xử lý giúp phân biệt khả năng đọc tổng của model và kết quả sau xử lý.',
                    '- Những hóa đơn có tên hàng lặp và thiếu dòng vẫn có giới hạn định danh dòng như trong báo cáo gốc.', '']
        appendix += comparison(evaluator, baseline, new, TEST_ROOT, output, golden)
        appendix += ['', '### Cấu hình và tính tái lập', '',
                     f"- Request thực tế: `{json.dumps(new['metadata']['request_options'], ensure_ascii=False)}`.",
                     f"- Golden SHA-256: `{new['metadata']['golden_sha256']}`.",
                     f"- Prompt SHA-256: `{new['metadata']['prompt_sha256']}`.",
                     f"- Mã OCR SHA-256: `{new['metadata']['service_sha256']}`.",
                     f"- Bộ chấm SHA-256: `{new['metadata']['evaluator_sha256']}`.",
                     '- Có bản chụp mã OCR và bộ chấm ở các file `*_snapshot.py.txt`; cấu hình API key không được lưu.', '']
        if baseline['metadata']['golden_sha256'] != new['metadata']['golden_sha256']:
            raise RuntimeError('Golden đã thay đổi; không thể so sánh trực tiếp với baseline.')
        if baseline['metadata']['prompt_sha256'] != new['metadata']['prompt_sha256']:
            appendix += ['- Lưu ý: prompt khác baseline; cần tính đến khác biệt này khi so sánh.', '']
        report_path.write_text(text + '\n'.join(appendix), encoding='utf-8')
        (output / 'README.md').write_text(
            '# ' + configured.OPENAI_MODEL + '\n\n'
            'Báo cáo: [bao_cao_danh_gia_ocr.md](bao_cao_danh_gia_ocr.md).\n\n'
            'Đầu ra mỗi ảnh: `results/01.json` đến `results/50.json`. Số liệu: `metrics.json`.\n'
            'Kiểm tra giữ nguyên dữ liệu cũ: `integrity_check.json`. Không dùng thư mục này để ghi đè một lượt khác.\n',
            encoding='utf-8')
    finally:
        changed = [name for name, expected in before.items()
                   if not (TEST_ROOT / name).is_file() or sha(TEST_ROOT / name) != expected]
        (output / 'integrity_check.json').write_text(json.dumps({
            'protected_files': len(before), 'changed_files': changed,
            'baseline_report_sha256': before['bao_cao_danh_gia_ocr.md'],
            'checked_at': datetime.now(BANGKOK).isoformat(timespec='seconds'),
        }, ensure_ascii=False, indent=2), encoding='utf-8')
        if changed:
            raise RuntimeError('File baseline đã thay đổi: ' + ', '.join(changed))
    print('FINAL_REPORT: ' + str(output / 'bao_cao_danh_gia_ocr.md'), flush=True)
    print('BASELINE: all existing files unchanged', flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--concurrency', type=int, choices=range(1, 5), default=2)
    logging.basicConfig(level=logging.WARNING)
    asyncio.run(run(parser.parse_args()))
