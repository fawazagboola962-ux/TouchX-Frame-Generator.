# TouchX Frame Generator

A small Android 12 app for frame-pacing diagnostics, built for the Vivo Y02 (3 GB, 60 Hz, no root).

## What it does

| Tab | What it does | Needs Shizuku |
|---|---|---|
| MONITOR | Refresh-rate detection and live pacing of TouchX's own screen | No |
| CAPTURE | Records a game's real frame timing for 30 or 60 seconds | Yes |
| TUNE | Lowers one game's render resolution to 90, 80 or 70 percent, with restore | Yes |
| LAB | Frame interpolation demo on TouchX's own animation | No |
| SYSTEM | Compatibility checks | No |

## What it cannot do

- It cannot generate or interpolate frames in other games. That needs support from the game or system.
- It cannot raise a 60 Hz panel above 60 Hz.
- Resolution scaling is a request to Android. Funtouch OS or the game may refuse or ignore it.
- Capture reads SurfaceFlinger timing, which some firmware restricts.

## Safety

- No root, and no system files are changed.
- The privileged service exposes a fixed list of actions, not a shell.
- Resolution changes are limited to apps you installed. Tap **RESTORE ALL** before uninstalling.
  Do not rely on a reboot or uninstall to undo them.
- No permanent app service. During a capture, a helper process polls once a second and
  exits by itself after 10 idle minutes.

## Use

1. Install and start Shizuku.
2. Open TouchX, go to SYSTEM, tap **ALLOW SHIZUKU**.
3. CAPTURE a game first to get a baseline, then try TUNE and capture again.
   Compare 1% low and hitches, not only average FPS.

## Build

- GitHub Actions: `.github/workflows/build-apk.yml` (run it from the Actions tab).
- Android Studio: open the folder, use JDK 17, then Build > Build APK.

Each GitHub Actions run signs the APK with a new debug key. To install a newer build,
first tap RESTORE ALL, then uninstall the old one.
