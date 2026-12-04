import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const html = await readFile(new URL('../index.html', import.meta.url), 'utf8');

// Splash entry regression: the original button remains clickable and the intro script
// supplies the fingerprint artwork without replacing the app's startApp action.
assert.match(html, /<button id="enterSplash"[^>]*onclick="window\.startApp\(\)">[\s\S]*?প্রবেশ করুন<\/button>/,
  'Splash button must retain its original startApp action and visible label');
assert.ok(html.includes("fingerprint-disc") && html.includes("fingerprint-label"),
  'Splash intro must supply the fingerprint artwork and label');

const introStart = html.slice(html.indexOf('function startIntro(){'), html.indexOf('\n}', html.indexOf('function startIntro(){')) + 2);
assert.ok(introStart.indexOf("portrait.classList.add('show')") < introStart.indexOf("reveal(greeting"),
  'Splash must reveal the portrait before Salam');
assert.ok(introStart.indexOf("reveal(greeting") < introStart.indexOf("reveal(bismillah"),
  'Splash must reveal Salam before Bismillah');
assert.ok(introStart.indexOf("reveal(bismillah") < introStart.indexOf("tagline.classList.add('show')"),
  'Splash must reveal Bismillah before the description');
assert.ok(introStart.indexOf("tagline.classList.add('show')") < introStart.indexOf("credit.classList.add('show')"),
  'Splash must reveal the description before the editor credit');
assert.ok(html.includes('#splash.entry-ready #enterSplash') && html.includes('linear-gradient(135deg,#fff2bd'),
  'Splash entry button must use the requested premium gold style');
assert.ok(html.includes('onclick="savePayslipPng()"'), 'Payslip submenu download button must invoke PNG export');
const pngStart = html.indexOf('async function savePayslipPng(){');
const pngEnd = html.indexOf('window.savePayslipPng=savePayslipPng;', pngStart);
const pngExporter = html.slice(pngStart, pngEnd);
assert.ok(pngStart >= 0 && pngExporter.includes('native.savePngToGallery'),
  'Payslip PNG exporter must save directly to the Android gallery');
assert.ok(pngExporter.indexOf('native.savePngToGallery') < pngExporter.indexOf('native.savePngToDownloads'),
  'Payslip PNG exporter must prefer Gallery and use Downloads only as fallback');

const nativeSetup = await readFile(new URL('../android-wrapper/setup-native-plugins.mjs', import.meta.url), 'utf8');
const finalFixes = await readFile(new URL('../android-wrapper/final-fixes.js', import.meta.url), 'utf8');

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

// Calendar and attendance bonus regression: Friday, official holiday and weekly off
// are not required working-day entries, but their daily wage remains payable.
const pad = n => String(n).padStart(2, '0');
let activeEntries = [];
const monthEntriesMock = () => activeEntries;
const monthWorkCalendar = new Function(
  'monthEntries', 'days', 'pad',
  declaration('monthWorkCalendar') + '; return monthWorkCalendar;'
)(monthEntriesMock, (y, m) => new Date(y, m, 0).getDate(), pad);
const year = 2026, month = 11;
for (let d = 1; d <= 30; d++) {
  const date = year + '-' + pad(month) + '-' + pad(d);
  if (new Date(year, month - 1, d).getDay() === 5) continue;
  activeEntries.push({ d: date, st: d === 9 ? 'সরকারি ছুটি' : d === 10 ? 'সাপ্তাহিক ছুটি' : 'কাজ' });
}
const calendar = monthWorkCalendar('test', year, month);
assert.equal(calendar.fridays, 4, 'All November 2026 Fridays must be excluded from workday count');
assert.equal(calendar.holidayDays, 2, 'Official and weekly holidays must be counted separately from workdays');
assert.equal(calendar.workingDays, 24, 'Only actual working dates should be required for a complete month');
assert.ok(!calendar.workingDates.includes('2026-11-09') && !calendar.workingDates.includes('2026-11-10'));

const monthlyAutoBonuses = new Function(
  'monthWorkCalendar', 'getU',
  declaration('monthlyAutoBonuses') + '; return monthlyAutoBonuses;'
)(monthWorkCalendar, () => ({ attB: 500, shiftB: 300, festivalMonths: '', festivalBonus: 0 }));
const oneLeaveEntries = activeEntries.map(x => ({ ...x }));
oneLeaveEntries.find(x => calendar.workingDates.includes(x.d)).st = 'ছুটি';
activeEntries = oneLeaveEntries;
const oneLeave = monthlyAutoBonuses('test', year, month);
assert.equal(oneLeave.isComplete, true);
assert.equal(oneLeave.attendanceBonus, 500, 'Exactly one leave must retain the attendance bonus');
const twoLeaveEntries = activeEntries.map(x => ({ ...x }));
twoLeaveEntries.filter(x => calendar.workingDates.includes(x.d)).slice(0, 2).forEach(x => { x.st = 'ছুটি'; });
activeEntries = twoLeaveEntries;
assert.equal(monthlyAutoBonuses('test', year, month).attendanceBonus, 0, 'Two leaves must remove attendance bonus');
const absentEntries = activeEntries.map(x => ({ ...x }));
absentEntries.find(x => calendar.workingDates.includes(x.d)).st = 'অনুপস্থিত';
activeEntries = absentEntries;
assert.equal(monthlyAutoBonuses('test', year, month).attendanceBonus, 0, 'Absence must remove attendance bonus');

const dayCalcMatch = html.match(/function dayCalc\(e,perDay,rate\)\{[^\n]*\}/);
assert.ok(dayCalcMatch, 'Daily wage calculator must exist');
const dayCalc = new Function(dayCalcMatch[0] + '; return dayCalc;')();
for (const status of ['কাজ', 'ছুটি', 'সরকারি ছুটি', 'সাপ্তাহিক ছুটি']) {
  assert.equal(dayCalc({ st: status, oh: 0, ti: 0, ni: 0 }, 100, 10).wage, 100, status + ' must receive full-day wage');
}
assert.equal(dayCalc({ st: 'অনুপস্থিত', oh: 0, ti: 0, ni: 0 }, 100, 10).wage, 0);

const slipStart = html.indexOf('function slip(u,S){');
assert.ok(slipStart >= 0, 'Payslip renderer must exist');
const slip = html.slice(slipStart, html.indexOf('\nasync function printCurrentPage', slipStart));
assert.ok(slip.includes('const manualReceivedOnly=r.tAuto===false'), 'Manual historical salary must not show invented salary breakdown');
assert.ok(slip.includes("manualReceivedOnly?pv('হাতে প্রাপ্ত বেতন'"), 'Manual payslip must show received salary separately');
assert.ok(slip.includes("pv('ভবিষ্যৎ তহবিল কর্তন',tk(r.fund||0))"), 'Manual payslip must show future fund deduction separately');
assert.ok(slip.includes('escapeSlipText(u.company||\'\')'), 'Company name must be escaped in payslip output');
assert.ok(slip.includes("pv('সাধারণ/চিকিৎসা ছুটি'"), 'Office payslip must include its leave-category breakdown');
assert.ok(slip.includes("pv('পারিবারিক ছুটি',bn(leaveCount('family')))"), 'Family leave must be reflected in the payslip');
assert.ok(slip.includes("pv('অসুস্থতা ছুটি',bn(leaveCount('illness')))"), 'Illness leave must be reflected in the payslip');
assert.ok(slip.includes("leaveData.filter(x=>x.type!=='absence')"), 'Absence must not be counted as leave in the payslip');
assert.ok((html.match(/const SLIP_THEMES=\[/g) || []).length === 1, 'Payslip theme selector definition must remain present');
const themeStart = html.indexOf('const SLIP_THEMES=['), themeEnd = html.indexOf('];', themeStart);
const themeList = html.slice(themeStart, themeEnd);
assert.equal((themeList.match(/\['/g) || []).length, 10, 'All ten selectable payslip themes must remain available');

const syncStart = html.indexOf('async function cloudRestore(k){');
const syncEnd = html.indexOf('\nasync function cloudPoll', syncStart);
const cloudRestore = html.slice(syncStart, syncEnd);
assert.ok(cloudRestore.includes('localValues.some'), 'First cloud restore must detect local-only fund years and months');
const startSyncStart = html.indexOf('function startCloudSync(k){');
const startSyncEnd = html.indexOf('\n}', startSyncStart);
assert.ok(html.slice(startSyncStart, startSyncEnd).includes("window.addEventListener('online'"), 'Pending offline changes must retry when the network returns');

assert.ok(html.includes('if(!dataUrl)dataUrl=await svgCapture()'), 'Payslip PNG export must retain its offline SVG fallback');
assert.ok(finalFixes.includes('window.savePayslipPng = window.savePayslipPng || savePayslipPng;'),
  'Android final fixes must not overwrite the main robust payslip exporter');
assert.ok(nativeSetup.includes('@PluginMethod\n    public void saveToDownloads(PluginCall call)'), 'Native JSON backup method must be exposed to Capacitor');
assert.ok(nativeSetup.includes('@PluginMethod\n    public void savePngToDownloads(PluginCall call)'), 'Native payslip PNG Downloads method must be exposed to Capacitor');
assert.ok(nativeSetup.includes('@PluginMethod\n    public void savePngToGallery(PluginCall call)'), 'Native payslip PNG Gallery method must be exposed to Capacitor');
assert.ok(nativeSetup.includes('registerPlugin(NativePrintPlugin.class)'), 'Native Android print plugin must be registered');

console.log('Smart Salary regression tests passed: OT allowances, salary normalization, legacy records, salary history, 2026 holiday/leave bonuses, full-day wage rules, manual payslip/fund separation, ten themes, offline sync retry, and native backup/PNG/print bridges.');
