#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""TRIODE's site: fm1-base's (the installer, the manual, the emulator), with this folder's front page, look and the app.

  site/make.py VERSION APK DEMO_MP3 FILM_MP4 OUT_DIR      after ./build.sh --release VERSION and ./build.sh --web --release VERSION"""
import base64, hashlib, json, re, shutil, subprocess, sys
from pathlib import Path
HERE = Path(__file__).resolve().parent; ROOT = HERE.parent
TESTED = "In a simulator, on an emulation of the FM-1's chip, and the app against the same firmware. Version {{VERSION}} has not been confirmed on a real FM-1 yet."
DEMO = json.loads((HERE / "demo.json").read_text(encoding="utf-8"))      # by site/demo.py
MARK = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 2h9v20H2z" fill="currentColor"/><path d="M14.25 3.25h6.5v17.5h-6.5z" fill="none" stroke="currentColor" stroke-width="2.5"/></svg>'
version, apk, demo, film, out = sys.argv[1], *map(Path, sys.argv[2:6])
read = lambda n: (HERE / n).read_text(encoding="utf-8")
def once(s, a, b, n=1):
    assert s.count(a) >= 1 and (n is None or s.count(a) == n), f"{s.count(a)} x {a[:70]!r}"
    return s.replace(a, b)
subprocess.run([sys.executable, str(ROOT / "base/tools/make_site.py"), str(ROOT / "app"), str(ROOT / f"app/build/triode-{version}.fwsc"), version, str(out)], check=True)
shutil.rmtree(out / "emu/o2", ignore_errors=True)
(out / "app").mkdir(); name = apk.name; shutil.copy(apk, out / "app" / name); shutil.copy(demo, out / "app/demo.mp3"); shutil.copy(film, out / "app/triode.mp4"); shutil.copytree(HERE / "img", out / "img")
val = {"TESTED": TESTED, "VERSION": version, "PKG": f"triode-{version}.fwsc", "APK": name, "APKSIZE": f"{apk.stat().st_size / 1048576:.1f}", "APKSHA": hashlib.sha256(apk.read_bytes()).hexdigest(), "REPO": "https://github.com/fresh10160-png/triode",
       "SITE": "https://fresh10160-png.github.io/triode/", "DEMO": json.dumps(DEMO), "MARK": MARK}
def fill(s):
    for k, v in val.items(): s = s.replace("{{" + k + "}}", v)
    assert "{{" not in s, re.findall(r"\{\{\w+\}\}", s)
    return s
theme = lambda fonts: read("theme.css").replace("FONTS", fonts)
(out / "index.html").write_text(fill(read("index.html").replace("/*THEME*/", theme("fonts")).replace("/*PANEL*/", read("panel.js"))), encoding="utf-8")
# the installer: the base's script as it is, its words where TRIODE has more to say, around this folder's page
p = out / "install/index.html"; s = p.read_text(encoding="utf-8")
script = s[s.index('<script type="module">'):s.index("</script>", s.index('<script type="module">')) + 9]
en = script.index("  en: {"); head, en = script[:en], script[en:]
en = once(en, 'confirmbak: "Installing can lose what TRIODE has saved."', 'confirmbak: "Coming from another firmware, its sounds and patterns on the FM-1 can be lost; that firmware\'s own page may offer a backup. Patterns saved by TRIODE stay where they are from 0.4.0 on; coming from an older one, install from the app, which moves them."')
en = once(en, 'reboot: "Restarting", done: "Done"', 'reboot: "Restarting", done: "Done. TRIODE is on the FM-1. That is one half. The other is the app on your phone."')
en = once(en, 'close other apps and browser tabs that use MIDI (another firmware\'s installer or editor)', 'close the TRIODE app and any other app or browser tab that uses MIDI')
script = head + en
body = fill(read("install.html"))
for i in set(re.findall(r'\$\("([\w-]+)"\)', script)): assert f'id="{i}"' in body, f"installer: no #{i}"
p.write_text('<!doctype html>\n<!-- SPDX-License-Identifier: MPL-2.0. The script: Copyright (C) 2026 Charles Vestal, Copyright (C) 2026 Leo Kuroshita (@kurogedelic), Hügelton Instruments (fm1-base, web/installer.html) -->\n<html lang="en">\n<head>\n<meta charset="utf-8">\n<meta name="viewport" content="width=device-width, initial-scale=1">\n<title>Install TRIODE</title>\n<meta name="description" content="Put TRIODE on an M-VAVE FM-1 from Chrome or Edge, and its app on an Android phone.">\n<meta name="theme-color" content="#3f629a">\n<link rel="icon" href="../img/icon.png">\n<style>\n'
             + theme("../fonts") + read("install.css") + "</style>\n</head>\n" + body + script + "\n<script>\n" + read("panel.js") + read("install.js") + "</script>\n</body>\n</html>\n", encoding="utf-8")
# the manual, in the same colours
p = out / "manual/index.html"; s = p.read_text(encoding="utf-8")
s = re.sub(r"--paper: #\w+; --sheet: #\w+; --rule: #\w+; --ink: #\w+; --muted: #\w+;", "--paper: #eef1f6; --sheet: #dde4ef; --rule: #aebcd4; --ink: #1c2c4c; --muted: #4a5a78;", s)
s = re.sub(r"--hot: #\w+; --hot-t: #\w+; --cool: #\w+; --cool-t: #\w+;", "--hot: #ff4a28; --hot-t: #ffd9cf; --cool: #2c4a7e; --cool-t: #cfdbef;", s); s = re.sub(r"--hot-ink: #\w+;", "--hot-ink: #a32a0c;", s)
s = once(s, "</style>", 'figure.shot { flex-basis: 100%; } figure.shot img { width: 100%; image-rendering: auto; border-radius: 8px; box-shadow: none; } figure.shot img[src$="fm1.png"] { width: 280px; image-rendering: pixelated; } figcaption { max-width: none; } td:first-child { font-weight: 700; padding-right: 1.2rem; }\n</style>', None)
# the pages in the order the front page has them
s = once(s, '<a href="../emu/">Emulator</a><a href="../install/">Install</a>', '<a href="../install/">Install</a><a href="../emu/">Emulator</a>')
# the way in: the chapters, before the first one
heads = re.findall(r'<h2 id="([^"]+)">(.*?)</h2>', s); assert heads[0][0] == "install", heads
s = once(s, '<h2 id="install">', '<nav class="contents" aria-label="Contents"><h2 id="contents">Contents</h2><ol>' + "".join(f'<li><a href="#{i}">{t}</a></li>' for i, t in heads) + '</ol></nav>\n<h2 id="install">')
p.write_text(s, encoding="utf-8")
# the emulator, in the same colours, whatever the browser's theme, with a way home
p = out / "emu/index.html"; s = p.read_text(encoding="utf-8")
s = once(s, "</style>", ':root, :root:not([data-theme="light"]) { --ground: #22396a; --ink: #eef2f8; --muted: #c9d6ea; --rule: #46659c; --accent: #ff7a55; --teal: #c6d1aa; --card: #14264a; --bad: #ffb3a2; --focus: #ffb45a; color-scheme: dark; }\n</style>', None)
s = once(s, "<h1>TRIODE</h1>", '<p><a href="../">TRIODE</a></p>\n  <h1>The FM-1 half, in the browser</h1>\n  <p>The same code the FM-1 runs. The phone\'s panel is not here: it needs the app and a real FM-1.</p>')
p.write_text(s, encoding="utf-8")
# the fonts inside the pages, and nothing drawn before they are ready: no other font shows, first or later
def fonts(narrow, more=""):
    face = lambda family, weight, f: f'@font-face {{ font-family: {family}; font-weight: {weight}; font-display: block; src: url(data:font/woff2;base64,{base64.b64encode((out / "fonts" / (f + ".woff2")).read_bytes()).decode()}) format("woff2"); }}\n'
    return ("<style>\n" + face("Barlow", 400, "Barlow-400") + face("Barlow", 600, "Barlow-600") + (face(narrow, 600, "BarlowSemiCondensed-600") + face(narrow, 700, "BarlowSemiCondensed-700") if narrow else "")
            + "code, kbd, pre, textarea { font-family: inherit !important; } ::file-selector-button { font: inherit; }\n.wait body { visibility: hidden; }\n" + more + "</style>\n"
            '<script>(d => { const c = d.documentElement.classList, go = () => c.remove("wait"); c.add("wait"); setTimeout(go, 1000); Promise.all([...d.fonts].map(f => f.load())).then(go, go); })(document);</script>\n')
for page, narrow, more in (("index.html", "BarlowSC", ""), ("install/index.html", "BarlowSC", ""), ("manual/index.html", None, 'html body { font-family: Barlow, "Helvetica Neue", Helvetica, Arial, sans-serif; }\n'),
                           ("emu/index.html", "'Barlow Semi Condensed'", ""), ("backup/index.html", "'Barlow Semi Condensed'", "")):
    p = out / page
    if not p.exists(): continue
    s = p.read_text(encoding="utf-8").replace('<link rel="stylesheet" href="../fonts/fonts.css">\n', "").replace(" → ", " > "); assert "<style>" in s, page
    p.write_text(s.replace("<style>", fonts(narrow, more) + "<style>", 1), encoding="utf-8")
print("site:", sum(f.stat().st_size for f in out.rglob("*") if f.is_file()) // 1024, "KB")
