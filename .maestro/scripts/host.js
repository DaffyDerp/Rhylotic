// Asks the e2e runner's host hook (tools/e2e/host_hooks.py) to do one step on the phone that a flow
// can't do itself, e.g. set the system font size or share text into Rhylotic. env: ACTION, ARG.
var arg = typeof ARG === 'undefined' ? '' : String(ARG)
var r = http.post('http://127.0.0.1:8765/' + ACTION, { body: arg, headers: { 'Content-Type': 'text/plain' } })
if (!r.ok) throw new Error('host hook ' + ACTION + ' failed: ' + r.body)
output.host = r.body
