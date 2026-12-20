#!/usr/bin/env python3
"""
Makes tools/e2e/fixtures/obsidian-vault.zip: a small Obsidian vault shaped like a real one, zipped
the way people zip it (the vault's folder at the top), for journey 14 and MarkdownVaultImportTest.

It holds Obsidian's own folders (.obsidian with settings and a plugin, .trash), a macOS __MACOSX
shadow, notes with front matter (aliases, block-list and inline tags, dates), wiki links by name and
by path, aliases and headings, a note embed, picture embeds (Obsidian's ![[ ]] and Markdown's ![ ]()
with an encoded space), a PDF link, links inside code that must stay as written, and three malformed
files: a Windows-1252 note, front matter that never closes, and binary data behind a .md name.

    python3 tools/e2e/make_obsidian_fixture.py
"""
import io
import os
import struct
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "fixtures", "obsidian-vault.zip")
TOP = "Garden vault/"


def png(w, h, rgb):
    raw = b"".join(b"\x00" + bytes(rgb) * w for _ in range(h))
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")


def jpeg(w, h, rgb):
    from PIL import Image
    buf = io.BytesIO()
    Image.new("RGB", (w, h), rgb).save(buf, "JPEG", quality=80)
    return buf.getvalue()


PDF = (b"%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj 2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj "
       b"3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n")

FILES = {
    ".obsidian/app.json": b'{"attachmentFolderPath":"attachments","newLinkFormat":"shortest"}',
    ".obsidian/workspace.json": b'{"main":{"id":"x"}}',
    ".obsidian/plugins/calendar/main.js": b"module.exports = {};",
    ".trash/Old idea.md": "An idea thrown away in Obsidian.".encode(),
    "Welcome.md": """---
aliases: [Start here]
tags: [garden, start]
created: 2026-03-01T09:30:00
cssclass: wide
---
# Welcome

The beds are in [[Beds/North bed]] and the seeds in [[Seed list|the seed list]].

![[ferry sign.png]]

Plan the season in [[Spring plan#March]]. #inbox
""".encode(),
    "Beds/North bed.md": """---
tags:
  - beds
  - spring
status: planted
---
Moved the **foxgloves**. What to sow next:

![[Seed list#To sow]]

See [the plan](../Plans/Spring%20plan.md) and the map:

![Garden map](../attachments/garden%20map.jpg)

The receipt: [[receipt.pdf]]
""".encode(),
    "Seed list.md": """Seeds kept in the shed.

## To sow

- [ ] Sweet peas
- [ ] Foxgloves

```
[[not a link]] and ![[nope.png]] stay as written in code
```
""".encode(),
    "Plans/Spring plan.md": """---
updated: 2026-04-02
---
## March

Turn the compost. Back to [[Welcome]].
""".encode(),
    "Daily/2026-12-19.md": "Frost tonight. Covered the [[North bed]].\n".encode(),
    "Broken/Café notes.md": "Notes from the caf\xe9: cr\xe8me br\xfbl\xe9e.\n".encode("cp1252"),
    "Broken/Unclosed.md": "---\ntitle: never closed\nThe rest of the note is still here.\n".encode(),
    "Broken/Binary.md": b"\x00\x01\x02 not text \x00\xff",
    "attachments/ferry sign.png": png(48, 32, (123, 44, 48)),
    "attachments/garden map.jpg": jpeg(64, 40, (47, 80, 64)),
    "attachments/receipt.pdf": PDF,
}


def main():
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr(zipfile.ZipInfo(TOP, date_time=(2026, 12, 1, 12, 0, 0)), b"")
        for path, data in FILES.items():
            info = zipfile.ZipInfo(TOP + path, date_time=(2026, 12, 1, 12, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)
        z.writestr("__MACOSX/Garden vault/._Welcome.md", b"\x00\x05\x16\x07 resource fork")
    print(OUT, os.path.getsize(OUT), "bytes")


if __name__ == "__main__":
    main()
