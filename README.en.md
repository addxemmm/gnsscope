# GNSScope

**A real-time Android probe for GNSS signal testing.**

**English** · [简体中文](README.md)

[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Android CI](https://github.com/addxemmm/gnsscope/actions/workflows/android.yml/badge.svg)](https://github.com/addxemmm/gnsscope/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/addxemmm/gnsscope)](https://github.com/addxemmm/gnsscope/releases)

GNSScope shows what your Android device actually receives from the GNSS constellation: satellites, C/N0, elevation/azimuth, position, speed, heading and the time decoded by the receiver. It does not modify location or inject mock locations; it only reads the Android GNSS HAL output.

It is intended for SDR/GNSS signal-source testing, conducted/shielded RF setups, receiver debugging and dynamic field analysis.

![Overview](docs/images/overview.png)

## Features

- Auto-detects GPS, Galileo, BeiDou, GLONASS, QZSS, SBAS and NavIC
- Constellation filter: show only the system under test
- Satellite signal band/protocol labels (GPS L1/L2/L5, Galileo E1/E5a/E5b/E6, BeiDou B1I/B1C/B2a/B2b/B3I, GLONASS G1/G2/G3, QZSS L1/L2/L5/L6, NavIC L5/S, SBAS L1/L5)
- Per-satellite tracked bands, with multi-frequency data from `GnssMeasurement` and NMEA GSV signal IDs
- Final-fix signal view: used-band statistics, multi-band satellite list and per-signal details
- NMEA fix quality: SPS/DGPS/RTK fixed/float, GGA satellite count and HDOP
- Compact single-screen overview: position, satellites, fix mode, time, constellations/bands
- Swipe left/right to switch between Overview / Satellites / Signals / Logs / Settings
- Live position: latitude, longitude, altitude, horizontal/vertical accuracy
- Motion: speed (km/h and m/s), bearing, 8-point cardinal direction, speed/bearing accuracy
- Time: receiver NMEA UTC, receiver local time, device UTC and device local time
- Per-satellite: PRN/SVID, C/N0, elevation, azimuth, band/protocol, used-in-fix, ephemeris/almanac flags
- Live raw NMEA view
- Configurable display timezone, default **UTC-8**
- Save JSON snapshots and export NMEA
- Automatic NDJSON session logs
- Foreground capture service: keeps recording with the screen off or another app in front
- ADB control: start/stop a session, snapshot, export NMEA, with a `tag` for correlating a transmitter run
- Structured `logcat` output for scripted dynamic analysis

## Screens

| Satellites | Logs |
|---|---|
| ![Satellites](docs/images/satellites.png) | ![Logs](docs/images/logs.png) |

| Settings | Overview |
|---|---|
| ![Settings](docs/images/settings.png) | ![Overview](docs/images/overview.png) |

## Install

Download the APK from [Releases](https://github.com/addxemmm/gnsscope/releases):

```text
GNSScope-1.2.0.apk
```

Or install with ADB:

```powershell
adb install -r GNSScope-1.2.0.apk
adb shell pm grant io.github.addxemmm.gnsscope android.permission.ACCESS_FINE_LOCATION
adb shell pm grant io.github.addxemmm.gnsscope android.permission.ACCESS_COARSE_LOCATION
```

Location permission can also be granted from the app on first launch.

> On Xiaomi/MIUI, if you see `INSTALL_FAILED_USER_RESTRICTED`, enable "Install via USB" or run:
>
> ```powershell
> adb shell settings put global install_non_market_apps 1
> adb shell settings put global adb_install_need_confirm 0
> ```

## Usage

1. Enable system location and the GPS provider.
2. For remote simulated locations, enable airplane mode and disable network-assisted positioning.
3. For cold-start tests, clear aiding data; if the GNSS engine stops producing satellites, reboot the phone.
4. On the **Satellites** tab, select only the constellation currently being transmitted.
5. Check that **used** is at least 4, then inspect 3D fix, time, speed and heading.

## ADB / automation control

GNSScope accepts explicit intents so a script can chain "transmitter start → phone capture → stop → pull logs":

```powershell
adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.START --es tag gps_l1_20261127

adb shell input keyevent 26   # screen off: capture continues in the foreground service

adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.STOP
```

`SNAPSHOT` and `EXPORT_NMEA` actions are also available. The `tag` is written to
`session_start` and every `state`, so phone logs can be matched to a transmitter
run and its `truth.csv`. Add `--ez keep_screen_on true` to keep the display on.
The end-to-end validator lives in `gnss-b210/python/phone_validate.py`.

## Logging and dynamic analysis

### logcat

```powershell
adb logcat -c
adb logcat -s GNSSCOPE GNSSCOPE_NMEA
```

- `GNSSCOPE`: one `STATE {json}` line per second and `SAT` lines every two seconds
- `GNSSCOPE_NMEA`: raw NMEA from the Android GNSS HAL

Example:

```text
I GNSSCOPE: STATE {"utc":"...","fix":3,"visible":9,"used":7,"speed_kmh":43.1,"bearing_cardinal":"E",...}
I GNSSCOPE: SAT GPS prn=4 cn0=44.0 el=52 az=130 freq=1575.42 used=true eph=true alm=true
I GNSSCOPE_NMEA: $GPGGA,...
```

### NDJSON files

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs/session_*.ndjson
```

Pull them with:

```powershell
adb pull /sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs ./gnss_logs
```

Event types:

- `session_start` / `session_end`
- `state`: full state once per second, including the satellite array
- `nmea`: every NMEA sentence

See [docs/LOGGING.en.md](docs/LOGGING.en.md) for details.

## Build

Requirements: JDK 17+, Android SDK Platform 35, Build Tools 36.1.

```powershell
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

APK output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

A signed release build needs a root-level `keystore.properties` (excluded by `.gitignore`):

```properties
storeFile=C:/path/to/gnsscope-release.jks
storePassword=***
keyAlias=gnsscope
keyPassword=***
```

Then run:

```powershell
.\gradlew.bat assembleRelease
```

## Project layout

```text
gnsscope/
├── app/src/main/java/io/github/addxemmm/gnsscope/MainActivity.java
├── app/src/main/res/values/styles.xml
├── docs/
├── .github/workflows/
├── build.gradle
├── settings.gradle
└── gradlew.bat
```

## Documentation

- [Usage](docs/USAGE.en.md) · [使用说明](docs/USAGE.md)
- [Logging](docs/LOGGING.en.md) · [日志与动态分析](docs/LOGGING.md)
- [Build & Release](docs/BUILD.en.md) · [构建与发布](docs/BUILD.md)
- [FAQ](docs/FAQ.en.md) · [常见问题](docs/FAQ.md)

## License

MIT © 2026 [addxemmm](https://github.com/addxemmm)
