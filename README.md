# Anthar-Jala Watch

Kotlin Android app for Project 76: a community borewell monitor that helps people log groundwater depth/yield, view a Google Maps heatmap, read recharge guidance, and receive simple GPS-cluster alerts.

## Features

- Borewell log: area/landmark, water depth, digging year, current yield, latitude, and longitude.
- Google Maps heatmap: uses Maps Utility `HeatmapTileProvider` for green/yellow/red heat intensity.
- GPS cluster logic: groups nearby coordinates and calculates average depth/yield for that cluster.
- Alerts: warns when the selected GPS cluster average depth is high or yield is low.
- Recharge guide: simple groundwater recharge steps.
- Vertical scale: shows water depth levels and marks the selected cluster average.
- Privacy: asks for approximate GPS cluster coordinates, not exact house numbers.

## Source Files

- Main app code: `app/src/main/java/com/example/antharjalawatch/MainActivity.kt`
- App manifest: `app/src/main/AndroidManifest.xml`
- Gradle config: `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`

## Open In Android Studio

1. Open Android Studio.
2. Select **File > Open**.
3. Choose this folder:
   `C:\Users\VARDH\Documents\Codex\2026-05-08\files-mentioned-by-the-user-76-2`
4. Wait for Gradle sync to finish.
5. If Android Studio asks for an SDK, select the installed Android SDK at:
   `C:\Users\VARDH\AppData\Local\Android\Sdk`

## Add Google Maps API Key

This updated version uses the real Google Maps SDK and Heatmap Layer, so you need a Google Maps API key.

1. Go to Google Cloud Console.
2. Create or select a project.
3. Enable **Maps SDK for Android**.
4. Create an API key.
5. Open this project file in Android Studio:
   `local.properties`
6. Add this line, replacing the value with your key:

```properties
MAPS_API_KEY=YOUR_REAL_GOOGLE_MAPS_API_KEY
```

7. Sync Gradle again.

Without this key, the app can build, but the live Google map tiles will not load correctly on the emulator.

## Run On Virtual Device

1. Open **Device Manager** in Android Studio.
2. Create or start any phone emulator with Android 16 / API 36 or newer.
3. Select the emulator in the device dropdown.
4. Click **Run**.

## Demo Inputs

Healthy cluster:

```text
Area: School Lane
Depth: 65
Year: 2020
Yield: 4.5
Latitude: 12.9754
Longitude: 77.5946
```

Critical cluster:

```text
Area: Temple Side
Depth: 145
Year: 2012
Yield: 1.4
Latitude: 12.9712
Longitude: 77.6128
```

Tap **Update GPS Cluster Heatmap**, then open the **Map** tab to see the Google Maps heatmap and selected cluster result.

## Command-Line Build

From this project folder:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT="$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug
```

The debug APK is generated at:

`app/build/outputs/apk/debug/app-debug.apk`
