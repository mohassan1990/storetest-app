#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
بياخد طلب البناء (JSON) ويكتبه في المشروعين:

  android/app-config.properties   -> اسم الحزمة، الاسم، اللينك، الأرقام
  windows/app.config.json         -> الاسم واللينك
  windows/package.json            -> productName / appId / اسم الاختصار
  + الأيقونة لو الطلب فيها icon_b64

الاستخدام:
  python3 scripts/apply_config.py --json payload.json
  PAYLOAD='{"id":"...","url":"...","name":"...","pkg":"...","type":"both"}' python3 scripts/apply_config.py

المفاتيح المقبولة في الطلب:
  id            (إلزامي) معرّف البناء، بيستخدم في اسم الـtag build-<id>
  url           (إلزامي) اللينك اللي التطبيق يفتحه
  name          اسم التطبيق اللي يظهر للمستخدم (افتراضي: صفحة)
  pkg           applicationId (افتراضي: com.magmo3t.page)
  type          android | windows | both (افتراضي: both)
  version_code  رقم النسخة لأندرويد (اختياري)
  version_name  اسم النسخة (اختياري)
  icon_b64      أيقونة PNG بترميز base64 (اختياري، بدون data: prefix أو معاه)
  icon_url      لينك أيقونة PNG ينزلها الـworkflow (اختياري، أفضل من base64)
"""

import argparse
import base64
import json
import os
import sys

# HIS 15 Dec: على ويندوز الكونسول بيبقى cp1252، فطبع أي عربي كان بيرمي UnicodeEncodeError
# ويكسّر الـjob. بنجبر المخرجات على UTF-8 مع بديل آمن.
try:
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    sys.stderr.reconfigure(encoding='utf-8', errors='replace')
except Exception:
    pass
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ANDROID_CFG = os.path.join(ROOT, "android", "app-config.properties")
WIN_CFG = os.path.join(ROOT, "windows", "app.config.json")
WIN_PKG = os.path.join(ROOT, "windows", "package.json")

PKG_RE = re.compile(r"^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$")
SEMVER_RE = re.compile(r"^\d+\.\d+\.\d+$")

MIPMAPS = [
    ("mdpi", 48),
    ("hdpi", 72),
    ("xhdpi", 96),
    ("xxhdpi", 144),
    ("xxxhdpi", 192),
]

DEFAULTS = {
    "name": "صفحة",
    "pkg": "com.magmo3t.page",
    "type": "both",
}


def fail(msg):
    print("ERROR: " + msg, file=sys.stderr)
    sys.exit(1)


def read_props(path):
    out = {}
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            out[k.strip()] = v.strip()
    return out


def load_payload(args):
    raw = None
    if args.json:
        with open(args.json, encoding="utf-8") as fh:
            raw = json.load(fh)
    else:
        env = os.environ.get("PAYLOAD", "").strip()
        if env and env != "null":
            raw = json.loads(env)
        else:
            inputs = os.environ.get("INPUTS", "").strip()
            if inputs and inputs != "null":
                raw = json.loads(inputs)
    if raw is None:
        raw = {}
    if not isinstance(raw, dict):
        fail("الطلب مش JSON object")

    clean = {}
    for key in ("id", "name", "url", "pkg", "type", "version_code", "version_name",
                "icon_b64", "icon_url"):
        if key in raw and raw[key] is not None:
            val = str(raw[key]).strip()
            if val:
                clean[key] = val
    return clean


def normalize(payload):
    if not payload.get("id"):
        fail("id ناقص في الطلب")
    if not payload.get("url"):
        fail("url ناقص في الطلب")

    url = payload["url"]
    if not re.match(r"^https?://[^\s]+$", url, re.I):
        fail("اللينك لازم يبدأ بـ http:// أو https:// : " + url)

    pkg = payload.get("pkg") or DEFAULTS["pkg"]
    if not PKG_RE.match(pkg):
        fail("اسم الحزمة غلط (لازم حروف صغيرة وأرقام ونقط، زي com.example.app): " + pkg)

    name = (payload.get("name") or DEFAULTS["name"]).replace("\n", " ").replace("\r", " ").strip()
    if not name:
        name = DEFAULTS["name"]
    if len(name) > 40:
        fail("اسم التطبيق أطول من 40 حرف")

    btype = (payload.get("type") or DEFAULTS["type"]).lower()
    if btype not in ("android", "windows", "both"):
        fail("type لازم يكون android أو windows أو both: " + btype)

    vcode = payload.get("version_code") or ""
    if vcode and not vcode.isdigit():
        fail("version_code لازم رقم صحيح: " + vcode)

    return {
        "id": payload["id"],
        "url": url,
        "name": name,
        "pkg": pkg,
        "type": btype,
        "version_code": vcode,
        "version_name": payload.get("version_name", ""),
        "icon_b64": payload.get("icon_b64", ""),
        "icon_url": payload.get("icon_url", ""),
    }


def write_android(cfg):
    current = read_props(ANDROID_CFG)
    vcode = cfg["version_code"] or current.get("versionCode") or "1"
    vname = cfg["version_name"] or current.get("versionName") or "1.0"

    lines = [
        "# اتكتب أوتوماتيك من طلب البناء " + cfg["id"] + " (scripts/apply_config.py).",
        "# التعديل اليدوي مسموح، بس أول بناء من اللوحة بيكتب الملف ده من جديد.",
        "appId=" + cfg["pkg"],
        "appName=" + cfg["name"],
        "baseUrl=" + cfg["url"],
        "versionCode=" + str(vcode),
        "versionName=" + vname,
    ]
    with open(ANDROID_CFG, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    return vcode, vname


def write_windows(cfg):
    data = {"name": cfg["name"], "url": cfg["url"], "appId": cfg["pkg"]}
    with open(WIN_CFG, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=2)
        fh.write("\n")

    with open(WIN_PKG, encoding="utf-8") as fh:
        pkg_json = json.load(fh)

    pkg_json["productName"] = cfg["name"]
    build = pkg_json.setdefault("build", {})
    build["appId"] = cfg["pkg"]
    build["productName"] = cfg["name"]
    nsis = build.setdefault("nsis", {})
    nsis["shortcutName"] = cfg["name"]
    nsis["uninstallDisplayName"] = cfg["name"]
    if SEMVER_RE.match(cfg["version_name"] or ""):
        pkg_json["version"] = cfg["version_name"]

    with open(WIN_PKG, "w", encoding="utf-8") as fh:
        json.dump(pkg_json, fh, ensure_ascii=False, indent=2)
        fh.write("\n")


def decode_b64(b64):
    data = b64.split(",", 1)[1] if b64.startswith("data:") else b64
    try:
        return base64.b64decode(data, validate=False)
    except Exception as exc:
        fail("الأيقونة مش base64 صالح: %s" % exc)


def fetch_icon(url):
    import urllib.request
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "page-app-build"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            raw = resp.read(4 * 1024 * 1024 + 1)
    except Exception as exc:
        fail("مش قادر أنزّل الأيقونة من %s : %s" % (url, exc))
    if len(raw) > 4 * 1024 * 1024:
        fail("الأيقونة أكبر من 4 ميجا")
    return raw


def write_icons(raw):
    if not raw.startswith(b"\x89PNG\r\n\x1a\n"):
        fail("الأيقونة لازم تكون PNG")

    try:
        from PIL import Image
    except ImportError:
        fail("محتاج Pillow لتحويل الأيقونة: pip install pillow")

    import io
    img = Image.open(io.BytesIO(raw)).convert("RGBA")
    w, h = img.size
    side = min(w, h)
    img = img.crop(((w - side) // 2, (h - side) // 2, (w - side) // 2 + side, (h - side) // 2 + side))

    res = os.path.join(ROOT, "android", "app", "src", "main", "res")
    for dens, size in MIPMAPS:
        target = os.path.join(res, "mipmap-" + dens, "ic_launcher.png")
        os.makedirs(os.path.dirname(target), exist_ok=True)
        img.resize((size, size), Image.LANCZOS).save(target, optimize=True)

    banner = Image.new("RGBA", (320, 180), (11, 18, 32, 255))
    banner.alpha_composite(img.resize((132, 132), Image.LANCZOS), (26, 24))
    banner.save(os.path.join(res, "drawable", "tv_banner.png"), optimize=True)

    win_dir = os.path.join(ROOT, "windows")
    icon512 = img.resize((512, 512), Image.LANCZOS)
    icon512.save(os.path.join(win_dir, "icon.png"), optimize=True)
    os.makedirs(os.path.join(win_dir, "build"), exist_ok=True)
    icon512.save(os.path.join(win_dir, "build", "icon.png"), optimize=True)
    img.resize((256, 256), Image.LANCZOS).save(
        os.path.join(win_dir, "build", "icon.ico"),
        format="ICO",
        sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )
    print("icon: written (from %dx%d png)" % (w, h))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--json", help="ملف الطلب (JSON)")
    args = ap.parse_args()

    cfg = normalize(load_payload(args))
    vcode, vname = write_android(cfg)
    write_windows(cfg)
    icon_bytes = None
    if cfg["icon_b64"]:
        icon_bytes = decode_b64(cfg["icon_b64"])
    elif cfg["icon_url"]:
        icon_bytes = fetch_icon(cfg["icon_url"])
    if icon_bytes is not None:
        write_icons(icon_bytes)

    print("build id : " + cfg["id"])
    print("name     : " + cfg["name"])
    print("url      : " + cfg["url"])
    print("pkg      : " + cfg["pkg"])
    print("type     : " + cfg["type"])
    print("version  : " + vname + " (" + str(vcode) + ")")

    out_path = os.environ.get("GITHUB_OUTPUT")
    if out_path:
        with open(out_path, "a", encoding="utf-8") as fh:
            fh.write("id=%s\n" % cfg["id"])
            fh.write("type=%s\n" % cfg["type"])
            fh.write("name=%s\n" % cfg["name"])
            fh.write("pkg=%s\n" % cfg["pkg"])
            fh.write("url=%s\n" % cfg["url"])
            fh.write("version_name=%s\n" % vname)
            fh.write("version_code=%s\n" % str(vcode))

    with open(os.path.join(ROOT, "build-payload.json"), "w", encoding="utf-8") as fh:
        json.dump(cfg, fh, ensure_ascii=False, indent=2)


if __name__ == "__main__":
    main()
