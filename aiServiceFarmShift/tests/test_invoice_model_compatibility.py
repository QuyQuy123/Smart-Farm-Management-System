"""Check the actual OCR request for modern and legacy model configurations."""
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import AsyncMock, MagicMock, patch

import httpx
from fastapi import HTTPException

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))


class InvoiceModelCompatibilityTest(unittest.IsolatedAsyncioTestCase):
    async def payload_for(self, model):
        from app.services.ocr_service import OcrService
        response = MagicMock()
        response.json.return_value = {'choices': [{'message': {'content': json.dumps({
            'isInvoice': True, 'totalAmount': 100,
            'items': [{'name': 'Medicine', 'qty': 1, 'unitPrice': 100, 'amount': 100}],
        })}}]}
        post = AsyncMock(return_value=response)
        with patch('app.services.ocr_service.settings.OPENAI_MODEL', model), patch.object(OcrService, '_post_openai', post):
            await OcrService()._call_vision_llm([(b'fake image', 'image/jpeg')])
        return post.call_args.args[0]

    async def test_gpt62_omits_unsupported_parameters_and_budgets_reasoning(self):
        for model in ('gpt-6.2-sol', 'gpt-6.2-astra'):
            with self.subTest(model=model):
                payload = await self.payload_for(model)
                self.assertEqual(model, payload['model'])
                self.assertEqual(8192, payload['max_completion_tokens'])
                self.assertEqual('low', payload['reasoning_effort'])
                self.assertNotIn('max_tokens', payload)
                self.assertNotIn('temperature', payload)
                self.assertEqual({'type': 'json_object'}, payload['response_format'])
                image = payload['messages'][0]['content'][1]['image_url']
                self.assertEqual('high', image['detail'])

    async def test_4o_mini_request_is_unchanged(self):
        payload = await self.payload_for('gpt-4o-mini')
        self.assertEqual(2000, payload['max_tokens'])
        self.assertEqual(.1, payload['temperature'])
        self.assertNotIn('reasoning_effort', payload)
        self.assertNotIn('max_completion_tokens', payload)

    async def test_400_identifies_invalid_parameter_without_exposing_provider_message(self):
        from app.services.ocr_service import OcrService
        response = httpx.Response(400, request=httpx.Request('POST', 'https://example.test'), json={
            'error': {'param': 'max_tokens', 'message': 'sensitive request content'},
        })
        with patch.object(OcrService, '_post_openai', new=AsyncMock(return_value=response)):
            with self.assertRaises(HTTPException) as caught:
                await OcrService()._call_vision_llm([(b'fake image', 'image/jpeg')])
        self.assertEqual(502, caught.exception.status_code)
        self.assertIn('max_tokens', caught.exception.detail)
        self.assertNotIn('sensitive request content', caught.exception.detail)

    async def test_non_json_400_returns_configuration_error(self):
        from app.services.ocr_service import OcrService
        response = httpx.Response(400, request=httpx.Request('POST', 'https://example.test'), text='bad request')
        with patch.object(OcrService, '_post_openai', new=AsyncMock(return_value=response)):
            with self.assertRaises(HTTPException) as caught:
                await OcrService()._call_vision_llm([(b'fake image', 'image/jpeg')])
        self.assertIn('cấu hình request OCR', caught.exception.detail)


if __name__ == '__main__':
    unittest.main()
