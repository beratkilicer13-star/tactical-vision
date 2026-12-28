# Namaz Asistanı / Prayer Voice

Offline-first Android prayer-time and worship companion. Prayer calculation, alarms, dhikr, Asma al-Husna and cached Qur’an reading work on-device; retrieving new Qur’an chapters and streaming recitation require internet. No account, advertisements, analytics SDK, or app server.

## Features
- On-device calculation of Fajr, Dhuhr, Asr, Maghrib, and Isha.
- GPS/current location or manually entered coordinates.
- Multiple calculation methods and Hanafi/Shafi'i Asr calculation.
- Per-prayer switches, global voice control, test-adhan action, and 45-minute preparation reminder enabled by default for new installs, with 5/10/15/30/45/60-minute choices and direct dhikr, Qur’an reading, and recitation actions.
- Seven-day rolling schedule; recalculates after reboot, app update, clock/time-zone change, locale change, and exact-alarm permission changes.
- Turkish and English interface; a bundled, offline 2 min 34 sec adhan recording plays at prayer time. Optional pre-prayer reminders continue to use device text-to-speech.
- **Play adhan** test action to preview the actual recording.
- Persistent dhikr counter with eleven dhikr phrases, custom goals, a post-prayer tasbihat guide, and a cited 99-name list with short Turkish meanings and sharing.\n- Selected Qur’an surah reading in Uthmani Arabic and Turkish Diyanet translation, in-app surah audio streaming, favorites, saved reading position, and a 114-surah bulk download for offline text/translation.\n- A small selection of hadith meanings with collection references and direct source links.\n- Diyanet Haber RSS headlines with date, source links, and a local cache for the last retrieved feed.\n- Daily shareable reflection cards clearly labelled as original in-app reminders, not Qur’an or hadith quotations.\n- Prayer times, saved worship tools and downloaded Qur’an text work offline; streaming recitation and first-time content downloads require internet.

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
The app requests location only to calculate prayer times. Qur’an chapter text and the Turkish translation are retrieved from AlQuran Cloud and cached on-device; audio is streamed from its CDN. Saved coordinates and preferences remain in private app storage and are not transmitted. See [PRIVACY.md](PRIVACY.md).

## Distribution
The workflow currently produces a debug-signed APK for testing, not a Play Store production release. Public store distribution requires a production signing key controlled by the publisher, a signed Android App Bundle, store listing assets, a completed Data safety declaration, and review against current Play policies. Never commit signing keys or passwords to this repository.

## Adhan audio
The bundled `Beautiful_adhan.ogg` recording is by Adam-synagda and is dedicated under CC0 1.0. Gradle downloads the original from Wikimedia Commons at build time and verifies its published SHA-1 before packaging. The app plays it locally and does not stream audio at runtime.

## Third-party component
Prayer calculations are provided by [Adhan Java](https://github.com/batoulapps/adhan-kotlin/tree/java), version 1.2.1, under the MIT license. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Qur’an content and attribution
- Arabic Uthmani text is requested from AlQuran Cloud's API. The API documents endpoints for all 114 surahs, editions, and audio editions: https://alquran.cloud/api
- Turkish translation edition identifier: `tr.diyanet`. It is displayed as supplied by the API; no changes are made to verse wording in the app.
- Audio surah stream: AlQuran Cloud CDN, Mishary Alafasy edition (`ar.alafasy`).
- Tanzil text notice and conditions: https://tanzil.net/docs/Text_License. Tanzil's Uthmani text carries CC BY 3.0, must be reproduced verbatim, and requires attribution and a link to Tanzil.
- The Diyanet translation's permission for a commercial app has not been independently verified. Obtain confirmation/approval for public commercial distribution before publishing a monetized release. The current debug APK is a development build, not a production publication.

## Religious content
The 99 names list and short explanations are based on the High Board of Religious Affairs publication *Fatwas of High Board of Religious Affairs* (2022), pp. 55–57. Hadith cards provide paraphrased Turkish meanings, collection references and source links; they are a small selection, not an exhaustive hadith database.

## News source
The optional news screen reads the public Diyanet Haber RSS feed at https://www.diyanethaber.com.tr/rss. It shows article headlines with links back to Diyanet Haber; the publisher identifies itself as owned by the Presidency of Religious Affairs. News is not bundled with the app and the latest retrieved RSS feed is cached locally.
