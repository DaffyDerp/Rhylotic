#!/usr/bin/env python3
"""
Before/after sheets for SCREEN_REVIEW.md: each row is one screen, before then after, in every
theme. "Before" is a CI screenshots artifact from before the overhaul (unzipped); "after" is
app/build/outputs/roborazzi.

    python3 -I tools/review/before_after.py BEFORE_DIR AFTER_DIR OUT_DIR
"""
import os
import sys
from PIL import Image, ImageDraw

before, after, out = sys.argv[1:4]
os.makedirs(out, exist_ok=True)

GROUPS = {
    "notes": ["notes-list", "notes-empty-first-run", "notes-selecting", "notes-backup-nudge", "search-results", "tag-sheet"],
    "editor": ["editor-formatted", "editor-raw", "editor-locked", "editor-find", "editor-item", "editor-paste-link"],
    "showpieces": ["web", "web-around-note", "garden", "garden-card", "collection-gallery", "collection-table"],
    "lists": ["tasks", "tasks-calendar", "collection-board", "collection-list", "trash", "activity"],
    "settings": ["settings", "settings-backups", "settings-locked-notes", "app-lock", "welcome-first-run", "capture"],
}
THEMES = ["light", "dark", "night"]
W = 200  # thumbnail width


def thumb(path):
    if not os.path.exists(path):
        im = Image.new("RGB", (W, int(W * 2.1)), (60, 60, 60))
        return im
    im = Image.open(path).convert("RGB")
    return im.resize((W, int(im.height * W / im.width)))


def sheet(name, screens, form="Phone", themes=THEMES):
    rows = []
    for s in screens:
        cells = []
        for t in themes:
            cells += [thumb(f"{before}/{form}/{t}/{s}.png"), thumb(f"{after}/{form}/{t}/{s}.png")]
        rows.append((s, cells))
    h = max(c.height for _, cs in rows for c in cs)
    cols = len(themes) * 2
    pad = 8
    img = Image.new("RGB", (cols * (W + pad) + pad + 6 * len(themes), len(rows) * (h + 30) + 40), (48, 46, 44))
    d = ImageDraw.Draw(img)
    for k, t in enumerate(themes):
        x = pad + k * (2 * (W + pad) + 6)
        d.text((x, 10), f"{t}: before", fill=(200, 190, 175))
        d.text((x + W + pad, 10), f"{t}: after", fill=(255, 240, 210))
    y = 30
    for s, cells in rows:
        d.text((pad, y), s, fill=(255, 255, 255))
        for i, c in enumerate(cells):
            x = pad + (i // 2) * (2 * (W + pad) + 6) + (i % 2) * (W + pad)
            img.paste(c, (x, y + 16))
        y += h + 30
    img.save(f"{out}/{name}.jpg", quality=78, optimize=True)
    print(name, img.size)


for g, screens in GROUPS.items():
    sheet(g, screens)
sheet("large-text", ["notes-list", "editor-formatted", "collection-gallery", "garden", "settings", "tasks"], form="LargeText", themes=["light"])
sheet("tablet", ["tablet-two-pane", "tablet-no-note"], form="Tablet")
