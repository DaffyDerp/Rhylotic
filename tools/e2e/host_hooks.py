#!/usr/bin/env python3
"""
A tiny local server the Maestro flows call (through .maestro/scripts/host.js) for the few steps a
flow can't take on the phone itself: changing the system font size, sharing into Rhylotic from
"another app" (an intent sent by adb), wiping the app's data mid-journey, putting a file in
Downloads. Only the fixed actions below exist; it listens on 127.0.0.1 only and runs for the
length of one e2e run (tools/e2e/run-flows.sh starts and stops it).
"""
import http.server
import os
import subprocess
import sys
import time

PKG = "com.daffyderp.rhylotic"
HERE = os.path.dirname(os.path.abspath(__file__))
FIXTURES = os.path.join(HERE, "fixtures")


def adb(*args, check=True):
    out = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=120)
    if check and out.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {out.stderr.strip() or out.stdout.strip()}")
    return out.stdout.strip()


def sh_quote(s):
    return "'" + s.replace("'", "'\\''") + "'"


def share_text(arg):
    adb("shell", f"am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT {sh_quote(arg)} -n {PKG}/.MainActivity")
    return "shared"


def media_uri(name):
    """Pushes a fixture into Pictures, has the media scanner index it, and returns its content:// URI."""
    adb("push", os.path.join(FIXTURES, name), f"/sdcard/Pictures/{name}")
    adb("shell", f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/{name}")
    for _ in range(20):
        rows = adb("shell", f"content query --uri content://media/external/images/media --projection _id --where \"_display_name='{name}'\"", check=False)
        ids = [r.split("_id=")[1].strip() for r in rows.splitlines() if "_id=" in r]
        if ids:
            return f"content://media/external/images/media/{ids[-1]}"
        time.sleep(1)
    raise RuntimeError(f"{name} never reached the media store")


def share_image(arg):
    uri = media_uri(arg or "ocr-sample.png")
    # As the shell user: Android passes on no read permission from root, and the app was refused the picture.
    adb("shell", f"su 2000 am start -a android.intent.action.SEND -t image/png --eu android.intent.extra.STREAM {uri} --grant-read-uri-permission -n {PKG}/.MainActivity")
    return uri


def push_download(arg):
    name = os.path.basename(arg)
    adb("push", os.path.join(FIXTURES, name), f"/sdcard/Download/{name}")
    adb("shell", f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/{name}")
    return name


def advance_clock(arg):
    """Moves the phone's clock forward by ARG minutes (adbd runs as root: see run-flows.sh)."""
    now = int(adb("shell", "date +%s"))
    stamp = time.strftime("%m%d%H%M%Y.%S", time.gmtime(now + int(arg) * 60))
    out = subprocess.run(["adb", "shell", f"date -u {stamp}"], capture_output=True, text=True, timeout=60)
    if out.returncode != 0:
        adb("shell", f"su 0 date -u {stamp}")
    adb("shell", "am broadcast -a android.intent.action.TIME_SET", check=False)
    return adb("shell", "date")


def hold(arg):
    """Presses and holds at "x%,y%,ms" of the screen without waiting, so the flow can look while the
    finger is still down (the Web's long-press preview shows only until the finger lifts)."""
    xp, yp, ms = (float(v) for v in arg.split(","))
    w, h = (int(v) for v in adb("shell", "wm size").split()[-1].split("x"))
    x, y = int(w * xp / 100), int(h * yp / 100)
    subprocess.Popen(["adb", "shell", f"input swipe {x} {y} {x} {y} {int(ms)}"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return f"{x},{y}"


def device_time(arg):
    """The phone's local time ARG minutes from now, as a task's due field writes it ("2026-12-20 14:03")."""
    now = int(adb("shell", "date +%s"))
    return adb("shell", f"date -d @{now + int(arg or 0) * 60} '+%Y-%m-%d %H:%M'")


def widget_tap(arg):
    """What tapping the Capture widget does: open Rhylotic with the widget's extra (capture,
    capture-voice or capture-photo). Placing a widget on the launcher isn't part of the flow."""
    adb("shell", f"am start -n {PKG}/.MainActivity --es rhylotic.open {sh_quote(arg or 'capture')}")
    return "opened"


def crash_app(arg):
    """Crashes Rhylotic the way a bug would: `am crash` makes the app's main thread throw, which goes
    through its uncaught-exception handler (the crash catcher) and ends the process."""
    adb("shell", f"am crash {PKG}")
    for _ in range(20):
        if not adb("shell", f"pidof {PKG}", check=False):
            return "crashed"
        time.sleep(0.5)
    return "crash sent (process still running)"


ACTIONS = {
    "crash_app": crash_app,
    "widget_tap": widget_tap,
    "device_time": device_time,
    "hold": hold,
    "advance_clock": advance_clock,
    "font_scale": lambda a: adb("shell", f"settings put system font_scale {float(a)}") or a,
    "share_text": share_text,
    "share_image": share_image,
    "push_download": push_download,
    "add_picture": lambda a: media_uri(a or "ocr-sample.png"),
    "wipe_app": lambda a: adb("shell", f"pm clear {PKG}"),
    "grant_notifications": lambda a: adb("shell", f"pm grant {PKG} android.permission.POST_NOTIFICATIONS") or "ok",
    "expand_notifications": lambda a: adb("shell", "cmd statusbar expand-notifications") or "ok",
    "collapse_notifications": lambda a: adb("shell", "cmd statusbar collapse") or "ok",
    "list_files": lambda a: adb("shell", f"run-as {PKG} find files cache -type f", check=False),
}


class Handler(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        action = self.path.strip("/")
        arg = self.rfile.read(int(self.headers.get("Content-Length") or 0)).decode()
        try:
            if action not in ACTIONS:
                raise RuntimeError(f"no such action: {action}")
            body, code = str(ACTIONS[action](arg)), 200
        except Exception as e:  # reported to the flow, which fails with it
            body, code = str(e), 500
        print(f"[host-hook] {action}({arg!r}) -> {code} {body[:200]}", flush=True)
        data = body.encode()
        self.send_response(code)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
    http.server.ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
