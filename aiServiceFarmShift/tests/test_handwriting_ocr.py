import io
import json
import time
import unittest
from unittest.mock import AsyncMock, MagicMock, patch

import httpx
import numpy as np
from PIL import Image, ImageDraw

from app.services.weight_slip_images import build_handwriting_views, rectify_page
from app.services.weight_slip_ocr import WeightSlipDraft, _merge_handwriting_check, _verify_handwriting, extract_weight_slip


def encode(image):
    output = io.BytesIO()
    image.save(output, 'JPEG')
    return output.getvalue()


def response(data):
    result = MagicMock()
    result.json.return_value = {'choices': [{'message': {'content': json.dumps(data)}}]}
    return result


class HandwritingImageTests(unittest.TestCase):
    def test_rectifies_large_paper_but_does_not_crop_to_internal_table(self):
        photo = Image.new('RGB', (1000, 1400), '#403b30')
        ImageDraw.Draw(photo).polygon([(130, 50), (850, 90), (930, 1350), (70, 1310)], fill='white')
        rectified, changed = rectify_page(photo)
        self.assertTrue(changed)
        self.assertLess(rectified.width, photo.width)
        self.assertGreater(rectified.height, photo.height * .8)

        document = Image.new('RGB', (1000, 1400), 'white')
        ImageDraw.Draw(document).rectangle((70, 350, 930, 1050), outline='black', width=4)
        unchanged, changed = rectify_page(document)
        self.assertFalse(changed)
        self.assertEqual(document.size, unchanged.size)

    def test_shadowed_page_has_colour_and_enhanced_views_and_overlapping_tables(self):
        gradient = np.tile(np.linspace(160, 250, 1000, dtype=np.uint8), (1400, 1))
        image = Image.fromarray(np.stack([gradient] * 3, axis=2))
        ImageDraw.Draw(image).text((150, 220), 'Handwritten header', fill=(20, 40, 160))
        views, photo = build_handwriting_views(encode(image))
        self.assertTrue(photo)
        labels = {label for label, _ in views}
        self.assertTrue({'FULL_PAGE', 'TOP_HEADER_ZOOM', 'TOP_HEADER_ZOOM_ENHANCED',
                         'TABLE_TOP_ZOOM', 'TABLE_BOTTOM_ZOOM', 'BOTTOM_SUMMARY_ZOOM_ENHANCED'} <= labels)
        for _, data in views:
            with Image.open(io.BytesIO(data)) as decoded:
                self.assertEqual('RGB', decoded.mode)
                self.assertGreater(decoded.width, 0)


class HandwritingVerificationTests(unittest.IsolatedAsyncioTestCase):
    def draft(self):
        return WeightSlipDraft.model_validate({'isWeightSlip': True, 'documentKind': 'WEIGHT_SLIP',
            'date': '2021-10-15', 'customer': 'Anh Hoàng', 'quantity': 779,
            'totalWeight': 1892.5, 'unitPrice': 58000, 'totalAmount': 109765000,
            'weighings': [{'quantity': 400, 'netWeight': 900}, {'quantity': 374, 'netWeight': 992.5}]})

    async def test_blind_reread_marks_year_disagreement_and_uses_row_evidence_for_birds(self):
        draft = self.draft()
        check = draft.model_dump(mode='json')
        check.update(date='2026-10-15', quantity=774)
        post = AsyncMock(return_value=response(check))
        with patch('app.services.weight_slip_ocr._post_openai', post):
            verified = await _verify_handwriting(draft, [('TOP_HEADER_ZOOM', b'image')], time.perf_counter())
        self.assertTrue(verified)
        self.assertIsNone(draft.date)  # No automatic choice of a plausible year.
        self.assertEqual(774, draft.quantity)
        self.assertIn('date', draft.reviewFields)
        self.assertNotIn('quantity', draft.reviewFields)  # Independently corroborated by complete rows.
        prompt = post.call_args.args[0]['messages'][0]['content'][0]['text']
        self.assertNotIn('2021-10-15', prompt)
        self.assertNotIn('779', prompt)
        self.assertNotIn('Anh Hoàng', prompt)

    async def test_unavailable_check_keeps_primary_draft_and_marks_for_review(self):
        draft = self.draft()
        with patch('app.services.weight_slip_ocr._post_openai', AsyncMock(side_effect=httpx.ReadTimeout('timeout'))):
            verified = await _verify_handwriting(draft, [('TOP_HEADER_ZOOM', b'image')], time.perf_counter())
        self.assertFalse(verified)
        self.assertEqual(779, draft.quantity)
        self.assertEqual('2021-10-15', draft.date.isoformat())
        self.assertIn('date', draft.reviewFields)
        self.assertTrue(any('Chưa đọc kiểm tra' in warning for warning in draft.warnings))

    async def test_budget_exhaustion_does_not_start_a_second_provider_request(self):
        draft = self.draft()
        with patch('app.services.weight_slip_ocr._post_openai', AsyncMock()) as post:
            self.assertFalse(await _verify_handwriting(draft, [('TOP_HEADER_ZOOM', b'image')], time.perf_counter() - 60))
            post.assert_not_called()
        self.assertIn('quantity', draft.reviewFields)

    def test_disputed_names_and_unsupported_quantities_are_not_silently_chosen(self):
        draft = self.draft()
        checked = WeightSlipDraft.model_validate({**draft.model_dump(mode='json'), 'customer': 'Anh Hùng', 'quantity': 777})
        _merge_handwriting_check(draft, checked)
        self.assertIsNone(draft.customer)
        self.assertIsNone(draft.quantity)

    def test_honorifics_and_phone_spacing_are_not_false_disagreements(self):
        draft = WeightSlipDraft(isWeightSlip=True, customer='Chị Vũ Thị Hương', phone='0983 412 658')
        checked = WeightSlipDraft(isWeightSlip=True, customer='Vũ Thị Hương', phone='0983412658')
        _merge_handwriting_check(draft, checked)
        self.assertEqual([], draft.reviewFields)

    async def test_photographed_input_invokes_independent_check_in_real_extraction_flow(self):
        draft = self.draft()
        checked = {**draft.model_dump(mode='json'), 'date': '2026-10-15', 'quantity': 774}
        image = encode(Image.new('RGB', (20, 20), 'white'))
        post = AsyncMock(side_effect=[response(draft.model_dump(mode='json')), response(checked)])
        with (patch('app.services.weight_slip_ocr.settings.OPENAI_API_KEY', 'test-only'),
              patch('app.services.weight_slip_ocr._post_openai', post),
              patch('app.services.weight_slip_ocr.build_handwriting_views', return_value=([('TOP_HEADER_ZOOM', image)], True))):
            result = await extract_weight_slip(image, 'image/jpeg')
        self.assertEqual(2, post.await_count)
        self.assertIsNone(result['date'])
        self.assertEqual(774, result['quantity'])

    async def test_matching_rereads_do_not_hide_a_conflict_with_row_count(self):
        draft = self.draft()
        image = encode(Image.new('RGB', (20, 20), 'white'))
        post = AsyncMock(return_value=response(draft.model_dump(mode='json')))
        with (patch('app.services.weight_slip_ocr.settings.OPENAI_API_KEY', 'test-only'),
              patch('app.services.weight_slip_ocr._post_openai', post),
              patch('app.services.weight_slip_ocr.build_handwriting_views', return_value=([('TOP_HEADER_ZOOM', image)], True))):
            result = await extract_weight_slip(image, 'image/jpeg')
        self.assertIsNone(result['quantity'])
        self.assertIn('quantity', result['reviewFields'])


if __name__ == '__main__':
    unittest.main()
