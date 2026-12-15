#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Merge BBS-style village/mouza CSV rows into the app's existing bangladesh-geo.json.

The source CSV must contain administrative names and a village name. Codes are
preserved when present. Existing app schema (root array, name/bn_name,
districts/upazilas/unions) is intentionally retained.
"""
from __future__ import annotations
import argparse, csv, json, re, sys, unicodedata
from difflib import SequenceMatcher
from collections import defaultdict
from pathlib import Path

ALIASES = {
 "division": ("division","division_name","divisionname","বিভাগ"),
 "district": ("district","zilla","zila","district_name","জেলা"),
 "upazila": ("upazila","upazilla","thana","upazila_name","উপজেলা","থানা"),
 "union": ("union","union_name","unionward","union_ward","ইউনিয়ন","ইউনিয়ন"),
 "village": ("village_bn","village_name_bn","village","village_name","village/mohalla","village_mohalla","গ্রাম","গ্রামের নাম"),
 "village_en": ("village_en","village_name_en","village_english"),
 "mouza": ("mouza","mauza","mouza_name","mauza_name","মৌজা"),
 "division_code": ("division_code","div_code","divcode","বিভাগ কোড"),
 "district_code": ("district_code","zilla_code","zila_code","জেলা কোড"),
 "upazila_code": ("upazila_code","upazilla_code","thana_code","উপজেলা কোড"),
 "union_code": ("union_code","unionward_code","ইউনিয়ন কোড","ইউনিয়ন কোড"),
 "mouza_code": ("mouza_code","mauza_code","jl_no","mouza_jl"),
 "village_code": ("village_code","villagecode","vl_code","গ্রাম কোড"),
}

NAME_EQUIVALENTS = {
    # BBS Census 2022 spellings -> spellings already used by the app's geo JSON.
    "barishal": "barisal",
    "chattogram": "chattagram",
    "cumilla": "comilla",
    "jashore": "jessore",
    "bogura": "bogra",
    "moulvibazar": "maulvibazar",
    "netrakona": "netrokona",
    "jhalokati": "jhalakathi",
    "rayganj": "raigonj",
    "pirganj": "pirgonj",
    "mahadebpur": "mohadevpur",
    "matlabuttar": "matlabnorth",
    "shibalay": "shibaloy",
    "ashashuni": "assasuni",
    "roumari": "rowmari",
    "singair": "singiar",
    "paikgachha": "paikgasa",
    "fulpur": "phulpur",
    "dhunat": "dhunot",
    "sadardakkhin": "sadarsouth",
    "adarshasadar": "comillasadar",
    "manoharganj": "monohargonj",
    "mahalchhari": "mohalchari",
    "mohanganj": "mohongonj",
    "chouhali": "chauhali",
    "gazaria": "gajaria",
    "mohanpur": "mohonpur",
    "ishwardi": "ishurdi",
    "lakkhichhari": "laxmichhari",
    "nesarabad(swarupkathi)": "nesarabad",
    "atgharia": "atghoria",
    "hijla": "hizla",
    "gaurnadi": "gournadi",
    "ujirpur": "wazirpur",
    "barishalsadar(kotwali)": "barisalsadar",
    "nakla": "nokla",
    "matlabdakkhin": "matlabsouth",
    "senbag": "senbug",
    "dacope": "dakop",
    "fulchhari": "phulchari",
    "shayestaganj": "shaistaganj",
    "dighalia": "digholia",
    "taraganj": "taragonj",
    "saidpur": "syedpur",
    "phultala": "fultola",
    "karnaphuli": "karnafuli",
}

def norm(s):
    s = unicodedata.normalize("NFKC", str(s or "")).strip().casefold()
    key = re.sub(r"[\s\u200c\u200d._-]+", "", s)
    return NAME_EQUIVALENTS.get(key, key)
def exact_match(nodes, name):
    """Match a bilingual registry name only when exactly one node agrees."""
    if not isinstance(name, dict):
        return None, "missing_name"
    wanted = {norm(name.get("en")), norm(name.get("bn"))} - {""}
    if not wanted:
        return None, "missing_name"
    matches = []
    for node in nodes or []:
        keys = node_names(node)
        if keys & wanted:
            matches.append(node)
    if len(matches) == 1:
        return matches[0], "matched"
    return None, "ambiguous" if matches else "unmatched"


def app_village_node(english, bangla="", source_key=""):
    """Create a truthful app village object without inventing a Bengali label."""
    english = str(english or "").strip()
    bangla = str(bangla or "").strip()
    label = english or bangla
    if not label:
        raise ValueError("A village needs a source-provided English or Bengali name")
    item = {"name": label}
    if bangla:
        item["bn_name"] = bangla
    if source_key:
        item["source_key"] = str(source_key)
    return item


def pick(row, key):
    lookup = {norm(k): v for k, v in row.items() if k is not None}
    for alias in ALIASES[key]:
        value = lookup.get(norm(alias))
        if value is not None and str(value).strip():
            return str(value).strip()
    return ""

def node_names(node):
    return {norm(node.get(k)) for k in ('name', 'bn_name') if node.get(k)}

def resolve(nodes, lookup, name, threshold):
    key = norm(name)
    if key in lookup:
        return lookup[key], "exact"
    ranked = []
    for node in nodes:
        score = max((SequenceMatcher(None, key, candidate).ratio()
                     for candidate in node_names(node)), default=0)
        ranked.append((score, node))
    ranked.sort(key=lambda item: item[0], reverse=True)
    if ranked and ranked[0][0] >= threshold:
        runner_up = ranked[1][0] if len(ranked) > 1 else 0
        if ranked[0][0] - runner_up >= 0.08:
            return ranked[0][1], "fuzzy"
    return None, "unmatched"
def index(nodes):
    result = {}
    for node in nodes:
        for key in node_names(node):
            result.setdefault(key, node)
    return result

def merge(csv_path: Path, geo_path: Path, out_path: Path):
    data = json.loads(geo_path.read_text(encoding="utf-8-sig"))
    if not isinstance(data, list):
        raise ValueError("Expected existing app schema: root JSON array")
    divisions = index(data)
    district_indexes = {}
    upazila_indexes = {}
    union_indexes = {}
    for d in data:
        district_indexes[id(d)] = index(d.get("districts", []))
        for z in d.get("districts", []):
            upazila_indexes[id(z)] = index(z.get("upazilas", []))
            for u in z.get("upazilas", []):
                union_indexes[id(u)] = index(u.get("unions", []))

    seen, warnings = set(), []
    stats = defaultdict(int)
    with csv_path.open("r", encoding="utf-8-sig", newline="") as f:
        reader = csv.DictReader(f)
        if not reader.fieldnames:
            raise ValueError("CSV header row is missing")
        required = ("division","district","upazila","union","village")
        missing = [k for k in required if not any(norm(a) in {norm(h) for h in reader.fieldnames} for a in ALIASES[k])]
        if missing:
            raise ValueError("Missing required columns: " + ", ".join(missing))
        for line, row in enumerate(reader, start=2):
            stats["rows"] += 1
            names = {k: pick(row,k) for k in required}
            if not all(names.values()):
                stats["incomplete"] += 1
                warnings.append(f"line {line}: missing administrative/village name")
                continue
            # Municipal/city wards are not rural unions; never attach them to a union.
            if names["union"].casefold().startswith(("ward no", "ward-")):
                stats["non_union_wards"] += 1
                continue

            d, dm = resolve(data, divisions, names["division"], 0.95)
            z_nodes = d.get("districts", []) if d else []
            z, zm = resolve(z_nodes, district_indexes.get(id(d), {}), names["district"], 0.88) if d else (None, "unmatched")
            u_nodes = z.get("upazilas", []) if z else []
            u, um = resolve(u_nodes, upazila_indexes.get(id(z), {}), names["upazila"], 0.88) if z else (None, "unmatched")
            un_nodes = u.get("unions", []) if u else []
            un, unm = resolve(un_nodes, union_indexes.get(id(u), {}), names["union"], 0.90) if u else (None, "unmatched")
            for level, mode in (("division", dm), ("district", zm), ("upazila", um), ("union", unm)):
                if mode == "fuzzy":
                    stats[f"{level}_fuzzy_matches"] += 1
            if not un:
                stats["unmatched"] += 1
                warnings.append(f"line {line}: parent not found: {' / '.join(names[k] for k in required[:4])}")
                continue
            village_bn, mouza = names["village"], pick(row,"mouza")
            village_en = pick(row,"village_en")
            vc, mc = pick(row,"village_code"), pick(row,"mouza_code")
            # Codes are only unique within their parent hierarchy/mouza.
            parents = tuple(norm(node.get("name") or node.get("bn_name")) for node in (d, z, u, un))
            key = (*parents, norm(mc or mouza), norm(vc or names["village"]))
            arr = un.setdefault('villages', [])
            if not isinstance(arr, list):
                raise ValueError('Union villages field is not an array')
            # Existing records are loaded into the identity set for idempotent reruns.
            for old in arr:
                if isinstance(old, dict):
                    seen.add((*parents, norm(old.get('mouza_code') or old.get('mouza_name')),
                              norm(old.get('village_code') or old.get('bn_name') or old.get('name'))))
                else:
                    seen.add((*parents, '', norm(old)))
            if key in seen:
                stats['duplicates'] += 1
                continue
            seen.add(key)
            item = {'name': village_en or village_bn, 'bn_name': village_bn}
            if mouza: item["mouza_name"] = mouza
            if mc: item["mouza_code"] = mc
            if vc: item["village_code"] = vc
            # Preserve a separately supplied English name if CSV has one.
            en = pick(row,"village_en")
            if en: item["name"] = en
            arr.append(item)
            stats["villages_added"] += 1

    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(data, ensure_ascii=False, separators=(",",":"))+"\n", encoding="utf-8")
    report = {k: stats[k] for k in ("rows","villages_added","duplicates","unmatched","incomplete",
                                      "non_union_wards","district_fuzzy_matches",
                                      "upazila_fuzzy_matches","union_fuzzy_matches")}
    print(json.dumps({"output":str(out_path),"report":report,"warnings":warnings[:50]},ensure_ascii=False,indent=2))
    if stats["villages_added"] == 0:
        raise SystemExit("No villages merged; output is not a usable village dataset.")

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--csv",required=True,type=Path,help="BBS/GIS CSV source")
    p.add_argument("--geo",default=Path("bangladesh-geo.json"),type=Path)
    p.add_argument("--out",default=Path("bangladesh-geo.json"),type=Path)
    a=p.parse_args()
    merge(a.csv,a.geo,a.out)

if __name__ == "__main__":
    main()
