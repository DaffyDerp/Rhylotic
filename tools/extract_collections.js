// Pulls Libraries 2's collection starters (mh) out of the legacy bundle (argv[2]) as JSON (argv[3]).
const fs = require('fs');
const s = fs.readFileSync(process.argv[2], 'utf8');
let i = s.indexOf('mh=[{id:"books"') + 3;
let depth = 0, j = i, q = null;
for (; j < s.length; j++) {
  const c = s[j];
  if (q) { if (c === '\\') { j++; continue } if (c === q) q = null; continue }
  if (c === '"' || c === "'" || c === '`') { q = c; continue }
  if (c === '[' || c === '(' || c === '{') depth++;
  if (c === ']' || c === ')' || c === '}') { depth--; if (depth === 0) break }
}
const ho = e => e.map((t, n) => { let [o, r] = t.split(":"); return { name: o, color: r != null ? +r : n % 12 } });
const list = new Function('ho', 'return ' + s.slice(i, j + 1))(ho);
fs.writeFileSync(process.argv[3], JSON.stringify(list, null, 1));
console.log(list.length, 'starters:', list.map(x => x.id).join(', '));
const types = new Set(); list.forEach(c => c.fields.forEach(f => types.add(f[1]))); console.log([...types].join(' '));
const views = new Set(); list.forEach(c => c.views.forEach(v => views.add(v[0]))); console.log([...views].join(' '));
