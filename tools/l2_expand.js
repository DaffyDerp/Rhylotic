// Runs Libraries 2's own placeholder code on test cases, to pin Rhylotic's port to it.
const fs = require('fs');
const s = fs.readFileSync(process.argv[2], 'utf8');
function grab(name) { const i = s.indexOf('function ' + name + '('); let d = 0, j = s.indexOf('){', i) + 1; for (; j < s.length; j++) { if (s[j] === '{') d++; if (s[j] === '}') { d--; if (!d) break } } return s.slice(i, j + 1) }
const src = `var id=/\\{\\{\\s*(date|time|title|cursor|ask)\\s*([+-]\\s*\\d+)?\\s*(?::([^}]*))?\\}\\}/gi,t8=["Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"],n8=["January","February","March","April","May","June","July","August","September","October","November","December"],Qv="dddd, MMMM D, YYYY",rh="\\0",uL="\\u0001",Uv="\\\\*\\\\*|__|==|~~|\\\\*|_|\`";
${grab('Rb')}${grab('_b')}${grab('nee')}${grab('Pl')}; return Pl;`;
const Pl = new Function(src)();
const now = new Date(2026, 11, 18, 14, 5);
const cases = JSON.parse(fs.readFileSync(process.argv[3], 'utf8'));
console.log(JSON.stringify(cases.map(c => Pl(c.text, { now, title: c.title, answers: c.answers || {} }))));
