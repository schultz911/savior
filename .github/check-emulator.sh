#!/usr/bin/env bash
# Disposable test device only. Do not dismiss system errors to force a pass.
set -euo pipefail
previous=""
for attempt in {1..45}; do
  if [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == "1" ]]; then
    focus=$(adb shell dumpsys window | awk '/mCurrentFocus=/ {if (!seen++) print}')
    case "$focus" in
      *"Not Responding"*|*"isn't responding"*|*"Application Error"*) break ;;
      *"mCurrentFocus=Window{"*)
        if [[ "$focus" == "$previous" && "$focus" != *com.android.systemui* ]]; then
          echo "Emulator ready. $focus"
          exit 0
        fi ;;
    esac
    previous="$focus"
  fi
  sleep 2
done
echo "Emulator did not reach a usable foreground window. ${focus:-No focus reported}" >&2
exit 1
