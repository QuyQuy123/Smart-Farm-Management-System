import unittest
from app.services.weight_slip_ocr import _build_openai_payload


class SalesOcrModelPayloadTests(unittest.TestCase):
    def test_reasoning_models_do_not_receive_rejected_legacy_parameters(self):
        for model in ("gpt-6.2-sol", "gpt-5", "o3", "o4-mini"):
            with self.subTest(model=model):
                payload = _build_openai_payload(model, [{"type": "text", "text": "test"}])
                self.assertNotIn("max_tokens", payload)
                self.assertNotIn("temperature", payload)
                self.assertEqual(8192, payload["max_completion_tokens"])
                self.assertEqual(model, payload["model"])

    def test_4o_mini_keeps_its_existing_request_contract(self):
        payload = _build_openai_payload("gpt-4o-mini", [])
        self.assertEqual(4096, payload["max_tokens"])
        self.assertEqual(0.0, payload["temperature"])
        self.assertNotIn("max_completion_tokens", payload)
