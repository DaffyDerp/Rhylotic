# Libraries 2 backup and export formats

Worked out from the old app's own code (`legacy-libraries2:www/app.js`, the
`buildZip` / `readBackup` / `sealForBackup` functions). The importer must match this.

## 1. Backup zip (`Libraries 2 backup YYYY-MM-DD.zip`)

```
backup/libraries2-backup.json
attachments/<attachmentId>-<safe-name>      (stored, not compressed)
notes/[<notebook>/]<folder path>/<title>.md (readable copies; ignore when the JSON is present)
templates/…
```

`backup/libraries2-backup.json`:

```json
{
  "format": "libraries2-backup", "version": 1,
  "created": "ISO time", "app": "versionName",
  "notes":   [ { "id", "notebookId", "folderId"|null, "md", "trashedAt"|null,
                 "trashGroup"|null, "lock"?: {...} , "sealed"?: ... } ],
  "folders": [ { "id", "notebookId", "name", "parentId"|null, "color",
                 "created", "trashedAt"|null, "trashGroup", "trashTop" } ],
  "meta":    { "notebooks": [ { "id", "name", "color", "icon", "templateId",
                                "created", "deletedAt" } ],
               "templates": [...], ...settings },
  "attachments": [ { "id", "name", "mime", "size", "created", "file", "enc"? } ],
  "versions": [...]
}
```

- A note's `md` starts with YAML front matter that holds its metadata:
  `title`, `folder` (path string), `tags` (list), `created`, `updated`
  (ISO strings), `favorite` (bool), plus any custom properties. The body follows
  the closing `---`.
- Attachments are referenced from the body as `(att:<id>…)` in links/images and as
  `key: att:<id>` values in front matter (e.g. a cover picture).
- `lock` = `{v, payload, hideTitle, atts, tasks, renamesSeen}` (HE() in app.js): the
  note is encrypted with the old app's vault (PIN). Its `md` is a placeholder whose
  front-matter title is the real title, or "Locked note" when `hideTitle` is true
  (zZ()), with `locked: true` in its properties. The lock holds no title. The text
  can't be read without the vault, so the importer reports it by that title and skips it.
- Trash: notes have `trashedAt` (ISO) and `trashGroup`; folders have `trashedAt`,
  `trashGroup`, `trashTop`; notebooks have `deletedAt`. Notes inside a trashed folder
  or deleted notebook may have only a `trashGroup`, so the importer treats a note
  whose folder/notebook is gone as trashed, and doesn't recreate trashed folders.
- `versions`: `{id, noteId, at (epoch ms), name, title, size, md}` where `md` is the
  whole note with front matter (KO()). With "encrypt everything" on, versions carry an
  encrypted `lock` instead of `md` and can't be read.
- `meta.templates`: `[{name, body, newTitle, description, props}]`, also written as
  `templates/<name>.md`. Imported into Rhylotic's Templates folder.
- With "encrypt everything" on, buildZip still writes decrypted notes and attachment
  bytes (Bb() decrypts them), so such backups import normally apart from versions.
- Dates are ISO strings from `new Date().toISOString()`; ids are base-36 (`Zn()`).
- An older format, `backup/libraries-backup.json`, came from the original Libraries
  app and is out of scope.

## 2. Password-sealed backup (`…zip.sealed` / `.sealed`)

```
{"format":"libraries2-sealed","v":1,"salt":"<b64>","iv":"<b64>","iter":150000}\n
<AES-256-GCM ciphertext of the zip above>
```

Key = PBKDF2-HMAC-SHA256(password, salt, iter, 256 bits). The ciphertext includes
the 16-byte GCM tag at the end, as WebCrypto produces it. Base64 is standard (with padding).

## 3. "Export everything" Markdown zip

"Export everything" (ML()) calls the same buildZip as backups, so it also contains
`backup/libraries2-backup.json`, plus `templates/` and `README.txt`; the importer
reads the JSON. The Markdown-only path below is for zips without it.

Plain `.md` files under `notes/[<notebook>/]<folder path>/`, with front matter as
above, and attachment links rewritten to relative paths into `attachments/`.
Folder structure comes from the file path. This zip has no
`backup/libraries2-backup.json`.

## Locked notes and the PIN vault (checked against app.js: eb, iJ, O_, Qx, Xx, ob, Bl, lL, rJ)

- `meta.vault` (in every backup): `{v: 2, kdf: {algorithm: "argon2id", params: {memory: 65536, iterations: 3, parallelism: 1}, salt} | {algorithm: "pbkdf2-sha256", params: {iterations: 600000}, salt}, iv, wrapped, recovery: {iv, wrapped}, pinLength, created, bio}`. `params` may be flat on `kdf`. Version 1 vaults have no `kdf`: PBKDF2-SHA256(PIN, salt, `iter` or 150000).
- Vault key (32 bytes) = AES-256-GCM-decrypt(KDF(UTF-8 PIN, base64 salt) → 32 bytes, `iv`, `wrapped`).
- Recovery key: the printed text is base32 over `0123456789ABCDEFGHJKMNPQRSTVWXYZ` (O→0, I/L→1, other characters ignored) → 32 raw bytes; AES-GCM-decrypt(`recovery.iv`, `recovery.wrapped`) → vault key.
- A locked note's `lock.payload` = `{v: 1, iv, data}` (standard base64): AES-GCM(vault key, iv) → JSON `{title, body, props, noteTags}`. `lock.atts` lists attachments encrypted with the vault.
- Rhylotic: Libraries2Vault opens these; Libraries2Importer.importLocked re-locks them under Rhylotic's vault. Vectors: tools/l2_vault_vectors.js (hash-wasm + WebCrypto).
