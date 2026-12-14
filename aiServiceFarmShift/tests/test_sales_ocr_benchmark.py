import unittest
from eval.run_sales_ocr_benchmark import FIELDS, compare_record, equal


class SalesOcrBenchmarkTests(unittest.TestCase):
    def expected(self):
        data = {label: 0 for label, _ in FIELDS.values()}
        data.update({"SĐT khách": "0987652431", "Tổng số con": 115, "Trống (con)": 115,
                     "Cân thực tế (kg)": 348, "Đơn giá (đ/kg)": 88000,
                     "Tổng thành tiền (VNĐ)": 30624000, "Số mã cân": 0})
        return data

    def result(self):
        gold = self.expected()
        return {key: gold[label] for key, (label, _) in FIELDS.items()}

    def test_customer_and_date_do_not_affect_numeric_grade(self):
        result = {**self.result(), "customer": None, "date": "1900-01-01"}
        grade = compare_record(self.expected(), {"success": True, "result": result})
        self.assertEqual(10, grade["matched_fields"])
        self.assertTrue(grade["all_numeric_phone_match"])
        self.assertTrue(grade["core_match"])

    def test_unknown_is_not_zero_and_reviews_are_not_discarded(self):
        result = {**self.result(), "femaleQuantity": None, "reviewFields": ["femaleQuantity", "date"]}
        grade = compare_record(self.expected(), {"success": True, "result": result})
        self.assertEqual(9, grade["matched_fields"])
        self.assertFalse(grade["all_numeric_phone_match"])
        self.assertEqual(["femaleQuantity"], grade["numeric_review_fields"])

    def test_failed_provider_result_cannot_score_as_correct_empty_data(self):
        grade = compare_record(self.expected(), {"success": False})
        self.assertEqual(0, grade["matched_fields"])
        self.assertFalse(grade["weighing_count_match"])
        self.assertFalse(grade["core_match"])

    def test_phone_format_is_normalized_but_digits_and_units_remain_strict(self):
        self.assertTrue(equal("phone", "+84 987 652 431", "0987652431"))
        self.assertFalse(equal("phone", "0989652431", "0987652431"))
        self.assertTrue(equal("totalWeight", 348.001, 348))
        self.assertFalse(equal("totalWeight", 348.002, 348))
        self.assertFalse(equal("quantity", 115.001, 115))
        self.assertFalse(equal("totalAmount", None, 0))
