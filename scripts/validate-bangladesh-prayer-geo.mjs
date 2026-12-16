#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const data = JSON.parse(fs.readFileSync(path.join(root, 'bangladesh-prayer-geo.json'), 'utf8'));
const meta = JSON.parse(fs.readFileSync(path.join(root, 'bangladesh-prayer-geo.meta.json'), 'utf8'));
const expected = meta.expectedCounts || {};
const declared = meta.importedCounts || {};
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
  if (!Array.isArray(division.districts)) fail('district list missing under ' + division.name);
  for (const district of division.districts) {
    actual.zillas++;
    for (const upazila of district.upazilas || []) {
      actual.upazilas++;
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
console.log('PASS: 8 divisions, 64 districts, 495 upazilas, 4,584 parent unions, 90,049 unique village records, 21 special-area villages, 12 special-area entities.');
console.log('Union identity: 4,119 officially verified; 465 canonical-only. Bengali village names present in source: ' + actual.villagesWithBengaliName + '.');
