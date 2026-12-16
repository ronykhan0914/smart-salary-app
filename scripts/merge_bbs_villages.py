#!/usr/bin/env python3
"""Merge BBS/GIS administrative CSV records into Smart Salary's geo JSON.

The app's existing schema is preserved: divisions[].districts[].upazilas[].unions[].
Only explicit village-name columns populate union.villages. Mouza-only records are
not silently relabelled as villages.
"""
from __future__ import annotations
import argparse
import csv
import json
import re
import sys
from pathlib import Path


def norm(value: object) -> str:
    return re.sub(r"[^\w\u0980-\u09ff]", "", str(value or "")).casefold()


def pick(row: dict, *keys: str) -> str:
    lookup = {norm(k): str(v or "").strip() for k, v in row.items() if k}
    for key in keys:
        value = lookup.get(norm(key), "")
        if value:
            return value
    return ""


def match(items: list, name: str, code: str = ""):
    wanted_name, wanted_code = norm(name), norm(code)
    for item in items:
        if not isinstance(item, dict):
            continue
        names = {norm(item.get("name")), norm(item.get("bn_name"))}
        codes = {norm(item.get(k)) for k in ("code", "bbs_code", "geocode", "id")}
        if (wanted_code and wanted_code in codes) or (wanted_name and wanted_name in names):
            return item
    return None


def merge(geo: list, rows: list[dict]) -> dict:
    added = unmatched = skipped_no_village = duplicate = 0
    seen = set()
    for row in rows:
        division = pick(row, "division", "division_name", "division_bn", "division_en")
        district = pick(row, "district", "zilla", "district_name", "district_bn", "district_en")
        upazila = pick(row, "upazila", "upazilla", "thana", "upazila_name", "upazila_bn", "upazila_en")
        union = pick(row, "union", "union_name", "union_bn", "union_en", "ward")
        village = pick(row, "village", "village_name", "village_bn", "village_en", "gram", "gram_name")
        if not village:
            skipped_no_village += 1
            continue

        dcode = pick(row, "division_code", "division_geocode")
        zcode = pick(row, "district_code", "zilla_code", "district_geocode")
        ucode = pick(row, "upazila_code", "upazilla_code", "upazila_geocode")
        uncode = pick(row, "union_code", "union_geocode")
        d = match(geo, division, dcode)
        z = match(d.get("districts", []) if d else [], district, zcode)
        u = match(z.get("upazilas", []) if z else [], upazila, ucode)
        un = match(u.get("unions", []) if u else [], union, uncode)
        if not un:
            unmatched += 1
            continue

        vcode = pick(row, "village_code", "village_geocode", "village_id")
        mouza_code = pick(row, "mouza_code", "mauza_code")
        key = (norm(uncode), norm(division), norm(district), norm(upazila),
               norm(union), norm(vcode), norm(mouza_code), norm(village))
        if key in seen:
            duplicate += 1
            continue
        seen.add(key)

        villages = un.setdefault("villages", [])
        if not isinstance(villages, list):
            raise ValueError(f"Union {union!r} has non-list villages field")
        existing = {
            norm(v if isinstance(v, str) else (v.get("bn_name") or v.get("name", "")))
            for v in villages if isinstance(v, (str, dict))
        }
        if norm(village) in existing:
            duplicate += 1
            continue
        item = {"name": village, "bn_name": village}
        if vcode:
            item["bbs_code"] = vcode
        if mouza_code:
            item["mouza_code"] = mouza_code
        villages.append(item)
        added += 1
    return {"rows_read": len(rows), "villages_added": added,
            "unmatched_parent_rows": unmatched, "rows_without_explicit_village": skipped_no_village,
            "duplicates_skipped": duplicate}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("geo_json")
    parser.add_argument("csv_file")
    parser.add_argument("-o", "--output", default="bangladesh-geo.enriched.json")
    args = parser.parse_args()
    geo = json.loads(Path(args.geo_json).read_text(encoding="utf-8"))
    if isinstance(geo, dict):
        geo = geo.get("divisions", [])
    if not isinstance(geo, list):
        sys.exit("ERROR: geo JSON must be a division array or an object with divisions[]")
    with open(args.csv_file, encoding="utf-8-sig", newline="") as stream:
        rows = list(csv.DictReader(stream))
    if not rows:
        sys.exit("ERROR: CSV has no data rows")
    report = merge(geo, rows)
    report["output"] = args.output
    Path(args.output).write_text(json.dumps(geo, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))
    if report["villages_added"] == 0:
        sys.exit("ERROR: no villages merged; verify CSV contains explicit village names and matching parent codes/names")


if __name__ == "__main__":
    main()
