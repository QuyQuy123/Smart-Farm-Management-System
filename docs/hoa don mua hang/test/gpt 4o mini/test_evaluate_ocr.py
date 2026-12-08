"""Offline checks for the evaluator; never calls an AI provider."""
from pathlib import Path
import tempfile
import unittest

from evaluate_ocr import assignment, equal, match_rows, report, score


class EvaluationTest(unittest.TestCase):
    def setUp(self):
        self.gold = {"code": "HD001", "date": "2026-12-07", "store_name": "Cửa hàng A",
                     "category": "thuoc_ga", "total": 615600, "total_quantity": 12,
                     "items": [{"name": "Vime Cipam - 100 g", "unit": "Gói", "quantity": 12,
                                "unit_price": 54000, "discount": 32400, "amount": 615600}]}
        self.record = {"id": 1, "success": True, "output": {
            "referenceCode": "HD001", "invoiceDate": "2026-12-07", "supplierName": "Cửa hàng A",
            "totalAmount": 615600, "items": [{"name": "Vime Cipam - 100 g", "unit": "Gói",
                "qty": 12, "unitPrice": 54000, "discountAmount": 32400, "amount": 615600}]}}

    def test_perfect_invoice(self):
        s = score(self.gold, self.record)
        self.assertTrue(s['perfect'])
        self.assertEqual((s['tp'], s['fp'], s['fn'], s['strict_rows']), (1, 0, 0, 1))
        self.assertEqual((s['discount_tp'], s['discount_exact']), (1, 1))

    def test_missing_discount_is_detected_even_when_returned_total_is_correct(self):
        self.record['output']['items'][0]['discountAmount'] = 0
        s = score(self.gold, self.record)
        self.assertEqual(s['tp'], 1)
        self.assertEqual(s['strict_rows'], 0)
        self.assertEqual(s['discount_fn'], 1)
        self.assertEqual(s['correct']['total'], 1)
        self.assertEqual(s['correct']['ocr_amount'], 1)
        self.assertEqual(s['correct']['amount'], 0)
        self.assertFalse(s['menu_total_ok'])
        self.assertEqual(s['absolute_error'], 32400)
        self.assertFalse(s['perfect'])

    def test_failure_is_not_removed_from_denominator(self):
        s = score(self.gold, {"id": 1, "success": False, "error": "timeout"})
        self.assertEqual((s['tp'], s['fp'], s['fn']), (0, 0, 1))
        self.assertEqual(s['discount_fn'], 1)
        self.assertIsNone(s['absolute_error'])
        self.assertEqual(s['correct']['total'], 0)

    def test_duplicate_row_is_false_positive(self):
        self.record['output']['items'] *= 2
        s = score(self.gold, self.record)
        self.assertEqual((s['tp'], s['fp'], s['fn']), (1, 1, 0))
        self.assertFalse(s['perfect'])
        self.assertEqual(s['discount_fp'], 1)

    def test_reordering_does_not_count_as_missing(self):
        g = self.gold['items'] + [{"name": "Doxery - 100 g"}]
        a = [{"name": "Doxery - 100 g"}, self.record['output']['items'][0]]
        pairs, missing, extra = match_rows(g, a)
        self.assertEqual(set(pairs), {(0, 1), (1, 0)})
        self.assertEqual((missing, extra), ([], []))

    def test_global_assignment_avoids_greedy_pairing(self):
        self.assertEqual(set(assignment([[101, 100.9], [100.8, 0]])), {(0, 1), (1, 0)})

    def test_repeated_similar_names_preserve_row_order(self):
        gold = [{'name': f'Cám gà Dabaco giai đoạn {i % 3 + 1} - J{i % 3 + 1}'} for i in range(12)]
        actual = [dict(g) for g in gold]
        actual[2]['name'] = 'Cám gà Dabaco giai đoạn 2 - J3'
        actual[4]['name'] = 'Cám gà Dabaco giai đoạn 2 - J1'
        actual[7]['name'] = 'Cám gà Dabaco giai đoạn 3 - J3'
        pairs, missing, extra = match_rows(gold, actual)
        self.assertEqual(set(pairs), {(i, i) for i in range(12)})
        self.assertEqual((missing, extra), ([], []))

    def test_normalization_preserves_pack_size_and_numbers(self):
        self.assertTrue(equal('name', 'Vimedox - 100 g', 'VIMEDOX 100g'))
        self.assertFalse(equal('name', 'Vimedox - 100 g', 'Vimedox - 500 g'))
        self.assertTrue(equal('quantity', 12, 12.0))
        self.assertFalse(equal('discount', 32400, 32401))
        self.assertFalse(equal('discount', 0, None))

    def test_report_is_written_for_success_and_failure(self):
        metadata = {'started_at': '2026-12-07T20:00:00+07:00',
                    'model': 'offline-test', 'concurrency': 1}
        for record in (self.record, {'id': 1, 'success': False, 'error': 'timeout'}):
            with self.subTest(success=record['success']), tempfile.TemporaryDirectory() as tmp:
                path = Path(tmp) / 'report.md'
                report([self.gold], [record], metadata, path)
                self.assertIn('Ma trận từng ảnh', path.read_text(encoding='utf-8'))
                self.assertTrue((path.parent / 'metrics.json').exists())


if __name__ == '__main__':
    unittest.main()
