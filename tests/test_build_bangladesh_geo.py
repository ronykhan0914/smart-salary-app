import csv, json, tempfile, unittest
from pathlib import Path
from tools.build_bangladesh_geo import merge

class GeoMergeTest(unittest.TestCase):
    def run_merge(self, geo, rows):
        td = tempfile.TemporaryDirectory()
        root = Path(td.name)
        gp, cp, out = root/"geo.json", root/"source.csv", root/"out.json"
        gp.write_text(json.dumps(geo, ensure_ascii=False), encoding="utf-8")
        with cp.open("w", encoding="utf-8", newline="") as f:
            w = csv.DictWriter(f, fieldnames=list(rows[0]))
            w.writeheader()
            w.writerows(rows)
        try:
            merge(cp, gp, out)
        except SystemExit:
            pass  # Zero-row/zero-match fixtures still produce a diagnostic output file.
        return td, json.loads(out.read_text(encoding="utf-8"))

    def test_hierarchy_and_composite_village_keys(self):
        geo=[{"name":"Dhaka","bn_name":"ঢাকা","districts":[{"name":"Gazipur","bn_name":"গাজীপুর","upazilas":[{"name":"Sreepur","bn_name":"শ্রীপুর","unions":[{"name":"Maona","bn_name":"মাওনা"}]}]}]}]
        rows=[
            {"division":"Dhaka","district":"Gazipur","upazila":"Sreepur","union":"Maona","village":"Village A","mouza_code":"001","village_code":"01"},
            {"division":"Dhaka","district":"Gazipur","upazila":"Sreepur","union":"Maona","village":"Village A","mouza_code":"001","village_code":"01"},
            {"division":"Dhaka","district":"Gazipur","upazila":"Sreepur","union":"Maona","village":"Village A","mouza_code":"002","village_code":"01"},
        ]
        td, result = self.run_merge(geo, rows); self.addCleanup(td.cleanup)
        villages=result[0]["districts"][0]["upazilas"][0]["unions"][0]["villages"]
        self.assertEqual(len(villages),2)
        self.assertEqual(villages[0]["bn_name"],"Village A")
        self.assertEqual({x["mouza_code"] for x in villages},{"001","002"})

    def test_division_alias_and_high_confidence_name_match(self):
        geo=[{"name":"Barisal","districts":[{"name":"Rangamati","upazilas":[{"name":"Baghaichari","unions":[{"name":"Baghaichari"}]}]}]}]
        rows=[{"division":"Barishal","district":"Rangamati","upazila":"Baghaichhari","union":"Baghaichhari","village":"Village B","mouza_code":"010","village_code":"002"}]
        td, result = self.run_merge(geo, rows); self.addCleanup(td.cleanup)
        village=result[0]["districts"][0]["upazilas"][0]["unions"][0]["villages"][0]
        self.assertEqual(village["bn_name"],"Village B")

    def test_non_union_ward_is_not_misattached(self):
        geo=[{"name":"Dhaka","districts":[{"name":"Gazipur","upazilas":[{"name":"Kaliakair","unions":[{"name":"Mouchak"}]}]}]}]
        rows=[{"division":"Dhaka","district":"Gazipur","upazila":"Kaliakair","union":"Ward No. 01","village":"Ward entry"}]
        td, result = self.run_merge(geo, rows); self.addCleanup(td.cleanup)
        self.assertFalse(result[0]["districts"][0]["upazilas"][0]["unions"][0].get("villages"))

    def test_ambiguous_upazila_name_is_not_guessed(self):
        geo=[{"name":"Dhaka","districts":[{"name":"Dhaka","upazilas":[{"name":"Dhamrai","unions":[]},{"name":"Dohar","unions":[]}]}]}]
        rows=[{"division":"Dhaka","district":"Dhaka","upazila":"Kotwali","union":"Kotwali","village":"Unknown"}]
        td, result = self.run_merge(geo, rows); self.addCleanup(td.cleanup)
        self.assertFalse(result[0]["districts"][0]["upazilas"][0].get("villages"))

class AppVillageDataTest(unittest.TestCase):
    def test_committed_villages_are_unique_and_visible_in_union_picker(self):
        root = Path(__file__).resolve().parents[1]
        geo = json.loads((root / "bangladesh-geo.json").read_text(encoding="utf-8"))
        unions = [
            union
            for division in geo
            for district in division.get("districts", [])
            for upazila in district.get("upazilas", [])
            for union in upazila.get("unions", [])
        ]
        villages = [v for union in unions for v in union.get("villages", [])]
        keys = [v.get("source_key") for v in villages]

        self.assertEqual((len(geo), sum(len(d.get("districts", [])) for d in geo)), (8, 64))
        self.assertEqual(len(unions), 4540)
        self.assertEqual(len(villages), 69723)
        self.assertEqual(sum(bool(u.get("villages")) for u in unions), 3558)
        self.assertEqual(len(set(keys)), len(villages))
        self.assertTrue(all(isinstance(v.get("name"), str) and v["name"].strip() for v in villages))
        self.assertTrue(all(v.get("source_key") for v in villages))
        self.assertEqual(sum(bool(v.get("bn_name")) for v in villages), 0)

        module = (root / "namaz-module.js").read_text(encoding="utf-8")
        self.assertIn("villageList=(selectedUnion?.villages||selectedUnion?.areas||[])", module)
        self.assertIn("villageNames=villageList.map", module)
        self.assertIn('id="nmVillageOptions"', module)
        self.assertIn('id="nmVillage" list="nmVillageOptions"', module)


if __name__=="__main__": unittest.main()
