# ShotKeys / لقطات

Screenshot and annotation app for Android that needs **no physical buttons** — useful when the
volume/power keys are broken.

- Kotlin, `minSdk 24`, `targetSdk 34`, no third-party libraries
- No internet permission, no ads, no tracking, nothing leaves the phone
- Arabic and English UI, dark and light themes

## Three ways to capture (each one is enough on its own)

| Trigger | How it works |
| --- | --- |
| Floating button | A small draggable button above every app; one tap captures |
| Shake | A light shake of the phone captures |
| Notification action | The service notification has a "Capture" button |

All three use `MediaProjection`, so Android shows its own "start capturing" dialog once per
session. The app explains that dialog in plain words before it appears.

## Editor

Crop, arrow, box, circle, text, and blur/mosaic for hiding sensitive parts — with undo.
Saved shots go to the in-app gallery **and** to `Pictures/ShotKeys` on the phone, and can be
shared to any app.

## Scrolling capture (beta)

The app scrolls the screen itself and stitches the frames into one long image. It needs the
Accessibility service switched on in Android settings. Still experimental — see the in-app note.

## Build

```bash
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

CI builds the APK and runs it on an Android emulator; the screenshots and logcat are committed
to `ci/` on `main`.

## Permissions

| Permission | Why |
| --- | --- |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PROJECTION` | keeps the capture service alive |
| `POST_NOTIFICATIONS` | the single service notification with the Capture button |
| `SYSTEM_ALERT_WINDOW` | the floating capture button |
| `WRITE_EXTERNAL_STORAGE` (max API 28) | saving to the phone gallery on old Android |
| Accessibility service (opt-in) | only for the experimental scrolling capture |
