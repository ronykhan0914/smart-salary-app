import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const html = await readFile(new URL('../index.html', import.meta.url), 'utf8');
const nativeSetup = await readFile(new URL('../android-wrapper/setup-native-plugins.mjs', import.meta.url), 'utf8');

function declaration(name) {
  const pattern = new RegExp('function\\s+' + name + '\\s*\\([^)]*\\)\\s*\\{[\\s\\S]*?\\n\\}', 'm');
  const match = html.match(pattern);
  assert.ok(match, 'Missing function: ' + name);
  return match[0];
}

const dailySource = declaration('dailyAllowances');
const dailyAllowances = new Function(
  'TIFFIN_OT_MIN', 'TIFFIN_AMT', 'NIGHT_SHIFT', 'NIGHT_AMT', 'GENERAL_NIGHT_OT', 'GENERAL_NIGHT_AMT',
  dailySource + '; return dailyAllowances;'
)(5, 22, 'B', 45, 7, 100);

const expected = [
  ['General 5h', 'General', 5, 22, 0],
  ['A Shift 5h', 'A', 5, 0, 0],
  ['General 7h', 'General', 7, 0, 100],
  ['A Shift 7h', 'A', 7, 0, 0],
  ['B Shift 3h', 'B', 3, 0, 45],
  ['B Shift 5h', 'B', 5, 0, 45],
  ['B Shift 5.5h', 'B', 5.5, 0, 45],
  ['B Shift 7h', 'B', 7, 0, 0],
];
for (const [label, shift, hours, tiffin, night] of expected) {
  assert.deepEqual(dailyAllowances(shift, hours), { ti: tiffin, ni: night }, label);
}

const ratesOf = new Function(declaration('ratesOf') + '; return ratesOf;')();
const normalized = ratesOf({
  e: { basic: '15000', house: '7500', medical: '750', travel: '450', food: '1250' },
  adj: '100'
});
assert.equal(normalized.sal, 25050, 'Salary components must be numeric, not concatenated strings');
assert.equal(normalized.perDay, 835);
assert.ok(Math.abs(normalized.rate - (15000 / 208 * 2)) < 1e-10);

const calcR = new Function('getU', declaration('calcR') + '; return calcR;')(() => ({
  e: { basic: 100, house: 50 }, adj: 10
}));
const legacyRecord = calcR('test', {
  bonus: '500', ot: '1000', shift: '200', festival: '100',
  fund: '565', transport: '100'
});
assert.equal(legacyRecord.sal, 160);
assert.equal(legacyRecord.add, 1800, 'Legacy salary additions must be added numerically');
assert.equal(legacyRecord.ded, 665, 'Legacy deductions must be added numerically');
assert.equal(legacyRecord.pay, 1295);

const historyStart = html.indexOf('function salaryHistoryView(u,R){');
const historyEnd = html.indexOf('\nlet leaveCalY=', historyStart);
assert.ok(historyStart >= 0 && historyEnd > historyStart, 'Salary history function must exist');
const history = html.slice(historyStart, historyEnd);
assert.ok(history.indexOf('const legacyFund=') < history.indexOf('Object.keys(legacyFund)'), 'Legacy fund must be initialized before use');
assert.ok(history.includes('Number(r.y)===yr'), 'Historical years must compare numeric values safely');
assert.ok(history.includes('legacyOnlyFund'), 'Legacy-only fund deductions must remain included in lifetime totals');

const selectStart = html.lastIndexOf('window.selectInputDay=function(day){');
const selectEnd = html.indexOf('};', selectStart);
assert.ok(selectStart >= 0 && selectEnd > selectStart, 'Final calendar date selector must exist');
assert.ok(html.slice(selectStart, selectEnd).includes("show('input')"), 'Selecting a calendar day must reload the selected day form');
const editStart = html.lastIndexOf('window.editInputDay=function(dateText){');
const editEnd = html.indexOf('};', editStart);
assert.ok(editStart >= 0 && editEnd > editStart, 'Final saved-day editor must exist');
assert.ok(html.slice(editStart, editEnd).includes("String(dateText).split('-')"), 'Saved-day editor must accept the ISO date emitted by the entry list');
const saveDayStart = html.lastIndexOf('saveDay2=function(){');
const saveDayEnd = html.indexOf('};', saveDayStart);
assert.ok(saveDayStart >= 0 && saveDayEnd > saveDayStart, 'Final daily save handler must exist');
assert.ok(html.slice(saveDayStart, saveDayEnd).includes('...calcPrev()'), 'Daily save must use the active allowance calculation');

assert.equal((html.match(/function totalsCard\(/g) || []).length, 1, 'Only one active totalsCard function should remain');
assert.ok(nativeSetup.includes('@PluginMethod\n    public void saveToDownloads(PluginCall call)'), 'Native JSON backup method must be exposed to Capacitor');

console.log('Smart Salary regression tests passed: 8 OT allowance cases, salary normalization, legacy record math, salary-history ordering/totals, active calendar selection/edit/save, and native backup bridge.');
