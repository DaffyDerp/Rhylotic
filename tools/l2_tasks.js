// Runs Libraries 2's own task code (legacy bundle argv[2]) on cases (argv[3]) to pin Rhylotic's port.
const fs = require('fs');
const s = fs.readFileSync(process.argv[2], 'utf8');
function grab(name) {
  const i = s.indexOf('function ' + name + '(');
  if (i < 0) throw new Error('missing ' + name);
  let j = s.indexOf('){', i) + 1, d = 0, q = null;
  for (; j < s.length; j++) {
    const c = s[j];
    if (q) { if (c === '\\') { j++; continue } if (c === q) q = null; continue }
    if (c === '"' || c === "'" || c === '`') { q = c; continue }
    if (c === '{') d++;
    if (c === '}') { d--; if (!d) break }
  }
  return s.slice(i, j + 1);
}
const fixed = `
var on=e=>String(e).padStart(2,"0"),_o=["Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"],
oo=e=>\`\${e.getFullYear()}-\${on(e.getMonth()+1)}-\${on(e.getDate())}\`,Oe=(e=new Date)=>oo(e),
mn=(e,t)=>e?t?\`\${e} \${t}\`:e:"",Gv=(e,t)=>Sa(e,12*t),_l=e=>Mt(e).getDay(),
km=e=>e+(e%100>=11&&e%100<=13?"th":["th","st","nd","rd"][e%10]||"th"),
Qb=e=>({su:0,mo:1,tu:2,we:3,th:4,fr:5,sa:6})[String(e).toLowerCase().slice(0,2)]??-1,
ree={a:1,an:1,one:1,two:2,three:3,four:4,five:5,six:6,seven:7,eight:8,nine:9,ten:10,other:2},
gL=e=>/^\\d+$/.test(e)?+e:ree[String(e).toLowerCase()]||1,
c8=e=>e.startsWith("day")?"day":e.startsWith("week")?"week":e.startsWith("month")?"month":"year",
a8={first:1,"1st":1,second:2,"2nd":2,third:3,"3rd":3,fourth:4,"4th":4,fifth:5,"5th":5,last:-1},
ah="(sunday|monday|tuesday|wednesday|thursday|friday|saturday|sun|mon|tues?|wed|thu(?:rs?)?|fri|sat)",
yL=\`\${ah}(?:\\\\s*(?:,|and|&)\\\\s*\${ah})*\`,
Kv=["due","start","priority","repeat","remind","estimate","postponed","created","done","next","id"],
uee=\`[ \\\\t]*\\\\[(\${Kv.join("|")})::[ \\\\t]*([^\\\\]\\\\n]*?)[ \\\\t]*(?:\\\\]|$)\`,
m8=()=>new RegExp(uee,"g"),xm=/^(\\s*)([-*+]) \\[( |x|X)\\](?:[ \\t]|$)/;
var __ids=0; function Gs(){return "id"+String(++__ids).padStart(4,"0")}
`;
const names = ['Mt', '$t', 'st', 'Sa', 'Co', 'qv', 'Zi', 'jv', 'l8', 'Dn', 'ur', 'ts', 'cr', 'u8', 'n1'];
const src = fixed + names.map(grab).join('\n') + '\nreturn {Dn,ur,ts,cr,u8,n1,reset:()=>{__ids=0}};';
const L = new Function(src)();
const cases = JSON.parse(fs.readFileSync(process.argv[3], 'utf8'));
const out = cases.map(c => {
  if (c.kind === 'repeat') { const r = L.ts(c.text); return r ? { rule: L.cr(r), next: L.u8(r, c.due || null, c.today) } : null }
  if (c.kind === 'toggle') { L.reset(); const lines = c.body.split('\n'); L.n1(lines, c.line, new Date(c.today + 'T12:00')); return lines.join('\n') }
  if (c.kind === 'write') return L.ur(c.line, c.changes, c.done == null ? {} : { done: c.done });
});
console.log(JSON.stringify(out, null, 1));
