import { structureFromTotal, monthSummary, payslip, prayerTimes, qiblaBearing, hijri, round2, DayRecord } from '../src/logic';

test('বেতন কাঠামো 19200', () => {
  const s = structureFromTotal(19200);
  expect(round2(s.basic)).toBe(11166.67);
  expect(round2(s.house)).toBe(5583.33);
  expect(round2(s.otRate)).toBe(107.37);
  expect(round2(s.total)).toBe(19200);
});
test('মাসের সারসংক্ষেপ নমুনা', () => {
  const recs: DayRecord[] = [
    { d: '2026-12-21', st: 'কাজ', sh: 'General', oh: 5, ti: 22, ni: 0 },
    { d: '2026-12-22', st: 'কাজ', sh: 'B', oh: 2, ti: 0, ni: 45 },
    { d: '2026-12-23', st: 'কাজ', sh: 'General', oh: 0, ti: 0, ni: 0 },
    { d: '2026-12-24', st: 'অনুপস্থিত', sh: 'General', oh: 0, ti: 0, ni: 0 },
  ];
  const s = monthSummary(recs, 19200);
  expect(round2(s.wageTotal)).toBe(1920);
  expect(round2(s.otTotal)).toBe(751.6);
  expect(round2(s.estimatedPay)).toBe(2738.6);
});
test('পে-স্লিপ gross/net', () => {
  const recs: DayRecord[] = [{ d: '2026-12-21', st: 'কাজ', sh: 'General', oh: 5, ti: 22, ni: 0 }];
  const p = payslip(recs, 19200, { bonus: 500, fund: 600, bus: 210 });
  expect(round2(p.gross)).toBe(20258.86);
  expect(round2(p.net)).toBe(19448.86);
});
test('নামাজের সময় ঢাকা 2026-12-25', () => {
  const t = prayerTimes(new Date(2026, 11, 25), 23.8103, 90.4125, 1, 1);
  expect(t.fajr).toBe('05:17');
  expect(t.asr).toBe('15:42');
  expect(t.isha).toBe('18:39');
  expect(t.sehriEnd).toBe('05:14');
});
test('কিবলা ও হিজরি', () => {
  expect(round2(qiblaBearing(23.8103, 90.4125))).toBe(277.57);
  const h = hijri(new Date(2026, 11, 25));
  expect(h.day).toBe(15); expect(h.month).toBe(7); expect(h.year).toBe(1448);
});
