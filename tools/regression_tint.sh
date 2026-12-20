#!/usr/bin/env bash
# ClockSeconds 状态栏图标上色回归脚本（配合 docs/specs/防负优化-状态栏图标上色.md）。
#
# 用途：读取设备心跳，或在竖屏/横屏通知栏与快捷设置里抓图，供人工比对。
# 所需环境：PATH 中的 adb；若未给出 -s/ADB_SERIAL，必须有且只有一个已连接设备。
#
# 用法:
#   tools/regression_tint.sh heartbeat [-s SERIAL]
#   tools/regression_tint.sh capture <output-dir> [-s SERIAL]
#   ADB=/path/to/adb tools/regression_tint.sh heartbeat -s SERIAL
set -euo pipefail

ADB="${ADB:-adb}"
ADB_SERIAL="${ADB_SERIAL:-}"
MODE="${1:-}"
OUT="${2:-}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    -s|--serial) ADB_SERIAL="${2:-}"; shift 2 ;;
    *) shift ;;
  esac
done

if ! command -v "$ADB" >/dev/null 2>&1; then
  echo "ERROR: adb not found: $ADB" >&2
  exit 2
fi

if [[ -z "$ADB_SERIAL" ]]; then
  COUNT="$("$ADB" devices | awk 'NR>1 && $2=="device" {n++} END {print n+0}')"
  if [[ "$COUNT" != "1" ]]; then
    echo "ERROR: connect exactly one device or pass -s SERIAL / ADB_SERIAL" >&2
    exit 2
  fi
  ADB_SERIAL="$("$ADB" devices | awk 'NR>1 && $2=="device" {print $1; exit}')"
fi

adb_cmd() { "$ADB" -s "$ADB_SERIAL" "$@"; }
hb() { adb_cmd shell settings get secure coloros_clock_seconds_active; }

case "$MODE" in
  heartbeat) hb ;;
  capture)
    if [[ -z "$OUT" ]]; then echo "need output dir" >&2; exit 2; fi
    mkdir -p "$OUT"
    adb_cmd shell wm size reset; sleep 1
    adb_cmd shell cmd statusbar expand-notifications; sleep 2
    adb_cmd exec-out screencap -p > "$OUT/portrait_notif.png"
    adb_cmd shell cmd statusbar collapse; sleep 1
    adb_cmd shell wm size 2772x1240; sleep 2
    adb_cmd shell cmd statusbar expand-notifications; sleep 2
    adb_cmd exec-out screencap -p > "$OUT/land_notif.png"
    adb_cmd shell cmd statusbar expand-settings; sleep 2
    adb_cmd exec-out screencap -p > "$OUT/land_qs.png"
    adb_cmd shell cmd statusbar collapse
    adb_cmd shell wm size reset
    echo "captured to $OUT"; echo "heartbeat: $(hb)" ;;
  *) echo "usage: $0 capture <dir> | heartbeat [-s SERIAL]" >&2; exit 2 ;;
esac
