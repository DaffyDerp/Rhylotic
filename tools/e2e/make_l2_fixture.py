#!/usr/bin/env python3
"""
Writes fixtures/libraries2-backup.zip: a Libraries 2 backup laid out exactly as Libraries 2 wrote it
(the same shape as core/data's FakeLibraries2 test builder): js-yaml front matter, notebooks, nested
folders, tags, [[links]], a picture stored uncompressed, a task and a trashed note. Journey 2 imports it.
"""
import json
import os
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
PNG = open(os.path.join(HERE, "fixtures", "ocr-sample.png"), "rb").read()


def md(title, folder, tags, created, updated, body, extra=""):
    s = "---\ntitle: " + (f"'{title}'" if ":" in title else title) + "\n"
    if folder:
        s += f"folder: {folder}\n"
    if tags:
        s += "tags:\n" + "".join(f"  - {t}\n" for t in tags)
    s += f"created: '{created}'\nupdated: '{updated}'\n" + extra + "---\n" + body
    return s


def note(nid, folder_id, text, trashed=None, nb="nbP"):
    return {"id": nid, "notebookId": nb, "folderId": folder_id, "trashedAt": trashed, "trashGroup": None, "md": text}


backup = {
    "format": "libraries2-backup", "version": 1, "created": "2026-11-30T00:00:00.000Z", "app": "2.9.1",
    "notes": [
        note("n1", "fBeds", md("North bed", "Garden/Beds", ["garden", "spring"], "2026-03-01T10:00:00.000Z", "2026-10-02T09:30:00.000Z",
                               "Moved the **foxgloves**. See [[Seed list]] and [[Frost dates|frost]].\n\n![Ferry sign](att:a1)\n\n- [ ] mulch the roses #compost\n",
                               extra="favorite: true\n")),
        note("n2", None, md("Seed list", None, ["garden"], "2026-02-11", "2026-02-12T08:00:00.000Z", "- Foxglove\n- Sweet pea\n- Nasturtium\n")),
        note("n3", "fGarden", md("Frost dates", "Garden", [], "2026-01-20T08:00:00.000Z", "2026-01-21T08:00:00.000Z", "Last frost around 12 May.\n")),
        note("n4", "fProj", md("Quarter plan: Q1", "Projects", ["work"], "2026-01-05T12:00:00.000Z", "2026-01-06T12:00:00.000Z", "Ship the harbour map.\n"), nb="nbW"),
        note("n5", None, md("Old idea", None, [], "2025-12-01T00:00:00.000Z", "2025-12-02T00:00:00.000Z", "maybe not"), trashed="2026-09-01T00:00:00.000Z"),
    ],
    "folders": [
        {"id": "fGarden", "notebookId": "nbP", "name": "Garden", "parentId": None, "color": 3, "created": "2026-01-01T00:00:00.000Z", "trashedAt": None},
        {"id": "fBeds", "notebookId": "nbP", "name": "Beds", "parentId": "fGarden", "color": 1, "created": "2026-01-02T00:00:00.000Z", "trashedAt": None},
        {"id": "fProj", "notebookId": "nbW", "name": "Projects", "parentId": None, "color": 0, "created": "2026-01-03T00:00:00.000Z", "trashedAt": None},
    ],
    "meta": {"notebooks": [
        {"id": "nbP", "name": "Personal", "color": 2, "icon": "book", "created": "2026-01-01", "deletedAt": None},
        {"id": "nbW", "name": "Work", "color": 4, "icon": "briefcase", "created": "2026-01-01", "deletedAt": None},
    ]},
    "attachments": [
        {"id": "a1", "name": "ferry sign.png", "mime": "image/png", "size": len(PNG), "created": "2026-03-01T10:05:00.000Z", "file": "attachments/a1-ferry-sign.png"},
    ],
    "versions": [],
}

out = os.path.join(HERE, "fixtures", "libraries2-backup.zip")
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("backup/libraries2-backup.json", json.dumps(backup))
    z.writestr(zipfile.ZipInfo("attachments/a1-ferry-sign.png"), PNG, compress_type=zipfile.ZIP_STORED)
    z.writestr("notes/Personal/Garden/Beds/North bed.md", "readable copy, ignored when the JSON is present")
print(out, os.path.getsize(out))
