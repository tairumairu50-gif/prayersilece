# Prayer Silence (Android, Samsung Galaxy Z Fold 7)

Puts the phone on vibrate at each prayer time for N minutes (default 10), then restores the previous ringer mode.

## Get the APK (no Android Studio needed)
1. Create a free GitHub repository and upload this whole folder (keep the .github folder).
2. Open the Actions tab > "Build APK" > Run workflow (it also runs on every push).
3. When it finishes, download the "PrayerSilence-apk" artifact, unzip it and copy app-debug.apk to the phone.
4. On the phone, open the APK and allow "Install unknown apps" for your file manager or browser.

## Or build locally
Open the folder in Android Studio (Ladybug or newer) and press Run, or run: gradle assembleDebug

## First launch
- Allow Do Not Disturb access (needed to change ringer mode).
- Allow Alarms & reminders (exact alarms).
- Samsung: Settings > Apps > Prayer Silence > Battery > Unrestricted.
- Use "Test now" to confirm vibrate starts and sound returns after 1 minute.
