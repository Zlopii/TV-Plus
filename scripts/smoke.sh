#!/bin/bash
# TV-Plus · Built by Zlopii
# Installs the phone and the TV app on the running emulator and lets each start; any crash fails the build.
set -e
for k in phone tv; do
  adb install -r build/TV-Plus-$k.apk; adb logcat -c
  adb shell am start -W -n app.tvplus.$k/com.tvplus.ui.Open; sleep 45
  adb logcat -d > build/smoke-$k.log
  if grep -E "FATAL EXCEPTION|VerifyError|ANR in app.tvplus" build/smoke-$k.log; then exit 1; fi
  adb shell pidof app.tvplus.$k; adb shell am force-stop app.tvplus.$k
done
