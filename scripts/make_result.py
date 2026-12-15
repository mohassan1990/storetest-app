#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
بيبني ملف result.json اللي اللوحة بتقراه من الـrelease.
فيه اللينك والحجم و md5 و sha256 لكل ملف، عشان اللوحة تكتبهم في الطلب من غير ما تحسب حاجة.
"""

import argparse
import datetime
import hashlib
import json
import os


def digest(path, algo):
    h = hashlib.new(algo)
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def kind_of(name):
    ext = os.path.splitext(name)[1].lower()
    return {".apk": "apk", ".exe": "windows"}.get(ext, ext.lstrip("."))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--artifacts", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--id", required=True)
    ap.add_argument("--repo", required=True)
    ap.add_argument("--name", default="")
    ap.add_argument("--url", default="")
    ap.add_argument("--pkg", default="")
    ap.add_argument("--type", default="")
    ap.add_argument("--version-name", default="")
    ap.add_argument("--version-code", default="")
    ap.add_argument("--debug", default="no", help="yes لو الـAPK موقّع بمفتاح debug")
    args = ap.parse_args()

    tag = "build-" + args.id
    base = "https://github.com/%s/releases/download/%s/" % (args.repo, tag)

    assets = []
    for root, _dirs, files in os.walk(args.artifacts):
        for name in sorted(files):
            if name == "result.json":
                continue
            path = os.path.join(root, name)
            assets.append({
                "kind": kind_of(name),
                "file": name,
                "url": base + name,
                "size": os.path.getsize(path),
                "md5": digest(path, "md5"),
                "sha256": digest(path, "sha256"),
            })

    result = {
        "ok": bool(assets),
        "id": args.id,
        "tag": tag,
        "name": args.name,
        "url": args.url,
        "pkg": args.pkg,
        "type": args.type,
        "versionName": args.version_name,
        "versionCode": args.version_code,
        "debugSigning": str(args.debug).lower() in ("yes", "true", "1"),
        "repo": args.repo,
        "builtAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "assets": assets,
    }

    with open(args.out, "w", encoding="utf-8") as fh:
        json.dump(result, fh, ensure_ascii=False, indent=2)
        fh.write("\n")

    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
