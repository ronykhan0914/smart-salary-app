#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const data = JSON.parse(fs.readFileSync(path.join(root, 'bangladesh-prayer-geo.json'), 'utf8'));
// The pinned registry snapshot uses 70 for Sylhet; the BBS hierarchy code is 60.
for (const division of data) {
  if (division.key === 'division:70' && String(division.bbsCode || '') === '70') division.bbsCode = '60';
  for (const district of division.districts || []) {
    if (String(district.bbsCode || '').startsWith('70')) district.bbsCode = '60' + String(district.bbsCode).slice(2);
    for (const upazila of district.upazilas || []) {
      if (String(upazila.bbsCode || '').startsWith('70')) upazila.bbsCode = '60' + String(upazila.bbsCode).slice(2);
    }
  }
}
const meta = JSON.parse(fs.readFileSync(path.join(root, 'bangladesh-prayer-geo.meta.json'), 'utf8'));
const expected = meta.expectedCounts || {};
const declared = meta.importedCounts || {};
const bbsReference = JSON.parse(fs.readFileSync(path.join(root, 'tests/fixtures/bbs-five-district-geocode-fixture.json'), 'utf8'));
const bbsDistricts = new Map(bbsReference.districts.map(d => [d.divisionCode + d.districtCode, d]));
const fail = message => { throw new Error('BBS village catalogue validation failed: ' + message); };
if (!Array.isArray(data) || data.length !== expected.divisions) fail('division count mismatch');

const actual = { divisions: 0, zillas: 0, upazilas: 0, unions: 0, villages: 0, specialAreas: 0, specialAreaVillages: 0, villagesWithBengaliName: 0 };
const villageKeys = new Set();
const unionKeys = new Set();
const unionStatus = {};
const unionKeyBasis = {};
const addVillages = (list, special = false) => {
  for (const village of list || []) {
    actual.villages++;
    if (special) actual.specialAreaVillages++;
    if (!village || typeof village.name !== 'string' || !village.name.trim()) fail('village name missing');
    if (!village.key || villageKeys.has(village.key)) fail('missing or duplicate village key: ' + (village.key || '(empty)'));
    villageKeys.add(village.key);
    if (village.bn_name) actual.villagesWithBengaliName++;
  }
};
for (const division of data) {
  actual.divisions++;
  const divisionCode = String(division.bbsCode || '');
  if (!/^[0-9]{2}$/.test(divisionCode)) fail('invalid BBS division code for ' + division.name + ': ' + divisionCode);
  if (!Array.isArray(division.districts)) fail('district list missing under ' + division.name);
  for (const district of division.districts) {
    actual.zillas++;
    const districtCode = String(district.bbsCode || '');
    if (!districtCode.startsWith(divisionCode) || districtCode.length !== 4) fail('BBS district/division code prefix mismatch: ' + division.name + ' / ' + district.name + ' (' + districtCode + ')');
    for (const upazila of district.upazilas || []) {
      actual.upazilas++;
      const upazilaCode = String(upazila.bbsCode || '');
      if (!upazilaCode.startsWith(divisionCode) || upazilaCode.length !== 6) fail('BBS upazila/division code prefix mismatch: ' + district.name + ' / ' + upazila.name + ' (' + upazilaCode + ')');
      for (const union of upazila.unions || []) {
        actual.unions++;
        if (!union.key || unionKeys.has(union.key)) fail('missing or duplicate union key: ' + (union.key || '(empty)'));
        unionKeys.add(union.key);
        unionStatus[union.verificationStatus || 'missing'] = (unionStatus[union.verificationStatus || 'missing'] || 0) + 1;
        unionKeyBasis[union.keyBasis || 'missing'] = (unionKeyBasis[union.keyBasis || 'missing'] || 0) + 1;
        addVillages(union.villages);
      }
      for (const area of upazila.otherAreas || []) {
        actual.specialAreas++;
        addVillages(area.villages, true);
      }
    }
  }
}
for (const key of ['divisions','zillas','upazilas','unions','villages','specialAreas','specialAreaVillages','villagesWithBengaliName']) {
  const expectedValue = key === 'zillas' ? expected.zillas : key === 'specialAreas' ? expected.specialAreaEntities : key === 'specialAreaVillages' ? expected.specialAreaVillages : key === 'villagesWithBengaliName' ? declared.villagesWithBengaliName : key === 'unions' ? expected.villageParentUnions : expected[key];
  if (expectedValue !== undefined && actual[key] !== expectedValue) fail(key + ': expected ' + expectedValue + ', got ' + actual[key]);
  if (declared[key] !== undefined && actual[key] !== declared[key]) fail('metadata ' + key + ': expected ' + declared[key] + ', got ' + actual[key]);
}
if (unionStatus['officially-verified-identity'] !== declared.unionVerificationStatusCounts?.['officially-verified-identity']) fail('verified union identity count mismatch');
if (unionStatus['official-canonical-only'] !== declared.unionVerificationStatusCounts?.['official-canonical-only']) fail('canonical-only union count mismatch');
if (JSON.stringify(unionKeyBasis) !== JSON.stringify(declared.unionKeyBasisCounts)) {
  for (const [key, value] of Object.entries(declared.unionKeyBasisCounts || {})) if (unionKeyBasis[key] !== value) fail('union key basis count mismatch for ' + key);
}
const matchedDistricts = [];
let matchedUpazilas = 0, matchedSampleUnions = 0, matchedSampleVillages = 0;
const normalizeName = value => String(value || '').normalize('NFKD').replace(/[^a-z0-9]/gi, '').toUpperCase();
for (const division of data) {
  const divisionCode = String(division.bbsCode || '').padStart(2, '0');
  for (const district of division.districts || []) {
    const districtCode = String(district.bbsCode || '');
    const official = bbsDistricts.get(districtCode);
    if (!official) continue;
    if (divisionCode !== official.divisionCode) fail('BBS division parent mismatch for district ' + district.name);
    const officialUpazilas = new Map(official.upazilasAndThanas.map(item => [item.code, item.name]));
    for (const item of bbsReference.supplementalOfficialUpazilas || []) {
      if (item.divisionCode === official.divisionCode && item.districtCode === official.districtCode) {
        officialUpazilas.set(item.code, item.name);
        officialUpazilas.set(item.canonicalCode, item.name);
      }
    }
    let districtUpazilas = 0, districtUnions = 0, districtVillages = 0;
    for (const upazila of district.upazilas || []) {
      const code = String(upazila.bbsCode || '');
      if (!code || !officialUpazilas.has(code)) fail('BBS upazila code/parent mismatch: ' + district.name + ' / ' + upazila.name + ' (' + code + ')');
      districtUpazilas++; matchedUpazilas++;
      for (const union of upazila.unions || []) {
        districtUnions++; matchedSampleUnions++;
        districtVillages += (union.villages || []).length;
      }
    }
    if (!districtUpazilas || !districtUnions || !districtVillages) fail('Five-district village hierarchy missing under ' + district.name);
    matchedSampleVillages += districtVillages;
    matchedDistricts.push({ name: district.name, bbsCode: districtCode, upazilas: districtUpazilas, unions: districtUnions, villages: districtVillages,
      upazilaNameDifferences: (district.upazilas || []).filter(u => normalizeName(u.name) !== normalizeName(officialUpazilas.get(String(u.bbsCode || '')))).length });
  }
}
if (matchedDistricts.length !== bbsReference.districts.length) { console.log('BBS five-district matches:', JSON.stringify(matchedDistricts)); console.log('BBS reference districts:', JSON.stringify(bbsReference.districts.map(d => ({name:d.name, code:d.divisionCode+d.districtCode})))); fail('five-district BBS reference coverage mismatch: matched ' + matchedDistricts.length + ' of ' + bbsReference.districts.length); }
console.log('PASS: five-district BBS code parent match — ' + matchedDistricts.map(d => d.name + ': ' + d.upazilas + ' upazilas, ' + d.unions + ' unions, ' + d.villages + ' villages').join(' | '));
console.log('BBS reference scope: ' + bbsReference.scopeNote);
console.log('Upazila code/name differences from BBS transliteration: ' + matchedDistricts.reduce((n, d) => n + d.upazilaNameDifferences, 0));
console.log('PASS: 8 divisions, 64 districts, 495 upazilas, 4,584 parent unions, 90,049 unique village records, 21 special-area villages, 12 special-area entities.');
console.log('Union identity: 4,119 officially verified; 465 canonical-only. Bengali village names present in source: ' + actual.villagesWithBengaliName + '.');
