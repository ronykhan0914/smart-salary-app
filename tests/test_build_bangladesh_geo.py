import csv, json, tempfile, unittest
from pathlib import Path
from tools.build_bangladesh_geo import merge

class GeoMergeTest(unittest.TestCase):
    def test_hierarchy_and_composite_village_keys(self):
        with tempfile.TemporaryDirectory() as td:
            root=Path(td)
            geo=[{"name":"Dhaka","bn_name":"ঢাকা","districts":[{"name":"Gazipur","bn_name":"গাজীপুর","upazilas":[{"name":"Sreepur","bn_name":"শ্রীপুর","unions":[{"name":"Maona","bn_name":"মাওনা"}]}]}]}]
            gp=root/"geo.json"; gp.write_text(json.dumps(geo,ensure_ascii=False),encoding="utf-8")
            cp=root/"source.csv"
            rows=[
                ["Dhaka","Gazipur","Sreepur","Maona","Village A","001","01"],
                ["Dhaka","Gazipur","Sreepur","Maona","Village A","001","01"],
                ["Dhaka","Gazipur","Sreepur","Maona","Village A","002","01"],
            ]
            with cp.open("w",encoding="utf-8",newline="") as f:
                w=csv.writer(f); w.writerow(["division","district","upazila","union","village","mouza_code","village_code"]); w.writerows(rows)
            out=root/"out.json"; merge(cp,gp,out)
            result=json.loads(out.read_text(encoding="utf-8"))
            villages=result[0]["districts"][0]["upazilas"][0]["unions"][0]["villages"]
            self.assertEqual(len(villages),2)
            self.assertEqual(villages[0]["bn_name"],"Village A")
            self.assertEqual({x["mouza_code"] for x in villages},{"001","002"})

if __name__=="__main__": unittest.main()
