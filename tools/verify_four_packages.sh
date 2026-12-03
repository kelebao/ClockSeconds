#!/usr/bin/env bash
# Single four-package gate for ClockSeconds.
#
# Usage:
#   ANDROID_HOME=/path/to/android-sdk \
#   RELEASE_KEYSTORE_FILE=/path/to/release.jks \
#   RELEASE_STORE_PASSWORD=... RELEASE_KEY_ALIAS=... RELEASE_KEY_PASSWORD=... \
#   tools/verify_four_packages.sh [expected_version_code] [expected_version_name]
#
# Builds all modern/legacy debug/release variants and their unit tests, checks
# i18n, then verifies every APK versionCode/versionName and production signature.
# No device installation is performed. Paths use the repo root and ANDROID_HOME/PATH.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

EXPECTED_VC="${1:-}"
EXPECTED_VN="${2:-}"

PYTHON_BIN="$(command -v python3 || command -v python)"
if [[ -z "$PYTHON_BIN" ]]; then
  echo "ERROR: python/python3 not found on PATH" >&2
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

BUILD_TOOLS_DIR="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -1 || true)"
if [[ -z "$BUILD_TOOLS_DIR" ]]; then
  echo "ERROR: no Android build-tools found under $ANDROID_HOME/build-tools" >&2
  exit 2
fi

AAPT="$BUILD_TOOLS_DIR/aapt2"
[[ -x "$AAPT" ]] || AAPT="$BUILD_TOOLS_DIR/aapt"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"
if [[ ! -x "$APKSIGNER" ]]; then
  # Windows SDK 只带 apksigner.bat；Git Bash 的 -x 不会自动补 .bat，回退一次。
  if [[ -f "$BUILD_TOOLS_DIR/apksigner.bat" ]]; then
    APKSIGNER="$BUILD_TOOLS_DIR/apksigner.bat"
  else
    echo "ERROR: apksigner not found in $BUILD_TOOLS_DIR" >&2
    exit 2
  fi
fi

EXPECTED_FINGERPRINT="${RELEASE_EXPECTED_FINGERPRINT:-2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e}"
EXPECTED_FINGERPRINT_COMPACT="$(printf '%s' "$EXPECTED_FINGERPRINT" | tr -d '[:space:]:' | tr 'A-Z' 'a-z')"

echo "[gate] expected versionCode=$EXPECTED_VC versionName=$EXPECTED_VN"
echo "[gate] build tools: $BUILD_TOOLS_DIR"
echo "[gate] building four variants with production signing"
./gradlew --no-daemon \
  assembleModernDebug assembleModernRelease \
  assembleLegacyDebug assembleLegacyRelease \
  testModernDebugUnitTest testModernReleaseUnitTest \
  testLegacyDebugUnitTest testLegacyReleaseUnitTest

echo "[gate] i18n consistency"
PYTHON_BIN="$(command -v python3 || command -v python)"
if [[ -z "$PYTHON_BIN" ]]; then
  echo "ERROR: python/python3 not found on PATH" >&2
  exit 2
fi
"$PYTHON_BIN" tools/check_i18n.py

verify_apk() {
  local apk="$1"
  if [[ ! -f "$apk" ]]; then
    echo "ERROR: APK not found: $apk" >&2
    return 1
  fi
  local badging
  badging="$("$AAPT" dump badging "$apk")"
  local vc vn
  vc="$(printf '%s\n' "$badging" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" | head -1)"
  vn="$(printf '%s\n' "$badging" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)"
  # flavor 后缀规则：legacy 无后缀；modern 加 -api102；debug 加 -test.clockprobe（两者可叠加）。
  local vn_ok=false
  local suffix
  for suffix in "" "-api102" "-test.clockprobe" "-api102-test.clockprobe"; do
    if [[ "$vn" == "$EXPECTED_VN$suffix" ]]; then
      vn_ok=true
      break
    fi
  done
  if [[ "$vc" != "$EXPECTED_VC" || "$vn_ok" != true ]]; then
    echo "ERROR: $apk version mismatch: got $vc/$vn, expected $EXPECTED_VC/$EXPECTED_VN(+-api102/-test.clockprobe)" >&2
    return 1
  fi
  local certs
  # apksigner 成功时输出 "Verifed"（官方拼写），失败时输出 "DOES NOT VERIFY"；
  # 用反例判定，避免依赖易错的拼写匹配。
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
  if [[ "$compact" != *"$EXPECTED_FINGERPRINT_COMPACT"* ]]; then
    echo "ERROR: certificate fingerprint mismatch in $apk; expected $EXPECTED_FINGERPRINT" >&2
    printf '%s\n' "$certs" >&2
    return 1
  fi
  echo "[gate] OK $apk versionCode=$vc versionName=$vn signature=$EXPECTED_FINGERPRINT"
}

verify_apk app/build/outputs/apk/modern/debug/app-modern-debug.apk
verify_apk app/build/outputs/apk/modern/release/app-modern-release.apk
verify_apk app/build/outputs/apk/legacy/debug/app-legacy-debug.apk
verify_apk app/build/outputs/apk/legacy/release/app-legacy-release.apk

echo "FOUR-PACKAGE GATE PASSED (no installation performed)"
