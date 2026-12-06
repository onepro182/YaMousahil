// YaMousahil smoke check: syntax of inline scripts + getElementById targets exist.
const fs = require('fs');
const vm = require('vm');

const html = fs.readFileSync('index.html', 'utf8');
let fail = 0;

// 1. Inline script syntax
const scripts = [...html.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)]
  .map(m => m[1]).filter(s => s.trim());
scripts.forEach((s, i) => {
  try { new vm.Script(s, { filename: `inline-${i}.js` }); }
  catch (e) { console.error(`SYNTAX ERROR inline script #${i}: ${e.message}`); fail = 1; }
});
console.log(`scripts checked: ${scripts.length}`);

// 2. Static ids referenced vs defined
const defined = new Set([...html.matchAll(/id="([^"]+)"/g)].map(m => m[1]));
// ids created dynamically in JS (id="..." inside template strings / setAttribute)
[...html.matchAll(/id=\\?"([^"\\]+)\\?"/g)].forEach(m => defined.add(m[1]));
const refs = new Set();
for (const m of html.matchAll(/getElementById\(\s*'([^']+)'\s*\)/g)) refs.add(m[1]);
for (const m of html.matchAll(/getElementById\(\s*"([^"]+)"\s*\)/g)) refs.add(m[1]);
// prefixes built dynamically (getElementById('x-' + ...)) and legacy/optional ids
const DYNAMIC = [
  /^fm6oa-panel-/, /^huj-panel-/, /^huj-tab-/, /^inh-/, /^isl-ayah-/, /^isl-pane-/,
  /^surah-item-/, /^mushaf/, /^live-open-link$/, /^live-file-mode$/, /^card-mushaf$/,
  /^card-quran$/, /^card-pharmacy$/, /^btn-auto-asma$/,
  // created at runtime or legacy guarded (if(!el) return) ids
  /^isl-toast$/, /^prayerTimeDisplay$/, /^qrc-bk-count$/, /^tajweed-pill-txt$/, /^tasbih-voice-btn$/, /^card-khadamat-link$/, /^landing-actions$/, /^ios-dialog$/, /^qr-lightbox$/, /^others-holding$/, /^card-others$/
];
const missing = [...refs].filter(r => !defined.has(r) && !DYNAMIC.some(rx => rx.test(r)));
if (missing.length) {
  console.error('MISSING IDS (' + missing.length + '):');
  missing.forEach(m => console.error('  - ' + m));
  fail = 1;
} else {
  console.log('all getElementById targets exist (or dynamic)');
}

// 3. Required files
for (const f of ['sw.js', 'manifest.webmanifest', 'version.json', 'Logo.png']) {
  if (!fs.existsSync(f)) { console.error('MISSING FILE: ' + f); fail = 1; }
}

process.exit(fail);
