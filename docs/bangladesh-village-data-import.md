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
