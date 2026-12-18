import fs from 'node:fs';

const file = 'index.html';
const source = fs.readFileSync(file, 'utf8');
const forbidden = /weather|seasonal-atmosphere|ss-seasonal|ss-dashboard-weather|weatherAmbience|weatherLiveLayer|ssWeather|salaryWeather|live-weather-particle|ss-season-particle|ss-season-(?:drift|rain|ripple|mist|glow)|ssDashboardWeather/i;

function cleanCss(css, extraSelector) {
  css = css.replace(/\/\*[\s\S]*?\*\//g, comment => forbidden.test(comment) ? '' : comment);
  function parse(input) {
    let output = '', index = 0;
    while (index < input.length) {
      const open = input.indexOf('{', index);
      if (open < 0) { output += input.slice(index); break; }
      const header = input.slice(index, open).trim();
      let depth = 1, end = open + 1, quote = '', escaped = false;
      for (; end < input.length && depth; end++) {
        const char = input[end];
        if (quote) {
          if (escaped) escaped = false;
          else if (char === '\\\\') escaped = true;
          else if (char === quote) quote = '';
          continue;
        }
        if (char === '"' || char === "'") quote = char;
        else if (char === '{') depth++;
        else if (char === '}') depth--;
      }
      if (depth) { output += input.slice(index); break; }
      const body = input.slice(open + 1, end - 1);
      if (/^@(?:media|supports|container|layer|document)\\b/i.test(header)) {
        const nested = parse(body);
        if (nested.trim()) output += header + '{' + nested + '}';
      } else if (/^@(?:-\\w+-)?keyframes\\b/i.test(header)) {
        if (!forbidden.test(header)) output += header + '{' + body + '}';
      } else if (header.startsWith('@')) {
        if (!forbidden.test(header)) output += header + '{' + body + '}';
      } else {
        const selectors = header.split(',').map(value => value.trim())
          .filter(value => value && !forbidden.test(value) && !(extraSelector && extraSelector.test(value)));
        if (selectors.length) output += selectors.join(',') + '{' + body + '}';
      }
      index = end;
    }
    return output;
  }
  return parse(css);
}

let result = source;
result = result.replace(/<(style|script)\\b([^>]*)>([\\s\\S]*?)<\\/\\1>/gi, (full, tag, attrs, body) => {
  const id = (attrs.match(/\\bid=["']([^"']+)["']/i) || [])[1] || '';
  if (tag.toLowerCase() === 'script') {
    if (/ss-disable-heavy-weather|smart-salary-weather-ambience|ss-seasonal-floating-atmosphere|ss-dashboard-weather-only/i.test(id)) return '';
    let cleaned = body;
    const cuts = [
      [/\\/\\*\\s*Full-screen live weather:[\\s\\S]*?\\/\\*\\s*Make daily OT entries/, '/* Make daily OT entries'],
      [/\\/\\*\\s*SS-WEATHER-01:[\\s\\S]*?\\/\\*\\s*SS-HOLIDAY-01:/, '/* SS-HOLIDAY-01:'],
      [/\\/\\*\\s*SS-WEATHER-02:[\\s\\S]*?\\/\\*\\s*SS-HOME-02:/, '/* SS-HOME-02:'],
      [/\\/\\*\\s*The first dashboard identity card[\\s\\S]*?\\/\\*\\s*One-page A4 fit/, '/* One-page A4 fit'],
      [/\\/\\*\\s*Repaint weather after dashboard render[\\s\\S]*?\\/\\*\\s*All twelve months remain selectable/, '/* All twelve months remain selectable']
    ];
    for (const [pattern, replacement] of cuts) cleaned = cleaned.replace(pattern, replacement);
    cleaned = cleaned
      .replace(/const season=\\$\\('ss-seasonal-atmosphere'\\);if\\(season\\)season\\.remove\\(\\);?/g, '')
      .replace(/const seasonLayer=document\\.getElementById\\('ss-seasonal-atmosphere'\\);[\\s\\S]*?if\\(seasonLayer&&seasonLayer\\.parentElement===splash\\)document\\.body\\.appendChild\\(seasonLayer\\);/g, '');
    if (forbidden.test(cleaned)) throw new Error('A mixed JavaScript block still contains animated weather code: ' + (id || 'inline script'));
    return '<script' + attrs + '>' + cleaned + '</script>';
  }

  if (/ss-seasonal-floating-atmosphere-style|ss-dec05-dashboard-weather-visible|smart-salary-live-weather-and-layout-r1/i.test(id)) return '';
  let extraSelector = null;
  if (/ss-dashboard-weather-startup-pdf|ss-dec05-followup-layout/i.test(id)) extraSelector = /\\.identity-card/;
  if (/smart-salary-change-set-r3|smart-salary-r4/i.test(id)) {
    extraSelector = /^(?:#app|#app header|#nav|#main|\\.page|#main \\.card|#main \\.hero)$/;
  }
  const cleaned = cleanCss(body, extraSelector);
  if (forbidden.test(cleaned)) throw new Error('A CSS block still contains animated weather code: ' + (id || 'inline style'));
  const newId = id
    .replace(/SS-SEASONAL-LAYER-VISIBILITY-FIX-20261203/i, 'SS-LAYER-VISIBILITY-FIX-20261203')
    .replace(/ss-dashboard-weather-startup-pdf-final-20261205/i, 'ss-dashboard-identity-pdf-final-20261205');
  if (newId !== id) attrs = attrs.replace(id, newId);
  return '<style' + attrs + '>' + cleaned + '</style>';
});
result = result.replace(/<!--[\\s\\S]*?-->/g, comment => forbidden.test(comment) ? '' : comment);
if (forbidden.test(result)) throw new Error('Animated weather identifiers or code remain in index.html.');
if (!result.includes('Emerald Mosque') || !result.includes('Royal Gold') || !result.includes('Night Crescent') || !result.includes('Islamic Arch')) {
  throw new Error('One or more saved background designs were removed unexpectedly.');
}
if (!result.includes('nm-final-tile')) throw new Error('Prayer menu card design was removed unexpectedly.');
if (result !== source) {
  fs.writeFileSync(file, result, 'utf8');
  console.log('Removed all animated weather and seasonal particle layers from index.html.');
} else {
  console.log('No animated weather code remained to remove.');
}
