import { readFile } from 'node:fs/promises';

const fixture = JSON.parse(await readFile(new URL('./prayer-validation-fixtures.json', import.meta.url), 'utf8'));
const { latitude, longitude } = fixture.location;
const failures = [];
const rows = new Map();

function minutes(value) {
  const match = String(value || '').match(/(\d{1,2}):(\d{2})/);
  if (!match) throw new Error('Invalid prayer time: ' + value);
  return Number(match[1]) * 60 + Number(match[2]);
}
function difference(a, b) {
  const d = Math.abs(minutes(a) - minutes(b));
  return Math.min(d, 1440 - d);
}
function noaaSolar(date, lat, lon, sunrise) {
  const [year, month, day] = date.split('-').map(Number);
  const n = Math.floor((Date.UTC(year, month - 1, day) - Date.UTC(year, 0, 0)) / 86400000);
  const longitudeHour = lon / 15;
  const t = n + ((sunrise ? 6 : 18) - longitudeHour) / 24;
  const meanAnomaly = 0.9856 * t - 3.289;
  const trueLongitude = (meanAnomaly + 1.916 * Math.sin(meanAnomaly * Math.PI / 180) +
    0.020 * Math.sin(2 * meanAnomaly * Math.PI / 180) + 282.634 + 360) % 360;
  let rightAscension = Math.atan(0.91764 * Math.tan(trueLongitude * Math.PI / 180)) * 180 / Math.PI;
  rightAscension = (rightAscension + 360) % 360;
  rightAscension += Math.floor(trueLongitude / 90) * 90 - Math.floor(rightAscension / 90) * 90;
  rightAscension /= 15;
  const sinDeclination = 0.39782 * Math.sin(trueLongitude * Math.PI / 180);
  const cosDeclination = Math.cos(Math.asin(sinDeclination));
  const cosHourAngle = (Math.cos(90.833 * Math.PI / 180) -
    sinDeclination * Math.sin(lat * Math.PI / 180)) /
    (cosDeclination * Math.cos(lat * Math.PI / 180));
  if (cosHourAngle < -1 || cosHourAngle > 1) throw new Error('NOAA solar hour angle out of range for ' + date);
  const hourAngle = (sunrise ? 360 - Math.acos(cosHourAngle) * 180 / Math.PI :
    Math.acos(cosHourAngle) * 180 / Math.PI) / 15;
  const localMeanTime = hourAngle + rightAscension - 0.06571 * t - 6.622;
  const utc = ((localMeanTime - longitudeHour) % 24 + 24) % 24;
  const local = (utc + 6) % 24;
  const total = Math.round(local * 60) % 1440;
  return String(Math.floor(total / 60)).padStart(2, '0') + ':' + String(total % 60).padStart(2, '0');
}
async function fetchCalendar(year, month) {
  const url = 'https://api.aladhan.com/v1/calendar/' + year + '/' + month + '?latitude=' + latitude +
    '&longitude=' + longitude + '&method=' + fixture.aladhan.method +
    '&school=' + fixture.aladhan.school + '&timezonestring=Asia%2FDhaka';
  let lastError;
  for (let attempt = 1; attempt <= 3; attempt++) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 12000);
    try {
      const response = await fetch(url, { signal: controller.signal, cache: 'no-store' });
      if (!response.ok) throw new Error('Aladhan HTTP ' + response.status);
      const payload = await response.json();
      if (payload.code !== 200 || !Array.isArray(payload.data)) throw new Error('Aladhan response schema mismatch');
      payload.data.forEach(item => {
        const [d, m, y] = String(item.date?.gregorian?.date || '').split('-');
        if (d && m && y) rows.set(y + '-' + m + '-' + d, item.timings);
      });
      return;
    } catch (error) {
      lastError = error;
      if (attempt < 3) await new Promise(resolve => setTimeout(resolve, attempt * 1500));
    } finally {
      clearTimeout(timeout);
    }
  }
  throw lastError || new Error('Aladhan request failed for ' + year + '/' + month);
}
await fetchCalendar(2026, 2);
await fetchCalendar(2027, 2);
await fetchCalendar(2027, 3);
console.log('Validation source: ' + fixture.name + ' + ' + fixture.ramadan2027Dhaka.name);
console.log('2027 official timetable published: ' + fixture.ramadan2027Dhaka.publicationDate + '; ' + fixture.ramadan2027Dhaka.sourceNote);
console.log('Aladhan method=' + fixture.aladhan.method + ', Hanafi school=' + fixture.aladhan.school + ', timezone=' + fixture.location.timezone);
for (const expected of [...fixture.dates, ...fixture.ramadan2027Dhaka.dates]) {
  const timings = rows.get(expected.date);
  if (!timings) { failures.push(expected.date + ': Aladhan date missing'); continue; }
  const fajr = String(timings.Fajr).match(/(\d{1,2}:\d{2})/)?.[1];
  const maghrib = String(timings.Maghrib).match(/(\d{1,2}:\d{2})/)?.[1];
  const sunrise = String(timings.Sunrise).match(/(\d{1,2}:\d{2})/)?.[1];
  const sunset = String(timings.Sunset).match(/(\d{1,2}:\d{2})/)?.[1];
  if (!fajr || !maghrib || !sunrise || !sunset) { failures.push(expected.date + ': Aladhan time fields missing'); continue; }
  const fajrDiff = difference(fajr, expected.fajr);
  const maghribDiff = difference(maghrib, expected.maghrib);
  const noaaRise = noaaSolar(expected.date, latitude, longitude, true);
  const noaaSet = noaaSolar(expected.date, latitude, longitude, false);
  const riseDiff = difference(sunrise, noaaRise);
  const setDiff = difference(sunset, noaaSet);
  console.log(expected.date + ' | IF Fajr Δ' + fajrDiff + 'm | IF Maghrib Δ' + maghribDiff +
    'm | NOAA sunrise Δ' + riseDiff + 'm | NOAA sunset Δ' + setDiff + 'm');
  if (expected.sehri && ![3, 4].includes(difference(expected.fajr, expected.sehri))) failures.push(expected.date + ': official Sehri/Fajr interval is outside the published 3–4 minute range');
  const fajrTolerance = Number(expected.fajrToleranceMinutes ?? fixture.toleranceMinutes);
  if (fajrDiff > fajrTolerance) failures.push(expected.date + ': Fajr differs from Islamic Foundation by ' + fajrDiff + 'm (tolerance ' + fajrTolerance + 'm)');
  if (maghribDiff > fixture.toleranceMinutes) failures.push(expected.date + ': Maghrib differs from Islamic Foundation by ' + maghribDiff + 'm');
  if (riseDiff > 2) failures.push(expected.date + ': Sunrise differs from NOAA by ' + riseDiff + 'm');
  if (setDiff > 2) failures.push(expected.date + ': Sunset differs from NOAA by ' + setDiff + 'm');
}
if (failures.length) {
  console.error('FAIL: ' + failures.join(' | '));
  process.exitCode = 1;
} else {
  console.log('PASS: 40 Islamic Foundation Dhaka dates (2026 and all 30 days of 2027) and 80 NOAA solar comparisons are within tolerance.');
}
