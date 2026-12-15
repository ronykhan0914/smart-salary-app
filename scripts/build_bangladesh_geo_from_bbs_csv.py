#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Merge BBS/GIS village-mouza CSV rows into Smart Salary bangladesh-geo.json.

The input must be an exported CSV table (UTF-8/UTF-8-SIG). It never invents
place names. Parent matching prefers official geocodes; normalized names are
only a fallback. Village identity includes both mouza and village codes.
"""
import argparse, csv, json, re, sys, unicodedata
from collections import Counter
from pathlib import Path

ALIASES = {
 "division_code": ["division_code","div_code","divn","division_geocode","division id"],
 "division": ["division","division_name","div_name","divn_name"],
 "district_code": ["district_code","zilla_code","zila","district_geocode"],
 "district": ["district","district_name","zilla_name","zila_name"],
 "upazila_code": ["upazila_code","upazilla_code","upza","upazila_geocode"],
 "upazila": ["upazila","upazilla","upazila_name","upazilla_name","upza_name"],
 "union_code": ["union_code","un_wr_cd","un_wr_cb","union_geocode"],
 "union": ["union","union_name","union_ward_name","un_name"],
 "mouza_code": ["mouza_code","mza_moh","mauza_code","mouza_geocode"],
 "mouza": ["mouza","mauza","mouza_name","mauza_name"],
 "village_code": ["village_code","vill","vill_code","village_geocode"],
 "village_en": ["village_name_en","name_english","village_en","vill_name_en"],
 "village_bn": ["village_name_bn","name_bangla","village_bn","vill_name_bn","village_name"],
}
def norm(s):
    s=unicodedata.normalize("NFKC", str(s or "")).strip().casefold()
    return re.sub(r"[^\w]+","",s, flags=re.UNICODE)
def code(s):
    s=str(s or "").strip()
    return re.sub(r"\.0$","",s)
def pick(row, key):
    for k in ALIASES[key]:
        if k in row and str(row[k] or "").strip(): return str(row[k]).strip()
    return ""
def read_rows(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        sample=f.read(8192); f.seek(0)
        try: dialect=csv.Sniffer().sniff(sample, delimiters=",;\t")
        except csv.Error: dialect=csv.excel
        reader=csv.DictReader(f,dialect=dialect)
        if not reader.fieldnames: raise ValueError("CSV header row missing")
        for raw in reader:
            row={norm(k):v for k,v in raw.items() if k}
            # retain common spelling variants as normalized keys
            yield row
def index_by_code(items, field):
    return {code(x.get(field)):x for x in items if code(x.get(field))}
def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--geo",required=True,help="Existing Smart Salary bangladesh-geo.json")
    ap.add_argument("--csv",required=True,help="BBS/GIS exported village CSV")
    ap.add_argument("--out",required=True,help="Output JSON path")
    ap.add_argument("--report",help="Optional JSON report path")
    a=ap.parse_args()
    geo=json.loads(Path(a.geo).read_text(encoding="utf-8"))
    if not isinstance(geo,list): raise ValueError("Expected app-compatible root JSON array")
    stats=Counter(); unmatched=[]; seen=set()
    div_idx=index_by_code(geo,"division_code")
    for row in read_rows(a.csv):
        stats["input_rows"]+=1
        # Geocode codes may not exist in the current app JSON; names remain fallback.
        def match(items, code_field, code_value, name):
            if code_value:
                hit=next((x for x in items if code(x.get(code_field))==code_value),None)
                if hit:return hit
            target=norm(name)
            return next((x for x in items if target and target in {norm(x.get("name")),norm(x.get("bn_name"))}),None)
        d=match(geo,"division_code",pick(row,"division_code"),pick(row,"division"))
        if not d: unmatched.append({"row":stats["input_rows"],"level":"division"}); continue
        districts=d.get("districts",[])
        z=match(districts,"district_code",pick(row,"district_code"),pick(row,"district"))
        if not z: unmatched.append({"row":stats["input_rows"],"level":"district"}); continue
        ups=z.get("upazilas",[])
        u=match(ups,"upazila_code",pick(row,"upazila_code"),pick(row,"upazila"))
        if not u: unmatched.append({"row":stats["input_rows"],"level":"upazila"}); continue
        unions=u.get("unions",[])
        un=match(unions,"union_code",pick(row,"union_code"),pick(row,"union"))
        if not un: unmatched.append({"row":stats["input_rows"],"level":"union"}); continue
        vbn=pick(row,"village_bn"); ven=pick(row,"village_en")
        if not (vbn or ven): stats["blank_village"]+=1; continue
        mc=code(pick(row,"mouza_code")); vc=code(pick(row,"village_code"))
        identity=(pick(row,"division_code"),pick(row,"district_code"),pick(row,"upazila_code"),pick(row,"union_code"),mc,vc,norm(vbn or ven))
        if identity in seen: stats["duplicates"]+=1; continue
        seen.add(identity)
        villages=un.setdefault("villages",[])
        villages.append({"name":ven or vbn,"bn_name":vbn or ven,"mouza_code":mc,"village_code":vc,
                         "mouza_name":pick(row,"mouza")})
        stats["villages_added"]+=1
    Path(a.out).write_text(json.dumps(geo,ensure_ascii=False,separators=(",",":"))+"\n",encoding="utf-8")
    report={"input_rows":stats["input_rows"],"villages_added":stats["villages_added"],
            "duplicates_skipped":stats["duplicates"],"blank_village_rows":stats["blank_village"],
            "unmatched_parent_rows":len(unmatched),"unmatched_examples":unmatched[:100]}
    if a.report: Path(a.report).write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print(json.dumps(report,ensure_ascii=False,indent=2))
    if unmatched: sys.exit(2)
if __name__=="__main__": main()
