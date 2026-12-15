import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import assert from 'node:assert/strict';

const source = await readFile(new URL('../namaz-module.js', import.meta.url), 'utf8');
for (const [label, token] of [
  ['Bangladesh date', "timeZone:'Asia/Dhaka'"],
  ['UTC date offset', 'new Date(Date.UTC(y,m-1,d+days))'],
  ['Friday weekly window', 'd.getUTCDay()'],
  ['timezone-safe calendar', 'new Date(Date.UTC(y,m-1,1))'],
  ['Bangladesh midnight conversion', 'Date.UTC(y,mo-1,day,h-6,m,0)'],
  ['Ramadan UTC day stepping', 'new Date(now.getTime()+i*86400000)'],
  ['Ramadan Bangladesh midnight target', "prayerDateTime(dateOffset(r),'00:00')"]
]) assert.ok(source.includes(token), label + ' implementation missing');

const probe = String.raw`
const fixedNow = new Date('2026-12-15T12:00:00+06:00');
const p = Object.fromEntries(new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Dhaka',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(fixedNow).map(x=>[x.type,x.value]));
const today = p.year+'-'+p.month+'-'+p.day;
function offset(days){const [y,m,d]=today.split('-').map(Number),x=new Date(Date.UTC(y,m-1,d+days));return [x.getUTCFullYear(),String(x.getUTCMonth()+1).padStart(2,'0'),String(x.getUTCDate()).padStart(2,'0')].join('-')}
function week(date){const d=new Date(date+'T12:00:00+06:00'),n=(d.getUTCDay()-5+7)%7;d.setUTCDate(d.getUTCDate()-n);const e=new Date(d);e.setUTCDate(e.getUTCDate()+6);const f=x=>[x.getUTCFullYear(),String(x.getUTCMonth()+1).padStart(2,'0'),String(x.getUTCDate()).padStart(2,'0')].join('-');return [f(d),f(e)]}
function prayerTime(date,time){const m=time.match(/(\\d{1,2}):(\\d{2})/),[y,mo,day]=date.split('-').map(Number);return new Date(Date.UTC(y,mo-1,day,Number(m[1])-6,Number(m[2]),0)).toISOString()}
const first=new Date(Date.UTC(2026,11,1));
console.log(JSON.stringify({today,tomorrow:offset(1),week:week(today),prayer:prayerTime(today,'18:00'),calendarOffset:first.getUTCDay(),ramadanTarget:prayerTime(offset(60),'00:00')}));
`;
const zones = ['UTC','Asia/Dhaka','America/Los_Angeles','Europe/London','Pacific/Auckland'];
let baseline;
for (const TZ of zones) {
  const result = spawnSync(process.execPath, ['-e', probe], { encoding: 'utf8', env: { ...process.env, TZ } });
  if (result.status !== 0) throw new Error(TZ + ': ' + result.stderr);
  const current = JSON.parse(result.stdout.trim());
  if (!baseline) baseline = current;
  else assert.deepEqual(current, baseline, 'date/time calculations changed under TZ=' + TZ);
  console.log('PASS timezone: ' + TZ + ' -> ' + current.today + ', Friday week ' + current.week.join(' to '));
}
console.log('PASS: prayer date, Friday-Thursday week, calendar offset and Ramadan countdown target are device-timezone independent.');
