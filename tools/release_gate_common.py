#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Pure helpers shared by the four-package gate and its self-tests.

All values here are release-policy constants; no Android SDK or network is used.
"""
import argparse
import re

BASE_APPLICATION_ID = "io.github.kelebao.colorosclockseconds"
MODERN_APPLICATION_ID = BASE_APPLICATION_ID + ".modern"
DEFAULT_BUILD_TOOLS_VERSION = "35.0.0"
VERSION_NAME_RE = re.compile(r"^\d+(?:\.\d+)+$")

# APK manifest versionName = base versionName from app/build.gradle.kts plus
# flavor/buildType suffixes. The base version remains pure dotted numeric.
_SUFFIXES = {
    ("legacy", "release"): "",
    ("legacy", "debug"): "-test.clockprobe",
    ("modern", "release"): "-api102",
    ("modern", "debug"): "-api102-test.clockprobe",
}


def validate_base_version(version_name):
    if not isinstance(version_name, str) or not VERSION_NAME_RE.match(version_name):
        raise ValueError("base versionName must be pure dotted numeric: %r" % (version_name,))
    return version_name


def version_tuple(version_name):
    validate_base_version(version_name)
    return tuple(int(part) for part in version_name.split("."))


def compare_versions(left, right):
    """Return -1/0/1 comparing dotted numeric versions with zero padding."""
    a, b = version_tuple(left), version_tuple(right)
    width = max(len(a), len(b))
    a += (0,) * (width - len(a))
    b += (0,) * (width - len(b))
    return (a > b) - (a < b)


def expected_application_id(flavor):
    if flavor == "legacy":
        return BASE_APPLICATION_ID
    if flavor == "modern":
        return MODERN_APPLICATION_ID
    raise ValueError("unknown flavor: %r" % (flavor,))


def expected_apk_version_name(base_version_name, flavor, build_type):
    validate_base_version(base_version_name)
    try:
        suffix = _SUFFIXES[(flavor, build_type)]
    except KeyError:
        raise ValueError("unknown flavor/buildType pair: %s/%s" % (flavor, build_type))
    return base_version_name + suffix


def cli(argv=None):
    parser = argparse.ArgumentParser(description="Print expected APK identity for one variant")
    parser.add_argument("--flavor", choices=("legacy", "modern"), required=True)
    parser.add_argument("--build-type", choices=("debug", "release"), required=True)
    parser.add_argument("--base-version", required=True)
    args = parser.parse_args(argv)
    print(expected_application_id(args.flavor))
    print(expected_apk_version_name(args.base_version, args.flavor, args.build_type))


if __name__ == "__main__":
    cli()
