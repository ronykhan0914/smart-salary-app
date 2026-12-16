import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import assert from 'node:assert/strict';

const source = await readFile(new URL('../namaz-module.js', import.meta.url), 'utf8');
const names = ['prayerTimeZone','zonedDateTime','localDate','prayerDateTime','dateOffset'];
const helpers = names.map(name => {
  const match = source.match(new RegExp('^function ' + name + '\\([^\\n]*$', 'm'));
  assert.ok(match, 'Missing ' + name + ' implementation');
  return match[0];
}).join('\\n');

const probe = helpers + String.raw`
let prayerLocation = { countryCode: 'OTHER' };
const zone = prayerTimeZone();
const date = '2026-12-17';
const target = prayerDateTime(date, '05:10');
const parts = Object.fromEntries(new Intl.DateTimeFormat('en-CA', {
  timeZone: zone, year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
}).formatToParts(target).map(x => [x.type, x.value]));
const today = localDate();
const tomorrow = dateOffset(1);
prayerLocation = { countryCode: 'BD' };
const bangladeshZone = prayerTimeZone();
console.log(JSON.stringify({ zone, parts, today, tomorrow, bangladeshZone }));
`;

const zones = ['UTC','Asia/Dhaka','America/Los_Angeles','Europe/London','Pacific/Auckland'];
for (const TZ of zones) {
  const result = spawnSync(process.execPath, ['-e', probe], {
    encoding: 'utf8', env: { ...process.env, TZ }
  });
  if (result.status !== 0) throw new Error(TZ + ': ' + result.stderr);
  const value = JSON.parse(result.stdout.trim());
  assert.equal(value.zone, TZ, TZ + ': device timezone was not applied');
  assert.deepEqual(
    [value.parts.year,value.parts.month,value.parts.day,value.parts.hour,value.parts.minute],
    ['2026','12','17','05','10'],
    TZ + ': prayer wall-clock conversion shifted'
  );
  const [y,m,d] = value.today.split('-').map(Number);
  const next = new Date(Date.UTC(y,m-1,d+1));
  const expected = [next.getUTCFullYear(),String(next.getUTCMonth()+1).padStart(2,'0'),String(next.getUTCDate()).padStart(2,'0')].join('-');
  assert.equal(value.tomorrow, expected, TZ + ': midnight/date rollover failed');
  assert.equal(value.bangladeshZone, 'Asia/Dhaka', TZ + ': Bangladesh baseline timezone changed');
  console.log('PASS ' + TZ + ': prayer time 05:10, date rollover, Bangladesh baseline');
}
console.log('PASS: five device timezones and Bangladesh timezone baseline.');
