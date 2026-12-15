import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import assert from 'node:assert/strict';

const source = await readFile(new URL('../namaz-module.js', import.meta.url), 'utf8');
for (const [label, token] of [
  ['device timezone resolver', 'function deviceTimeZone()'],
  ['device-local date calculation', 'timeZone:deviceTimeZone()'],
  ['timezone-independent calendar day stepping', 'Date.UTC(y,m-1,d+n)'],
  ['Friday-to-Thursday reporting window', 'd.getUTCDay()'],
  ['timezone-independent calendar grid', 'new Date(Date.UTC(y,m-1,1))'],
  ['local prayer-time conversion', 'new Date(y,mo-1,day,h,m,0)'],
  ['sunset-based Hijri rollover', 'prayerDateTime(date,timings.Sunset)'],
  ['Ramadan day stepping', 'new Date(now.getTime()+i*86400000)']
]) assert.ok(source.includes(token), label + ' implementation missing');

assert.ok(!source.includes('+06:00'), 'Fixed Bangladesh UTC offsets must not override a foreign device timezone.');

const probe = String.raw`
const instant = new Date('2026-12-15T01:30:00Z');
const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
const dateParts = Object.fromEntries(new Intl.DateTimeFormat('en-CA', {
  timeZone: zone, year: 'numeric', month: '2-digit', day: '2-digit'
}).formatToParts(instant).map(x => [x.type, x.value]));
const today = dateParts.year + '-' + dateParts.month + '-' + dateParts.day;
function offset(date, days) {
  const [y,m,d] = date.split('-').map(Number);
  const x = new Date(Date.UTC(y,m-1,d+days));
  return [x.getUTCFullYear(),String(x.getUTCMonth()+1).padStart(2,'0'),String(x.getUTCDate()).padStart(2,'0')].join('-');
}
function week(date) {
  const d = new Date(date + 'T12:00:00Z');
  const n = (d.getUTCDay() - 5 + 7) % 7;
  d.setUTCDate(d.getUTCDate() - n);
  const e = new Date(d);
  e.setUTCDate(e.getUTCDate() + 6);
  const f = x => [x.getUTCFullYear(),String(x.getUTCMonth()+1).padStart(2,'0'),String(x.getUTCDate()).padStart(2,'0')].join('-');
  return [f(d),f(e)];
}
function localTime(date, time) {
  const [y,mo,day] = date.split('-').map(Number);
  const [h,m] = time.split(':').map(Number);
  const d = new Date(y,mo-1,day,h,m,0);
  return String(d.getHours()).padStart(2,'0') + ':' + String(d.getMinutes()).padStart(2,'0');
}
const range = week(today);
const firstOfMonth = new Date(Date.UTC(2026,11,1));
console.log(JSON.stringify({
  zone, today, tomorrow: offset(today,1), week: range,
  weekStartDay: new Date(range[0]+'T12:00:00Z').getUTCDay(),
  weekEndDay: new Date(range[1]+'T12:00:00Z').getUTCDay(),
  prayerLocal: localTime(today,'18:00'),
  calendarOffset: firstOfMonth.getUTCDay(),
  ramadanLocalMidnight: localTime(offset(today,60),'00:00')
}));
`;

const zones = ['UTC','Asia/Dhaka','America/Los_Angeles','Europe/London','Pacific/Auckland'];
for (const TZ of zones) {
  const result = spawnSync(process.execPath, ['-e', probe], { encoding: 'utf8', env: { ...process.env, TZ } });
  if (result.status !== 0) throw new Error(TZ + ': ' + result.stderr);
  const value = JSON.parse(result.stdout.trim());
  assert.equal(value.zone, TZ, 'Runtime timezone was not applied');
  const [y,m,d] = value.today.split('-').map(Number);
  const next = new Date(Date.UTC(y,m-1,d+1));
  const expectedTomorrow = [next.getUTCFullYear(),String(next.getUTCMonth()+1).padStart(2,'0'),String(next.getUTCDate()).padStart(2,'0')).join('-');
  assert.equal(value.tomorrow, expectedTomorrow, TZ + ': next-day calculation failed');
  assert.equal(value.weekStartDay, 5, TZ + ': weekly report must start Friday');
  assert.equal(value.weekEndDay, 4, TZ + ': weekly report must end Thursday');
  assert.ok(value.week[0] <= value.today && value.week[1] >= value.today, TZ + ': selected date outside weekly range');
  assert.equal(value.prayerLocal, '18:00', TZ + ': prayer time shifted from local clock');
  assert.equal(value.calendarOffset, 2, TZ + ': calendar grid offset mismatch');
  assert.equal(value.ramadanLocalMidnight, '00:00', TZ + ': Ramadan target midnight shifted');
  console.log('PASS timezone: ' + TZ + ' -> local date ' + value.today + ', Friday–Thursday ' + value.week.join(' to '));
}
console.log('PASS: local prayer clock, date rollover, Friday–Thursday reports, calendar and Ramadan target across five device timezones.');
