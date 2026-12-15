# Bangladesh village data import

The app's `bangladesh-geo.json` currently uses a root array with
`name`, `bn_name`, `districts`, `upazilas`, and `unions`. Village entries
must be placed under the matching union's `villages` array and use
`name` / `bn_name` so the existing location picker can read them.

## Import an official/exported BBS or Bangladesh GIS CSV

```bash
python3 tools/build_bangladesh_geo.py \
  --geo bangladesh-geo.json \
  --csv /path/to/official-village-geocode.csv \
  --out /tmp/bangladesh-geo.with-villages.json \
  --report /tmp/village-import-report.json
```

Review the report before replacing the app data. Any unmatched parent row exits
with status 2. The importer does not synthesize names. Parent matching uses
geocode values when present, then normalized English/Bangla names. Duplicate
identity includes the full administrative parent path, mouza code, village
code, and normalized name; a village code by itself is not treated as globally
unique.

## Data sources / provenance

- Bangladesh GIS Portal: https://gis.gov.bd/ — its Geocode facility advertises
  Division-to-Village filtering and Excel download.
- BBS Population and Housing Census 2022 publications:
  https://bbs.portal.gov.bd/site/page/b432a7e5-8b4d-4dac-a76c-a9be4e85828c
- A publicly shared 2022 Census GIS repository contains separate village and
  mauza GeoPackage archives: https://github.com/mominul58/Bangladesh-2022-Census-GIS

The third-party GIS archive is not itself a BBS-hosted download. Verify its
metadata, field names, coverage, and licensing against the official source
before treating it as authoritative. No village rows are added to the app
until a source file has been downloaded and its parent codes validated.


## Verified BBS 2022 registry import

The repository also includes `tools/import_location_registry.py`. It consumes
the independently maintained Bangladesh Location Registry 2026.08.04 export,
but promotes only canonical village records whose source reference is the BBS
Population and Housing Census 2022 Community Series. National Portal page
observations are deliberately excluded because some published pages contain
personnel or unrelated rows rather than village names.

The importer matches the complete division / zilla / upazila / union path by
exact bilingual names after the spelling normalization already used by this
repository. It does not use fuzzy parent assignment. Non-union areas and
unmatched parents are not attached. The source snapshot contains English
village names only; the importer leaves `bn_name` absent when the source has
no Bengali name. The existing location picker consequently displays the
English `name` fallback rather than a fabricated Bengali translation.

The validation workflow reports matched and unmatched unions, the number of
villages added, and the number without Bengali names. The registry is an
independent derived dataset, not a Government of Bangladesh publication or
endorsement. Attribute the underlying data to BBS PHC 2022 Community Series
and check the original source terms before redistributing a new snapshot.


### Verified import result — 2026-12-15

The exact-match import completed and its output was committed to
`bangladesh-geo.json` on `feat/prayer-19-final`.

- Existing app hierarchy preserved: 8 divisions, 64 districts, 495 upazilas,
  and 4,540 unions.
- 69,723 unique BBS village records attached to 3,558 app union nodes.
- 3,628 registry union identities matched; 70 matched union nodes had no
  village records in the source snapshot.
- 1,110 registry union identities did not match the app hierarchy; 20,070
  village records under them were not attached.
- 24 registry union identities mapping ambiguously to 12 app union nodes were
  rejected; their 235 village records were not attached.
- 21 non-union local-area records were skipped.
- Zero village-parent conflicts and zero invalid village records.
- All 69,723 imported village names are English-only in this source snapshot;
  no `bn_name` value was fabricated.

The app's existing `nmVillage` datalist reads
`selectedUnion.villages` and displays `bn_name || name`, so these records
appear as English fallback names after a union is selected. The 982 app union
nodes without attached village records remain an explicit data-coverage gap;
they are not populated with guessed names.

The generated JSON is approximately 5.0 MB (about 0.75 MB when gzip-compressed).
