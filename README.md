# Touch X FG2

Android 12+ app: screen update rate monitor with floating counter, thermal status,
Shizuku connection check, and a frame-blending testbench.

## Build
- Android Studio: open this folder, then Build > Build APK(s).
- GitHub: push the folder to a repository, open Actions > Build APK, download the artifact.
- Command line (Android SDK installed): `sh ./gradlew assembleDebug`

## Limits
- The counter measures how often the screen updates, not a game's internal frame rate.
- Nothing here generates frames for, or speeds up, other apps.
- Shizuku is only connected; no feature uses it yet.
