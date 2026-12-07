"""Regression checks for document totals; all provider responses are mocked."""
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import AsyncMock, MagicMock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))


class InvoiceTotalReconciliationTest(unittest.IsolatedAsyncioTestCase):
    async def extract(self, **changes):
        from app.services.ocr_service import OcrService
        payload = {
            'isInvoice': True,
            'items': [{'name': 'Tylo Doxy Nanovet - 100 g', 'qty': 1, 'unit': 'Gói',
                       'unitPrice': 92000, 'discountAmount': 18400, 'amount': 349600}],
            'totalAmount': 349600, 'previousDebt': 0, 'remainingDebt': 349600,
            'paidAmount': 0, 'warnings': [],
        }
        payload.update(changes)
        response = MagicMock()
        response.json.return_value = {'choices': [{'message': {'content': json.dumps(payload)}}]}
        service = OcrService()
        with patch.object(service, '_post_openai', new=AsyncMock(return_value=response)):
            return await service._call_vision_llm([(b'fake image', 'image/png')])

    async def test_unpaid_total_equal_remaining_debt_is_preserved_with_mismatch_warning(self):
        result = await self.extract()
        self.assertEqual(349600, result.totalAmount)
        self.assertEqual(1, result.items[0].qty)  # Do not guess the correct quantity.
        self.assertEqual(349600, result.items[0].amount)
        self.assertTrue(any(w.startswith('Tổng tiền') and '73.600' in w for w in result.warnings))
        self.assertTrue(any('Dòng hàng #1' in w for w in result.warnings))

    async def test_total_equal_previous_debt_is_not_discarded(self):
        result = await self.extract(previousDebt=349600)
        self.assertEqual(349600, result.totalAmount)

    async def test_legitimate_paid_amount_equal_old_debt_is_preserved(self):
        result = await self.extract(
            items=[{'name': 'Medicine', 'qty': 2, 'unitPrice': 100000, 'amount': 200000}],
            totalAmount=200000, paidAmount=50000, previousDebt=50000, remainingDebt=150000)
        self.assertEqual(50000, result.paidAmount)
        self.assertEqual('Thanh toán một phần', result.paymentStatus)
        self.assertEqual([], result.warnings)

    async def test_overpayment_requires_review(self):
        result = await self.extract(paidAmount=349601)
        self.assertEqual(0, result.paidAmount)
        self.assertEqual('Trả sau', result.paymentStatus)
        self.assertTrue(any('Tiền đã thanh toán vượt' in w for w in result.warnings))

    async def test_missing_total_is_calculated_but_explicitly_flagged(self):
        result = await self.extract(totalAmount=None)
        self.assertEqual(73600, result.totalAmount)
        self.assertTrue(any('đang tạm tính' in w for w in result.warnings))

    async def test_positive_total_is_not_scaled_to_fit_potentially_wrong_lines(self):
        result = await self.extract(
            items=[{'name': 'Medicine', 'qty': 10, 'unitPrice': 100000, 'amount': 1000000}],
            totalAmount=100000, remainingDebt=100000)
        self.assertEqual(100000, result.totalAmount)
        self.assertTrue(any(w.startswith('Tổng tiền') for w in result.warnings))

    async def test_small_money_difference_is_not_hidden_by_1000_vnd_tolerance(self):
        result = await self.extract(
            items=[{'name': 'Medicine', 'qty': 1, 'unitPrice': 100000, 'amount': 100000}],
            totalAmount=100050, remainingDebt=100050)
        self.assertEqual(100050, result.totalAmount)
        self.assertTrue(any(w.startswith('Tổng tiền') for w in result.warnings))

    async def test_fallback_rounds_each_line_like_purchase_save(self):
        result = await self.extract(
            items=[{'name': name, 'qty': .5, 'unitPrice': 1, 'amount': 1} for name in ('A', 'B')],
            totalAmount=None, remainingDebt=0)
        self.assertEqual(2, result.totalAmount)


if __name__ == '__main__':
    unittest.main()
