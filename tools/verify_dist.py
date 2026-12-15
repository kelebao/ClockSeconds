#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Verify dist/vc<vc> contains exactly the four versioned APKs and matching SHA256SUMS."""
import hashlib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def fail(message):
    print("ERROR: " + message, file=sys.stderr)
    raise SystemExit(1)


def main():
    if len(sys.argv) != 3:
        fail("usage: verify_dist.py <versionCode> <versionName>")
    vc, vn = sys.argv[1], sys.argv[2]
    if not re.fullmatch(r"\d+", vc) or not re.fullmatch(r"\d+(?:\.\d+)+", vn):
        fail("versionCode/versionName must be digits / dotted numeric")
    d = ROOT / "dist" / ("vc" + vc)
    if not d.is_dir():
        fail("dist directory not found: " + str(d))
    expected = {
        f"ClockSeconds-vc{vc}-{vn}-api102-test.clockprobe.apk",
        f"ClockSeconds-vc{vc}-{vn}-api102.apk",
        f"ClockSeconds-vc{vc}-{vn}-test.clockprobe.apk",
        f"ClockSeconds-vc{vc}-{vn}.apk",
    }
    actual = {p.name for p in d.iterdir() if p.is_file() and p.suffix == ".apk"}
    if actual != expected:
        fail("dist APK set mismatch: missing=%s extra=%s" % (
            sorted(expected - actual), sorted(actual - expected)))
    for name in sorted(expected):
        apk = d / name
        if apk.stat().st_size == 0:
            fail("empty APK: " + str(apk))
    sums = d / "SHA256SUMS"
    if not sums.is_file():
        fail("SHA256SUMS not found: " + str(sums))
    entries = {}
    for line in sums.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line:
            continue
        m = re.match(r"^([0-9a-fA-F]{64})\s+\*?(.+)$", line)
        if not m:
            fail("bad SHA256SUMS line: " + line)
        entries[m.group(2).strip()] = m.group(1).lower()
    if set(entries) != expected:
        fail("SHA256SUMS entry set mismatch: missing=%s extra=%s" % (
            sorted(expected - set(entries)), sorted(set(entries) - expected)))
    for name in sorted(expected):
        digest = hashlib.sha256((d / name).read_bytes()).hexdigest()
        if digest != entries[name]:
            fail("SHA256SUMS mismatch for %s: expected %s got %s" % (name, entries[name], digest))
    print("[gate] dist OK: 4 APKs + SHA256SUMS verified for vc%s/%s" % (vc, vn))


if __name__ == "__main__":
    main()
