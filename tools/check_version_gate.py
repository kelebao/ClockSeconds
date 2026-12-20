#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Validate version monotonicity from an independent source (release tags).

The current version comes from the build input; the baseline comes from git tags
(or explicit baseline arguments). Reading both from app/build.gradle.kts would be
self-confirming and is deliberately avoided here.
"""
import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from release_gate_common import compare_versions  # noqa: E402

TAG_VERSION_RE = re.compile(r"^v(\d+(?:\.\d+)+)$")
VC_RE = re.compile(r"\bversionCode\s*=\s*(\d+)")
VN_RE = re.compile(r"\bversionName\s*=\s*\"([^\"]+)\"")


def fail(message):
    raise SystemExit("ERROR: " + message)


def read_gradle_version(text):
    vc = VC_RE.search(text or "")
    vn = VN_RE.search(text or "")
    if not vc or not vn:
        return None
    return vc.group(1), vn.group(1)


def git(args, cwd):
    result = subprocess.run(["git", *args], cwd=str(cwd), capture_output=True, text=True,
                            encoding="utf-8", errors="replace")
    if result.returncode != 0 or result.stdout is None:
        return None
    return result.stdout.strip()


def tag_version(tag):
    match = TAG_VERSION_RE.match(tag or "")
    return match.group(1) if match else None


def tagged_gradle_version(tag, root):
    text = git(["show", "%s:app/build.gradle.kts" % tag], root)
    return read_gradle_version(text)


def _validate_pair(vc, vn):
    if not re.fullmatch(r"\d+", vc or ""):
        fail("versionCode must be digits: %r" % (vc,))
    if not re.fullmatch(r"\d+(?:\.\d+)+", vn or ""):
        fail("versionName must be pure dotted numeric: %r" % (vn,))


def _check_current_tag(current_tag, expected_vc, expected_vn, root):
    tag_vn = tag_version(current_tag)
    if tag_vn is None:
        fail("current tag must be v<versionName>: %s" % current_tag)
    if tag_vn != expected_vn:
        fail("current tag %s expects versionName %s, got %s" % (current_tag, tag_vn, expected_vn))
    tag_vc_vn = tagged_gradle_version(current_tag, root)
    if tag_vc_vn is None:
        fail("cannot read versionCode/versionName from %s:app/build.gradle.kts" % current_tag)
    if tag_vc_vn != (expected_vc, expected_vn):
        fail("%s points to version %s/%s, expected %s/%s" % (
            current_tag, tag_vc_vn[0], tag_vc_vn[1], expected_vc, expected_vn))
    head = git(["rev-parse", "HEAD"], root)
    commit = git(["rev-list", "-n", "1", current_tag], root)
    if head and commit and head != commit:
        fail("%s does not point to HEAD (%s != %s)" % (current_tag, commit, head))


def _scan_tags(expected_vc, expected_vn, root, ignore_tag=None):
    """Return the best previous release tag, failing on duplicate/regressed versions."""
    raw = git(["tag", "--list"], root)
    tags = raw.splitlines() if raw else []
    candidates = []
    for tag in tags:
        if tag == ignore_tag:
            # A release build checks out the current tag itself; it is not a baseline.
            continue
        vn = tag_version(tag)
        if vn is None:
            continue
        cmp = compare_versions(vn, expected_vn)
        if cmp == 0:
            fail("version %s is already tagged by %s; bump versionCode/versionName" % (expected_vn, tag))
        if cmp > 0:
            fail("version regression: %s is newer than current %s" % (tag, expected_vn))
        tagged = tagged_gradle_version(tag, root)
        if tagged is None or tagged[1] != vn:
            # Historical tags may predate the current Gradle layout; they cannot
            # serve as a trustworthy versionCode baseline, so skip them.
            continue
        candidates.append((vn, int(tagged[0]), tag))
    if not candidates:
        return None
    candidates.sort(key=lambda item: (version_key(item[0]), item[1]))
    return candidates[-1]


def version_key(version_name):
    parts = tuple(int(part) for part in version_name.split("."))
    return parts + (0,) * (8 - min(len(parts), 8))


def select_baseline(expected_vc, expected_vn, root=".", baseline_vc=None, baseline_vn=None, current_tag=None):
    """Return a dict describing the trusted baseline used for the increment check."""
    expected_vc = str(expected_vc)
    expected_vn = str(expected_vn)
    _validate_pair(expected_vc, expected_vn)
    root = Path(root)
    if current_tag:
        _check_current_tag(current_tag, expected_vc, expected_vn, root)

    if bool(baseline_vc) != bool(baseline_vn):
        fail("baseline-version-code and baseline-version-name must be supplied together")
    if baseline_vc or baseline_vn:
        # Explicit baselines are used for isolated tests and CI environments without tags.
        # Do not scan repository tags in this mode: unrelated historical release tags must not
        # invalidate a deliberately supplied baseline.
        baseline_vc, baseline_vn = str(baseline_vc), str(baseline_vn)
        _validate_pair(baseline_vc, baseline_vn)
        baseline = {"source": "explicit", "tag": "", "version_code": baseline_vc,
                    "version_name": baseline_vn}
    else:
        previous = _scan_tags(expected_vc, expected_vn, root, current_tag)
        if previous:
            baseline = {"source": "git-tag", "tag": previous[2], "version_code": str(previous[1]),
                        "version_name": previous[0]}
        else:
            fail("no trustworthy previous release tag found; pass --baseline-version-code/--baseline-version-name")

    if int(expected_vc) <= int(baseline["version_code"]):
        fail("versionCode must increase: current %s <= baseline %s (%s)" % (
            expected_vc, baseline["version_code"], baseline["source"]))
    if compare_versions(expected_vn, baseline["version_name"]) <= 0:
        fail("versionName must increase: current %s <= baseline %s (%s)" % (
            expected_vn, baseline["version_name"], baseline["source"]))
    return baseline


def main():
    parser = argparse.ArgumentParser(description="Gate current version against an independent baseline")
    parser.add_argument("--version-code", required=True)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--repo-root", default=".")
    parser.add_argument("--baseline-version-code")
    parser.add_argument("--baseline-version-name")
    parser.add_argument("--current-tag")
    args = parser.parse_args()
    baseline = select_baseline(
        args.version_code,
        args.version_name,
        args.repo_root,
        args.baseline_version_code,
        args.baseline_version_name,
        args.current_tag,
    )
    print("[version-gate] baseline source=%s tag=%s versionCode=%s versionName=%s" % (
        baseline["source"], baseline["tag"] or "-", baseline["version_code"], baseline["version_name"]))
    print("[version-gate] current versionCode=%s versionName=%s is strictly greater" % (
        args.version_code, args.version_name))


if __name__ == "__main__":
    main()
