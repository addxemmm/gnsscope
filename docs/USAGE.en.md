# Usage

**English** · [简体中文](USAGE.md)

## Start

1. Open GNSScope.
2. Grant location permission.
3. Make sure system location is enabled.
4. Tap **Start capture** at the bottom.

## Tabs

### Overview

- Compact 4×2 metrics: fix state, used/visible satellites, fix mode, GGA satellites, speed, heading, C/N0, accuracy
- Position / motion: latitude, longitude, altitude, horizontal/vertical accuracy, speed/heading and their accuracies, provider
- Time / signal quality: receiver NMEA time, receiver Location time, device time, max/average C/N0, NMEA type
- Constellations / signals: used/visible count per system, used bands, GGA fix mode/HDOP
- Content is compressed into a single screen on a typical phone; no scrolling needed

### Satellites

- Filter by constellation: GPS / Galileo / BeiDou / GLONASS / QZSS / SBAS / NavIC / Unknown
- **All** / **None**
- Per satellite: system, PRN, C/N0, elevation, azimuth, band/protocol, used-in-fix, ephemeris/almanac flags

### Signals

- Final-fix signal summary: visible/used satellites, NMEA fix mode, GGA satellite count and HDOP
- Used-band statistics such as `GPS L1 ×5 · GPS L5 ×2 · BDS B1I ×4`
- Multi-band satellite list such as `GPS 5 L1+L5`
- Per-signal rows: band, frequency, C/N0, elevation, azimuth, status
- Status: `FIX` = Android marks the satellite used; `SAT` = satellite is used but this band is not separately marked; `-` = not used
- Bands: GPS L1/L2/L5, Galileo E1/E5a/E5b/E6, BeiDou B1I/B1C/B2a/B2b/B3I, GLONASS G1/G2/G3, QZSS L1/L2/L5/L6, NavIC L5/S, SBAS L1/L5

### Logs

- Last 60 NMEA sentences
- Export NMEA
- Copy the logcat command
- Current NDJSON log path

### Settings

- Display timezone, defaults to the device timezone (UTC+8 in China); can be changed
- Log directory and logcat tags

## Gestures

- Swipe left on any screen to move to the next tab
- Swipe right to move to the previous tab
- Stops at the first/last tab
- Buttons, list scrolling and text selection remain usable

## Timezone

The timezone only affects display; it never changes the time encoded in the navigation message.

The app shows:

```text
Receiver local (selected timezone)
Receiver UTC (NMEA)
Device local (selected timezone)
Device UTC
```

## ADB / automation

```powershell
adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.START --es tag gps_l1_01
adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.STOP
```

`START` begins capture (requesting location permission first if needed), `STOP`
writes `session_end` and closes the NDJSON file. `SNAPSHOT` and `EXPORT_NMEA`
map to the corresponding buttons. The `tag` is written to `session_start` and
every `state`, so phone logs can be matched to a transmitter run and its
`truth.csv`. Capture continues with the screen off via the foreground service;
add `--ez keep_screen_on true` to keep the display on.

## Snapshots

Tap **Save snapshot** to write:

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/snapshots/gnss_*.json
```

The snapshot contains position, accuracy, speed, heading, visible/used counts, satellites and recent NMEA.

## Tips

- For remote simulated locations, enable airplane mode and disable network-assisted positioning.
- After clearing aiding data, reboot the phone if no satellites appear.
- Select only the constellation currently being transmitted.
- A 3D fix needs at least four used satellites.
