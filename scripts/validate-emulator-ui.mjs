import fs from 'node:fs';

const phase = process.argv[2];
const input = phase === 'before'
  ? 'emulator-results/splash-window.xml'
  : 'emulator-results/after-entry-window.xml';

if (!['before', 'after'].includes(phase)) {
  throw new Error('Usage: node scripts/validate-emulator-ui.mjs before|after');
}

const xml = fs.readFileSync(input, 'utf8');
const nodes = [...xml.matchAll(/<node\\b[^>]*\\/?>(?:<\\/node>)?/g)].map(match => match[0]);
const attr = (node, name) => {
  const escaped = name.replace(/[.*+?^${}()|[\\]\\\\]/g, '\\\\$&');
  const match = node.match(new RegExp('\\\\b' + escaped + '="([^"]*)"'));
  return match ? match[1].replaceAll('&amp;', '&').replaceAll('&quot;', '"').replaceAll('&lt;', '<').replaceAll('&gt;', '>') : '';
};
const texts = nodes.map(node => attr(node, 'text')).filter(Boolean);
console.log(phase === 'before' ? 'Visible UI text:' : 'After-entry UI text:', texts);

if (phase === 'before') {
  const entry = nodes.find(node => attr(node, 'text').includes('প্রবেশ করুন') || attr(node, 'content-desc').includes('প্রবেশ করুন'));
  if (!entry) throw new Error('FAIL: splash entry button not visible to UIAutomator');
  const bounds = attr(entry, 'bounds');
  const match = bounds.match(/^\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]$/);
  if (!match) throw new Error('FAIL: entry button has no usable bounds: ' + bounds);
  const [x1, y1, x2, y2] = match.slice(1).map(Number);
  fs.writeFileSync('emulator-results/entry-tap.txt', `${Math.floor((x1 + x2) / 2)},${Math.floor((y1 + y2) / 2)}`);
} else {
  if (!texts.some(text => text.includes('লগইন') || text.includes('নতুন হিসাব খুলুন'))) {
    throw new Error('FAIL: splash button did not reveal login screen');
  }
  console.log('PASS: splash entry button opened login screen');
}
