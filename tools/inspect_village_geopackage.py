#!/usr/bin/env python3
"""Inspect attribute schema in a downloaded Census village GeoPackage."""
import json, sqlite3, sys, tempfile, zipfile
from pathlib import Path

source = Path(sys.argv[1])
out = Path(sys.argv[2])
tmp = None
if source.suffix.lower() == '.gpkg':
    gpkg = source
else:
    tmp = tempfile.TemporaryDirectory()
    with zipfile.ZipFile(source) as zf:
        names = [n for n in zf.namelist() if n.lower().endswith('.gpkg')]
        if len(names) != 1: raise SystemExit(f'Expected one .gpkg member, found {len(names)}')
        gpkg = Path(tmp.name) / 'source.gpkg'
        gpkg.write_bytes(zf.read(names[0]))
con = sqlite3.connect(f'file:{gpkg}?mode=ro', uri=True)
tables = [r[0] for r in con.execute("SELECT table_name FROM gpkg_contents WHERE data_type IN ('features','attributes') ORDER BY table_name") ]
report = {'source': source.name, 'gpkg': gpkg.name, 'tables': []}
for table in tables:
    quoted = '"' + table.replace('"','""') + '"'
    info = list(con.execute(f'PRAGMA table_info({quoted})'))
    columns = [r[1] for r in info if r[1].lower() not in ('geom','geometry')]
    rows = con.execute(f'SELECT * FROM {quoted} LIMIT 5').fetchall()
    sample = [{k: (v.decode('utf-8','replace') if isinstance(v,bytes) else v) for k,v in zip([r[1] for r in info],row) if k.lower() not in ('geom','geometry')} for row in rows]
    report['tables'].append({'table':table,'columns':columns,'sample':sample})
con.close()
out.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(report,ensure_ascii=False,indent=2))
if tmp: tmp.cleanup()