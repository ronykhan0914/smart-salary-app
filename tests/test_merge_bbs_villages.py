import unittest
from scripts.merge_bbs_villages import merge


class MergeBbsVillagesTests(unittest.TestCase):
    def setUp(self):
        self.geo = [{
            "name": "Dhaka", "bn_name": "ঢাকা", "code": "30",
            "districts": [{
                "name": "Gazipur", "bn_name": "গাজীপুর", "code": "33",
                "upazilas": [{
                    "name": "Kaliakair", "bn_name": "কালিয়াকৈর", "code": "12",
                    "unions": [{"name": "Mouchak", "bn_name": "মৌচাক", "code": "04"}]
                }]
            }]
        }]

    def test_adds_explicit_village_and_preserves_app_shape(self):
        report = merge(self.geo, [{
            "division": "ঢাকা", "district": "গাজীপুর", "upazila": "কালিয়াকৈর",
            "union": "মৌচাক", "village": "বড়ইবাড়ী", "village_code": "001"
        }])
        union = self.geo[0]["districts"][0]["upazilas"][0]["unions"][0]
        self.assertEqual(report["villages_added"], 1)
        self.assertEqual(union["villages"][0]["bn_name"], "বড়ইবাড়ী")
        self.assertEqual(union["villages"][0]["bbs_code"], "001")

    def test_deduplicates_same_village(self):
        row = {"division": "Dhaka", "district": "Gazipur", "upazila": "Kaliakair",
               "union": "Mouchak", "village": "Boroibari", "village_code": "001"}
        report = merge(self.geo, [row, row])
        self.assertEqual(report["villages_added"], 1)
        self.assertEqual(report["duplicates_skipped"], 1)

    def test_does_not_call_mouza_a_village(self):
        report = merge(self.geo, [{
            "division": "Dhaka", "district": "Gazipur", "upazila": "Kaliakair",
            "union": "Mouchak", "mouza": "Mouza only"
        }])
        self.assertEqual(report["villages_added"], 0)
        self.assertEqual(report["rows_without_explicit_village"], 1)

    def test_reports_unmatched_parent(self):
        report = merge(self.geo, [{
            "division": "Dhaka", "district": "Gazipur", "upazila": "Kaliakair",
            "union": "Unknown", "village": "Boroibari"
        }])
        self.assertEqual(report["unmatched_parent_rows"], 1)


if __name__ == "__main__":
    unittest.main()
