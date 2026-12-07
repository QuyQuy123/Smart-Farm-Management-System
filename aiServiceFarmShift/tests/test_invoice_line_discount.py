import unittest
import json
import sys
from pathlib import Path
from unittest.mock import AsyncMock, MagicMock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))


class InvoiceLineDiscountMathTest(unittest.TestCase):
    def test_discounted_line_and_invoice_discount_are_subtracted_once(self):
        from app.schemas.ocr_schema import InvoiceItemSchema
        from app.services.ocr_service import _verify_and_reconcile_invoice_math
        for amount in (615600, None):
            with self.subTest(amount=amount):
                items = [InvoiceItemSchema(name="Vime Cipam", qty=12, unitPrice=54000,
                                           amount=amount, discountAmount=32400),
                         InvoiceItemSchema(name="Vimedox", qty=10, unitPrice=95000, amount=950000)]
                warnings = []
                rows, total = _verify_and_reconcile_invoice_math(items, 10000, 0, 0, 1555600, warnings)
                self.assertEqual(615600, rows[0].amount)
                self.assertEqual(54000, rows[0].unitPrice)
                self.assertEqual(1555600, total)
                self.assertEqual([], warnings)

    def test_missing_unit_price_is_recovered_before_discount(self):
        from app.schemas.ocr_schema import InvoiceItemSchema
        from app.services.ocr_service import _verify_and_reconcile_invoice_math
        items = [InvoiceItemSchema(name="Vime Cipam", qty=12, amount=615600, discountAmount=32400)]
        rows, total = _verify_and_reconcile_invoice_math(items, 0, 0, 0, 615600, [])
        self.assertEqual(54000, rows[0].unitPrice)
        self.assertEqual(615600, total)



class InvoiceLineDiscountExtractionTest(unittest.IsolatedAsyncioTestCase):
    async def test_extraction_preserves_line_discount_in_response(self):
        from app.services.ocr_service import OcrService
        service = OcrService()
        response = MagicMock()
        response.json.return_value = {"choices": [{"message": {"content": json.dumps({
            "isInvoice": True,
            "items": [{"name": "Vime Cipam", "qty": 12, "unit": "Gói",
                       "unitPrice": 54000, "amount": 615600, "discountAmount": 32400}],
            "totalAmount": 615600, "confidence": 98, "warnings": []
        })}}]}
        with patch.object(service, "_post_openai", new=AsyncMock(return_value=response)):
            result = await service._call_vision_llm([(b"image", "image/png")])
        self.assertEqual(32400, result.items[0].discountAmount)
        self.assertEqual(615600, result.items[0].amount)
        self.assertEqual(615600, result.totalAmount)
        self.assertEqual([], result.warnings)
