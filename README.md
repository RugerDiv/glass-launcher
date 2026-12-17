<div align="center">

<img src="./promo/poster.jpg" alt="Glass Launcher for Android TV" width="100%">

# Glass Launcher

**A reversible Android TV launcher with Frosted, Clear, and Blur glass themes, dynamic app/HDMI input rows, and muted looping video wallpapers.**

[![Android TV](https://img.shields.io/badge/Android_TV-SDK_35-34d399?style=for-the-badge&labelColor=09070a)](./app/build.gradle)
[![Launch Film](https://img.shields.io/badge/Launch_Film-GitHub_Pages-ff453a?style=for-the-badge&labelColor=09070a)](https://rugerdiv.github.io/glass-launcher/)
[![License](https://img.shields.io/badge/Non--Default-Safe_%26_Reversible-f5f5f7?style=for-the-badge&labelColor=09070a)](#reversible-by-design)

[Watch Launch Film](https://rugerdiv.github.io/glass-launcher/) · [Download Promo MP4](./promo/glass-launcher-cinematic.mp4) · [Screenshots](#screenshots) · [Build & Sideload](#build--sideload)

</div>

---

Glass Launcher runs as a standalone Android TV app without hijacking your Home button. Google TV, Projectivy, and existing launchers stay intact—press **Back** or **Home** at any time to return immediately.

## Screenshots

| Home Screen (Frosted Glass + Video Wallpaper) | Apps & Physical HDMI Inputs |
| :---: | :---: |
| <img src="./evidence/home-frosted-final.png" alt="Glass Launcher home screen with frosted glass tiles and video background" width="100%"> | <img src="./evidence/inputs-frosted-final.png" alt="Dynamic Android TV apps and HDMI input tiles" width="100%"> |

| Frosted / Clear / Blur Theme Picker | In-App Video Wallpaper Picker |
| :---: | :---: |
| <img src="./evidence/themes-frosted-final.png" alt="Theme picker with Frosted, Clear, and Blur modes" width="100%"> | <img src="./evidence/video-picker.png" alt="Fallback wallpaper picker reading Movies/GlassLauncher" width="100%"> |

---

## Features

- **Reversible by Design**: Launches as a normal activity (`com.ruger.glasslauncher/.MainActivity`) rather than overriding the system `HOME` intent.
- **Live Video Wallpapers**: Copies user-selected MP4/video files into private storage, validates the video track, and loops muted hardware playback behind D-pad cards.
- **Built-In Picker Fallback**: On Android TV builds with stripped or broken document pickers (e.g., TCL Android 12), an in-app picker reads `/sdcard/Movies` and `/sdcard/Movies/GlassLauncher` cleanly after storage permission is granted.
- **Dynamic Apps & HDMI Inputs**: Discovers installed TV/leanback apps and physical passthrough HDMI inputs (`TvView`) in separate D-pad rows.
- **Local ADB Wallpaper Uploader**: Browser utility in [`tools/wallpaper-uploader`](./tools/wallpaper-uploader/README.md) (`127.0.0.1` only) checks ADB every 3 seconds and pushes videos directly to `/sdcard/Movies/GlassLauncher`.

---

## Build & Sideload

### 1. Build the Debug APK
Requires **JDK 17** and **Android SDK Platform 35**:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "C:\path\to\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

Output: `app\build\outputs\apk\debug\app-debug.apk`

### 2. Sideload Over ADB (Without Changing Default Home)

```powershell
$device = "TV_IP:5555"
adb connect $device
adb -s $device install -r .\app\build\outputs\apk\debug\app-debug.apk
adb -s $device shell am start -n com.ruger.glasslauncher/.MainActivity
```

### 3. Push Video Wallpapers From Your PC

```powershell
Set-Location .\tools\wallpaper-uploader
python server.py
```

Open `http://127.0.0.1:<port>` while ADB debugging is authorized, drop a video file, then open **Launcher settings → Import wallpaper** on your TV.

Run uploader unit tests:
```powershell
python -m unittest -v
```

---

## System Notes & Screensaver Behavior

- **DreamService Support**: Registers a standard Android `DreamService` backed by your saved wallpaper. Some Google TV OEM builds lock **System → Ambient mode** to Google's built-in source and hide third-party dream pickers; Glass Launcher detects this and opens TV Settings instead of modifying hidden secure settings.
- **Promo Credits**: Launch film subtitles and font licenses live in [`promo/subtitles_en.srt`](./promo/subtitles_en.srt) and [`promo/licenses/`](./promo/licenses/).
