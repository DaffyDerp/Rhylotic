// Test vectors for the Garden: runs Libraries 2's own plant code (www/garden/garden.js).
// Usage: node tools/l2_garden.js /path/to/garden.js
const fs = require('fs');
const src = fs.readFileSync(process.argv[2], 'utf8');
const a = src.slice(src.indexOf('var It=(1n<<64n)'), src.indexOf('function as('));
const b = src.slice(src.indexOf('function _o('), src.indexOf('var X=Math.PI*2'));
const T = new Function(a + ';' + b + ';return {ge,Te,Un,Ho,lo,ns,Fo,ss,_o,ro,aa,Ct};')();
const day = 864e5, now = Date.UTC(2026, 11, 18, 12, 0, 0);
const out = { hashes: {}, notes: [], weather: [], text: [] };
for (const s of ['', 'a', 'n1', 'l2-note-7', 'Ünïcode ✿', 'weather:2026-12-18']) out.hashes[s] = T.ge(s).toString();
const cases = [
  { id: 'n1', words: 0, createdAt: now, updatedAt: now },
  { id: 'n2', words: 120, createdAt: now - 20 * day, updatedAt: now - 30 * day, linkCount: 2, openTasks: 3 },
  { id: 'n3', words: 900, createdAt: now - 400 * day, updatedAt: now - 200 * day, linkCount: 9, doneTasks: 7, openTasks: 1 },
  { id: 'n4', words: 300, createdAt: now - 70 * day, updatedAt: now - 2 * day, linkCount: 4, isFavorite: true },
  { id: 'n5', words: 50, createdAt: now - 5 * day, updatedAt: now - 5 * day, isDaily: true },
  { id: 'n6', words: 80, createdAt: now - 9 * day, updatedAt: now - 9 * day, collectionId: 'c1' },
  { id: 'abc-123', words: 640, createdAt: now - 61 * day, updatedAt: now - 100 * day, linkCount: 3 },
];
for (const c of cases) { const d = T.Ho(c, now); out.notes.push({ input: c, plant: d, label: T.lo(d, 'Title') }); }
for (let m = 0; m < 12; m++) for (const dd of [1, 15]) {
  const dt = new Date(2026, m, dd, 10, 0, 0);
  out.weather.push({ y: 2026, m: m + 1, d: dd, season: T.ro(dt, false), south: T.ro(dt, true), weather: T.aa(dt, false), weatherSouth: T.aa(dt, true) });
}
for (const t of ['# Head\n\nSome *words* and [[Link|shown]] here.\n- [ ] open\n- [x] done\n```\n- [ ] in code\n```\n![pic](x.png) [site](http://x) it’s fine', '---\nk: v\n---\nBody only']) {
  out.text.push({ text: t, plainLength: T.Fo(t).length, words: T.ss(T.Fo(t)), tasks: T.ns(t) });
}
console.log(JSON.stringify(out, (k, v) => typeof v === 'bigint' ? v.toString() : v, 1));
