# Changelog

All notable changes to GNSScope are documented here.

## [1.3.0] - 2026-12-04

### Added

- `CLEAR_AIDING` ADB intent (`io.github.addxemmm.gnsscope.action.CLEAR_AIDING`): calls
  `LocationManager.sendExtraCommand("gps", "delete_aiding_data", null)` without rebooting,
  logs `CLEAR_AIDING ok=<bool>` and appends a `clear_aiding` NDJSON record while recording
- Gated raw-observation logging via `GnssMeasurementsEvent.Callback` (`--ez raw_meas true`,
  default `false`, plus a Settings toggle): compact `measurement` NDJSON lines with per-satellite
  system/svid/carrier frequency/C/N0/pseudorange rate/ADR state and AGC dB
  (API 26 `getAutomaticGainControlLevelDb()`, API 33 `getGnssAutomaticGainControls()`)

### Changed

- Raw measurement records are capped at one per second to keep session logs small

## [1.2.0] - 2026-11-27

### Added

- Foreground capture service: NDJSON logging continues with the screen off or while another app is in front
- ADB/automation intents `START`, `STOP`, `SNAPSHOT`, `EXPORT_NMEA` with a `tag` extra for matching a session to a transmitter run
- State records now include `solution`, `location_fix`, `gga_fix`, `last_location_age_ms`, and `tag`
- Session header records `tag` and package name

### Changed

- Display timezone defaults to the device timezone (UTC+8 on the test Mi 10) instead of a hard-coded UTC-8; an explicit user selection is still remembered
- `onPause` no longer stops capture; `onDestroy` closes the session cleanly

## [1.1.0] - 2026-11-26

### Added

- Satellite signal band/protocol labels (GPS L1/L2/L5, Galileo E1/E5a/E5b/E6, BeiDou B1I/B1C/B2a/B2b/B3I, GLONASS G1/G2/G3, QZSS L1/L2/L5/L6, NavIC L5/S, SBAS L1/L5)
- New **Signals** tab: used-signal summary, multi-band satellite list, per-signal frequency/C/N0/elevation/azimuth/fix table
- Multi-frequency tracking via `GnssMeasurement` and NMEA GSV signal IDs, merged with `GnssStatus`
- NMEA fix quality parsing: GGA quality (SPS/DGPS/RTK fixed/float), GGA satellite count, HDOP, RMC mode
- Per-satellite `band`/`bands` and per-signal data in logs and snapshots
- Used-band statistics in state JSON and overview
- Compact single-screen overview layout (4×2 metrics + condensed position/time/constellation cards)
- Swipe left/right to switch tabs

## [1.0.0] - 2026-11-25

### Added

- Android GNSS probe with GPS, Galileo, BeiDou, GLONASS, QZSS, SBAS and NavIC detection
- Tabbed UI: Overview, Satellites, Logs, Settings
- Constellation filter with persistent selection
- Position, altitude, accuracy, speed, heading and cardinal direction
- Receiver NMEA UTC, receiver local time, device UTC/local time
- Configurable display timezone (default UTC-8)
- Per-satellite C/N0, elevation, azimuth, carrier frequency and fix/ephemeris/almanac flags
- Raw NMEA viewer and export
- JSON snapshot export
- Structured `logcat` output (`GNSSCOPE`, `GNSSCOPE_NMEA`)
- Automatic NDJSON session logs
- GitHub Actions debug build workflow
- Bilingual README and documentation (Chinese / English)

[1.3.0]: https://github.com/addxemmm/gnsscope/releases/tag/v1.3.0
[1.2.0]: https://github.com/addxemmm/gnsscope/releases/tag/v1.2.0
[1.1.0]: https://github.com/addxemmm/gnsscope/releases/tag/v1.1.0
[1.0.0]: https://github.com/addxemmm/gnsscope/releases/tag/v1.0.0
