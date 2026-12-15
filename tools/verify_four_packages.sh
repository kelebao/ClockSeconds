#!/usr/bin/env bash
# Single four-package gate for ClockSeconds.
#
# Usage:
#   PYTHON_BIN=/path/to/python3 \
#   ANDROID_HOME=/path/to/android-sdk \
#   RELEASE_KEYSTORE_FILE=/path/to/release.jks \
#   RELEASE_STORE_PASSWORD=... RELEASE_KEY_ALIAS=... RELEASE_KEY_PASSWORD=... \
#   tools/verify_four_packages.sh [expected_version_code] [expected_version_name]
#
# Reproducibility:
#   PYTHON_BIN must be explicit. Build-tools is fixed to 35.0.0 by default;
#   override with ANDROID_BUILD_TOOLS_VERSION only for a documented reason.
#   Version monotonicity is checked against release tags (CI fetches tags), not
#   only against app/build.gradle.kts. Optional explicit baseline:
#   CLOCKSECONDS_BASELINE_VERSION_CODE=... CLOCKSECONDS_BASELINE_VERSION_NAME=...
#   GATE_CURRENT_TAG=v<versionName> enables the release-tag identity check.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

EXPECTED_VC="${1:-}"
EXPECTED_VN="${2:-}"

if [[ -z "${PYTHON_BIN:-}" ]]; then
  echo "ERROR: PYTHON_BIN must be set explicitly (python3 or a pinned interpreter)" >&2
  exit 2
fi
if [[ ! -x "$PYTHON_BIN" ]] && ! command -v "$PYTHON_BIN" >/dev/null 2>&1; then
  echo "ERROR: PYTHON_BIN is not executable: $PYTHON_BIN" >&2
  exit 2
fi

if [[ -z "$EXPECTED_VC" || -z "$EXPECTED_VN" ]]; then
  eval "$("$PYTHON_BIN" - <<'PY'
import re
from pathlib import Path
src = Path('app/build.gradle.kts').read_text(encoding='utf-8')
vc = re.search(r'versionCode\s*=\s*(\d+)', src)
vn = re.search(r'versionName\s*=\s*"([^"]+)"', src)
if not vc or not vn:
    raise SystemExit('ERROR: cannot read versionCode/versionName from app/build.gradle.kts')
print(f'EXPECTED_VC={vc.group(1)}')
print(f'EXPECTED_VN={vn.group(1)}')
PY
)"
fi

: "${ANDROID_HOME:=}"
: "${ANDROID_SDK_ROOT:=$ANDROID_HOME}"
if [[ -z "$ANDROID_HOME" ]]; then
  echo "ERROR: ANDROID_HOME is required" >&2
  exit 2
fi
export ANDROID_HOME ANDROID_SDK_ROOT

for env_name in RELEASE_KEYSTORE_FILE RELEASE_STORE_PASSWORD RELEASE_KEY_ALIAS RELEASE_KEY_PASSWORD; do
  if [[ -z "${!env_name:-}" ]]; then
    echo "ERROR: $env_name is required for signed four-package verification" >&2
    exit 2
  fi
done
if [[ ! -f "$RELEASE_KEYSTORE_FILE" ]]; then
  echo "ERROR: RELEASE_KEYSTORE_FILE does not exist: $RELEASE_KEYSTORE_FILE" >&2
  exit 2
fi

BUILD_TOOLS_VERSION="${ANDROID_BUILD_TOOLS_VERSION:-35.0.0}"
BUILD_TOOLS_DIR="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION"
if [[ ! -d "$BUILD_TOOLS_DIR" ]]; then
  echo "ERROR: build-tools $BUILD_TOOLS_VERSION not found: $BUILD_TOOLS_DIR" >&2
  echo "       install it or set ANDROID_BUILD_TOOLS_VERSION explicitly" >&2
  exit 2
fi
AAPT=""
for candidate in aapt2 aapt2.exe aapt aapt.exe; do
  if [[ -x "$BUILD_TOOLS_DIR/$candidate" ]]; then
    AAPT="$BUILD_TOOLS_DIR/$candidate"
    break
  fi
done
APKSIGNER=""
for candidate in apksigner apksigner.exe apksigner.bat; do
  if [[ -f "$BUILD_TOOLS_DIR/$candidate" ]]; then
    APKSIGNER="$BUILD_TOOLS_DIR/$candidate"
    break
  fi
done
if [[ -z "$AAPT" ]]; then
  echo "ERROR: aapt/aapt2 not found in $BUILD_TOOLS_DIR" >&2
  exit 2
fi
if [[ -z "$APKSIGNER" ]]; then
  echo "ERROR: apksigner not found in $BUILD_TOOLS_DIR" >&2
  exit 2
fi

EXPECTED_FINGERPRINT="${RELEASE_EXPECTED_FINGERPRINT:-2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e}"
EXPECTED_FINGERPRINT_COMPACT="$(printf '%s' "$EXPECTED_FINGERPRINT" | tr -d '[:space:]:' | tr 'A-Z' 'a-z')"

if [[ ! "$EXPECTED_VC" =~ ^[0-9]+$ ]]; then
  echo "ERROR: expected versionCode must be digits: $EXPECTED_VC" >&2
  exit 2
fi
if [[ ! "$EXPECTED_VN" =~ ^[0-9]+(\.[0-9]+)+$ ]]; then
  echo "ERROR: versionName must be pure dotted numeric (example 1.7.96): $EXPECTED_VN" >&2
  exit 2
fi

VERSION_GATE_ARGS=(--version-code "$EXPECTED_VC" --version-name "$EXPECTED_VN" --repo-root "$REPO_ROOT")
if [[ -n "${CLOCKSECONDS_BASELINE_VERSION_CODE:-}" || -n "${CLOCKSECONDS_BASELINE_VERSION_NAME:-}" ]]; then
  if [[ -z "${CLOCKSECONDS_BASELINE_VERSION_CODE:-}" || -z "${CLOCKSECONDS_BASELINE_VERSION_NAME:-}" ]]; then
    echo "ERROR: CLOCKSECONDS_BASELINE_VERSION_CODE and _NAME must be supplied together" >&2
    exit 2
  fi
  VERSION_GATE_ARGS+=(--baseline-version-code "$CLOCKSECONDS_BASELINE_VERSION_CODE"
                      --baseline-version-name "$CLOCKSECONDS_BASELINE_VERSION_NAME")
fi
if [[ -n "${GATE_CURRENT_TAG:-}" ]]; then
  VERSION_GATE_ARGS+=(--current-tag "$GATE_CURRENT_TAG")
fi

echo "[gate] expected versionCode=$EXPECTED_VC versionName=$EXPECTED_VN"
echo "[gate] build tools $BUILD_TOOLS_VERSION: $BUILD_TOOLS_DIR"
echo "[gate] independent version monotonicity gate"
"$PYTHON_BIN" tools/check_version_gate.py "${VERSION_GATE_ARGS[@]}"

echo "[gate] building four variants with production signing"
GRADLE_TASKS=(assembleModernDebug assembleModernRelease assembleLegacyDebug assembleLegacyRelease testModernDebugUnitTest testModernReleaseUnitTest testLegacyDebugUnitTest testLegacyReleaseUnitTest)
./gradlew --no-daemon "${GRADLE_TASKS[@]}"

echo "[gate] release policy and diagnostics isolation"
"$PYTHON_BIN" tools/check_release_isolation.py

echo "[gate] self-contained release tool tests"
"$PYTHON_BIN" tools/tests/test_create_release.py
"$PYTHON_BIN" tools/tests/test_release_gate_common.py
"$PYTHON_BIN" tools/tests/test_check_i18n.py

echo "[gate] i18n consistency"
"$PYTHON_BIN" tools/check_i18n.py

verify_apk() {
  local apk="$1"
  local flavor="$2"
  local build_type="$3"
  if [[ ! -f "$apk" ]]; then
    echo "ERROR: APK not found: $apk" >&2
    return 1
  fi
  local identity
  mapfile -t identity < <("$PYTHON_BIN" tools/release_gate_common.py \
    --flavor "$flavor" --build-type "$build_type" --base-version "$EXPECTED_VN" | tr -d '\r')
  local expected_pkg="${identity[0]}"
  local expected_vn="${identity[1]}"
  local badging
  badging="$("$AAPT" dump badging "$apk")"
  local vc vn pkg
  vc="$(printf '%s\n' "$badging" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" | head -1)"
  vn="$(printf '%s\n' "$badging" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)"
  pkg="$(printf '%s\n' "$badging" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -1)"
  if [[ "$vc" != "$EXPECTED_VC" ]]; then
    echo "ERROR: $apk versionCode mismatch: got $vc, expected $EXPECTED_VC" >&2
    return 1
  fi
  if [[ "$vn" != "$expected_vn" ]]; then
    echo "ERROR: $apk versionName mismatch: got $vn, expected $expected_vn" >&2
    return 1
  fi
  if [[ "$pkg" != "$expected_pkg" ]]; then
    echo "ERROR: $apk applicationId mismatch: got $pkg, expected $expected_pkg" >&2
    return 1
  fi
  local certs
  certs="$("$APKSIGNER" verify --print-certs "$apk" 2>&1)"
  if printf '%s\n' "$certs" | grep -qi 'DOES NOT VERIFY'; then
    echo "ERROR: signature verification failed: $apk" >&2
    printf '%s\n' "$certs" >&2
    return 1
  fi
  if ! printf '%s\n' "$certs" | grep -qi 'SHA-256 digest'; then
    echo "ERROR: no certificate digest found: $apk" >&2
    printf '%s\n' "$certs" >&2
    return 1
  fi
  local compact
  compact="$(printf '%s\n' "$certs" | tr -d '[:space:]:' | tr 'A-Z' 'a-z')"
  if ! printf '%s' "$compact" | grep -q "$EXPECTED_FINGERPRINT_COMPACT"; then
    echo "ERROR: certificate fingerprint mismatch in $apk; expected $EXPECTED_FINGERPRINT" >&2
    printf '%s\n' "$certs" >&2
    return 1
  fi
  echo "[gate] OK $apk package=$pkg versionCode=$vc versionName=$vn signature=$EXPECTED_FINGERPRINT"
}

verify_apk app/build/outputs/apk/modern/debug/app-modern-debug.apk modern debug
verify_apk app/build/outputs/apk/modern/release/app-modern-release.apk modern release
verify_apk app/build/outputs/apk/legacy/debug/app-legacy-debug.apk legacy debug
verify_apk app/build/outputs/apk/legacy/release/app-legacy-release.apk legacy release

if [[ -d "dist/vc${EXPECTED_VC}" || "${VERIFY_DIST_REQUIRED:-0}" == "1" ]]; then
  echo "[gate] dist artifact verification"
  "$PYTHON_BIN" tools/verify_dist.py "$EXPECTED_VC" "$EXPECTED_VN"
fi

echo "FOUR-PACKAGE GATE PASSED"
