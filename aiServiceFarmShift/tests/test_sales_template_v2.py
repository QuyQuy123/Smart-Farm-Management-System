import io
import json
import time
import unittest
from unittest.mock import AsyncMock, patch

import httpx
from PIL import Image

from app.services.weight_slip_ocr import (
    PROMPT, WeightSlipDraft, Weighing, _parse_vn_number, _reconcile_template_rows, extract_weight_slip,
    _merge_handwriting_check, _recover_gender_rows, _verify_handwriting,
)


def slip(**changes):
    raw = {
        'isWeightSlip': True, 'documentKind': 'WEIGHT_SLIP', 'hasGenderColumns': True,
        'customer': 'Nguyễn Văn An', 'date': '2026-11-29', 'quantity': 90, 'totalWeight': 180,
        'unitPrice': 58000, 'totalAmount': 10440000, 'totalGrossWeight': 202.5, 'totalTareWeight': 22.5,
        'weighings': [
            {'code': '1 / 12,5', 'cages': 2, 'grossWeight': '112,5', 'quantity': 50, 'maleQuantity': 20, 'femaleQuantity': 30},
            {'code': '2 / 10', 'cages': 2, 'grossWeight': 90, 'quantity': 40, 'maleQuantity': 10, 'femaleQuantity': 30},
        ],
    }
    return {**raw, **changes}


class SalesTemplateV2Tests(unittest.TestCase):
    def test_row_evidence_resolves_summary_gender_review_flags(self):
        draft = WeightSlipDraft.model_validate(slip(maleQuantity=30, femaleQuantity=60, reviewFields=['maleQuantity', 'femaleQuantity']))
        _reconcile_template_rows(draft)
        checked = WeightSlipDraft.model_validate(slip(weighings=[], maleQuantity=31, femaleQuantity=59))
        _merge_handwriting_check(draft, checked)
        self.assertEqual((30, 60), (draft.maleQuantity, draft.femaleQuantity))
        self.assertNotIn('maleQuantity', draft.reviewFields)
        self.assertNotIn('femaleQuantity', draft.reviewFields)

    def test_second_pass_recovers_missing_row_genders_only_when_totals_and_rows_match(self):
        raw = slip()
        for row in raw['weighings']:
            row['maleQuantity'] = None
            row['femaleQuantity'] = None
        draft = WeightSlipDraft.model_validate(raw)
        checked = WeightSlipDraft.model_validate(slip())
        _reconcile_template_rows(draft)
        _reconcile_template_rows(checked)
        _recover_gender_rows(draft, checked)
        _merge_handwriting_check(draft, checked)
        self.assertEqual([(20, 30), (10, 30)], [(row.maleQuantity, row.femaleQuantity) for row in draft.weighings])
        self.assertEqual((30, 60), (draft.maleQuantity, draft.femaleQuantity))

    def test_second_pass_gender_disagreement_marks_row_instead_of_overwriting_it(self):
        draft = WeightSlipDraft.model_validate(slip())
        checked = WeightSlipDraft.model_validate(slip())
        _reconcile_template_rows(draft)
        _reconcile_template_rows(checked)
        checked.weighings[0].maleQuantity = 21
        checked.weighings[0].femaleQuantity = 29
        _recover_gender_rows(draft, checked)
        self.assertEqual(20, draft.weighings[0].maleQuantity)
        self.assertIn('maleQuantity', draft.weighings[0].reviewFields)
        self.assertIn('weighings', draft.reviewFields)

    def test_second_pass_does_not_recover_from_a_different_weight_total(self):
        draft = WeightSlipDraft.model_validate(slip())
        checked = WeightSlipDraft.model_validate(slip(totalWeight=181))
        _reconcile_template_rows(draft)
        _reconcile_template_rows(checked)
        checked.weighings[0].netWeight = 101
        old_rows = draft.weighings
        _recover_gender_rows(draft, checked)
        self.assertIs(old_rows, draft.weighings)
    def test_splits_combined_code_tare_and_reconciles_seven_columns(self):
        draft = WeightSlipDraft.model_validate(slip())
        _reconcile_template_rows(draft)
        self.assertEqual('1', draft.weighings[0].code)
        self.assertEqual(12.5, draft.weighings[0].tareWeight)
        self.assertEqual(100, draft.weighings[0].netWeight)
        self.assertEqual(30, draft.maleQuantity)
        self.assertEqual(60, draft.femaleQuantity)
        self.assertEqual(90, draft.quantity)
        self.assertEqual(180, draft.totalWeight)
        self.assertEqual(4, draft.totalCages)
        self.assertFalse(draft.warnings)
        self.assertIn('totalTareWeight', draft.model_dump(mode='json'))

    def test_printed_twenty_two_row_numbers_do_not_become_sales(self):
        rows = [{'code': f'{index} / ................'} for index in range(1, 23)]
        draft = WeightSlipDraft(isWeightSlip=True, hasGenderColumns=True, weighings=rows)
        _reconcile_template_rows(draft)
        self.assertEqual([], draft.weighings)
        for field in ('quantity', 'totalWeight', 'maleQuantity', 'femaleQuantity', 'totalCages'):
            self.assertIsNone(getattr(draft, field))

    def test_derives_total_birds_from_two_sex_counts_without_double_counting(self):
        draft = WeightSlipDraft.model_validate(slip(quantity=None, weighings=[{
            'code': 1, 'maleQuantity': 20, 'femaleQuantity': 30, 'netWeight': 100,
        }], totalWeight=100))
        _reconcile_template_rows(draft)
        self.assertEqual(50, draft.quantity)
        self.assertEqual(20, draft.maleQuantity)
        self.assertEqual(30, draft.femaleQuantity)

    def test_does_not_infer_birds_from_cages_or_unknown_gender_cells(self):
        draft = WeightSlipDraft.model_validate(slip(quantity=None, totalWeight=None, weighings=[{
            'code': '1 / 10', 'cages': 10, 'grossWeight': 100,
        }]))
        _reconcile_template_rows(draft)
        self.assertEqual(90, draft.totalWeight)
        self.assertIsNone(draft.quantity)
        self.assertIsNone(draft.maleQuantity)
        self.assertIsNone(draft.femaleQuantity)
        self.assertIn('maleQuantity', draft.reviewFields)

    def test_partial_gender_reading_is_not_turned_into_a_guessed_distribution(self):
        draft = WeightSlipDraft.model_validate(slip(weighings=[], maleQuantity=30, femaleQuantity=None))
        _reconcile_template_rows(draft)
        self.assertEqual(30, draft.maleQuantity)
        self.assertIsNone(draft.femaleQuantity)
        self.assertIn('femaleQuantity', draft.reviewFields)

    def test_explicit_all_male_count_proves_female_count_is_zero(self):
        draft = WeightSlipDraft.model_validate(slip(weighings=[], maleQuantity=90, femaleQuantity=None))
        _reconcile_template_rows(draft)
        self.assertEqual(0, draft.femaleQuantity)

    def test_conflicting_sex_totals_are_cleared_instead_of_used_for_stock(self):
        raw = slip()
        raw['weighings'][0]['maleQuantity'] = 21
        draft = WeightSlipDraft.model_validate(raw)
        _reconcile_template_rows(draft)
        self.assertIsNone(draft.maleQuantity)
        self.assertIsNone(draft.femaleQuantity)
        self.assertIn('weighings', draft.reviewFields)
        self.assertTrue(any('cộng số mái' in message for message in draft.warnings))

    def test_ambiguous_or_conflicting_combined_tare_is_not_guessed(self):
        for raw in ({'code': '1 / 12?5'}, {'code': '1 / 12,5', 'tareWeight': 15}):
            row = Weighing.model_validate(raw)
            self.assertIsNone(row.tareWeight)
            self.assertIn('tareWeight', row.reviewFields)

    def test_vietnamese_decimals_and_integer_counts_are_not_rounded(self):
        self.assertEqual(12.345, _parse_vn_number('12,345'))
        self.assertEqual(1234, _parse_vn_number('1.234', as_int=True, single_dot3_as_thousands=True))
        self.assertIsNone(_parse_vn_number('1,5', as_int=True))
        self.assertIsNone(_parse_vn_number(1.5, as_int=True))
        self.assertIsNone(_parse_vn_number('1 / 12,5'))
        self.assertIsNone(_parse_vn_number('20 trống 30 mái', as_int=True))
        self.assertEqual(58000, _parse_vn_number('58.000 đ/kg', single_dot3_as_thousands=True))
        self.assertEqual(1234, _parse_vn_number('1 234', as_int=True, single_dot3_as_thousands=True))

    def test_invalid_gross_tare_is_marked_and_does_not_produce_negative_net(self):
        draft = WeightSlipDraft.model_validate(slip(totalWeight=None, weighings=[{'code': '1 / 12,5', 'grossWeight': 10}]))
        _reconcile_template_rows(draft)
        self.assertIsNone(draft.weighings[0].netWeight)
        self.assertIn('totalWeight', draft.reviewFields)


class SalesTemplateV2ExtractionTests(unittest.IsolatedAsyncioTestCase):
    async def test_verification_path_reads_row_genders_and_recovers_missing_primary_cells(self):
        raw = slip()
        for row in raw['weighings']:
            row['maleQuantity'] = None
            row['femaleQuantity'] = None
        draft = WeightSlipDraft.model_validate(raw)
        _reconcile_template_rows(draft)
        response = httpx.Response(200, request=httpx.Request('POST', 'https://example.test'), json={
            'choices': [{'message': {'content': json.dumps(slip())}}],
        })
        post = AsyncMock(return_value=response)
        with patch('app.services.weight_slip_ocr._post_openai', post):
            self.assertTrue(await _verify_handwriting(draft, [('TABLE', b'image')], time.perf_counter()))
        self.assertEqual([(20, 30), (10, 30)], [(row.maleQuantity, row.femaleQuantity) for row in draft.weighings])
        self.assertNotIn('maleQuantity', draft.reviewFields)
        self.assertIn('ROW BY ROW', post.call_args.args[0]['messages'][0]['content'][0]['text'])

    async def test_real_extraction_path_exposes_counts_rows_and_net_summary(self):
        buffer = io.BytesIO()
        Image.new('RGB', (20, 20), 'white').save(buffer, 'PNG')
        response = httpx.Response(200, request=httpx.Request('POST', 'https://example.test'), json={
            'choices': [{'message': {'content': json.dumps(slip())}}],
        })
        post = AsyncMock(return_value=response)
        with patch('app.services.weight_slip_ocr.settings.OPENAI_API_KEY', 'test-only'), patch('app.services.weight_slip_ocr._post_openai', post):
            result = await extract_weight_slip(buffer.getvalue(), 'image/png')
        self.assertEqual((30, 60, 90), (result['maleQuantity'], result['femaleQuantity'], result['quantity']))
        self.assertEqual(180, result['totalWeight'])
        self.assertEqual(22.5, result['totalTareWeight'])
        self.assertEqual(1, post.await_count)
        self.assertIn('Mã cân / Trọng lượng bì', PROMPT)
        self.assertIn('NEVER convert cages to bird count', PROMPT)


if __name__ == '__main__':
    unittest.main()
