#!/usr/bin/env bash
# ClockSeconds 状态栏图标上色回归脚本（配合 docs/防负优化-状态栏图标上色.md）
# 用法: tools/regression_tint.sh capture <output-dir>
#       tools/regression_tint.sh heartbeat
set -e
ADB="/d/Android/Sdk/platform-tools/adb.exe"
SERIAL="ab8b3a49"
MODE="$1"; OUT="$2"
hb(){ "$ADB" -s "$SERIAL" shell settings get secure coloros_clock_seconds_active; }
case "$MODE" in
  heartbeat) hb ;;
  capture)
    [ -z "$OUT" ] && { echo "need output dir"; exit 2; }
    mkdir -p "$OUT"
    "$ADB" -s "$SERIAL" shell wm size reset; sleep 1
    "$ADB" -s "$SERIAL" shell cmd statusbar expand-notifications; sleep 2
    "$ADB" -s "$SERIAL" exec-out screencap -p > "$OUT/portrait_notif.png"
    "$ADB" -s "$SERIAL" shell cmd statusbar collapse; sleep 1
    "$ADB" -s "$SERIAL" shell wm size 2772x1240; sleep 2
    "$ADB" -s "$SERIAL" shell cmd statusbar expand-notifications; sleep 2
    "$ADB" -s "$SERIAL" exec-out screencap -p > "$OUT/land_notif.png"
    "$ADB" -s "$SERIAL" shell cmd statusbar expand-settings; sleep 2
    "$ADB" -s "$SERIAL" exec-out screencap -p > "$OUT/land_qs.png"
    "$ADB" -s "$SERIAL" shell cmd statusbar collapse
    "$ADB" -s "$SERIAL" shell wm size reset
    echo "captured to $OUT"; echo "heartbeat: $(hb)" ;;
  *) echo "usage: $0 capture <dir> | heartbeat"; exit 2 ;;
esac