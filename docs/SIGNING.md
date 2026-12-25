# Signing key

Android only updates an installed app when the new APK is signed with the same key.
Without the secrets below, each build gets a throwaway key: installing a newer APK means
uninstalling the old one first, **which deletes the expenses saved in it**.

This repo is public, so the key must never be committed. Set it up once, on a computer
with Java:

1. Create the key and choose a strong password (use the same one for the store and the key):

   ```
   keytool -genkeypair -v -storetype PKCS12 -keystore release.jks -alias expenses -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Turn it into text:

   - Linux or macOS: `base64 < release.jks | tr -d '\n' > release.txt`
   - Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\release.jks")) > release.txt`

3. In GitHub, open Settings > Secrets and variables > Actions and add:

   | Secret | Value |
   | --- | --- |
   | `KEYSTORE_BASE64` | the contents of `release.txt` |
   | `KEYSTORE_PASSWORD` | the password |
   | `KEY_ALIAS` | `expenses` |

4. Delete `release.txt`. Keep `release.jks` and its password somewhere safe. If you lose
   them, the app can't be updated without uninstalling it.
