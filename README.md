# Expense Tracker

A private, offline expense tracker for Android 9 and above.

## Privacy

- The app has no internet permission. Every build fails if one appears.
- Expenses are stored in an AES-256 encrypted database (SQLCipher). The key is made on the
  phone and protected by Android Keystore.
- The app opens with the phone's fingerprint, face or PIN.
- Google backup and phone-to-phone transfer are off for all app data.
- **Never commit real SMS messages, statements or exported data. This repo is public.**

The quick-add box opens without the app lock so that adding stays fast. It never shows
saved expenses.

## Status

- [x] Phase 1: encrypted database, app lock, categories, manual add, home screen icon
- [ ] Phase 2: bank SMS detection from 1 November 2026, category prompt
- [ ] Phase 3: dashboard, charts, backup of monthly category totals only

## Getting the APK

Open the latest run under **Actions > Android build**, download `expense-tracker-apk`,
unzip it and install `app-release.apk`. Read [docs/SIGNING.md](docs/SIGNING.md) before
saving expenses you want to keep.

## Building

```
./gradlew testDebugUnitTest assembleRelease
./gradlew connectedDebugAndroidTest   # needs a phone or emulator
```
