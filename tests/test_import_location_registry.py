import unittest

from tools.import_location_registry import merge_registry


class RegistryImportTests(unittest.TestCase):
    def setUp(self):
        self.geo = [{
            "name": "Dhaka", "bn_name": "ঢাকা", "districts": [{
                "name": "Gazipur", "bn_name": "গাজীপুর", "upazilas": [{
                    "name": "Kaliakair", "bn_name": "কালিয়াকৈর", "unions": [{
                        "name": "Mouchak", "bn_name": "মৌচাক"
                    }]
                }]
            }]
        }]
        self.entities = {
            "divisions": [{"key": "division:30", "name": {"en": "Dhaka", "bn": "ঢাকা"}}],
            "zillas": [{"key": "zilla:3033", "name": {"en": "Gazipur", "bn": "গাজীপুর"},
                        "relations": {"divisionKey": "division:30"}}],
            "upazilas": [{"key": "upazila:303312", "name": {"en": "Kaliakair", "bn": "কালিয়াকৈর"},
                          "relations": {"zillaKey": "zilla:3033"}}],
            "unions": [{"key": "union:30331204", "name": {"en": "Mouchak", "bn": "মৌচাক"},
                        "relations": {"divisionKey": "division:30", "zillaKey": "zilla:3033",
                                      "administrativeArea": {"kind": "upazila", "key": "upazila:303312"}}}],
            "villages": [{
                "key": "village:30-33-12-04-01-001", "kind": "village",
                "name": {"en": "Boroibari", "bn": None},
                "bbsPublishedCodePath": ["30", "33", "12", "04", "01", "001"],
                "mauza": {"publishedCode": "01", "name": "Boroibari"},
                "relations": {"administrativeArea": {"kind": "upazila", "key": "upazila:303312"},
                              "localArea": {"kind": "union", "key": "union:30331204"}},
                "verificationStatus": "officially-verified-identity",
                "sourceRefs": ["bbs-phc-2022-community-series"]
            }]
        }

    def test_english_only_village_is_added_without_fake_bengali(self):
        report = merge_registry(self.geo, self.entities)
        village = self.geo[0]["districts"][0]["upazilas"][0]["unions"][0]["villages"][0]
        self.assertEqual(report["villages_added"], 1)
        self.assertEqual(village["name"], "Boroibari")
        self.assertNotIn("bn_name", village)
        self.assertEqual(village["mouza_code"], "01")

    def test_repeat_import_is_idempotent(self):
        merge_registry(self.geo, self.entities)
        report = merge_registry(self.geo, self.entities)
        self.assertEqual(report["villages_added"], 0)
        self.assertEqual(report["duplicate_villages_skipped"], 1)

    def test_non_union_local_areas_are_not_attached_to_a_union(self):
        row = dict(self.entities["villages"][0])
        row["key"] = "village:forest-1"
        row["relations"] = dict(row["relations"], localArea={"kind": "forest-range", "key": "forest:1"})
        self.entities["villages"] = [row]
        report = merge_registry(self.geo, self.entities)
        self.assertEqual(report["villages_added"], 0)
        self.assertEqual(report["non_union_local_area_records_skipped"], 1)

    def test_unmatched_parent_is_not_fuzzily_attached(self):
        self.entities["unions"][0]["name"]["en"] = "Mouchack"
        self.entities["unions"][0]["name"]["bn"] = None
        report = merge_registry(self.geo, self.entities)
        self.assertEqual(report["villages_added"], 0)
        self.assertEqual(report["registry_unions_unmatched"], 1)
        self.assertEqual(report["villages_under_unmatched_unions"], 1)


if __name__ == "__main__":
    unittest.main()
