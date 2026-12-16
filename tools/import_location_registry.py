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
from collections import Counter, defaultdict
from pathlib import Path
from difflib import SequenceMatcher

from tools.build_bangladesh_geo import app_village_node, exact_match, norm


def _match_exact(nodes: list, name: dict) -> tuple[dict | None, str]:
    return exact_match(nodes, name)

def _name_similarity(source_name: dict, app_node: dict) -> float:
    source_values = [norm(source_name.get("en")), norm(source_name.get("bn"))]
    app_values = [norm(app_node.get("name")), norm(app_node.get("bn_name"))]
    scores = [
        SequenceMatcher(None, left, right).ratio()
        for left in source_values for right in app_values
        if left and right
    ]
    return max(scores, default=0.0)


def _entity_index(records: list[dict]) -> dict[str, dict]:
    return {x["key"]: x for x in records if isinstance(x, dict) and x.get("key")}


def merge_registry(geo: list, entities: dict[str, list[dict]]) -> dict:
    divisions = _entity_index(entities.get("divisions", []))
    zillas = _entity_index(entities.get("zillas", []))
    upazilas = _entity_index(entities.get("upazilas", []))
    unions = _entity_index(entities.get("unions", []))
    villages = entities.get("villages", [])

    app_divisions = geo
    candidate_app_union_by_key: dict[str, dict] = {}
    target_sources: dict[int, list[str]] = defaultdict(list)
    stats = Counter()
    unmatched = []
    ambiguous_examples = []
    union_match_methods: dict[str, str] = {}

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

        match_method = "exact_path"
        if not un and d and z and not u:
            district_union_matches = []
            upazila_scores = [
                (_name_similarity(upazila_src.get("name") or {}, app_upazila), app_upazila)
                for app_upazila in (z.get("upazilas") or [])
            ]
            upazila_scores.sort(key=lambda item: item[0], reverse=True)
            for app_upazila in (z.get("upazilas") or []):
                for app_union in (app_upazila.get("unions") or []):
                    exact_union, _ = _match_exact([app_union], source_union.get("name") or {})
                    if exact_union:
                        district_union_matches.append((app_upazila, exact_union))
            if len(district_union_matches) == 1 and upazila_scores:
                candidate_upazila, candidate_union = district_union_matches[0]
                candidate_score = _name_similarity(upazila_src.get("name") or {}, candidate_upazila)
                second_score = next(
                    (score for score, node in upazila_scores if node is not candidate_upazila),
                    0.0,
                )
                if candidate_score >= 0.85 and candidate_score - second_score >= 0.08:
                    un = candidate_union
                    match_method = "unique_union_in_district_with_high_confidence_upazila_match"
                    stats["registry_unions_matched_fallback_candidate"] += 1

        if un:
            candidate_app_union_by_key[union_key] = un
            target_sources[id(un)].append(union_key)
            union_match_methods[union_key] = match_method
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

    ambiguous_source_keys = set()
    app_union_by_key = {}
    for source_keys in target_sources.values():
        if len(source_keys) > 1:
            ambiguous_source_keys.update(source_keys)
            stats["ambiguous_app_union_targets"] += 1
            stats["ambiguous_registry_unions"] += len(source_keys)
            if len(ambiguous_examples) < 100:
                ambiguous_examples.append({"source_union_keys": source_keys})
        else:
            key = source_keys[0]
            app_union_by_key[key] = candidate_app_union_by_key[key]
    stats["registry_unions_matched"] = len(app_union_by_key)
    stats["registry_unions_matched_fallback"] = sum(
        1 for key in app_union_by_key if union_match_methods.get(key) != "exact_path"
    )
    stats["registry_unions_matched_exact"] = (
        stats["registry_unions_matched"] - stats["registry_unions_matched_fallback"]
    )
    stats["app_unions_matched"] = len({id(x) for x in app_union_by_key.values()})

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
        if union_key in ambiguous_source_keys:
            stats["villages_under_ambiguous_unions"] += 1
            continue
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
        item = app_village_node(english, bangla, source_key)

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
        "matching_policy": "exact full path; fallback requires exact division/district, unique exact union name in that district, and upazila name similarity >=0.85 with >=0.08 margin",
        "source_union_count": len(unions),
        "app_union_count": sum(len(z.get("unions", [])) for d in geo for x in d.get("districts", []) for z in x.get("upazilas", [])),
        "registry_unions_matched": stats["registry_unions_matched"],
        "registry_unions_matched_exact": stats["registry_unions_matched_exact"],
        "registry_unions_matched_fallback": stats["registry_unions_matched_fallback"],
        "registry_unions_unmatched": stats["registry_unions_unmatched"],
        "registry_unions_ambiguous": stats["ambiguous_registry_unions"],
        "ambiguous_app_union_targets": stats["ambiguous_app_union_targets"],
        "app_unions_matched": stats["app_unions_matched"],
        "app_unions_with_villages": sum(1 for x in {id(v): v for v in app_union_by_key.values()}.values() if x.get("villages")),
        "villages_added": stats["villages_added"],
        "villages_without_bengali_name": stats["villages_without_bengali_name"],
        "duplicate_villages_skipped": stats["duplicate_villages_skipped"],
        "villages_under_unmatched_unions": stats["villages_under_unmatched_unions"],
        "villages_under_ambiguous_unions": stats["villages_under_ambiguous_unions"],
        "non_union_local_area_records_skipped": stats["non_union_local_area_records_skipped"],
        "unverified_village_records_skipped": stats["unverified_village_records_skipped"],
        "non_bbs_village_records_skipped": stats["non_bbs_village_records_skipped"],
        "village_parent_conflicts": stats["village_parent_conflicts"],
        "villages_without_any_name": stats["villages_without_any_name"],
        "unmatched_union_examples": unmatched,
        "ambiguous_union_examples": ambiguous_examples,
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
    if report["villages_added"] == 0 and report["duplicate_villages_skipped"] == 0:
        raise SystemExit("No BBS villages were attached; inspect the parent-matching report")


if __name__ == "__main__":
    main()
