# Bangladesh village data import

The app's `bangladesh-geo.json` currently uses a root array with
`name`, `bn_name`, `districts`, `upazilas`, and `unions`. Village entries
must be placed under the matching union's `villages` array and use
`name` / `bn_name` so the existing location picker can read them.

## Import an official/exported BBS or Bangladesh GIS CSV

```bash
python3 scripts/build_bangladesh_geo_from_bbs_csv.py \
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
