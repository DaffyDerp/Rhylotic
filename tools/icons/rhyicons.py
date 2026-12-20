#!/usr/bin/env python3
"""
Rhylotic Line: the app's own icon set (DESIGN.md §5).

Every glyph is defined once here, on a 24-unit grid with a 20-unit live area. Stroke widths follow
broad-nib logic, the way a calligraphy pen held at an angle leaves them: vertical strokes heavy (V),
horizontal strokes light (H), diagonals and curves in between (D). That contrast is what makes the
set feel drawn rather than built from a template.

    python3 tools/icons/rhyicons.py kotlin  > core/designsystem/.../RhyIcons.kt
    python3 tools/icons/rhyicons.py sheet out.svg   (contact sheet for review)
"""
import math
import sys

V, H, D, F = 1.75, 1.35, 1.5, 1.15  # vertical, horizontal, diagonal/curve, fine detail

ICONS = {}
MIRRORED = set()


def icon(name, mirror=False):
    def deco(fn):
        ICONS[name] = fn()
        if mirror:
            MIRRORED.add(name)
        return fn
    return deco


def s(d, w=D):
    return ("s", d, w)


def f(d):
    return ("f", d, 0)


def circle_d(cx, cy, r):
    return f"M{cx - r:g} {cy:g}a{r:g} {r:g} 0 1 0 {2 * r:g} 0a{r:g} {r:g} 0 1 0 {-2 * r:g} 0z"


def ring(cx, cy, r, w=D):
    return s(circle_d(cx, cy, r), w)


def dot(cx, cy, r):
    return f(circle_d(cx, cy, r))


def rrect(x, y, w, h, r):
    return (f"M{x + r:g} {y:g}h{w - 2 * r:g}a{r:g} {r:g} 0 0 1 {r:g} {r:g}v{h - 2 * r:g}"
            f"a{r:g} {r:g} 0 0 1 {-r:g} {r:g}h{-(w - 2 * r):g}a{r:g} {r:g} 0 0 1 {-r:g} {-r:g}"
            f"v{-(h - 2 * r):g}a{r:g} {r:g} 0 0 1 {r:g} {-r:g}z")


def taper(x1, y1, x2, y2, w1, w2):
    """A nib stroke from (x1,y1) to (x2,y2), w1 wide at the start and w2 at the end, round-ended."""
    ang = math.atan2(y2 - y1, x2 - x1)
    nx, ny = -math.sin(ang), math.cos(ang)
    r1, r2 = w1 / 2, w2 / 2
    a = (x1 + nx * r1, y1 + ny * r1)
    b = (x2 + nx * r2, y2 + ny * r2)
    c = (x2 - nx * r2, y2 - ny * r2)
    d = (x1 - nx * r1, y1 - ny * r1)
    return f(f"M{a[0]:.2f} {a[1]:.2f}L{b[0]:.2f} {b[1]:.2f}A{r2:.2f} {r2:.2f} 0 0 1 {c[0]:.2f} {c[1]:.2f}"
             f"L{d[0]:.2f} {d[1]:.2f}A{r1:.2f} {r1:.2f} 0 0 1 {a[0]:.2f} {a[1]:.2f}z")


def corners(inset=4.0, arm=4.0, r=1.6, w=D):
    a, b = inset, 24 - inset
    return [
        s(f"M{a} {a + arm}V{a + r}a{r} {r} 0 0 1 {r} {-r}H{a + arm}", w),
        s(f"M{b - arm} {a}H{b - r}a{r} {r} 0 0 1 {r} {r}V{a + arm}", w),
        s(f"M{b} {b - arm}V{b - r}a{r} {r} 0 0 1 {-r} {r}H{b - arm}", w),
        s(f"M{a + arm} {b}H{a + r}a{r} {r} 0 0 1 {-r} {-r}V{b - arm}", w),
    ]


def star_d(cx=12, cy=12.4, R=8.4, r=3.7):
    pts = []
    for i in range(10):
        ang = -math.pi / 2 + i * math.pi / 5
        rad = R if i % 2 == 0 else r
        pts.append((cx + rad * math.cos(ang), cy + rad * math.sin(ang)))
    return "M" + "L".join(f"{x:.2f} {y:.2f}" for x, y in pts) + "z"


def gear_d(cx=12, cy=12, ro=8.7, ri=6.7, teeth=8):
    pts = []
    step = 2 * math.pi / teeth
    for i in range(teeth):
        a = i * step - math.pi / 2
        for da, r in ((-0.30, ri), (-0.17, ro), (0.17, ro), (0.30, ri)):
            pts.append((cx + r * math.cos(a + da * step / 0.75 * 0.75), cy + r * math.sin(a + da * step / 0.75 * 0.75)))
    return "M" + "L".join(f"{x:.2f} {y:.2f}" for x, y in pts) + "z"


# ---------------------------------------------------------------- glyphs

@icon("Close")
def _(): return [s("M6.5 6.5Q11.8 11.7 17.5 17.5"), s("M17.5 6.5Q12.2 11.9 6.5 17.5")]

@icon("Add")
def _(): return [s("M12 5v14", V), s("M5 12h14", H)]

@icon("Error")
def _(): return [ring(12, 12, 8.5), s("M12 7.6v5.6", V), dot(12, 16.4, 1.05)]

@icon("More")
def _(): return [dot(12, 5.5, 1.5), dot(12, 12, 1.5), dot(12, 18.5, 1.5)]

@icon("Search")
def _(): return [ring(10.4, 10.4, 6.1), s("M7.4 9.3a3.3 3.3 0 0 1 2-2", F), s("M15 15l4.9 4.9", 2.2)]

@icon("SearchOff")
def _(): return [ring(10.4, 10.4, 6.1), s("M8.6 8.6l3.6 3.6M12.2 8.6l-3.6 3.6", F + .1), s("M15 15l4.9 4.9", 2.2)]

@icon("Tasks")
def _(): return [s("M20.2 11.4a8.2 8.2 0 1 1-4.5-6.8"), s("M8.3 11.9l2.8 2.8L20 5.4")]

@icon("Tag")
def _(): return [
    s("M4 12.3V5.5A1.5 1.5 0 0 1 5.5 4h6.8l8.2 8.2a1.6 1.6 0 0 1 0 2.3l-5.9 5.9a1.6 1.6 0 0 1-2.3 0z"),
    ring(8.3, 8.3, 1.35, F), s("M7.4 7.4C6.2 5.9 4.9 4.1 2.6 3.2", F - .15)]

@icon("Lock")
def _(): return [s("M8 10.5V8a4 4 0 0 1 8 0v2.5"), s(rrect(5, 10.5, 14, 10, 2.4)), dot(12, 14.9, 1.25), s("M12 15.6v2.1", 1.4)]

@icon("Unlock")
def _(): return [s("M8 10.5V8a4 4 0 0 1 7.7-1.5"), s(rrect(5, 10.5, 14, 10, 2.4)), dot(12, 14.9, 1.25), s("M12 15.6v2.1", 1.4)]

@icon("Quill")
def _(): return [
    s("M19.6 4.4C13.8 4.9 9.6 8.7 7.7 15.2l1.1 1.1C15.3 14.4 19.1 10.2 19.6 4.4z", 1.3),
    s("M15.6 8.4L11.2 12.8", F), taper(17.2, 6.8, 4.6, 19.4, .9, 1.9), s("M12 20.2h7.6", H)]

@icon("Delete")
def _(): return [s("M4.5 7.5h15", H), s("M6 7.5l1.4 11.4a1.8 1.8 0 0 0 1.8 1.6h5.6a1.8 1.8 0 0 0 1.8-1.6L18 7.5"),
                 s("M10 10.6l.3 6.8", F), s("M14 10.6l-.3 6.8", F), s("M9.6 7.5c.2-1.8 1.1-2.9 2.4-2.9s2.2 1.1 2.4 2.9", F)]

@icon("DeleteForever")
def _(): return [s("M4.5 7.5h15", H), s("M6 7.5l1.4 11.4a1.8 1.8 0 0 0 1.8 1.6h5.6a1.8 1.8 0 0 0 1.8-1.6L18 7.5"),
                 s("M10 11.6l4 4M14 11.6l-4 4", 1.35), s("M9.6 7.5c.2-1.8 1.1-2.9 2.4-2.9s2.2 1.1 2.4 2.9", F)]

@icon("Pin")
def _(): return [s("M8.8 3.8h6.4", H), s("M10 4v5.2l-3 3.1v1.4h10v-1.4l-3-3.1V4"), taper(12, 13.8, 12, 20.8, 1.7, .55)]

@icon("Mic")
def _(): return [s(rrect(9, 3.5, 6, 10.6, 3)), s("M5.8 11.4a6.2 6.2 0 0 0 12.4 0"), s("M12 17.7v2.8", V), s("M9 20.5h6", H)]

@icon("Stop")
def _(): return [f(rrect(6.5, 6.5, 11, 11, 2.4))]

@icon("Collections")
def _(): return [s(rrect(4, 6, 3.8, 14, .9)), s(rrect(9.2, 4, 3.8, 16, .9)),
                 s("M14.7 6.8l3.4-.9 3.4 13.2-3.4.9z"), s("M4 9.2h3.8", F), s("M9.2 7.4h3.8", F), s("M9.2 16.6h3.8", F)]

@icon("Book")
def _(): return [s("M12 6.6c-2-1.6-4.8-2.2-8.5-2v13c3.7-.2 6.5.4 8.5 2 2-1.6 4.8-2.2 8.5-2v-13c-3.7-.2-6.5.4-8.5 2z", 1.4),
                 s("M12 6.6v12.9", V - .1), s("M6 8.4c1.6 0 2.9.3 4 .9", F - .1), s("M18 8.4c-1.6 0-2.9.3-4 .9", F - .1),
                 s("M6 11.4c1.6 0 2.9.3 4 .9", F - .1), s("M18 11.4c-1.6 0-2.9.3-4 .9", F - .1)]

@icon("Sort")
def _(): return [s("M4 7h16", H + .1), s("M4 12h11", H + .1), s("M4 17h6", H + .1)]

@icon("Link")
def _(): return [s("M10.2 13.8a3.6 3.6 0 0 0 5.1 0l3-3a3.6 3.6 0 0 0-5.1-5.1l-1.2 1.2"),
                 s("M13.8 10.2a3.6 3.6 0 0 0-5.1 0l-3 3a3.6 3.6 0 0 0 5.1 5.1l1.2-1.2")]

@icon("ChevronUp")
def _(): return [s("M6.8 14.6l5.2-5.2 5.2 5.2", 1.6)]

@icon("ChevronDown")
def _(): return [s("M6.8 9.4l5.2 5.2 5.2-5.2", 1.6)]

@icon("ChevronRight", mirror=True)
def _(): return [s("M9.4 6.8l5.2 5.2-5.2 5.2", 1.6)]

@icon("ChevronLeft", mirror=True)
def _(): return [s("M14.6 6.8L9.4 12l5.2 5.2", 1.6)]

@icon("Image")
def _(): return [s(rrect(3.5, 5, 17, 14, 2.2)), s("M3.9 16.6l5-5 4.2 4.2 2.4-2.4 4.7 4.7", 1.4), ring(15.4, 9.3, 1.55, F + .1)]

@icon("Web")
def _():
    hub = (12, 12.4)
    nodes = [(5.2, 6.4, 1.7), (18.9, 5.8, 1.5), (19.3, 17.6, 1.8), (5.4, 18.3, 1.4)]
    out = [s(f"M{x} {y}Q{(x + hub[0]) / 2 + (0.8 if i % 2 else -0.8):.2f} {(y + hub[1]) / 2:.2f} {hub[0]} {hub[1]}", 1.1) for i, (x, y, _) in enumerate(nodes)]
    out.append(s("M5.2 6.4Q12 2.6 18.9 5.8", 1.0))
    out += [dot(x, y, r) for x, y, r in nodes]
    out.append(dot(hub[0], hub[1], 2.5))
    out.append(s("M5.4 18.3Q12.4 21.4 19.3 17.6", 1.0))
    return out

@icon("History")
def _(): return [s("M4.6 12a7.4 7.4 0 1 0 2.2-5.3"), s("M4.4 4.6v3.8h3.8", 1.4), s("M12 8v4.3l2.9 1.9")]

@icon("BackupRestore")
def _(): return [s("M4.6 12a7.4 7.4 0 1 0 2.2-5.3"), s("M4.4 4.6v3.8h3.8", 1.4), dot(12, 12, 1.7)]

@icon("Warning")
def _(): return [s("M10.6 4.7a1.6 1.6 0 0 1 2.8 0l7.6 13.4a1.6 1.6 0 0 1-1.4 2.4H4.4A1.6 1.6 0 0 1 3 18.1z"),
                 s("M12 9.6v4.6", V), dot(12, 17.1, 1.05)]

@icon("Visible")
def _(): return [s("M2.8 12c2.2-4 5.4-6.2 9.2-6.2s7 2.2 9.2 6.2c-2.2 4-5.4 6.2-9.2 6.2S5 16 2.8 12z"), ring(12, 12, 3), dot(12, 12, 1.1)]

@icon("Hidden")
def _(): return [s("M3 10.2c2.4 3 5.4 4.7 9 4.7s6.6-1.7 9-4.7"),
                 s("M6.2 13.1l-1.5 2.1", F + .1), s("M10 14.7l-.5 2.5", F + .1), s("M14 14.7l.5 2.5", F + .1), s("M17.8 13.1l1.5 2.1", F + .1)]

@icon("Title")
def _(): return [s("M5 6.5h14", H), s("M12 6.5v12", V), s("M9.4 18.5h5.2", H), s("M5 6.5v1.8", F + .1), s("M19 6.5v1.8", F + .1)]

@icon("Star")
def _(): return [s(star_d(), 1.4)]

@icon("StarFilled")
def _(): return [f(star_d()), s(star_d(), 1.4)]

@icon("Settings")
def _(): return [s(gear_d(), 1.4), ring(12, 12, 2.9)]

@icon("Restore")
def _(): return [s("M4.5 14.5v3.3a1.7 1.7 0 0 0 1.7 1.7h11.6a1.7 1.7 0 0 0 1.7-1.7v-3.3"), s("M12 15.2V4.6", V), s("M8 8.4l4-4 4 4")]

@icon("Download")
def _(): return [s("M4.5 14.5v3.3a1.7 1.7 0 0 0 1.7 1.7h11.6a1.7 1.7 0 0 0 1.7-1.7v-3.3"), s("M12 4.2v10.6", V), s("M8 11l4 4 4-4")]

@icon("Repeat")
def _(): return [s("M16.8 3.8l2.9 2.9-2.9 2.9"), s("M4.3 11.5V10a3.3 3.3 0 0 1 3.3-3.3h12"),
                 s("M7.2 20.2l-2.9-2.9 2.9-2.9"), s("M19.7 12.5V14a3.3 3.3 0 0 1-3.3 3.3h-12")]

@icon("Circle")
def _(): return [ring(12, 12, 8)]

@icon("QrScan")
def _(): return corners() + [s(rrect(8, 8, 3.2, 3.2, .6), F), s(rrect(12.8, 8, 3.2, 3.2, .6), F), s(rrect(8, 12.8, 3.2, 3.2, .6), F), dot(14.4, 14.4, 1.05)]

@icon("Camera")
def _(): return [s("M4 8.2a1.7 1.7 0 0 1 1.7-1.7h2.5l1.5-2h4.6l1.5 2h2.5A1.7 1.7 0 0 1 20 8.2v9.6a1.7 1.7 0 0 1-1.7 1.7H5.7A1.7 1.7 0 0 1 4 17.8z"),
                 ring(12, 13, 3.6), dot(17, 9.3, .8)]

@icon("Lightbulb")
def _(): return [s("M9 17.4v-1.1c0-1.2-.6-2.2-1.5-3.1A5.6 5.6 0 0 1 12 3.5a5.6 5.6 0 0 1 4.5 9.7c-.9.9-1.5 1.9-1.5 3.1v1.1"),
                 s("M9.2 17.6h5.6", H), s("M10 20.3h4", H), s("M10.4 11.6l1.6 1.6 1.6-1.6", F - .1)]

@icon("Info")
def _(): return [ring(12, 12, 8.5), s("M12 11v5.6", V), dot(12, 7.8, 1.05), s("M10.7 11H12", F)]

@icon("Quote")
def _(): return [dot(7.8, 14.6, 2.4), s("M5.5 14.2C5.3 10.8 6.6 8.3 9.6 6.9"), dot(16.3, 14.6, 2.4), s("M14 14.2c-.2-3.4 1.1-5.9 4.1-7.3")]

@icon("Italic")
def _(): return [s("M14.4 5.1L9.6 18.9", 1.6), s("M11.2 5h6.3", H), s("M6.5 19h6.3", H)]

@icon("Bold")
def _(): return [s("M7.2 5h5.4a3.5 3.5 0 0 1 0 7H7.2", 1.9), s("M7.2 12h6.3a3.7 3.7 0 0 1 0 7.4H7.2", 1.9), s("M7.2 5v14.4", 2.2)]

FOLDER = "M3.5 7.2A1.7 1.7 0 0 1 5.2 5.5h4l2 2h7.6a1.7 1.7 0 0 1 1.7 1.7v8.6a1.7 1.7 0 0 1-1.7 1.7H5.2a1.7 1.7 0 0 1-1.7-1.7z"

@icon("Folder")
def _(): return [s(FOLDER), s("M3.8 10.2h16.4", F - .1)]

@icon("NewFolder")
def _(): return [s(FOLDER), s("M12 10.6v5.2", V - .15), s("M9.4 13.2h5.2", H)]

@icon("Move")
def _(): return [s(FOLDER), s("M8.4 13.2h6.6", H), s("M12.6 10.7l2.5 2.5-2.5 2.5")]

@icon("Flag")
def _(): return [taper(5.6, 3.8, 5.6, 20.6, 1.9, 1.5), s("M5.6 4.8c3-1.4 5.5 1.4 8.5 0s3.6-.8 4.5-.3v8c-.9-.5-1.6-1.4-4.5.3s-5.5-1.4-8.5 0", 1.4)]

@icon("Fingerprint")
def _(): return [s("M6 18c-1-1.8-1.5-3.8-1.5-6a7.5 7.5 0 0 1 13.8-4.1", 1.3), s("M19.4 11c.1.6.1 1.2.1 1.8", 1.3),
                 s("M8.6 19.6c-.8-1.7-1.3-3.6-1.3-5.6v-2a4.7 4.7 0 0 1 9.4 0v1", 1.3), s("M16.7 16.5c-.2 1.3-.6 2.6-1.1 3.7", 1.3),
                 s("M12 12v2.5c0 2.2.6 4.2 1.6 6", 1.3)]

@icon("FilterOff")
def _(): return [s("M3.5 5h13l-5 6v5.8l-3 1.6V11z"), s("M15.6 13.6l4.4 4.4M20 13.6l-4.4 4.4", 1.35)]

@icon("Scan")
def _(): return corners() + [s("M8.2 9.8h7.6", F + .05), s("M8.2 12.8h7.6", F + .05), s("M8.2 15.8h4.6", F + .05)]

@icon("Note")
def _(): return [s("M6.6 3.5H14l4.5 4.5v11A1.5 1.5 0 0 1 17 20.5H6.6A1.5 1.5 0 0 1 5.1 19V5a1.5 1.5 0 0 1 1.5-1.5z"),
                 s("M14 3.6V8h4.4", F + .1), s("M8.4 12h6.8", F + .05), s("M8.4 15h6.8", F + .05), s("M8.4 18h3.8", F + .05)]

@icon("Copy")
def _(): return [s("M15.4 4.4H7a1.8 1.8 0 0 0-1.8 1.8v10", 1.4), s(rrect(8.8, 7.8, 10, 12.7, 1.8))]

@icon("CloudOff")
def _(): return [s("M7 18.5a4 4 0 0 1-.6-8 5.5 5.5 0 0 1 10.6-1.2 4.6 4.6 0 0 1 .6 9.2z"), s("M4.2 4.2l15.6 15.6", 1.4)]

@icon("CheckCircle")
def _(): return [ring(12, 12, 8.5), s("M8.2 12.3l2.6 2.6 5-5.4")]

@icon("Checkbox")
def _(): return [s(rrect(4.5, 4.5, 15, 15, 3.2)), s("M8.1 12.2l2.8 2.8 5.2-5.8")]

@icon("Focus")
def _(): return corners() + [ring(12, 12, 3.2), dot(12, 12, 1.2)]

@icon("Archive")
def _(): return [s(rrect(3.8, 5, 16.4, 4.6, 1.2)), s("M5.4 9.6v8.4A1.5 1.5 0 0 0 6.9 19.5h10.2A1.5 1.5 0 0 0 18.6 18V9.6"), s("M10 13h4", H)]

@icon("Attach")
def _(): return [s("M15.5 7.6l-6.4 6.5a1.8 1.8 0 0 0 2.6 2.6l7-7.2a3.6 3.6 0 0 0-5.1-5.1l-7.2 7.3a5.4 5.4 0 0 0 7.6 7.6l5.7-5.8")]

@icon("Back", mirror=True)
def _(): return [s("M19.6 12H5.2", H), s("M10.6 6L4.6 12l6 6", 1.6)]

@icon("Forward", mirror=True)
def _(): return [s("M4.4 12h14.4", H), s("M13.4 6l6 6-6 6", 1.6)]

@icon("Undo", mirror=True)
def _(): return [s("M8.8 6.4L4.4 10.8l4.4 4.4"), s("M4.8 10.8H14a5 5 0 0 1 0 10h-2.2")]

@icon("Redo", mirror=True)
def _(): return [s("M15.2 6.4l4.4 4.4-4.4 4.4"), s("M19.2 10.8H10a5 5 0 0 0 0 10h2.2")]

@icon("List", mirror=True)
def _(): return [dot(5, 7, 1.3), dot(5, 12, 1.3), dot(5, 17, 1.3), s("M9 7h11", H), s("M9 12h11", H), s("M9 17h11", H)]

@icon("Sprout")
def _(): return [s("M12 20.5v-9.2", V), s("M12 14.2C12 10.6 9.5 8.6 5.5 8.6c0 3.5 2.6 5.6 6.5 5.6z", 1.4),
                 s("M12 11.6c0-3.6 2.4-6 6.5-6 0 3.8-2.6 6-6.5 6z", 1.4), s("M7.5 20.5h9", H)]

@icon("Calendar")
def _(): return [s(rrect(4, 5.5, 16, 14.5, 2.2)), s("M4 10h16", H), s("M8.5 3.6v3.6", V - .1), s("M15.5 3.6v3.6", V - .1), dot(8.5, 14, 1), dot(12, 14, 1), dot(15.5, 14, 1)]

@icon("Board")
def _(): return [s(rrect(3.8, 4.5, 4.6, 15, 1.2)), s(rrect(9.7, 4.5, 4.6, 10, 1.2)), s(rrect(15.6, 4.5, 4.6, 12.5, 1.2))]

@icon("Table")
def _(): return [s("M4 6.5h16", H), s("M4 11.5h16", F), s("M4 15.5h16", F), s("M4 19.5h16", F), s("M9.4 6.5v13", F)]

@icon("Key")
def _(): return [ring(8, 16, 4.2), dot(8, 16, 1.2), s("M11 13L19.6 4.4", D), s("M17.2 6.8l2.4 2.4", D), s("M14.6 9.4l1.8 1.8", D)]

@icon("Password")
def _(): return [s(rrect(3, 6.2, 18, 11.6, 2.6)), dot(7.4, 12, 1.25), dot(11, 12, 1.25), dot(14.6, 12, 1.25), s("M18 9.4v5.2", V - .15)]

@icon("Chart")
def _(): return [s("M6.5 18.5v-5", V), s("M12 18.5v-11", V), s("M17.5 18.5v-7.5", V), s("M3.8 20.5h16.4", H)]

@icon("Bell")
def _(): return [s("M5.2 17.2a6.8 6.8 0 0 1 13.6 0", D), s("M3.6 17.8h16.8", H), s("M12 10.4v-2.6", V - .15), dot(12, 6.4, 1.3), s("M10 20.2h4", F)]


# ---------------------------------------------------------------- writing tools (format bar, insert menu, sketch)

@icon("Underline")
def _(): return [s("M7.5 4.5v6.2a4.5 4.5 0 0 0 9 0V4.5", D), s("M6 19.5h12", H)]

@icon("Strike")
def _(): return [s("M16.6 7.4c-.7-1.6-2.4-2.6-4.6-2.6-2.6 0-4.4 1.4-4.4 3.3 0 1.4 1 2.4 3 3", D),
                 s("M8 16.4c.6 1.8 2.3 2.9 4.5 2.9 2.8 0 4.6-1.5 4.6-3.5 0-.9-.3-1.6-.9-2.2", D), s("M4.5 12.3h15", H)]

@icon("Highlight")
def _(): return [s("M14.6 4.2l5.2 5.2-7.6 7.6-5.2-5.2z", D), s("M7 11.8l-1.6 4.8 2 2 4.8-1.6", D), s("M4 20.2h7", H)]

@icon("Code")
def _(): return [s("M8.4 7.2L3.8 12l4.6 4.8"), s("M15.6 7.2l4.6 4.8-4.6 4.8"), s("M13.4 5.2l-2.8 13.6", F)]

@icon("NumberedList", mirror=True)
def _(): return [s("M4.4 5.6l1.2-.8v4.4", F), s("M3.9 12.2c.3-.6.9-.9 1.5-.9.8 0 1.3.5 1.3 1.1 0 1-2.8 2-2.8 3.1h2.9", F),
                 s("M9.6 7h10.4", H), s("M9.6 12.6h10.4", H), s("M9.6 18h10.4", H)]

@icon("Indent", mirror=True)
def _(): return [s("M4 5.5h16", H), s("M11 10.2h9", H), s("M11 14.4h9", H), s("M4 19h16", H), s("M4.4 9.6l2.8 2.7-2.8 2.7")]

@icon("Outdent", mirror=True)
def _(): return [s("M4 5.5h16", H), s("M11 10.2h9", H), s("M11 14.4h9", H), s("M4 19h16", H), s("M7.2 9.6L4.4 12.3l2.8 2.7")]

@icon("Divider")
def _(): return [s("M3.8 12h4.6", H), s("M15.6 12h4.6", H), dot(12, 12, 1.15), s("M6 6.5h12", F), s("M6 17.5h12", F)]

@icon("Callout")
def _(): return [s(rrect(3.8, 4.8, 16.4, 14.4, 2.4)), s("M7.6 8.6v6.8", V), s("M10.6 9.4h6", H), s("M10.6 12h6", F), s("M10.6 14.6h3.6", F)]

@icon("CodeBlock")
def _(): return [s(rrect(3.8, 4.8, 16.4, 14.4, 2.4)), s("M9.4 9.4L6.9 12l2.5 2.6", D), s("M14.6 9.4l2.5 2.6-2.5 2.6", D)]

@icon("Footnote")
def _(): return [s("M4 9h9", H), s("M4 13h9", H), s("M4 17h6", H), s("M16.6 4.8l1.4-.9v5.2", D), s("M15.8 9.1h3.6", F)]

@icon("Clock")
def _(): return [ring(12, 12, 8.4), s("M12 7.2v5.1l3.3 2.1", D)]

@icon("Math")
def _(): return [s("M17.4 5.5H6.6l5.6 6.5-5.6 6.5h10.8", D)]

@icon("Toggle")
def _(): return [f("M4.6 6.6l4.4 2.6-4.4 2.6z"), s("M11.4 9.2h8.4", H), s("M8 15h11.8", F), s("M8 18.6h8", F)]

@icon("Sketch")
def _(): return [s("M3.8 16.8c2.4-4.2 4.2-6 5.4-5.4 1.6.8-1.8 5.2-.2 6 1.4.7 3.2-3.2 5.2-3.6 1.6-.3 1.6 2.4 3.4 2.4 1 0 1.8-.6 2.6-1.4", D),
                 s("M14.2 9.4l4.8-4.8 1.6 1.6-4.8 4.8-2.2.6z", F)]

@icon("Pen")
def _(): return [s("M14.8 4.6l4.6 4.6-9.6 9.6-5.4 1 1-5.4z", D), s("M12.6 6.8l4.6 4.6", F), dot(8.6, 15.4, 0.9)]

@icon("Pencil")
def _(): return [s("M15.2 4.4l4.4 4.4L9 19.4l-5 .6.6-5z", D), s("M13 6.6l4.4 4.4", F), s("M4.6 15l4.4 4.4", F)]

@icon("Highlighter")
def _(): return [s("M13.6 4.2l6.2 6.2-6.6 6.6-6.2-6.2z", D), s("M7 10.8l-1.8 1.8v3.2l3 3 3.2-.1 1.8-1.7", D), f("M3.6 20.4h5.2l-1.6-1.6h-2z")]

@icon("Eraser")
def _(): return [s("M14.4 4.6l5.2 5.2-8.4 8.4H7.6l-3.4-3.4z", D), s("M9.2 9.8l5.2 5.2", F), s("M11.2 18.2h8.6", H)]

@icon("Embed")
def _(): return [s(rrect(4.2, 3.8, 15.6, 16.4, 2.2)), s(rrect(7.4, 9.4, 9.2, 6.8, 1.4), F), s("M7.4 6.8h6", H)]

@icon("Template")
def _(): return [s(rrect(4.4, 3.8, 15.2, 16.4, 2)), s("M8 8.2h8", H), s("M8 12h3.4", F), s("M13.4 12h2.6", F), s("M8 15.8h8", F)]

@icon("File")
def _(): return [s("M6.6 3.5H14l4.5 4.5v11A1.5 1.5 0 0 1 17 20.5H6.6A1.5 1.5 0 0 1 5.1 19V5a1.5 1.5 0 0 1 1.5-1.5z"), s("M14 3.6V8h4.4", 1.25)]

@icon("Globe")
def _(): return [ring(12, 12, 8.4), s("M3.8 12h16.4", F), s("M12 3.6c-2.6 2.4-3.6 5.2-3.6 8.4s1 6 3.6 8.4", F), s("M12 3.6c2.6 2.4 3.6 5.2 3.6 8.4s-1 6-3.6 8.4", F)]

@icon("LinkCard")
def _(): return [s(rrect(3.6, 5, 16.8, 14, 2.4)), s("M3.8 9.4h16.4", F), s("M7.2 13h9.6", H), s("M7.2 16h5.6", F)]

# Depth (section 4b): icons a note or folder can wear, and the tools that choose them.
@icon("Heart")
def _(): return [s("M12 19.4C7.6 16.3 4 13.3 4 9.5 4 7.1 5.8 5.3 8.1 5.3c1.6 0 3 .9 3.9 2.2.9-1.3 2.3-2.2 3.9-2.2 2.3 0 4.1 1.8 4.1 4.2 0 3.8-3.6 6.8-8 9.9z")]

@icon("Home")
def _(): return [s("M3.9 11.3 12 4.6l8.1 6.7"), s("M6.3 9.6v8.8a1 1 0 0 0 1 1h9.4a1 1 0 0 0 1-1V9.6", V), s("M10.2 19.3v-4.6h3.6v4.6", F)]

@icon("Music")
def _(): return [ring(12.4, 16.6, 2.6), s("M15 16.4V4.8", V), s("M15 4.8c1.7.7 3.6 1.7 4 3.9", D)]

@icon("Plane")
def _(): return [s("M3.8 11.3 20.2 4.4l-5.3 15.3-3.4-6.3z"), s("M11.5 13.4 20.2 4.4", F)]

@icon("Coffee")
def _(): return [s("M5 9.2h11v5a4.3 4.3 0 0 1-4.3 4.3H9.3A4.3 4.3 0 0 1 5 14.2z"), s("M16 10.6h1.3a2.2 2.2 0 0 1 0 4.4H16", F),
                 s("M8.6 3.8c-.9 1 .9 1.9 0 3", F), s("M12.2 3.8c-.9 1 .9 1.9 0 3", F), s("M4 20.6h13", H)]

@icon("Briefcase")
def _(): return [s(rrect(3.8, 7.6, 16.4, 11.6, 2)), s("M9 7.6V5.9a1.3 1.3 0 0 1 1.3-1.3h3.4A1.3 1.3 0 0 1 15 5.9v1.7", F), s("M3.9 12.6h16.2", F)]

@icon("SmartFolder")
def _(): return [s("M12.6 19.5H5.2a1.7 1.7 0 0 1-1.7-1.7V7.2A1.7 1.7 0 0 1 5.2 5.5h4l2 2h7.6a1.7 1.7 0 0 1 1.7 1.7v3"), s("M3.8 10.2h16.4", F - .1),
                 f("M17.4 12.4c.3 2.1.9 2.7 3 3-2.1.3-2.7.9-3 3-.3-2.1-.9-2.7-3-3 2.1-.3 2.7-.9 3-3z")]

@icon("Palette")
def _(): return [s("M12 4C7.3 4 4 7.4 4 11.6 4 15.8 7.4 20 11.3 20c1.3 0 1.9-.8 1.9-1.7 0-1.2-1-1.5-1-2.6 0-.9.7-1.5 1.7-1.5h2.2c2.3 0 3.9-1.6 3.9-3.9C20 6.9 16.4 4 12 4z"),
                 dot(8.1, 11.2, 1.15), dot(10.3, 7.9, 1.15), dot(14.1, 7.9, 1.15), dot(16.3, 10.9, 1.15)]

@icon("TextSize")
def _(): return [s("M3.8 18.6 8.4 6l4.6 12.6"), s("M5.6 14.2h5.6", H), ring(17.1, 15.8, 2.7), s("M19.8 12.8v5.8", V)]

@icon("Share")
def _(): return [s("M8.6 8.4L12 5l3.4 3.4"), s("M12 5.4v9.4", V),
                 s("M8.2 10.6H6.6A1.6 1.6 0 0 0 5 12.2v6.2A1.6 1.6 0 0 0 6.6 20h10.8a1.6 1.6 0 0 0 1.6-1.6v-6.2a1.6 1.6 0 0 0-1.6-1.6h-1.6")]

@icon("Expand")
def _(): return [s("M4.6 9.2V4.6h4.6"), s("M14.8 4.6h4.6v4.6"), s("M19.4 14.8v4.6h-4.6"), s("M9.2 19.4H4.6v-4.6"),
                 s("M5 5l4 4", F), s("M19 5l-4 4", F), s("M19 19l-4-4", F), s("M5 19l4-4", F)]

@icon("Comment")
def _(): return [s("M5.6 4.8h12.8a1.6 1.6 0 0 1 1.6 1.6v8.2a1.6 1.6 0 0 1-1.6 1.6h-7.2l-4.4 3.4v-3.4H5.6A1.6 1.6 0 0 1 4 14.6V6.4a1.6 1.6 0 0 1 1.6-1.6z"),
                 s("M8 9.2h8", F), s("M8 12.2h5.2", F)]


ALIASES = {
    # Material name -> Rhylotic name, used by the migration script.
    "Close": "Close", "ArrowBack": "Back", "Add": "Add", "ErrorOutline": "Error", "MoreVert": "More",
    "Search": "Search", "TaskAlt": "Tasks", "Tag": "Tag", "Lock": "Lock", "Edit": "Quill",
    "DeleteOutline": "Delete", "Delete": "Delete", "PushPin": "Pin", "Mic": "Mic",
    "CollectionsBookmark": "Collections", "AutoStories": "Book", "KeyboardArrowRight": "ChevronRight",
    "KeyboardArrowLeft": "ChevronLeft", "KeyboardArrowUp": "ChevronUp", "KeyboardArrowDown": "ChevronDown",
    "ExpandMore": "ChevronDown", "ExpandLess": "ChevronUp", "Sort": "Sort", "Link": "Link", "Image": "Image",
    "Hub": "Web", "History": "History", "WarningAmber": "Warning", "VisibilityOff": "Hidden",
    "Visibility": "Visible", "Title": "Title", "Stop": "Stop", "StarBorder": "Star", "Star": "StarFilled",
    "SettingsBackupRestore": "BackupRestore", "Settings": "Settings", "SearchOff": "SearchOff",
    "Restore": "Restore", "Repeat": "Repeat", "RadioButtonUnchecked": "Circle", "QrCodeScanner": "QrScan",
    "PhotoCamera": "Camera", "Lightbulb": "Lightbulb", "Info": "Info", "FormatQuote": "Quote",
    "FormatItalic": "Italic", "FormatBold": "Bold", "Folder": "Folder", "Flag": "Flag",
    "Fingerprint": "Fingerprint", "FilterAltOff": "FilterOff", "DriveFileMove": "Move", "Download": "Download",
    "DocumentScanner": "Scan", "Description": "Note", "DeleteForever": "DeleteForever",
    "CreateNewFolder": "NewFolder", "ContentCopy": "Copy", "CloudOff": "CloudOff", "CheckCircle": "CheckCircle",
    "CheckBox": "Checkbox", "CenterFocusStrong": "Focus", "Backup": "Archive", "AttachFile": "Attach",
    "Undo": "Undo", "Redo": "Redo", "FormatListBulleted": "List",
}


def kotlin():
    out = ["// Generated by tools/icons/rhyicons.py. Edit the generator, not this file.",
           "package com.daffyderp.rhylotic.core.designsystem.icons", "",
           "import androidx.compose.ui.graphics.Color",
           "import androidx.compose.ui.graphics.SolidColor",
           "import androidx.compose.ui.graphics.StrokeCap",
           "import androidx.compose.ui.graphics.StrokeJoin",
           "import androidx.compose.ui.graphics.vector.ImageVector",
           "import androidx.compose.ui.graphics.vector.addPathNodes",
           "import androidx.compose.ui.unit.dp", "",
           "/**",
           " * Rhylotic Line (DESIGN.md §5): fine-line, broad-nib icons drawn for this app. Every Material",
           " * icon in the app is replaced by one of these. Tinted by LocalContentColor like any icon.",
           " */",
           "object RhyIcons {"]
    for name in ICONS:
        out.append(f"    val {name}: ImageVector by lazy {{ build(\"{name}\", {str(name in MIRRORED).lower()}, {name}_PARTS) }}")
    out.append("")
    for name, parts in ICONS.items():
        items = ", ".join(f'P({"true" if k == "f" else "false"}, "{d}", {w}f)' for k, d, w in parts)
        out.append(f"    private val {name}_PARTS = listOf({items})")
    out += ["",
            "    private class P(val fill: Boolean, val d: String, val w: Float)", "",
            "    private fun build(name: String, mirror: Boolean, parts: List<P>): ImageVector {",
            "        val b = ImageVector.Builder(name = \"Rhy.$name\", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirror)",
            "        for (p in parts) {",
            "            if (p.fill) b.addPath(addPathNodes(p.d), fill = SolidColor(Color.Black))",
            "            else b.addPath(addPathNodes(p.d), stroke = SolidColor(Color.Black), strokeLineWidth = p.w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)",
            "        }",
            "        return b.build()",
            "    }",
            "}", ""]
    return "\n".join(out)


def sheet(path, ink="#1D1A15", bg="#FAF5EA", scale=3):
    names = list(ICONS)
    cols = 10
    cell = 24 * scale + 40
    rows = (len(names) + cols - 1) // cols
    W, Hh = cols * cell, rows * (cell + 14)
    parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{Hh}"><rect width="100%" height="100%" fill="{bg}"/>']
    for i, n in enumerate(names):
        x, y = (i % cols) * cell + 20, (i // cols) * (cell + 14) + 14
        parts.append(f'<g transform="translate({x},{y}) scale({scale})">')
        for k, d, w in ICONS[n]:
            if k == "f":
                parts.append(f'<path d="{d}" fill="{ink}"/>')
            else:
                parts.append(f'<path d="{d}" fill="none" stroke="{ink}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>')
        parts.append("</g>")
        parts.append(f'<text x="{x + 36}" y="{y + 24 * scale + 14}" font-family="sans-serif" font-size="11" text-anchor="middle" fill="#7a6e60">{n}</text>')
    parts.append("</svg>")
    open(path, "w").write("".join(parts))


if __name__ == "__main__":
    if sys.argv[1] == "kotlin":
        print(kotlin())
    elif sys.argv[1] == "sheet":
        sheet(sys.argv[2])
    elif sys.argv[1] == "aliases":
        for k, v in ALIASES.items():
            print(k, v)
