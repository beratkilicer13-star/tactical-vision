# Namaz Asistanı / Prayer Voice

Offline-first Android prayer-time companion with scheduled spoken reminders. No account, advertisements, analytics SDK, or app server.

## Features
- On-device calculation of Fajr, Dhuhr, Asr, Maghrib, and Isha.
- GPS/current location or manually entered coordinates.
- Multiple calculation methods and Hanafi/Shafi'i Asr calculation.
- Per-prayer switches, global voice control, test-voice action, and optional 5/10/15-minute reminders.
- Seven-day rolling schedule; recalculates after reboot, app update, clock/time-zone change, locale change, and exact-alarm permission changes.
- Turkish and English interface; a bundled, offline 2 min 34 sec adhan recording plays at prayer time. Optional pre-prayer reminders continue to use device text-to-speech.
- **Play adhan** test action to preview the actual recording.
- Works offline after a location has been saved.

## Build
Requirements: JDK 17, Android SDK Platform 36, Build Tools 36.0.0, Gradle 8.13.

From this directory:
```bash
gradle --no-daemon clean :app:testDebugUnitTest :app:assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`.

The repository-level GitHub Actions workflow `.github/workflows/namaz-asistani.yml` builds and tests this app when changes are pushed to the `namaz-asistani` branch, and can also be started manually. It uploads a debug-signed APK artifact for 14 days.

## First launch
1. Grant location permission, or enter coordinates manually.
2. Enable Android **Alarms & reminders** special access for precise timing.
3. Enable notifications.
4. Check the calculation method and Asr school used in your location.
5. Press **Play adhan** to preview the bundled adhan. Pre-prayer reminders use the installed text-to-speech voice.
6. On phones with aggressive background management, set battery use to unrestricted and allow auto-start where available.

When exact-alarm access is denied, the app falls back to inexact alarms; reminders may be late. Force-stop, device power-off, and manufacturer restrictions can prevent Android from delivering alarms. No app can guarantee delivery under those conditions.

## Accuracy
Prayer times vary by calculation method and local authority. The Turkey-style option is an angle approximation, **not** a certified Diyanet timetable. High-latitude locations can also require a locally preferred calculation rule. Compare important times with a trusted local mosque or official timetable. This app is a utility, not a religious authority.

The app currently uses the device time zone. For correct results, enable automatic date, time, and time-zone settings when using current location.

## Privacy
The app requests location only to calculate prayer times. Saved coordinates and preferences remain in private app storage. It does not declare Android's Internet permission and does not transmit location or usage data. See [PRIVACY.md](PRIVACY.md).

## Distribution
The workflow currently produces a debug-signed APK for testing, not a Play Store production release. Public store distribution requires a production signing key controlled by the publisher, a signed Android App Bundle, store listing assets, a completed Data safety declaration, and review against current Play policies. Never commit signing keys or passwords to this repository.

## Adhan audio
The bundled `Beautiful_adhan.ogg` recording is by Adam-synagda and is dedicated under CC0 1.0. Gradle downloads the original from Wikimedia Commons at build time and verifies its published SHA-1 before packaging. The app plays it locally and does not stream audio at runtime.

## Third-party component
Prayer calculations are provided by [Adhan Java](https://github.com/batoulapps/adhan-kotlin/tree/java), version 1.2.1, under the MIT license. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
