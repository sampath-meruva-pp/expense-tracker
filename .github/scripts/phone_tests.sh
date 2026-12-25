#!/usr/bin/env bash
HERE=$(dirname "$0")
inbox() { sleep 8; echo "=== $1"; adb shell content query --uri content://sms/inbox --projection address:body; }
adb shell dumpsys telephony.registry | grep -m2 -oE "mVoiceRegState=[^,]*"; adb shell getprop gsm.sim.state
adb emu sms send 5551234 plain control; inbox "plain send"
P=$(python3 $HERE/sms_pdu.py HDFCBK "variant one"); echo "$P"
adb emu sms pdu $P; inbox "pdu as is"
P=$(python3 $HERE/sms_pdu.py HDFCBK "variant two"); adb emu sms pdu 07911326040000F0${P:2}; inbox "pdu with smsc"
P=$(python3 $HERE/sms_pdu.py HDFCBK "variant three" | tr a-f A-F); adb emu sms pdu 07911326040000F0${P:2}; inbox "upper with smsc"
adb emu sms send HDFCBK variant four; inbox "named sender via send"
echo "=== radio"; adb logcat -d -b radio | grep -iE "sms|CMT" | tail -60 | cut -c1-250
exit 1
