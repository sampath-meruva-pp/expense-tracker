#!/usr/bin/env bash
# Sends a made-up bank SMS to the emulator and follows it through to a saved category,
# then runs the instrumented tests.
set -euo pipefail
PKG=com.sampathmeruva.expensetracker
HERE=$(dirname "$0")

wait_for_notification() {
  for _ in $(seq 1 30); do
    if adb shell dumpsys notification --noredact | grep -F "$1" >/dev/null; then echo "OK: $1"; return 0; fi
    sleep 1
  done
  echo "::error::No notification with: $1"
  echo "--- inbox (made-up messages only)"
  adb shell content query --uri content://sms/inbox --projection address:date:body || true
  echo "--- notifications from the app"
  adb shell dumpsys notification --noredact | grep -A25 "pkg=$PKG" | grep -E "pkg=|title|text|importance" | head || true
  echo "--- log"
  adb logcat -d | grep -E "InboundSms|GsmInbound|SmsReceiver|ExpenseTracker|AndroidRuntime|BroadcastQueue.*$PKG|SMS_RECEIVED" | tail -30 || true
  return 1
}

./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
for p in READ_SMS RECEIVE_SMS POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p; done
# Android holds back broadcasts until an app has been opened once.
adb shell am start -W -n $PKG/.ui.MainActivity
adb shell input keyevent KEYCODE_HOME

# The emulated modem can still be registering just after boot.
for _ in $(seq 1 60); do
  if adb shell dumpsys telephony.registry | grep -q "mServiceState={mVoiceRegState=0"; then break; fi
  sleep 1
done

send() { adb emu sms pdu "$(python3 "$HERE/sms_pdu.py" "$1" "$2")"; }
send "HDFCBK" "123456 is the OTP for txn of Rs.999.00 at SWIGGY on card ending 1234."
send "HDFCBK" "Rs.250.00 debited from A/c XX1234 on 25-12-26 to SWIGGY (UPI Ref No 600000000001). Not you? Call 1800"
wait_for_notification "₹250 spent at Swiggy"
if adb shell dumpsys notification --noredact | grep -F "₹999" >/dev/null; then
  echo "::error::The OTP message was treated as an expense"; exit 1
fi

adb shell cmd statusbar expand-notifications
sleep 3
adb shell uiautomator dump /sdcard/ui.xml >/dev/null
adb pull /sdcard/ui.xml ui.xml >/dev/null
TAP=$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
for node in ET.parse("ui.xml").iter("node"):
    if node.get("text", "").endswith("Food"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
if [ -z "$TAP" ]; then echo "::error::No Food button on the notification"; grep -o 'text="[^"]*"' ui.xml | sort -u; exit 1; fi
adb shell input tap $TAP
wait_for_notification "Saved in Food"
adb shell cmd statusbar collapse

# The bank SMS stays in the emulator's inbox for the inbox scan test.
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.fakeSms=true --stacktrace
