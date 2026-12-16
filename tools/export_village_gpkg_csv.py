#!/usr/bin/env python3
"""Export village attributes from the 2022 Census GeoPackage to normalized CSV."""
import csv, sqlite3, sys
from pathlib import Path
src, out = Path(sys.argv[1]), Path(sys.argv[2])
con = sqlite3.connect(f'file:{src}?mode=ro', uri=True)
tables = [r[0] for r in con.execute("SELECT table_name FROM gpkg_contents WHERE data_type IN ('features','attributes')") ]
table = next((t for t in tables if t.casefold() == 'village'), None)
if not table: raise SystemExit(f'Village layer not found; available layers: {tables}')
info = list(con.execute('PRAGMA table_info("' + table.replace('"','""') + '")'))
columns = {r[1].casefold():r[1] for r in info}
required = ['division_name','district_name','upazila_name','union_name','village_name']
missing = [x for x in required if x not in columns]
if missing: raise SystemExit(f'Missing required fields {missing}; found {list(columns)}')
mapping = {'division':'division_name','district':'district_name','upazila':'upazila_name','union':'union_name','village':'village_name','division_code':'division_code','district_code':'district_code','upazila_code':'upazila_code','union_code':'union_code','mouza':'mauza_name','mouza_code':'mauza_code','village_code':'village_code'}
available = {out_name:columns[src_name] for out_name,src_name in mapping.items() if src_name in columns}
quoted = '"' + table.replace('"','""') + '"'
sql = 'SELECT ' + ','.join('"'+c.replace('"','""')+'"' for c in available.values()) + ' FROM ' + quoted
rows = con.execute(sql)
out.parent.mkdir(parents=True,exist_ok=True)
with out.open('w',encoding='utf-8-sig',newline='') as f:
    w=csv.DictWriter(f,fieldnames=list(available)); w.writeheader()
    count=0
    for row in rows:
        w.writerow(dict(zip(available,row))); count+=1
con.close()
print(f'Exported {count} village rows from {src.name}; fields={list(available)}')