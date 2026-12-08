# Glass Launcher

A reversible, separate Android TV launcher with dynamic app/input tiles, Frosted/Clear/Blur themes, and a muted looping video background. Google TV and Projectivy remain installed; this project does not select itself as the default Home app.

## Promo

[![Glass Launcher ad poster](./promo/poster.jpg)](https://rugerd.github.io/glass-launcher/)

[Play the 30-second ad](https://rugerd.github.io/glass-launcher/) · [Download MP4](./promo/glass-launcher-cinematic.mp4) · [English subtitles](./promo/subtitles_en.srt) · [Production credits](./promo/CREDITS.txt)

## Build

Install JDK 17 and Android SDK Platform 35, then set `JAVA_HOME` and `ANDROID_HOME` to their installation folders. From this folder in PowerShell:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "C:\path\to\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

The debug APK is written to `app\build\outputs\apk\debug\app-debug.apk`.

To install it for testing without changing the default launcher:

```powershell
$device = "TV_IP:5555"
adb -s $device install -r .\app\build\outputs\apk\debug\app-debug.apk
adb -s $device shell am start -n com.ruger.glasslauncher/.MainActivity
```

## Wallpapers

On the TV, open **Launcher settings → Import wallpaper**. The app copies the selected video to its private storage, validates that it contains video, then plays it muted and loops it behind the home screen. The installed screensaver service uses the same saved video.

The local uploader is in [`tools/wallpaper-uploader`](./tools/wallpaper-uploader/README.md). Run `python server.py` from that folder; its page binds to `127.0.0.1`, checks ADB every three seconds, and enables uploads only for an authorized device. Files are staged in `/sdcard/Movies/GlassLauncher`; import them on the TV with the launcher's picker.

This TCL Android 12 TV has no functional system document picker. The launcher detects its placeholder and offers an in-app picker for supported videos in `Movies` and `Movies/GlassLauncher`, after Android grants media access. This fallback does not write into another app's private storage.

## Apps and inputs

Apps and physical passthrough inputs are discovered dynamically and shown in separate D-pad browsable rows. Selecting an HDMI input opens it through Android TV's `TvView`; press Back on the remote to return to Glass Launcher.

## Screensaver support

The APK registers a standard Android DreamService that plays the saved video. This TV does not expose Android's standard dream-selection screen; its **System → Ambient mode** menu currently offers Google's built-in source only. The launcher's Screensaver option opens TV Settings and explains the limitation. Google TV's existing screensaver remains selected; no system screensaver setting is changed automatically.

## Verification

See [`evidence`](./evidence/) for launcher screenshots:

- [Final home screen and video background](./evidence/home-frosted-final.png)
- [Apps and inputs](./evidence/inputs-frosted-final.png)
- [Frosted/Clear/Blur theme picker](./evidence/themes-frosted-final.png)
- [Wallpaper video picker](./evidence/video-picker.png)

The uploader's focused tests run with:

```powershell
Set-Location .\tools\wallpaper-uploader
python -m unittest -v
```
