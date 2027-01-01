# Display & Touch Controller

## Build the APK
- Android Studio: open this folder, let it sync, then Run.
- GitHub: every push to the `display-controller` branch builds the APK.
  Open Actions > Build Display Controller APK and download `DisplayController.apk`.

## What the app does
- Refresh rate: requests the chosen rate for this app's window.
- Phone-wide refresh rate and pointer speed: applied through Shizuku. Without Shizuku,
  shows the ADB command to run from a computer.
- Screen protector mode: opens Display settings.

## Changes from the original single file
Apps targeting Android 6 or later cannot write private system settings
(refresh rate, pointer speed), even with Modify System Settings or
WRITE_SECURE_SETTINGS. Both permissions were removed.
