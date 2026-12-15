#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Create or idempotently update the Xposed-Modules-Repo release from explicit inputs.

Usage:
    PYTHON_BIN=... ANDROID_HOME=... python tools/create_release.py --tag 790-1.7.96 --apk <legacy-release-apk> --body <release-body-path> --dry-run
    ... --confirm       # actually call GitHub; never run implicitly

Safety and release rules:
  * Tag must be exactly "<versionCode>-<versionName>" with pure dotted numeric
    versionName, for example 790-1.7.96.
  * APK must be the legacy release package
    io.github.kelebao.colorosclockseconds with matching versionCode/versionName,
    production signature and optional expected SHA-256.
  * Module-repo release: tag is <versionCode>-<versionName>, title is the pure
    versionName, draft=false, prerelease=false, body is UTF-8 Markdown.
  * GET before write: PATCH an existing release instead of POSTing a duplicate;
    GET assets first and skip a matching asset rather than uploading twice.
  * Attachment name is always
    io.github.kelebao.colorosclockseconds_<versionName>.apk regardless of the
    local APK filename (LSPosed update check depends on this rule).
  * GITHUB_TOKEN is required only for --confirm. Dry-run makes no network call.
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from release_gate_common import DEFAULT_BUILD_TOOLS_VERSION  # noqa: E402

REPO = os.environ.get("GITHUB_RELEASE_REPOSITORY", "Xposed-Modules-Repo/io.github.kelebao.colorosclockseconds")
API = f"https://api.github.com/repos/{REPO}"
EXPECTED_SHA256 = os.environ.get("RELEASE_EXPECTED_SHA256", "")
EXPECTED_FINGERPRINT = os.environ.get(
    "RELEASE_EXPECTED_FINGERPRINT",
    "2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e",
)
LEGACY_APPLICATION_ID = "io.github.kelebao.colorosclockseconds"
TAG_RE = re.compile(r"^(?P<version_code>\d+)-(?P<version_name>\d+(?:\.\d+)+)$")


def fail(message):
    raise SystemExit(f"ERROR: {message}")


def find_build_tools(android_home):
    if not android_home:
        fail("ANDROID_HOME/ANDROID_SDK_ROOT is required for APK verification")
    version = os.environ.get("ANDROID_BUILD_TOOLS_VERSION") or DEFAULT_BUILD_TOOLS_VERSION
    tools = Path(android_home) / "build-tools" / version
    if not tools.is_dir():
        fail(f"Android build-tools {version} not found: {tools} (set ANDROID_BUILD_TOOLS_VERSION to override)")
    aapt = next((tools / name for name in ("aapt2", "aapt2.exe", "aapt", "aapt.exe")
                 if (tools / name).is_file()), None)
    apksigner = next((tools / name for name in ("apksigner", "apksigner.exe", "apksigner.bat")
                      if (tools / name).is_file()), None)
    if aapt is None or apksigner is None:
        fail(f"aapt/aapt2 and apksigner are required under {tools}")
    return str(aapt), str(apksigner)


def run_tool(cmd):
    argv = list(map(str, cmd))
    if argv[0].lower().endswith(".bat"):
        argv = ["cmd", "/c", *argv]
    result = subprocess.run(argv, capture_output=True, text=True)
    if result.returncode != 0:
        fail(f"command failed: {' '.join(argv)}\n{result.stdout}{result.stderr}")
    return result.stdout.strip()


def apk_identity(apk, aapt):
    if not apk.is_file():
        fail(f"APK not found: {apk}")
    if apk.stat().st_size == 0:
        fail(f"APK is empty: {apk}")
    lines = run_tool([aapt, "dump", "badging", str(apk)]).splitlines()
    values = {}
    for line in lines:
        match = re.search(r"versionCode='([^']+)'", line)
        if match:
            values["versionCode"] = match.group(1)
        match = re.search(r"versionName='([^']+)'", line)
        if match:
            values["versionName"] = match.group(1)
        match = re.search(r"package:\s+name='([^']+)'", line)
        if match:
            values["package"] = match.group(1)
    missing = {"versionCode", "versionName", "package"} - values.keys()
    if missing:
        fail(f"APK badging is missing {sorted(missing)}: {apk}")
    return values


def verify_signature(apk, apksigner):
    output = run_tool([apksigner, "verify", "--print-certs", str(apk)])
    lowered = output.lower()
    if "does not verify" in lowered or "verification failed" in lowered or "verified" not in lowered:
        fail(f"APK signature verification failed: {apk}\n{output}")
    if EXPECTED_FINGERPRINT:
        normalized = re.sub(r"[^0-9a-f]", "", lowered)
        expected = EXPECTED_FINGERPRINT.lower().replace(":", "").replace(" ", "")
        if expected not in normalized:
            fail(f"APK certificate fingerprint mismatch; expected {expected}: {apk}\n{output}")
    return output


def require_legacy_release_identity(identity, expected_vc, expected_vn):
    if identity.get("package") != LEGACY_APPLICATION_ID:
        fail(f"module repo APK must be legacy package {LEGACY_APPLICATION_ID}, got {identity.get('package')!r}")
    if identity.get("versionCode") != str(expected_vc):
        fail(f"tag versionCode {expected_vc} != APK versionCode {identity.get('versionCode')}")
    if identity.get("versionName") != expected_vn:
        fail(f"tag versionName {expected_vn} != APK versionName {identity.get('versionName')!r} (modern/debug suffixes are not allowed here)")


def verify_inputs(tag, apk, body):
    match = TAG_RE.match(tag)
    if not match:
        fail(f"tag must be <versionCode>-<versionName> with pure dotted numeric version: {tag}")
    if not body.is_file():
        fail(f"release body not found: {body}")
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    aapt, apksigner = find_build_tools(android_home)
    identity = apk_identity(apk, aapt)
    require_legacy_release_identity(identity, match.group("version_code"), match.group("version_name"))
    if EXPECTED_SHA256:
        digest = hashlib.sha256(apk.read_bytes()).hexdigest().lower()
        if digest != EXPECTED_SHA256.lower():
            fail(f"APK SHA-256 mismatch: expected {EXPECTED_SHA256}, got {digest}")
    certs = verify_signature(apk, apksigner)
    return identity, certs


def asset_name_for(version_name):
    return f"{LEGACY_APPLICATION_ID}_{version_name}.apk"


def build_payload(tag, version_name, body_text):
    return {
        "tag_name": tag,
        "name": version_name,
        "body": body_text,
        "draft": False,
        "prerelease": False,
    }


def api_request(method, url, headers, payload=None, data=None,
                content_type=None, allow_404=False):
    request_headers = dict(headers)
    body = data
    if payload is not None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        content_type = "application/json"
    if content_type:
        request_headers["Content-Type"] = content_type
    request = urllib.request.Request(url, data=body, headers=request_headers, method=method)
    try:
        with urllib.request.urlopen(request) as response:
            raw = response.read()
    except urllib.error.HTTPError as exc:
        if allow_404 and exc.code == 404:
            return None
        detail = exc.read().decode("utf-8", errors="replace")
        fail(f"GitHub API {method} {url} failed: HTTP {exc.code}\n{detail}")
    if not raw:
        return None
    if raw.lstrip()[:1] in (b"{", b"["):
        return json.loads(raw.decode("utf-8"))
    return raw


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
    version_name = identity["versionName"]
    payload = build_payload(tag, version_name, body.read_text(encoding="utf-8"))
    tag_url = f"{API}/releases/tags/{urllib.parse.quote(tag, safe='')}"

    existing = api_request("GET", tag_url, headers, allow_404=True)
    if existing is None:
        release = api_request("POST", f"{API}/releases", headers, payload=payload)
        print("RELEASE_CREATED")
    else:
        release = api_request("PATCH", f"{API}/releases/{existing['id']}", headers, payload=payload)
        print("RELEASE_PATCHED")
    if release.get("draft"):
        fail("release is still draft=true after create/patch")

    release_id = release["id"]
    asset_name = asset_name_for(version_name)
    apk_bytes = apk.read_bytes()
    local_size = len(apk_bytes)
    local_digest = "sha256:" + hashlib.sha256(apk_bytes).hexdigest()
    assets = api_request("GET", f"{API}/releases/{release_id}/assets", headers) or []
    matches = [item for item in assets if item.get("name") == asset_name]
    if matches:
        asset = matches[0]
        if asset.get("size") not in (None, local_size):
            fail(f"remote asset {asset_name} size {asset.get('size')} != local {local_size}; delete the stale asset manually before rerunning")
        remote_digest = (asset.get("digest") or "").lower()
        if not remote_digest:
            fail(f"remote asset {asset_name} has no digest; cannot prove idempotency, delete it manually before rerunning")
        if remote_digest != local_digest:
            fail(f"remote asset {asset_name} digest {remote_digest} != local {local_digest}; delete the stale asset manually before rerunning")
        print(f"ASSET_EXISTS {asset_name}")
    else:
        upload_url = release["upload_url"].split("{")[0]
        upload_url += "?name=" + urllib.parse.quote(asset_name, safe="")
        asset = api_request("POST", upload_url, headers, data=apk_bytes,
                            content_type="application/vnd.android.package-archive")
        print(f"ASSET_UPLOADED {asset.get('name')} {asset.get('size')}")
    print(f"RELEASE_ID {release_id}")
    print(f"ASSET {asset_name} {local_size}")
    print("DONE")


def main():
    parser = argparse.ArgumentParser(description="Create or idempotently update the module-repo release")
    parser.add_argument("--tag", required=True, help="versionCode-versionName, must match the legacy APK")
    parser.add_argument("--apk", required=True, type=Path, help="signed legacy release APK to upload")
    parser.add_argument("--body", required=True, type=Path, help="UTF-8 Markdown release body")
    parser.add_argument("--confirm", action="store_true", help="actually call GitHub (network)")
    parser.add_argument("--dry-run", action="store_true", help="validate inputs and stop before any network call")
    args = parser.parse_args()
    if args.confirm == args.dry_run:
        fail("pass exactly one of --confirm or --dry-run")
    identity, certs = verify_inputs(args.tag, args.apk, args.body)
    print(f"APK package={identity['package']} versionCode={identity['versionCode']} versionName={identity['versionName']}")
    print("APK signature verified")
    print(certs)
    if args.dry_run:
        print(f"DRY-RUN: no Release created; asset would be {asset_name_for(identity['versionName'])}")
        return
    publish(args.tag, args.apk, args.body, identity)


if __name__ == "__main__":
    main()
