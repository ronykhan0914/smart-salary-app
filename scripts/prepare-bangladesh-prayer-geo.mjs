#!/usr/bin/env node
/**
 * Build the prayer-location geography from the pinned 2022 BBS-derived
 * Bangladesh Location Registry snapshot. No names or parent relations are
 * inferred: only canonical keys and explicit source relationships are used.
 *
 * Usage:
 *   node scripts/prepare-bangladesh-prayer-geo.mjs <extracted-release-dir>
 *     <existing-bangladesh-geo.json> <output-geo.json> <output-meta.json>
 */
import fs from 'node:fs';
import path from 'node:path';

const [sourceRoot, oldGeoPath, outputPath, metaPath] = process.argv.slice(2);
if (!sourceRoot || !oldGeoPath || !outputPath || !metaPath) {
  throw new Error('Usage: node scripts/prepare-bangladesh-prayer-geo.mjs <source-dir> <old-geo.json> <output-geo.json> <meta.json>');
}

const EXPECTED = { divisions: 8, zillas: 64, upazilas: 495, villageParentUnions: 4584, specialAreaVillages: 21, specialAreaEntities: 12, villages: 90049 };
const REGISTRY_UNION_ENTITY_COUNT = 4762;
const COLLECTIONS = ['divisions', 'zillas', 'upazilas', 'unions', 'villages'];

function walk(dir) {
  const found = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) found.push(...walk(full));
    else found.push(full);
  }
  return found;
}

const files = walk(sourceRoot);
function loadCollection(name) {
  const suffix = path.join('json', 'entities', name + '.json');
  const file = files.find(p => p.endsWith(suffix));
  if (!file) throw new Error('Release collection missing: ' + suffix);
  const envelope = JSON.parse(fs.readFileSync(file, 'utf8'));
  if (!Array.isArray(envelope.records)) throw new Error('Invalid records array: ' + file);
  if (Number(envelope.recordCount) !== envelope.records.length) {
    throw new Error('recordCount mismatch in ' + file + ': ' + envelope.recordCount + ' vs ' + envelope.records.length);
  }
  if (envelope.entityType && envelope.entityType !== name.slice(0, -1) && !(name === 'zillas' && envelope.entityType === 'zilla')) {
    throw new Error('Unexpected entityType in ' + file + ': ' + envelope.entityType);
  }
  return envelope.records;
}

const records = Object.fromEntries(COLLECTIONS.map(name => [name, loadCollection(name)]));
const specialAreaRecords = loadCollection('local-special-areas');
if (specialAreaRecords.length !== EXPECTED.specialAreaEntities) {
  throw new Error('Local special-area entity count mismatch: expected ' + EXPECTED.specialAreaEntities + ', got ' + specialAreaRecords.length);
}
for (const name of ['divisions', 'zillas', 'upazilas', 'villages']) {
  if (records[name].length !== EXPECTED[name]) {
    throw new Error(name + ' count mismatch: expected ' + EXPECTED[name] + ', got ' + records[name].length);
  }
}
if (records.unions.length !== REGISTRY_UNION_ENTITY_COUNT) {
  throw new Error('Registry union entity count mismatch: expected ' + REGISTRY_UNION_ENTITY_COUNT + ', got ' + records.unions.length);
}

function uniqueIndex(list, label) {
  const map = new Map();
  for (const item of list) {
    if (!item?.key || map.has(item.key)) throw new Error('Missing/duplicate ' + label + ' key: ' + item?.key);
    map.set(item.key, item);
  }
  return map;
}
const indexes = Object.fromEntries(COLLECTIONS.map(name => [name, uniqueIndex(records[name], name)]));
const specialAreaIndex = uniqueIndex(specialAreaRecords, 'local-special-areas');
const normalize = value => String(value || '').normalize('NFKC').toLocaleLowerCase('en')
  .replace(/[’']/g, '').replace(/[^a-z0-9]+/g, ' ').trim().replace(/\\s+/g, ' ');
const getName = r => {
  const en = typeof r?.name === 'string' ? r.name : r?.name?.en;
  const bn = typeof r?.bn_name === 'string' ? r.bn_name : r?.name?.bn;
  if (!en || !String(en).trim()) throw new Error('Missing English source name for ' + r?.key);
  return { en: String(en).trim(), bn: bn && String(bn).trim() ? String(bn).trim() : null };
};
const rel = r => r?.relations || {};
const villageUnionKeys = new Set();
const nonUnionVillageParents = [];
for (const village of records.villages) {
  const local = rel(village).localArea;
  if (!local?.key || local.kind !== 'union') {
    const names = getName(village);
    nonUnionVillageParents.push({
      villageKey: village.key,
      villageName: names.en,
      villageBengaliName: names.bn,
      localAreaKind: local?.kind || null,
      localAreaKey: local?.key || null,
      otherRelations: rel(village)
    });
    continue;
  }
  villageUnionKeys.add(local.key);
}
const specialKindCounts = {};
for (const item of nonUnionVillageParents) {
  const kind = item.localAreaKind || 'missing';
  specialKindCounts[kind] = (specialKindCounts[kind] || 0) + 1;
  if (!item.localAreaKey || !specialAreaIndex.has(item.localAreaKey)) {
    throw new Error('Special-area village has no matching official local-special-area entity: ' + item.villageKey + ' / ' + item.localAreaKey);
  }
  if (item.otherRelations?.administrativeArea?.kind !== 'upazila' || !item.otherRelations.administrativeArea.key) {
    throw new Error('Special-area village has no explicit upazila parent: ' + item.villageKey);
  }
}
if (nonUnionVillageParents.length !== EXPECTED.specialAreaVillages ||
    specialKindCounts.cantonment !== 17 || specialKindCounts['forest-range'] !== 4 ||
    Object.keys(specialKindCounts).length !== 2) {
  throw new Error('Unexpected non-union village parent distribution: ' + JSON.stringify(specialKindCounts));
}
if (villageUnionKeys.size !== EXPECTED.villageParentUnions) {
  throw new Error('BBS village parent union count mismatch: expected ' + EXPECTED.villageParentUnions + ', got ' + villageUnionKeys.size);
}
const usedUnionRecords = records.unions.filter(un => villageUnionKeys.has(un.key));
if (usedUnionRecords.length !== villageUnionKeys.size) throw new Error('One or more village parent union keys are missing from canonical union entities.');
const unionStatusCounts = {};
const unionKeyBasisCounts = {};
const invalidUnionSamples = [];
for (const un of usedUnionRecords) {
  const status = un.verificationStatus || 'missing';
  const keyBasis = un.keyBasis || 'missing';
  unionStatusCounts[status] = (unionStatusCounts[status] || 0) + 1;
  unionKeyBasisCounts[keyBasis] = (unionKeyBasisCounts[keyBasis] || 0) + 1;
  const refs = Array.isArray(un.sourceRefs) ? un.sourceRefs : [];
  const parentKey = rel(un).administrativeArea?.key || rel(un).upazilaKey;
  const parentCode = String(parentKey || '').replace(/^upazila:/, '');
  const code = String(un.communitySeriesBbsCode || un.nationalPortalBbsCode || '').trim();
  const codeKeyValid = code ? un.key === 'union:' + code : Boolean(parentCode && un.key.startsWith('union:' + parentCode + ':') && un.key.length > ('union:' + parentCode + ':').length);
  const statusValid = ['officially-verified-identity','official-canonical-only'].includes(status);
  const sourceValid = refs.includes('bbs-phc-2022-community-series') && refs.includes('national-portal-union-directory');
  const parentValid = Boolean(parentKey && indexes.upazilas.has(parentKey));
  if (!statusValid || !sourceValid || !parentValid || !keyBasis || !codeKeyValid) {
    if (invalidUnionSamples.length < 30) invalidUnionSamples.push({key:un.key,name:un.name,keyBasis,communitySeriesBbsCode:un.communitySeriesBbsCode,nationalPortalBbsCode:un.nationalPortalBbsCode,verificationStatus:status,sourceRefs:refs,parentKey});
  }
}
if (invalidUnionSamples.length) {
  console.log(JSON.stringify({unionStatusCounts,unionKeyBasisCounts,invalidUnionSamples},null,2));
  throw new Error('One or more village-parent unions failed source, status, explicit parent, or code/name-key validation.');
}
const unionCodes = usedUnionRecords.map(un => String(un.communitySeriesBbsCode || un.nationalPortalBbsCode || '').trim()).filter(Boolean);
if (new Set(unionCodes).size !== unionCodes.length) throw new Error('Duplicate verified BBS/Portal union code among village parents.');
const unionScopedNameKeyCount = usedUnionRecords.length - unionCodes.length;
const oldGeo = JSON.parse(fs.readFileSync(oldGeoPath, 'utf8'));
if (!Array.isArray(oldGeo)) throw new Error('Existing bangladesh-geo.json is not a division array');

function matchOld(list, englishName) {
  const key = normalize(englishName);
  const hits = (list || []).filter(x => normalize(x.name) === key);
  return hits.length === 1 ? hits[0] : null;
}
// The pinned registry snapshot labels Sylhet with division prefix 70, but BBS PHC 2022
// metadata defines Sylhet as division code 60. Normalize BBS hierarchy codes only;
// preserve stable registry entity keys and national-portal union identifiers.
function normalizeBbsCode(record) {
  const key = String(record?.key || '');
  const code = String(record?.bbsCode || '');
  const isSylhetHierarchy = key === 'division:70' || /^zilla:70[0-9]{2}$/.test(key) || /^upazila:70[0-9]{4}$/.test(key);
  return isSylhetHierarchy && code.startsWith('70') ? '60' + code.slice(2) : code;
}

function decorate(record, oldRecord) {
  const names = getName(record);
  const oldBn = oldRecord?.bn_name && String(oldRecord.bn_name).trim();
  const bn = oldBn || names.bn || names.en;
  const aliases = [...new Set([oldRecord?.name, oldRecord?.bn_name, names.en, names.bn]
    .filter(Boolean).map(String).filter(x => x !== bn && x !== names.en))];
  const result = {
    key: record.key,
    name: names.en,
    bn_name: bn,
    ...(aliases.length ? { aliases } : {}),
    ...(normalizeBbsCode(record) ? { bbsCode: normalizeBbsCode(record) } : {}),
    ...(record.communitySeriesBbsCode ? { communitySeriesBbsCode: String(record.communitySeriesBbsCode) } : {}),
    ...(record.nationalPortalBbsCode ? { nationalPortalBbsCode: String(record.nationalPortalBbsCode) } : {}),
    ...(record.keyBasis ? { keyBasis: record.keyBasis } : {}),
    ...(record.verificationStatus ? { verificationStatus: record.verificationStatus } : {}),
    ...(Array.isArray(record.sourceRefs) ? { sourceRefs: [...record.sourceRefs] } : {}),
    ...(oldRecord?.lat ? { lat: oldRecord.lat } : {}),
    ...(oldRecord?.long ? { long: oldRecord.long } : {})
  };
  return result;
}

const tree = records.divisions.map(d => ({ ...decorate(d, matchOld(oldGeo, getName(d).en)), districts: [] }));
const divisionByKey = new Map(tree.map((node, i) => [records.divisions[i].key, node]));
const oldDivisionByKey = new Map(records.divisions.map(d => {
  const oldD = matchOld(oldGeo, getName(d).en);
  return [d.key, oldD];
}));

for (const z of records.zillas) {
  const parentKey = rel(z).divisionKey;
  const parent = divisionByKey.get(parentKey);
  if (!parent) throw new Error('Unresolved division parent for zilla ' + z.key + ': ' + parentKey);
  const oldDivision = oldDivisionByKey.get(parentKey);
  const oldZ = matchOld(oldDivision?.districts, getName(z).en);
  parent.districts.push({ ...decorate(z, oldZ), upazilas: [], city_corporations: oldZ?.city_corporations || [] });
}
const zillaByKey = new Map();
for (const z of records.zillas) {
  const d = divisionByKey.get(rel(z).divisionKey);
  zillaByKey.set(z.key, d.districts.find(x => x.key === z.key));
}
for (const u of records.upazilas) {
  const zKey = rel(u).zillaKey;
  const parent = zillaByKey.get(zKey);
  if (!parent) throw new Error('Unresolved zilla parent for upazila ' + u.key + ': ' + zKey);
  const oldZ = matchOld(oldGeo.find(d => d.districts?.some(x => x.name === parent.name))?.districts, parent.name);
  const oldU = matchOld(oldZ?.upazilas, getName(u).en) || (() => {
    for (const d of oldGeo) for (const district of d.districts || []) {
      if (normalize(district.name) === normalize(parent.name)) {
        const found = matchOld(district.upazilas, getName(u).en);
        if (found) return found;
      }
    }
    return null;
  })();
  parent.upazilas.push({ ...decorate(u, oldU), unions: [], otherAreas: [], pourashavas: oldU?.pourashavas || [] });
}
const upazilaByKey = new Map();
for (const u of records.upazilas) {
  const z = zillaByKey.get(rel(u).zillaKey);
  upazilaByKey.set(u.key, z.upazilas.find(x => x.key === u.key));
}
for (const un of usedUnionRecords) {
  const parentKey = rel(un).administrativeArea?.key || rel(un).upazilaKey;
  const parent = upazilaByKey.get(parentKey);
  if (!parent) throw new Error('Unresolved upazila parent for union ' + un.key + ': ' + parentKey);
  let oldUnion = null;
  for (const d of oldGeo) for (const district of d.districts || []) {
    if (normalize(district.name) !== normalize(records.zillas.find(z => z.key === rel(records.upazilas.find(u => u.key === parentKey))?.zillaKey)?.name?.en)) continue;
    const oldUpazila = matchOld(district.upazilas, parent.name);
    if (oldUpazila) { oldUnion = matchOld(oldUpazila.unions, getName(un).en); if (oldUnion) break; }
  }
  parent.unions.push({ ...decorate(un, oldUnion), villages: [] });
}
const unionByKey = new Map();
for (const u of usedUnionRecords) {
  const parentKey = rel(u).administrativeArea?.key || rel(u).upazilaKey;
  const parent = upazilaByKey.get(parentKey);
  unionByKey.set(u.key, parent.unions.find(x => x.key === u.key));
}

let bengaliVillageNames = 0;
const importedVillageKeys = new Set();
function makeVillageItem(village) {
  if (importedVillageKeys.has(village.key)) throw new Error('Duplicate village key across parent areas: ' + village.key);
  importedVillageKeys.add(village.key);
  const names = getName(village);
  const refs = Array.isArray(village.sourceRefs) ? village.sourceRefs : (Array.isArray(village.provenance?.sourceRefs) ? village.provenance.sourceRefs : []);
  if (!refs.some(x => String(x).startsWith('bbs-phc-2022-community'))) {
    throw new Error('Village lacks BBS Community Series provenance: ' + village.key);
  }
  const item = { key: village.key, name: names.en };
  if (names.bn) { item.bn_name = names.bn; bengaliVillageNames++; }
  return item;
}
const specialAreaByParent = new Map();
for (const village of records.villages) {
  const local = rel(village).localArea;
  if (!local?.key) throw new Error('Village has no explicit local-area key: ' + village.key);
  if (local.kind === 'union') {
    const parent = unionByKey.get(local.key);
    if (!parent) throw new Error('Unresolved union parent for village ' + village.key + ': ' + local.key);
    parent.villages.push(makeVillageItem(village));
  } else {
    const admin = rel(village).administrativeArea;
    const parent = admin?.kind === 'upazila' ? upazilaByKey.get(admin.key) : null;
    const areaRecord = specialAreaIndex.get(local.key);
    if (!parent || !areaRecord) throw new Error('Unresolved special-area/upazila parent for village ' + village.key);
    const mapKey = admin.key + '|' + local.key;
    let area = specialAreaByParent.get(mapKey);
    if (!area) {
      area = { ...decorate(areaRecord, null), kind: local.kind, villages: [] };
      parent.otherAreas.push(area);
      specialAreaByParent.set(mapKey, area);
    }
    area.villages.push(makeVillageItem(village));
  }
}
const importedVillages = importedVillageKeys.size;
if (importedVillages !== EXPECTED.villages) throw new Error('Only ' + importedVillages + ' of ' + EXPECTED.villages + ' villages received a verified administrative/local-area parent.');
for (const d of tree) for (const z of d.districts) for (const u of z.upazilas) {
  for (const un of u.unions) {
    un.villages.sort((a, b) => normalize(a.bn_name || a.name).localeCompare(normalize(b.bn_name || b.name), 'en'));
    if (new Set(un.villages.map(v => v.key)).size !== un.villages.length) throw new Error('Duplicate village key inside union ' + un.key);
  }
  for (const area of u.otherAreas) {
    area.villages.sort((a, b) => normalize(a.bn_name || a.name).localeCompare(normalize(b.bn_name || b.name), 'en'));
    if (new Set(area.villages.map(v => v.key)).size !== area.villages.length) throw new Error('Duplicate village key inside special area ' + area.key);
  }
}
for (const d of tree) {
  d.districts.sort((a, b) => normalize(a.name).localeCompare(normalize(b.name), 'en'));
  for (const z of d.districts) {
    z.upazilas.sort((a, b) => normalize(a.name).localeCompare(normalize(b.name), 'en'));
    for (const u of z.upazilas) u.unions.sort((a, b) => normalize(a.name).localeCompare(normalize(b.name), 'en'));
  }
}
fs.writeFileSync(outputPath, JSON.stringify(tree), 'utf8');
const meta = {
  schemaVersion: 1,
  source: 'Bangladesh Bureau of Statistics, Population and Housing Census 2022, Community Series; normalized through Bangladesh Location Registry snapshot data-2026.08.04',
  sourceRelease: 'https://github.com/montasim/bangladesh-location-registry/releases/tag/data-2026.08.04',
  bbsSource: 'https://bbs.portal.gov.bd/pages/static-pages/6922e073933eb65569e27220',
  expectedCounts: EXPECTED,
  importedCounts: {
    divisions: tree.length,
    zillas: tree.reduce((n, d) => n + d.districts.length, 0),
    upazilas: tree.reduce((n, d) => n + d.districts.reduce((a, z) => a + z.upazilas.length, 0), 0),
    unions: tree.reduce((n, d) => n + d.districts.reduce((a, z) => a + z.upazilas.reduce((b, u) => b + u.unions.length, 0), 0), 0),
    registryUnionEntityRecords: records.unions.length,
    villageParentUnionCount: villageUnionKeys.size,
    unionVerificationStatusCounts: unionStatusCounts,
    unionKeyBasisCounts,
    unionsWithExplicitCode: unionCodes.length,
    unionsWithUpazilaScopedNameKey: unionScopedNameKeyCount,
    specialAreas: tree.reduce((n, d) => n + d.districts.reduce((a, z) => a + z.upazilas.reduce((b, u) => b + u.otherAreas.length, 0), 0), 0),
    specialAreaVillages: nonUnionVillageParents.length,
    localSpecialAreaEntities: specialAreaRecords.length,
    villages: importedVillages,
    villagesWithBengaliName: bengaliVillageNames
  },
  namingPolicy: 'No Bengali transliteration is fabricated. If BBS/verified source Bengali name is absent, the selector displays the published English village name. Villages whose census parent is a cantonment or forest range are kept under that named special area, never forced into a union.',
  specialAreaParentCounts: specialKindCounts,
  verification: 'Unique official entity keys, explicit union or named special-area parent keys, upazila parent validation, BBS Community Series provenance on every village, exact expected record counts, and no fabricated union assignments.'
};
fs.writeFileSync(metaPath, JSON.stringify(meta, null, 2) + '\n', 'utf8');
console.log(JSON.stringify(meta, null, 2));
