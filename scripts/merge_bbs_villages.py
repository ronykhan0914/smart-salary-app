#!/usr/bin/env python3
"""Merge BBS geocode CSV rows (division..village) into Smart Salary's existing geo JSON.

Usage:
  python scripts/merge_bbs_villages.py bangladesh-geo.json bbs_geocode.csv -o bangladesh-geo.enriched.json
CSV must contain division,district,upazila,union and village (or mouza/village).
Names are matched against existing bn_name/name; no administrative nodes are fabricated.
"""
import argparse, csv, json, re, sys
from pathlib import Path

def norm(value):
    return re.sub(r"[^\w\u0980-\u09ff]", "", str(value or "")).casefold()

def pick(row, *keys):
    lookup={norm(k): (v or "").strip() for k,v in row.items() if k}
    for key in keys:
        value=lookup.get(norm(key), "")
        if value: return value
    return ""

def match(items, name):
    key=norm(name)
    return next((x for x in items if key and key in {norm(x.get("name")),norm(x.get("bn_name"))}), None)

def main():
    p=argparse.ArgumentParser()
    p.add_argument("geo_json"); p.add_argument("csv_file"); p.add_argument("-o","--output",default="bangladesh-geo.enriched.json")
    a=p.parse_args()
    geo=json.loads(Path(a.geo_json).read_text(encoding="utf-8"))
    if isinstance(geo,dict): geo=geo.get("divisions",[])
    with open(a.csv_file,encoding="utf-8-sig",newline="") as f:
        rows=list(csv.DictReader(f))
    if not rows: sys.exit("ERROR: CSV has no data rows")
    added=0; unmatched=0; seen=set()
    for row in rows:
        division=pick(row,"division","division_name","division_bn")
        district=pick(row,"district","zilla","district_name","district_bn")
        upazila=pick(row,"upazila","upazilla","thana","upazila_name","upazila_bn")
        union=pick(row,"union","union_name","union_bn","ward")
        village=pick(row,"village","village_name","village_bn","mouza","mouza_name","mauza","mauza_name")
        if not all((division,district,upazila,union,village)): continue
        d=match(geo,division); z=match(d.get("districts",[]) if d else [],district)
        u=match(z.get("upazilas",[]) if z else [],upazila); un=match(u.get("unions",[]) if u else [],union)
        if not un: unmatched+=1; continue
        village_code=pick(row,"village_code","village_geocode","mouza_code","mauza_code","geocode","code")
        parent_code=pick(row,"union_code","union_geocode")
        key=(norm(division),norm(district),norm(upazila),norm(union),norm(village),norm(village_code),norm(parent_code))
        if key in seen: continue
        seen.add(key)
        arr=un.setdefault("villages",[])
        if not any(norm(v if isinstance(v,str) else (v.get("bn_name") or v.get("name"))) == norm(village) for v in arr): 
            arr.append({"name":village,"bn_name":village,"bbs_code":village_code} if village_code else village); added+=1
    Path(a.output).write_text(json.dumps(geo,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
    print(json.dumps({"rows_read":len(rows),"villages_added":added,"unmatched_parent_rows":unmatched,"output":a.output},ensure_ascii=False))
    if added==0: sys.exit("ERROR: no village rows merged; check CSV headers and parent-name spelling")

if __name__=="__main__": main()
