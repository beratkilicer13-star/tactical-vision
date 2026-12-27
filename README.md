# TACTICAL VISION — Android Overlay MVP

**Target:** Android 8.0+ (API 26+), tested design target Android 14 / Redmi Note 10 5G.

This project creates a movable floating control and a transparent, non-touchable drawing layer above other apps. With the user's MediaProjection approval, it samples the visible screen and looks for red-dominant visual damage cues close to the screen edges. When a cue is stable across adjacent frames, it draws an estimated attack-direction line and arrow.

## Important limits

- This is **not** wallhack/ESP and does not inspect PUBG memory, network traffic, hidden entities, or player coordinates.
- It can only infer a direction when the game visibly renders a directional damage cue that matches the detector heuristic.
- It does not decode PUBG's internal audio stream. A normal microphone recording cannot reliably establish the direction of an in-game shot on its own.
- Screen-capture access is granted by Android's system prompt and must be approved for each new capture session. Some games or protected surfaces may appear black or incomplete in MediaProjection.
- The red-edge detector is a first-pass heuristic. PUBG graphics settings, damage effects, map lighting, and HUD layout can affect its accuracy; tune thresholds on real captured examples before relying on it.
- It cannot identify a shooter's exact distance or position. The displayed percentage is a heuristic signal score, not a calibrated probability.

## Build the APK

1. Open this folder in **Android Studio** (Giraffe or newer recommended).
2. Let Gradle sync complete. The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compile SDK 35, and target SDK 34.
3. Select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Android Studio writes the debug APK under `app/build/outputs/apk/debug/`.
5. Install that APK on the phone. You can also use `tools/build_debug_apk.sh` (Linux/macOS) or `.bat` (Windows) when Gradle and Android SDK 35 are configured.

An Android SDK and Android Studio/Gradle toolchain are required to produce an APK. The source project itself is provided here; this container does not have an Android SDK installed, so an APK was not built or device-tested in this session.

## First run on the phone

1. Open TACTICAL VISION.
2. Tap **OVERLAY İZNİNİ AÇ** and allow “Display over other apps”.
3. Tap **ANALİZİ BAŞLAT** and approve Android's screen-capture prompt.
4. Switch to PUBG Mobile. A small `TV ON` control should remain above the game.
5. Tap `TV ON` to pause/resume analysis. Drag the floating pill to reposition it. Tap `×` to stop and remove the overlay.
6. Use the persistent notification's **Durdur** action to stop the service if needed.

## Optional Shizuku / ADB

Shizuku is optional; ordinary Android overlay settings are the primary permission path.

- Official Shizuku download: https://shizuku.rikka.app/download/
- On Android 11+, Shizuku can be started using Wireless debugging. Once its shell is running, the app's **SHIZUKU KOMUTUNU KOPYALA** button copies:

```sh
appops set com.tacticalvision.overlay SYSTEM_ALERT_WINDOW allow
```

Run that command in Shizuku's `rish` shell if you choose to use the ADB route. A computer with ADB can instead run `tools/grant_overlay_adb.sh` (or the `.bat` version on Windows). Shizuku/ADB does not grant MediaProjection consent; that always remains a user-confirmed Android prompt.

## Project structure

- `MainActivity.kt` — permission flow and launcher UI.
- `OverlayService.kt` — foreground MediaProjection service, overlay windows, draggable toggle.
- `AttackDirectionDetector.kt` — bounded edge-pixel detector for visible red damage cues.
- `DirectionOverlayView.kt` — transparent attack-direction line and label.
- `tools/` — optional ADB app-op helper scripts.

## Known first-version limitations

- The detector is heuristic and requires calibration against real PUBG screenshots/recordings from the target device.
- Current detection is based on the visual red cue only. Audio direction, weapon classification, distance estimation, replay analysis, and player tracking are not implemented.
- Xiaomi battery management may stop long-running services. Set the app battery mode to **No restrictions** only if Android is killing the foreground service during normal use.
