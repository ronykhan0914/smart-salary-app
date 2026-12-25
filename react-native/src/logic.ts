// Smart Salary — হিসাবের লজিক (বর্তমান অ্যাপ ও Native সংস্করণের যাচাইকৃত সূত্র হুবহু)
export const MEDICAL = 750, FOOD = 1250, TRANSPORT = 450;
export interface Structure { basic: number; house: number; medical: number; travel: number; food: number; otRate: number; total: number; }
export function structureFromTotal(total: number): Structure {
  const fixed = MEDICAL + FOOD + TRANSPORT;
  if (total <= fixed) return { basic: 0, house: 0, medical: MEDICAL, travel: TRANSPORT, food: FOOD, otRate: 0, total: fixed };
  const basic = (total - fixed) / 1.5;
  const house = basic * 0.5;
  return { basic, house, medical: MEDICAL, travel: TRANSPORT, food: FOOD, otRate: basic / 208 * 2, total: basic + house + fixed };
}
export const perDay = (salary: number) => salary / 30;
export function dailyAllowances(shift: string, hours: number) {
  if (shift === 'A') return { tiffin: 0, night: 0 };
  if (shift === 'B' && hours >= 1) return { tiffin: 0, night: 45 };
  if (shift === 'General' && hours === 7) return { tiffin: 0, night: 100 };
  if (shift === 'General' && hours === 5) return { tiffin: 22, night: 0 };
  return { tiffin: 0, night: 0 };
}
export interface DayRecord { d: string; st: string; sh: string; oh: number; ti: number; ni: number; leaveType?: string; }
export function dayCalc(r: DayRecord, monthlyTotal: number) {
  const s = structureFromTotal(monthlyTotal);
  const pd = perDay(monthlyTotal);
  const absent = r.st === 'অনুপস্থিত' || r.st === 'অনুপস্থিতি';
  const isFriday = new Date(r.d + 'T00:00:00').getDay() === 5;
  const wage = isFriday ? pd : absent ? 0 : pd;
  const a = dailyAllowances(r.sh, r.oh);
  const ot = r.oh * s.otRate;
  return { wage, ot, tiffin: a.tiffin, night: a.night, total: wage + ot + a.tiffin + a.night };
}
export function monthSummary(records: DayRecord[], monthlyTotal: number) {
  let wage = 0, ot = 0, ti = 0, ni = 0, hours = 0;
  for (const r of records) { const d = dayCalc(r, monthlyTotal); wage += d.wage; ot += d.ot; ti += d.tiffin; ni += d.night; hours += r.oh; }
  return {
    presentDays: records.filter(r => r.st === 'কাজ').length,
    absentDays: records.filter(r => r.st === 'অনুপস্থিত' || r.st === 'অনুপস্থিতি').length,
    leaveDays: records.filter(r => r.st === 'ছুটি').length,
    weeklyOffDays: records.filter(r => r.st === 'সাপ্তাহিক ছুটি').length,
    overtimeHours: hours, wageTotal: wage, otTotal: ot, tiffinTotal: ti, nightTotal: ni,
    allowanceTotal: ti + ni, estimatedPay: wage + ot + ti + ni,
  };
}
export interface PayslipInputs { arrears?: number; bonus?: number; shiftBonus?: number; festival?: number; adjustment?: number; fund?: number; bus?: number; relativeDed?: number; loan?: number; qsDed?: number; maternityAdjustment?: number; advance?: number; absenceDed?: number; tax?: number; stamp?: number; unpaidDed?: number; }
export function payslip(records: DayRecord[], monthlyTotal: number, i: PayslipInputs) {
  const s = monthSummary(records, monthlyTotal);
  const adj = i.adjustment || 0;
  const gross = monthlyTotal + s.allowanceTotal + (i.arrears || 0) + (i.bonus || 0) + (i.shiftBonus || 0) + (i.festival || 0) + s.otTotal + Math.max(0, adj);
  const deductions = Math.max(0, i.fund || 0) + (i.bus || 0) + (i.relativeDed || 0) + (i.loan || 0) + (i.qsDed || 0) + Math.max(0, i.maternityAdjustment || 0) + (i.advance || 0) + (i.absenceDed || 0) + (i.tax || 0) + (i.stamp || 0) + (i.unpaidDed || 0) + Math.max(0, -adj);
  return { structure: structureFromTotal(monthlyTotal), summary: s, gross, deductions, net: gross - deductions };
}
export const LEAVE_TYPES: [string, string][] = [['leave','নৈমিত্তিক ছুটি'],['illness','অসুস্থতা ছুটি'],['compensatory','কম্পেনসেটরি ছুটি'],['earned','অর্জিত ছুটি'],['unpaid','বিনা বেতন ছুটি'],['umrah','উমরাহ হজ্জ্ব ছুটি'],['special','স্পেশাল ছুটি']];
export function leaveSummary(records: DayRecord[]) {
  const leave = records.filter(r => r.st === 'ছুটি');
  const rows = LEAVE_TYPES.map(([type, label]) => ({ type, label, days: leave.filter(r => r.leaveType === type).length }));
  const legacy = leave.filter(r => !LEAVE_TYPES.some(([t]) => t === r.leaveType)).length;
  if (legacy > 0) rows.push({ type: 'legacy', label: 'পূর্বের রেকর্ড', days: legacy });
  return { rows, totalLeave: leave.length, absentDays: records.filter(r => r.st === 'অনুপস্থিত').length, govtHoliday: records.filter(r => r.st === 'সরকারি ছুটি').length, weeklyOff: records.filter(r => r.st === 'সাপ্তাহিক ছুটি').length };
}
export const GRADE_SALARIES = [21500, 20000, 19200, 17000, 9875];
export const round2 = (v: number) => Math.round(v * 100) / 100;

// ---- তাকওয়া: নামাজের সময় (namaz-module.js nmOfflinePrayerTimings হুবহু) ----
export const PRAYERS: [string, string][] = [['fajr','ফজর'],['dhuhr','যোহর'],['asr','আসর'],['maghrib','মাগরিব'],['isha','এশা']];
export const METHODS: [number, string][] = [[1,'করাচি (ফজর/ইশা ১৮°)'],[3,'মুসলিম ওয়ার্ল্ড লিগ (১৮°/১৭°)'],[2,'ISNA (১৫°/১৫°)'],[5,'মিশর (১৯.৫°/১৭.৫°)'],[4,'উম্মুল কুরা (১৮.৫°, ইশা +৯০ মিনিট)'],[0,'শিয়া ইসনা আশারি (১৬°/১৪°)']];
const METHOD_CFG: Record<number, {fajr:number; isha?:number; ishaMinutes?:number; maghrib?:number}> = {
  0:{fajr:16,isha:14,maghrib:4},1:{fajr:18,isha:18},2:{fajr:15,isha:15},3:{fajr:18,isha:17},
  4:{fajr:18.5,ishaMinutes:90},5:{fajr:19.5,isha:17.5},7:{fajr:17.7,isha:14,maghrib:4},
  8:{fajr:19.5,ishaMinutes:90},9:{fajr:18,isha:17.5},10:{fajr:18,ishaMinutes:90},
  11:{fajr:20,isha:18},12:{fajr:12,isha:12},13:{fajr:18,isha:17},14:{fajr:16,isha:15},
  15:{fajr:18,isha:18.5},16:{fajr:18.2,isha:18.2},17:{fajr:16,isha:14,maghrib:4}};
export function shiftTime(hhmm: string, delta: number) {
  const p = hhmm.split(':'); if (p.length !== 2) return hhmm;
  const n = ((+p[0] * 60 + +p[1] + delta) % 1440 + 1440) % 1440;
  return String(Math.floor(n / 60)).padStart(2, '0') + ':' + String(n % 60).padStart(2, '0');
}
export interface PrayerTimings { fajr: string; sunrise: string; dhuhr: string; asr: string; maghrib: string; sunset: string; isha: string; sehriEnd: string; iftar: string; }
export function prayerTimes(date: Date, lat: number, lon: number, method = 1, school = 1, offsets: Record<string, number> = {}): PrayerTimings {
  const rad = Math.PI / 180, deg = 180 / Math.PI, tz = 6;
  const year = date.getFullYear(), month = date.getMonth() + 1, day = date.getDate();
  const a = Math.floor((14 - month) / 12), yy = year + 4800 - a, mm = month + 12 * a - 3;
  const jdn = day + Math.floor((153 * mm + 2) / 5) + 365 * yy + Math.floor(yy / 4) - Math.floor(yy / 100) + Math.floor(yy / 400) - 32045;
  const jd = jdn - 0.5 + (12 - tz) / 24, t = (jd - 2451545) / 36525;
  const l0 = (280.46646 + 36000.76983 * t + 0.0003032 * t * t) % 360;
  const m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) % 360;
  const e = 0.016708634 - 0.000042037 * t - 0.0000001267 * t * t;
  const c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * Math.sin(m * rad) + (0.019993 - 0.000101 * t) * Math.sin(2 * m * rad) + 0.000289 * Math.sin(3 * m * rad);
  const lambda = l0 + c - 0.00569 - 0.00478 * Math.sin((125.04 - 1934.136 * t) * rad);
  const epsilon = 23.439291 - 0.0130042 * t + 0.00256 * Math.cos((125.04 - 1934.136 * t) * rad);
  const decl = Math.asin(Math.sin(epsilon * rad) * Math.sin(lambda * rad)) * deg;
  const y = Math.pow(Math.tan(epsilon * rad / 2), 2);
  const equation = 4 * deg * (y * Math.sin(2 * l0 * rad) - 2 * e * Math.sin(m * rad) + 4 * e * y * Math.sin(m * rad) * Math.cos(2 * l0 * rad) - 0.5 * y * y * Math.sin(4 * l0 * rad) - 1.25 * e * e * Math.sin(2 * m * rad));
  const noon = 12 + tz - lon / 15 - equation / 60;
  const hourAngle = (alt: number) => {
    const ratio = (Math.sin(alt * rad) - Math.sin(lat * rad) * Math.sin(decl * rad)) / (Math.cos(lat * rad) * Math.cos(decl * rad));
    return Math.acos(Math.max(-1, Math.min(1, ratio))) * deg / 15;
  };
  const cfg = METHOD_CFG[method] || METHOD_CFG[1];
  const sunrise = noon - hourAngle(-0.833), sunset = noon + hourAngle(-0.833);
  const maghrib = cfg.maghrib ? noon + hourAngle(-cfg.maghrib) : sunset;
  const asrAlt = Math.atan(1 / ((school === 0 ? 1 : 2) + Math.tan(Math.abs(lat - decl) * rad))) * deg;
  const asr = noon + hourAngle(asrAlt);
  let ishaMinutes = cfg.ishaMinutes || 0;
  if (method === 4 && hijri(date).month === 9) ishaMinutes = 120;
  const isha = ishaMinutes ? maghrib + ishaMinutes / 60 : noon + hourAngle(-(cfg.isha || 18));
  const fajr = noon - hourAngle(-cfg.fajr);
  const fmt = (v: number, key: string) => {
    const delta = key === 'Sunrise' || key === 'Sunset' ? 0 : Math.max(-15, Math.min(15, offsets[key] || 0));
    const n = ((Math.round(v * 60) + delta) % 1440 + 1440) % 1440;
    return String(Math.floor(n / 60)).padStart(2, '0') + ':' + String(n % 60).padStart(2, '0');
  };
  const fajrS = fmt(fajr, 'Fajr'), maghribS = fmt(maghrib, 'Maghrib');
  return { fajr: fajrS, sunrise: fmt(sunrise, 'Sunrise'), dhuhr: fmt(noon + 1 / 60, 'Dhuhr'), asr: fmt(asr, 'Asr'), maghrib: maghribS, sunset: fmt(sunset, 'Sunset'), isha: fmt(isha, 'Isha'), sehriEnd: shiftTime(fajrS, -3), iftar: shiftTime(maghribS, 3) };
}
export function qiblaBearing(lat: number, lon: number) {
  const rad = (x: number) => x * Math.PI / 180;
  const kaabaLat = rad(21.4225), dl = rad(39.8262) - rad(lon), phi = rad(lat);
  const deg = Math.atan2(Math.sin(dl), Math.cos(phi) * Math.tan(kaabaLat) - Math.sin(phi) * Math.cos(dl)) * 180 / Math.PI;
  return (deg + 360) % 360;
}
export const HIJRI_MONTHS = ['মুহাররম','সফর','রবিউল আউয়াল','রবিউস সানি','জমাদিউল আউয়াল','জমাদিউস সানি','রজব','শাবান','রমজান','শাওয়াল','জিলকদ','জিলহজ'];
export function hijri(date: Date) {
  const a = Math.floor((14 - (date.getMonth() + 1)) / 12);
  const yy = date.getFullYear() + 4800 - a, mm = date.getMonth() + 1 + 12 * a - 3;
  const jdn = date.getDate() + Math.floor((153 * mm + 2) / 5) + 365 * yy + Math.floor(yy / 4) - Math.floor(yy / 100) + Math.floor(yy / 400) - 32045;
  const days = jdn - 1948440;
  const year = Math.floor((30 * days + 10646) / 10631);
  const yearStart = (year - 1) * 354 + Math.floor((3 + 11 * year) / 30);
  const doy = days - yearStart;
  const month = Math.min(12, Math.floor(2 * doy / 59) + 1);
  const monthStart = Math.ceil(29.5 * (month - 1));
  const day = doy - monthStart + 1;
  return { year, month, day, monthName: HIJRI_MONTHS[month - 1], text: `${day} ${HIJRI_MONTHS[month - 1]} ${year} হিজরি (গণনাভিত্তিক সম্ভাব্য তারিখ)` };
}
export const IMPORTANT_DATES: [string, string][] = [['১ মহররম','ইসলামি নববর্ষ'],['১০ মহররম','আশুরা'],['১২ রবিউল আউয়াল','ঈদে মিলাদুন্নবী (সা.)'],['২৭ রজব','শবে মেরাজ'],['১৫ শাবান','শবে বরাত'],['১ রমজান','রমজান শুরু'],['২৭ রমজান','শবে কদর (সম্ভাব্য)'],['১ শাওয়াল','ঈদুল ফিতর'],['৯ জিলহজ','আরাফার দিন'],['১০ জিলহজ','ঈদুল আজহা']];
