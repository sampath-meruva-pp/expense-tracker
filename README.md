# Expense Tracker

A private, offline expense tracker for Android 9 and above.

## Privacy

- The app has no internet permission. Every build fails if one appears.
- Expenses are stored in an AES-256 encrypted database (SQLCipher). The key is made on the
  phone and protected by Android Keystore.
- The app opens with the phone's fingerprint, face or PIN.
- Google backup and phone-to-phone transfer carry one file only: the total per category for each
  finished month. Never expenses, merchants, banks or SMS. Android skips the cloud backup unless
  it can be encrypted, and it can be switched off in Settings.
- Exported totals are locked with your password (PBKDF2, AES-256-GCM).
- **Never commit real SMS messages, statements or exported data. This repo is public.**

- From a bank SMS the app keeps the amount, merchant, date, bank and last 4 digits, plus a
  one-way fingerprint so no message is counted twice. The message text is never stored.
- Only SMS from 1 November 2026 onwards are read.

The quick-add box and the category prompt open without the app lock so that adding stays fast.
They never show saved expenses.

## Status

- [x] Phase 1: encrypted database, app lock, categories, manual add, home screen icon
- [x] Phase 2: bank SMS detection from 1 November 2026, category prompt
- [x] Phase 3: charts, search, backup of monthly category totals only

## Getting the APK

Open the latest run under **Actions > Android build**, download `expense-tracker-apk` and
unzip it. Google Play Protect in India can block apps that read SMS when they are installed
from a browser or file manager. Installing from a computer is the developer route:

1. On the phone, turn on Developer options and USB debugging, then connect the cable.
2. On the computer, with [platform-tools](https://developer.android.com/tools/releases/platform-tools)
   installed, run `adb install app-release.apk`.
3. Turn USB debugging off again.

If Android refuses SMS access, open the app's App info page, tap the three dots, choose
**Allow restricted settings**, then allow SMS under Permissions.

Read [docs/SIGNING.md](docs/SIGNING.md) before
saving expenses you want to keep.

## Building

```
./gradlew testDebugUnitTest assembleRelease
./gradlew connectedDebugAndroidTest   # needs a phone or emulator
```
