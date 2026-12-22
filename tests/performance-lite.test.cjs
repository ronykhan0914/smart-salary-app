const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync(require('node:path').join(__dirname, '..', 'performance-lite.js'), 'utf8');
function detect(navigator, reducedMotion = false) {
  const classes = [];
  const context = {
    document: { documentElement: { classList: { add: (...names) => classes.push(...names) } } },
    navigator,
    window: { matchMedia: () => ({ matches: reducedMotion }) }
  };
  vm.runInNewContext(source, context);
  return [...new Set(classes)].sort();
}

test('constrained Android device receives lightweight profile', () => {
  assert.deepEqual(detect({ userAgent: 'Android', deviceMemory: 2, hardwareConcurrency: 8 }), ['ss-performance-lite']);
});
test('capable Android device keeps full visual profile', () => {
  assert.deepEqual(detect({ userAgent: 'Android', deviceMemory: 8, hardwareConcurrency: 8 }), []);
});
test('low-core iPhone receives lightweight profile', () => {
  assert.deepEqual(detect({ userAgent: 'iPhone', hardwareConcurrency: 2 }), ['ss-performance-lite']);
});
test('data saver connection receives lightweight profile', () => {
  assert.deepEqual(detect({ userAgent: 'Android', deviceMemory: 8, hardwareConcurrency: 8, connection: { saveData: true } }), ['ss-performance-lite']);
});
test('reduced-motion preference is respected on any device', () => {
  assert.deepEqual(detect({ userAgent: 'Desktop', deviceMemory: 8, hardwareConcurrency: 8 }, true), ['ss-performance-lite', 'ss-reduced-motion']);
});
