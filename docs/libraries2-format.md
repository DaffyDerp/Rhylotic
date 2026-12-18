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
- `lock` means the note is encrypted with the old app's vault (PIN). Its text can't
  be read without that vault, so the importer reports it and skips it.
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

Plain `.md` files under `notes/[<notebook>/]<folder path>/`, with front matter as
above, and attachment links rewritten to relative paths into `attachments/`.
Folder structure comes from the file path. This zip has no
`backup/libraries2-backup.json`.
