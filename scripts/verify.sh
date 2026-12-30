#!/usr/bin/env bash
# Runs inside the CI emulator: installs the APK, taps through the calculator with real
# touch events, and compares every result hash against the exact digits.
set -x
mkdir -p screens
if python3 scripts/drive.py; then
  echo "VERIFY OK"
else
  echo "VERIFY FAILED"
  echo "---- Hasba log ----"
  adb logcat -d -s Hasba:I | tail -60
  echo "---- crashes ----"
  adb logcat -d | grep -A 20 "FATAL EXCEPTION" | head -60
  exit 1
fi
