// Builds Libraries 2-format locked-note vectors (meta.vault + lock.payload) the way its app.js did,
// with hash-wasm's Argon2id (what Libraries 2 used) and WebCrypto. Run with NODE_PATH to l2vault/node_modules.
const { argon2id } = require('hash-wasm');
const { webcrypto: { subtle } } = require('crypto');
const b64 = b => Buffer.from(b).toString('base64');
const fixed = (n, seed) => Uint8Array.from({ length: n }, (_, i) => (i * 31 + seed) & 255);
const sE = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
function oJ(e){let t=0,n=0,o="";for(let r of e)for(n=n<<8|r,t+=8;t>=5;)o+=sE[n>>>t-5&31],t-=5;return t>0&&(o+=sE[n<<5-t&31]),o.replace(/(.{4})/g,"$1-").replace(/-$/,"")}
async function gcm(raw, iv, data) { const k = await subtle.importKey('raw', raw, { name: 'AES-GCM' }, false, ['encrypt']); return new Uint8Array(await subtle.encrypt({ name: 'AES-GCM', iv }, k, data)) }
async function pbkdf2(pin, salt, iterations) { const k = await subtle.importKey('raw', new TextEncoder().encode(pin), 'PBKDF2', false, ['deriveBits']); return new Uint8Array(await subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations }, k, 256)) }
(async () => {
  const pin = '2468';
  const vaultKey = fixed(32, 7), salt = fixed(16, 3), iv = fixed(12, 5), riv = fixed(12, 9), piv = fixed(12, 11), recovery = fixed(32, 13);
  const argon = await argon2id({ password: new TextEncoder().encode(pin), salt, parallelism: 1, iterations: 3, memorySize: 65536, hashLength: 32, outputType: 'binary' });
  const payloadJson = JSON.stringify({ title: 'Diary', body: 'Dear diary, the paring knife is finally sharp.', props: { mood: 'calm' }, noteTags: ['private'] });
  const payload = { v: 1, iv: b64(piv), data: b64(await gcm(vaultKey, piv, new TextEncoder().encode(payloadJson))) };
  const argonVault = { v: 2, kdf: { algorithm: 'argon2id', params: { memory: 65536, iterations: 3, parallelism: 1 }, salt: b64(salt) }, iv: b64(iv), wrapped: b64(await gcm(argon, iv, vaultKey)),
    recovery: { iv: b64(riv), wrapped: b64(await gcm(recovery, riv, vaultKey)) }, pinLength: 4 };
  const pb = await pbkdf2(pin, salt, 1000);
  const pbkdfVault = { v: 2, kdf: { algorithm: 'pbkdf2-sha256', iterations: 1000, salt: b64(salt) }, iv: b64(iv), wrapped: b64(await gcm(pb, iv, vaultKey)) };
  const legacy = await pbkdf2(pin, salt, 150000);
  const legacyVault = { v: 1, salt: b64(salt), iv: b64(iv), wrapped: b64(await gcm(legacy, iv, vaultKey)) };
  console.log(JSON.stringify({ pin, recoveryText: oJ(recovery), payload, argonVault, pbkdfVault, legacyVault }, null, 1));
})();
