# Usage

**English** · [简体中文](USAGE.md)

## Start

1. Open GNSScope.
2. Grant location permission.
3. Make sure system location is enabled.
4. Tap **Start capture** at the bottom.

## Tabs

### Overview

- Fix state: 3D / 2D / NO
- Used / visible satellites
- Speed in km/h (m/s in the detail card)
- Heading in degrees plus N/NE/E/SE/S/SW/W/NW
- Maximum C/N0 and horizontal accuracy
- Position, time and constellation summary

### Satellites

- Filter by constellation: GPS / Galileo / BeiDou / GLONASS / QZSS / SBAS / NavIC / Unknown
- **All** / **None**
- Per satellite: system, PRN, C/N0, elevation, azimuth, carrier frequency, used-in-fix, ephemeris/almanac flags

### Logs

- Last 60 NMEA sentences
- Export NMEA
- Copy the logcat command
- Current NDJSON log path

### Settings

- Display timezone, default UTC-8
- Log directory and logcat tags

## Timezone

The timezone only affects display; it never changes the time encoded in the navigation message.

The app shows:

```text
Receiver local (selected timezone)
Receiver UTC (NMEA)
Device local (selected timezone)
Device UTC
```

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
