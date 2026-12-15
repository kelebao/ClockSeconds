#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Verify release-only Gradle policy and debug/release diagnostics isolation.

Checks that release has diagnostics disabled, R8 minify and resource shrink enabled,
and that debug-only diagnostic strings are absent from the release APK DEX.
"""
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GRADLE = ROOT / "app" / "build.gradle.kts"
RELEASE_APK = ROOT / "app" / "build" / "outputs" / "apk" / "modern" / "release" / "app-modern-release.apk"
DEBUG_APK = ROOT / "app" / "build" / "outputs" / "apk" / "modern" / "debug" / "app-modern-debug.apk"
MARKERS = [b"RUN_DIAGNOSTIC", b"buildDiagnostic", b"widgetCheck"]


def fail(message):
    print("ERROR: " + message, file=sys.stderr)
    raise SystemExit(1)


def main():
    src = GRADLE.read_text(encoding="utf-8")
    release = re.search(r"release\s*\{(.*?)\n\s*\}", src, re.S)
    debug = re.search(r"debug\s*\{(.*?)\n\s*\}", src, re.S)
    if not release or not debug:
        fail("cannot find release/debug buildType blocks in app/build.gradle.kts")
    rel = release.group(1)
    dbg = debug.group(1)
    if "ENABLE_DIAGNOSTICS\", \"false\"" not in rel:
        fail("release must set ENABLE_DIAGNOSTICS=false")
    if "ENABLE_DIAGNOSTICS\", \"true\"" not in dbg:
        fail("debug must set ENABLE_DIAGNOSTICS=true")
    if "isMinifyEnabled = true" not in rel:
        fail("release must enable isMinifyEnabled")
    if "isShrinkResources = true" not in rel:
        fail("release must enable isShrinkResources")
    for apk, expect in ((RELEASE_APK, False), (DEBUG_APK, True)):
        if not apk.is_file():
            fail("APK not found: " + str(apk))
        with zipfile.ZipFile(apk) as z:
            dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
        present = [m.decode() for m in MARKERS if m in dex]
        if expect and not present:
            fail("debug APK has no diagnostic markers: " + str(apk))
        if not expect and present:
            fail("release APK leaks diagnostic markers " + ",".join(present) + ": " + str(apk))
    print("[gate] release policy OK; diagnostics isolated (release 0 markers, debug >0)")


if __name__ == "__main__":
    main()
