"""Generate deterministic, standalone Vietnamese OCR invoice fixtures."""
from pathlib import Path
from datetime import date, timedelta
import random
import json
from html import escape

ROOT = Path(__file__).resolve().parent
RNG = random.Random(20261205)
SOURCES = [
    'https://vemedim.com/vi/1/chuyen-nganh-chan-nuoi-gia-suc-gia-cam/products/276/vimedox',
    'https://vemedim.com/en/1/specialized-in-livestock-and-poultry/products/149/doxy-tylo',
    'https://vemedim.com/vi/1/chuyen-nganh-chan-nuoi-gia-suc-gia-cam/products/49/doxy-200',
    'https://vemedim.com/vi/1/chuyen-nganh-chan-nuoi-gia-suc-gia-cam/products/470/vime-cipam',
    'https://vemedim.com/en/1/specialized-in-livestock-and-poultry/products/576/colenro',
    'https://vemedim.com/ms/1/specialized-in-livestock-and-poultry/products/147/vicox-toltra-ga',
    'https://vemedim.com/en/1/specialized-in-livestock-and-poultry/products/299/tylofos',
    'https://nanovetpharma.com.vn/tylo-doxy',
    'https://congbao.chinhphu.vn/tai-ve-van-ban-so-10-2016-tt-bnnptnt-19889-14297?format=pdf',
    'https://dabacobinhphuoc.com.vn/tin-tuc/post/ky-thuat-chan-nuoi-ga-long-mau-dabaco/77',
]
# Product names researched above; package sizes and all prices are synthetic fixtures.
MEDICINES = [
    ('Vimedox', 'Gói', '100 g', 95000),
    ('Doxy Tylo', 'Gói', '100 g', 85000),
    ('Doxy 200', 'Gói', '100 g', 65000),
    ('Vime Cipam', 'Gói', '100 g', 55000),
    ('Colenro', 'Chai', '100 ml', 78000),
    ('Vicox Toltra (gà)', 'Chai', '100 ml', 120000),
    ('Tylofos', 'Gói', '100 g', 105000),
    ('Tylo Doxy Nanovet', 'Gói', '100 g', 90000),
    ('Vimecox (SPE3)', 'Gói', '100 g', 68000),
    ('Genta-Tylo', 'Gói', '100 g', 72000),
    ('Vimegenco', 'Gói', '100 g', 58000),
    ('Doxery', 'Gói', '100 g', 82000),
    ('Doxyt', 'Gói', '100 g', 88000),
]
CATALOG = MEDICINES + [(n, 'Chai' if u == 'Chai' else 'Hộp',
    '500 ml' if u == 'Chai' else '500 g', p * 4) for n, u, pack, p in MEDICINES]

ONES = ['không', 'một', 'hai', 'ba', 'bốn', 'năm', 'sáu', 'bảy', 'tám', 'chín']
def triplet(n, full=False):
    h, t, u = n // 100, n // 10 % 10, n % 10
    parts = []
    if h or full:
        parts += [ONES[h], 'trăm']
    if t >= 2:
        parts += [ONES[t], 'mươi']
    elif t == 1:
        parts += ['mười']
    elif u and (h or full):
        parts += ['lẻ']
    if u:
        parts += ['mốt' if u == 1 and t >= 2 else 'lăm' if u == 5 and t else ONES[u]]
    return ' '.join(parts)

def words(n):
    if n == 0:
        return 'Không đồng chẵn'
    parts = []
    for divisor, label in [(10**9, 'tỷ'), (10**6, 'triệu'), (1000, 'nghìn'), (1, '')]:
        group, n = divmod(n, divisor)
        if group:
            parts.append((triplet(group, bool(parts) and group < 100) + ' ' + label).strip())
    return (' '.join(parts) + ' đồng chẵn').capitalize()

def money(n):
    return f'{n:,}'

CSS = '''
@page { size: A4 landscape; margin: 10mm; }
* { box-sizing: border-box; }
body { margin: 0; color: #111; background: #e7e7e7; font-family: "Times New Roman", serif; font-size: 15px; }
.invoice { width: 277mm; min-height: 190mm; margin: 18px auto; padding: 8mm 4mm; background: white; }
.meta { display: flex; justify-content: space-between; font-style: italic; margin-bottom: 5px; }
h1 { text-align: center; font-size: 24px; margin: 0 0 7px; }
.customer { display: grid; grid-template-columns: 1fr 1fr; gap: 4px 18px; margin-bottom: 7px; }
.address { grid-column: 1 / -1; }
table { border-collapse: collapse; width: 100%; table-layout: fixed; }
th, td { border: 1px solid #333; padding: 4px 6px; vertical-align: middle; }
th { font-weight: bold; text-align: center; }
.center { text-align: center; }
.number { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
.summary td { padding-top: 3px; padding-bottom: 3px; }
.total { font-weight: bold; }
.in-words { font-style: italic; margin: 7px 0 17px; }
.signatures { display: flex; justify-content: space-around; text-align: center; min-height: 60px; }
.signatures strong { font-size: 16px; }
@media print { body { background: white; } .invoice { width: 100%; min-height: 0; margin: 0; padding: 0; } }
'''

def render(inv):
    rows = '\n'.join(
        f'<tr class="item" data-index="{i}"><td class="center">{i}</td>'
        f'<td>{escape(r["name"])}</td><td class="center">{r["unit"]}</td>'
        f'<td class="number">{r["quantity"]}</td><td class="number">{money(r["unit_price"])}</td>'
        f'<td class="number">{money(r["discount"])}</td><td class="number">{money(r["amount"])}</td></tr>'
        for i, r in enumerate(inv['items'], 1))
    summary = f'<tr class="summary total"><td></td><td colspan="2">Tổng cộng</td><td class="number">{inv["total_quantity"]}</td><td></td><td></td><td class="number">{money(inv["total"])}</td></tr>'
    d = date.fromisoformat(inv['date'])
    return f'''<!doctype html>
<html lang="vi"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="description" content="Dữ liệu giả lập phục vụ kiểm thử OCR hóa đơn mua hàng">
<title>{inv['code']} - Hóa đơn bán hàng</title><style>{CSS}</style></head>
<body><!-- Synthetic OCR fixture. Store details, prices, quantities and packages are simulated. -->
<main class="invoice">
<div class="meta"><span>Số: <b>{inv['code']}</b></span><span>Ngày {d.day:02d} tháng {d.month:02d} năm {d.year}</span></div>
<h1>HÓA ĐƠN BÁN HÀNG</h1>
<div class="customer"><div class="address">Tên cửa hàng: {escape(inv['store_name'])}</div>
<div>Khách hàng: Anh Miền Bính</div><div>Số điện thoại: 0989149421</div>
<div class="address">Địa chỉ: Yên Sơn xã Yên Lãng, Phú Thọ</div></div>
<table aria-label="Chi tiết hàng hóa">
<colgroup><col style="width:4%"><col style="width:39%"><col style="width:6%"><col style="width:6%"><col style="width:14%"><col style="width:12%"><col style="width:19%"></colgroup>
<thead><tr><th>STT</th><th>Tên Hàng</th><th>ĐVT</th><th>SL</th><th>Đơn giá</th><th>Chiết khấu</th><th>Thành tiền</th></tr></thead>
<tbody>{rows}</tbody><tfoot>{summary}</tfoot></table>
<p class="in-words">Viết bằng chữ: {words(inv['total'])}</p>
<div class="signatures"><div><strong>KHÁCH HÀNG</strong></div><div><strong>NGƯỜI BÁN HÀNG</strong></div></div>
</main></body></html>
'''

def main():
    invoices = []
    for index in range(1, 51):
        medicine = index <= 45
        count = 10 + (index - 1) % 6
        items = []
        selected = RNG.sample(CATALOG, count) if medicine else None
        for line in range(count):
            if medicine:
                name, unit, pack, base = selected[line]
                name = f'{name} - {pack}'
                qty = RNG.randint(1, 12)
            else:
                stage = line % 3 + 1
                name = f'Cám gà Dabaco giai đoạn {stage} - J{stage}'
                # Consume the original draw to preserve subsequent fixture prices.
                RNG.randint(10, 70)
                unit, base, qty = 'Bao', {1: 325000, 2: 310000, 3: 295000}[stage], [100, 200, 150, 130][(index - 46 + line) % 4]
            price = base + RNG.choice([-2, -1, 0, 1, 2]) * 1000
            gross = qty * price
            discount = (gross * RNG.choice([0, 0, 0, 2, 5]) // 100) if index % 3 == 0 else 0
            items.append(dict(name=name, unit=unit, quantity=qty, unit_price=price,
                              discount=discount, amount=gross-discount))
        total = sum(r['amount'] for r in items)
        # Preserve the original random sequence so existing item fixtures stay unchanged.
        RNG.choice([0, 350000, 1250000, 4800000, 12500000])
        kind = 'thuoc_ga' if medicine else 'cam_dabaco'
        inv = dict(code=f'HD{103572 + index}', category=kind,
                   filename=f'{index:02d}_{kind}.html', date=(date(2026, 9, 25)+timedelta(days=index-1)).isoformat(),
                   customer='Anh Miền Bính', address='Yên Sơn xã Yên Lãng, Phú Thọ', phone='0989149421',
                   store_name=('Cửa hàng thuốc thú y An Phát' if index <= 20 else
                               'Cửa hàng thuốc thú y Minh Tâm' if index <= 45 else
                               'Cửa hàng thức ăn chăn nuôi Thành Đạt'),
                   items=items, total_quantity=sum(r['quantity'] for r in items),
                   total=total)
        (ROOT / inv['filename']).write_text(render(inv), encoding='utf-8')
        invoices.append(inv)
    (ROOT / 'expected_ocr.json').write_text(json.dumps(dict(
        note='Dữ liệu giả lập. Tên cửa hàng là thông tin giả lập. Quy cách đóng gói, giá và lô hàng dùng để test; không phải báo giá nhà sản xuất. '
             'Chiết khấu là số tiền trên từng dòng. Thành tiền = SL × đơn giá − chiết khấu. '
             'Viết bằng chữ là tổng cộng. '
             'Tên cám mô tả ba giai đoạn, không đại diện mã sản phẩm chính thức.',
        sources=SOURCES, invoices=invoices), ensure_ascii=False, indent=2), encoding='utf-8')
    assert len(invoices) == 50
    assert sum(x['category'] == 'thuoc_ga' for x in invoices) == 45
    for inv in invoices:
        assert 10 <= len(inv['items']) <= 15
        assert inv['total'] == sum(r['quantity'] * r['unit_price'] - r['discount'] for r in inv['items'])
    print(f'Generated and validated {len(invoices)} invoices; {sum(len(x["items"]) for x in invoices)} item rows.')

if __name__ == '__main__':
    main()
