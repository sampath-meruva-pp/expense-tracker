"""Prints an SMS-DELIVER PDU for the emulator, so a test can use a bank-style sender name.

Usage: sms_pdu.py SENDER TEXT   (plain ASCII, up to 160 characters)
"""
import sys
from datetime import datetime, timezone


def pack7(text):
    bits = 0
    for i, char in enumerate(text):
        bits |= ord(char) << (7 * i)
    return bits.to_bytes((len(text) * 7 + 7) // 8, "little")


def deliver(sender, text):
    assert len(text) <= 160 and text.isascii() and not set(text) & set("@$_[]{}\\^~|`")
    name = pack7(sender)
    stamp = datetime.now(timezone.utc).strftime("%y%m%d%H%M%S") + "00"
    swapped = bytes.fromhex("".join(stamp[i + 1] + stamp[i] for i in range(0, 14, 2)))
    head = bytes([0x00, 0x04, len(name) * 2, 0xD0]) + name + bytes([0x00, 0x00])
    return (head + swapped + bytes([len(text)]) + pack7(text)).hex()


print(deliver(sys.argv[1], sys.argv[2]))
