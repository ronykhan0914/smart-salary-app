#!/usr/bin/env python3
"""Inspect attribute schema in a downloaded Census village GeoPackage ZIP."""
import json, sqlite3, sys, tempfile, zipfile
from pathlib import Path

archive = Path(sys.argv[1])
out = Path(sys.argv[2])
with tempfile.TemporaryDirectory() as td:
    with zipfile.ZipFile(archive) as zf:
        gpkg_names = [n for n in zf.namelist() if n.lower().endswith('.gpkg')]
        if not gpkg_names: raise SystemExit('No .gpkg file found in source ZIP')
        if len(gpkg_names) != 1: raise SystemExit(f'Expected one GeoPackage, found {len(gpkg_names)}')
        gpkg = Path(td) / 'source.gpkg'
        gpkg.write_bytes(zf.read(gpkg_names[0]))
    con = sqlite3.connect(f'file:{gpkg}?mode=ro', uri=True)
    tables = [r[0] for r in con.execute("SELECT table_name FROM gpkg_contents WHERE data_type IN ('features','attributes') ORDER BY table_name") ]
    report = {'archive': archive.name, 'gpkg_member': gpkg_names[0], 'tables': []}
    for table in tables:
        cols = [r[1] for r in con.execute(f'PRAGMA table_info("{table}")') if r[1].lower() not in ('geom','geometry')]
        safe = table.replace('"','""')
        rows = con.execute(f'SELECT * FROM "{safe}" LIMIT 5').fetchall()
        col_names = [r[1] for r in con.execute(f'PRAGMA table_info("{safe}")') ]
        sample = []
        for row in rows:
            sample.append({k: (v.decode('utf-8','replace') if isinstance(v,bytes) else v) for k,v in zip(col_names,row) if k.lower() not in ('geom','geometry')})
        report['tables'].append({'table':table,'columns':cols,'sample':sample})
    con.close()
out.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(report,ensure_ascii=False,indent=2))