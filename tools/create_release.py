#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Create a GitHub Release from explicit, already-validated inputs.

Usage:
    python tools/create_release.py \
        --tag <versionCode-versionName> \
        --apk <signed-apk-path> \
        --body <release-body-path> \
        --confirm

    python tools/create_release.py --tag ... --apk ... --body ... --dry-run

Safety:
  * No tag, APK, body or explicit --confirm/--dry-run means immediate exit.
  * The tag must be exactly "<versionCode>-<versionName>" (for example 555-1.3.91-audit-fixes).
  * The APK's android:versionCode/versionName must match the tag before any network call.
  * APK must be signed and carry the expected production certificate fingerprint.
  * Legacy tags and APK filenames are not special-cased; any mismatch with the
    APK manifest is rejected.
  * GITHUB_TOKEN is still required for real (non-dry-run) publishing.
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.request
from pathlib import Path

REPO = os.environ.get("GITHUB_RELEASE_REPOSITORY", "Xposed-Modules-Repo/io.github.kelebao.colorosclockseconds")
API = f"https://api.github.com/repos/{REPO}"
EXPECTED_SHA256 = os.environ.get("RELEASE_EXPECTED_SHA256", "")
EXPECTED_FINGERPRINT = os.environ.get(
    "RELEASE_EXPECTED_FINGERPRINT",
    "2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e",
)
TAG_RE = re.compile(r"^(?P<version_code>\d+)-(?P<version_name>[^+/\\\s][^+/\\]*)$")


def fail(message):
    raise SystemExit(f"ERROR: {message}")


def find_build_tools(android_home):
    if not android_home:
        fail("ANDROID_HOME/ANDROID_SDK_ROOT is required for APK verification")
    root = Path(android_home) / "build-tools"
    if not root.is_dir():
        fail(f"Android build-tools directory not found: {root}")
    candidates = sorted(
        (p for p in root.iterdir() if (p / "aapt2").is_file() or (p / "aapt").is_file()),
        key=lambda p: p.name,
        reverse=True,
    )
    if not candidates:
        fail(f"aapt/aapt2 not found under {root}")
    tools = candidates[0]
    aapt = tools / "aapt2"
    if not aapt.is_file():
        aapt = tools / "aapt"
    apksigner = tools / "apksigner"
    if not apksigner.is_file():
        apksigner = tools / "apksigner.bat"
    if not apksigner.is_file():
        fail(f"apksigner not found under {tools}")
    return str(aapt), str(apksigner)


def run(cmd):
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        fail(f"command failed: {' '.join(map(str, cmd))}\n{result.stdout}{result.stderr}")
    return result.stdout.strip()


def apk_identity(apk, aapt):
    if not apk.is_file():
        fail(f"APK not found: {apk}")
    if apk.stat().st_size == 0:
        fail(f"APK is empty: {apk}")
    lines = run([aapt, "dump", "badging", str(apk)]).splitlines()
    values = {}
    for line in lines:
        m = re.search(r"versionCode='([^']+)'", line)
        if m:
            values["versionCode"] = m.group(1)
            continue
        m = re.search(r"versionName='([^']+)'", line)
        if m:
            values["versionName"] = m.group(1)
            continue
        m = re.search(r"package: name='([^']+)'", line)
        if m:
            values["package"] = m.group(1)
    missing = {"versionCode", "versionName", "package"} - values.keys()
    if missing:
        fail(f"APK badging is missing {sorted(missing)}: {apk}")
    return values


def verify_signature(apk, apksigner):
    output = run([apksigner, "verify", "--print-certs", str(apk)])
    lowered = output.lower()
    if "verified" not in lowered or "does not verify" in lowered or "verification failed" in lowered:
        fail(f"APK signature verification failed: {apk}\n{output}")
    if EXPECTED_FINGERPRINT:
        normalized = re.sub(r"[^0-9a-f]", "", lowered)
        expected = EXPECTED_FINGERPRINT.lower().replace(":", "").replace(" ", "")
        if expected not in normalized:
            fail(f"APK certificate fingerprint mismatch; expected {expected}: {apk}\n{output}")
    return output


def verify_inputs(tag, apk, body):
    m = TAG_RE.match(tag)
    if not m:
        fail(f"tag must be <versionCode>-<versionName>: {tag}")
    if not body.is_file():
        fail(f"release body not found: {body}")
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    aapt, apksigner = find_build_tools(android_home)
    identity = apk_identity(apk, aapt)
    if identity["versionCode"] != m.group("version_code"):
        fail(f"tag versionCode {m.group('version_code')} != APK versionCode {identity['versionCode']}")
    if identity["versionName"] != m.group("version_name"):
        fail(f"tag versionName {m.group('version_name')} != APK versionName {identity['versionName']}")
    if EXPECTED_SHA256:
        digest = hashlib.sha256(apk.read_bytes()).hexdigest().lower()
        if digest != EXPECTED_SHA256.lower():
            fail(f"APK SHA-256 mismatch: expected {EXPECTED_SHA256}, got {digest}")
    certs = verify_signature(apk, apksigner)
    return identity, certs


def publish(tag, apk, body, identity):
    token = os.environ.get("GITHUB_TOKEN")
    if not token:
        fail("GITHUB_TOKEN missing")
    headers = {
        "Authorization": f"Bearer {token}",
        "Accept": "application/vnd.github+json",
        "User-Agent": "clockseconds-release",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    payload = {
        "tag_name": tag,
        "name": tag,
        "body": body.read_text(encoding="utf-8"),
        "prerelease": False,
    }
    req = urllib.request.Request(
        f"{API}/releases",
        data=json.dumps(payload).encode(),
        headers=headers,
        method="POST",
    )
    with urllib.request.urlopen(req) as resp:
        release = json.loads(resp.read())
    upload_url = release["upload_url"].split("{")[0]
    asset_name = apk.name
    with apk.open("rb") as source:
        data = source.read()
    upload = urllib.request.Request(
        f"{upload_url}?name={asset_name}",
        data=data,
        headers={**headers, "Content-Type": "application/vnd.android.package-archive"},
        method="POST",
    )
    with urllib.request.urlopen(upload) as resp:
        asset = json.loads(resp.read())
    print(f"RELEASE_ID {release['id']}")
    print(f"ASSET {asset['name']} {asset['size']}")
    print("DONE")


def main():
    parser = argparse.ArgumentParser(description="Create a GitHub Release from explicit inputs")
    parser.add_argument("--tag", required=True, help="versionCode-versionName, must match APK")
    parser.add_argument("--apk", required=True, type=Path, help="signed APK to upload")
    parser.add_argument("--body", required=True, type=Path, help="UTF-8 Markdown release body")
    parser.add_argument("--confirm", action="store_true", help="actually publish (network call)")
    parser.add_argument("--dry-run", action="store_true", help="validate inputs and stop before publishing")
    args = parser.parse_args()
    if args.confirm == args.dry_run:
        fail("pass exactly one of --confirm or --dry-run")
    identity, certs = verify_inputs(args.tag, args.apk, args.body)
    print(f"APK package={identity['package']} versionCode={identity['versionCode']} versionName={identity['versionName']}")
    print("APK signature verified")
    print(certs)
    if args.dry_run:
        print("DRY-RUN: validated inputs; no Release created")
        return
    publish(args.tag, args.apk, args.body, identity)


if __name__ == "__main__":
    main()
