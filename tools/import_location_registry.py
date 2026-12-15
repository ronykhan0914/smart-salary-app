#!/usr/bin/env python3
"""Import BBS 2022 village entities into the app's existing union hierarchy.

Only canonical village entities sourced from the BBS PHC 2022 Community Series
are considered. National Portal source observations are intentionally excluded:
their public pages may contain unrelated/personnel rows. Parent matching is
exact after the repository's documented spelling normalization; no fuzzy
parent assignment or invented Bengali translations are performed.
"""
from __future__ import annotations

import argparse
import json
from collections import Counter
from pathlib import Path

from tools.build_bangladesh_geo import norm


def _name_keys(value: dict | None) -> set[str]:
    if not isinstance(value, dict):
        return set()
    name = value.get("name") or {}
    if not isinstance(name, dict):
        return set()
    return {norm(name.get("en")), norm(name.get("bn"))} - {""}


def _match_exact(nodes: list, name: dict) -> tuple[dict | None, str]:
    wanted = _name_keys({"name": name})
    if not wanted:
        return None, "missing_name"
    matches = []
    for node in nodes or []:
        keys = {norm(node.get("name")), norm(node.get("bn_name"))} - {""}
        if keys & wanted:
            matches.append(node)
    if len(matches) == 1:
        return matches[0], "matched"
    return None, "ambiguous" if matches else "unmatched"


def _entity_index(records: list[dict]) -> dict[str, dict]:
    return {x["key"]: x for x in records if isinstance(x, dict) and x.get("key")}


def merge_registry(geo: list, entities: dict[str, list[dict]]) -> dict:
    divisions = _entity_index(entities.get("divisions", []))
    zillas = _entity_index(entities.get("zillas", []))
    upazilas = _entity_index(entities.get("upazilas", []))
    unions = _entity_index(entities.get("unions", []))
    villages = entities.get("villages", [])

    app_divisions = geo
    app_union_by_key: dict[str, dict] = {}
    stats = Counter()
    unmatched = []
    matched_registry_unions = set()

    for union_key, source_union in unions.items():
        rel = source_union.get("relations") or {}
        division_src = divisions.get(rel.get("divisionKey"))
        zilla_src = zillas.get(rel.get("zillaKey"))
        admin = rel.get("administrativeArea") or {}
        upazila_src = upazilas.get(admin.get("key"))
        if not (division_src and zilla_src and upazila_src):
            stats["unions_missing_source_parent"] += 1
            continue

        d, dm = _match_exact(app_divisions, division_src.get("name") or {})
        z, zm = _match_exact((d or {}).get("districts", []), zilla_src.get("name") or {}) if d else (None, "unmatched")
        u, um = _match_exact((z or {}).get("upazilas", []), upazila_src.get("name") or {}) if z else (None, "unmatched")
        un, unm = _match_exact((u or {}).get("unions", []), source_union.get("name") or {}) if u else (None, "unmatched")

        if un:
            app_union_by_key[union_key] = un
            matched_registry_unions.add(union_key)
            stats["registry_unions_matched"] += 1
        else:
            stats["registry_unions_unmatched"] += 1
            if len(unmatched) < 100:
                unmatched.append({
                    "union_key": union_key,
                    "division": (division_src.get("name") or {}).get("en"),
                    "zilla": (zilla_src.get("name") or {}).get("en"),
                    "upazila": (upazila_src.get("name") or {}).get("en"),
                    "union": (source_union.get("name") or {}).get("en"),
                    "match_status": "/".join([dm, zm, um, unm]),
                })

    for village in villages:
        if not isinstance(village, dict):
            stats["invalid_village_records"] += 1
            continue
        refs = village.get("sourceRefs") or []
        if "bbs-phc-2022-community-series" not in refs:
            stats["non_bbs_village_records_skipped"] += 1
            continue
        if village.get("verificationStatus") != "officially-verified-identity":
            stats["unverified_village_records_skipped"] += 1
            continue
        rel = village.get("relations") or {}
        local = rel.get("localArea") or {}
        if local.get("kind") != "union":
            stats["non_union_local_area_records_skipped"] += 1
            continue
        union_key = local.get("key")
        app_union = app_union_by_key.get(union_key)
        if not app_union:
            stats["villages_under_unmatched_unions"] += 1
            continue
        source_upazila_key = (unions.get(union_key, {}).get("relations", {}).get("administrativeArea") or {}).get("key")
        if (rel.get("administrativeArea") or {}).get("key") != source_upazila_key:
            stats["village_parent_conflicts"] += 1
            continue

        names = village.get("name") or {}
        english = str(names.get("en") or "").strip()
        bangla = str(names.get("bn") or "").strip()
        if not english and not bangla:
            stats["villages_without_any_name"] += 1
            continue

        source_key = village.get("key") or ""
        village_path = village.get("bbsPublishedCodePath") or []
        mauza = village.get("mauza") or {}
        item = {
            "name": english or bangla,
            "source_key": source_key,
            "source": "BBS Population and Housing Census 2022 — Community Series",
        }
        if bangla:
            item["bn_name"] = bangla
        if village_path:
            item["bbs_code_path"] = village_path
            item["bbs_code"] = village_path[-1]
        if mauza.get("name"):
            item["mouza_name"] = mauza["name"]
        if mauza.get("publishedCode"):
            item["mouza_code"] = mauza["publishedCode"]

        target = app_union.setdefault("villages", [])
        if not isinstance(target, list):
            raise ValueError(f"Union {app_union.get('name')!r} has a non-array villages field")
        if source_key and any(isinstance(old, dict) and old.get("source_key") == source_key for old in target):
            stats["duplicate_villages_skipped"] += 1
            continue
        target.append(item)
        stats["villages_added"] += 1
        if not bangla:
            stats["villages_without_bengali_name"] += 1

    return {
        "source": "BBS Population and Housing Census 2022 — Community Series",
        "source_snapshot": "Bangladesh Location Registry 2026.08.04 (derived export)",
        "source_registry_is_independent": True,
        "matching_policy": "exact administrative path after spelling normalization; no fuzzy matching",
        "source_union_count": len(unions),
        "app_union_count": sum(len(z.get("unions", [])) for d in geo for x in d.get("districts", []) for z in x.get("upazilas", [])),
        "registry_unions_matched": stats["registry_unions_matched"],
        "registry_unions_unmatched": stats["registry_unions_unmatched"],
        "villages_added": stats["villages_added"],
        "villages_without_bengali_name": stats["villages_without_bengali_name"],
        "duplicate_villages_skipped": stats["duplicate_villages_skipped"],
        "villages_under_unmatched_unions": stats["villages_under_unmatched_unions"],
        "non_union_local_area_records_skipped": stats["non_union_local_area_records_skipped"],
        "unverified_village_records_skipped": stats["unverified_village_records_skipped"],
        "non_bbs_village_records_skipped": stats["non_bbs_village_records_skipped"],
        "village_parent_conflicts": stats["village_parent_conflicts"],
        "villages_without_any_name": stats["villages_without_any_name"],
        "unmatched_union_examples": unmatched,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--geo", type=Path, default=Path("bangladesh-geo.json"))
    parser.add_argument("--registry", type=Path, required=True, help="Extracted registry root containing json/entities/")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()

    geo = json.loads(args.geo.read_text(encoding="utf-8-sig"))
    if not isinstance(geo, list):
        raise SystemExit("App geo file must retain its existing root-array schema")

    base = args.registry / "json" / "entities"
    entities = {
        key: json.loads((base / f"{filename}.json").read_text(encoding="utf-8"))["records"]
        for key, filename in (
            ("divisions", "divisions"),
            ("zillas", "zillas"),
            ("upazilas", "upazilas"),
            ("unions", "unions"),
            ("villages", "villages"),
        )
    }
    report = merge_registry(geo, entities)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(geo, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({k: v for k, v in report.items() if k != "unmatched_union_examples"}, ensure_ascii=False, indent=2))
    if report["villages_added"] == 0:
        raise SystemExit("No BBS villages were attached; inspect the parent-matching report")


if __name__ == "__main__":
    main()
