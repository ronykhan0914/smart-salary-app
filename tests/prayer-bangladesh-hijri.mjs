import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import assert from 'node:assert/strict';

const source = await readFile(new URL('../namaz-module.js', import.meta.url), 'utf8');
const constant = source.match(/^const BANGLADESH_RAMADAN_1448=.*;$/m);
assert.ok(constant, 'Missing Bangladesh Ramadan 1448 override');
const names = ['bdRamadanHijriDay', 'bdRamadanCountdownOverride'];
const helpers = names.map(name => {
  const match = source.match(new RegExp('^function ' + name + '\\([^\\n]*$', 'm'));
  assert.ok(match, 'Missing ' + name + ' implementation');
  return match[0];
});
const probe = [
  constant[0],
  ...helpers,
  [
    "const afterSunset = new Date(Date.parse('2027-02-08T00:00:00Z') + 86400000).toISOString().slice(0,10);",
    "console.log(JSON.stringify({",
    "  firstDay: bdRamadanHijriDay('2027-02-09'),",
    "  ninthDay: bdRamadanHijriDay('2027-02-17'),",
    "  lastDay: bdRamadanHijriDay('2027-03-10'),",
    "  afterSunsetOnFirstTaraweeh: bdRamadanHijriDay(afterSunset),",
    "  countdownFrom2026_12_17: bdRamadanCountdownOverride('2026-12-17'),",
    "  countdownOnEve: bdRamadanCountdownOverride('2027-02-08'),",
    "  countdownDuringRamadan: bdRamadanCountdownOverride('2027-02-09') === null,",
    "  fallbackAfterRamadan: bdRamadanCountdownOverride('2027-03-11') === undefined,",
    "  outsideRange: bdRamadanHijriDay('2027-03-11') === null",
    "}));"
  ].join('\n')
].join('\n');
const result = spawnSync(process.execPath, ['-e', probe], { encoding: 'utf8' });
if (result.status !== 0) throw new Error(result.stderr);
const actual = JSON.parse(result.stdout.trim());
assert.deepEqual(actual, {
  firstDay: 1, ninthDay: 9, lastDay: 30, afterSunsetOnFirstTaraweeh: 1,
  countdownFrom2026_12_17: 54, countdownOnEve: 1,
  countdownDuringRamadan: true, fallbackAfterRamadan: true, outsideRange: true
});
console.log('PASS: Bangladesh 1448 Hijri override, first-Taraweeh sunset rollover, 30-day range and Ramadan countdown.');
