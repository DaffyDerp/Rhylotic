// Pulls the built-in template list out of the legacy Libraries 2 bundle (passed as argv[2]).
const fs = require('fs');
const s = fs.readFileSync(process.argv[2], 'utf8');
const start = s.indexOf('Jt=(e,t,n,o,r,i,a="",s=null)=>');
let i = s.indexOf('Pb=[', start) + 3;
// Walk to the matching ']' while skipping strings and template literals.
let depth = 0, j = i, q = null;
for (; j < s.length; j++) {
  const c = s[j];
  if (q) { if (c === '\\') { j++; continue } if (c === q) q = null; continue }
  if (c === '"' || c === "'" || c === '`') { q = c; continue }
  if (c === '[' || c === '(' || c === '{') depth++;
  if (c === ']' || c === ')' || c === '}') { depth--; if (depth === 0) break }
}
const arr = s.slice(i, j + 1);
const Jt = (e,t,n,o,r,i,a="",s=null)=>({id:"b:"+e,category:t,name:n,description:o,newTitle:r,keywords:a,props:s||{},body:i.replace(/^\n/,"").replace(/^(\s*(?:>\s*)?[-*] \[[ xX]\])$/gm,"$1 ")});
const list = new Function('Jt', 'return ' + arr)(Jt);
fs.writeFileSync(process.argv[3], JSON.stringify(list, null, 1));
console.log(list.length, 'templates');
