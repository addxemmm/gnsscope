# Logging & Dynamic Analysis

**English** · [简体中文](LOGGING.md)

GNSScope provides three logging layers:

1. Real-time structured `logcat`
2. On-device NDJSON session files
3. Manual JSON snapshots and NMEA export

## logcat

```powershell
adb logcat -c
adb logcat -s GNSSCOPE GNSSCOPE_NMEA
```

### STATE

One JSON line per second:

```text
I GNSSCOPE: STATE {"utc":"2026-11-24 09:19:23 UTC","fix":0,"visible":0,"used":0,"timezone_offset_min":480,"nmea_utc":"","nmea_type":"$GPRMC","systems":{}}
```

After a fix it also contains:

```text
lat, lon, alt_m, hacc_m, vacc_m, speed_mps, speed_kmh,
bearing_deg, bearing_cardinal, cn0_max, cn0_avg, systems,
fix_quality, fix_mode, gga_sats, hdop, rmc_mode, used_bands
```

`used_bands` counts the reported band of each satellite used in the fix:

```json
{"GPS L1":5,"GPS L5":2,"BDS B1I":4}
```

### SAT

Every two seconds, one line per satellite:

```text
I GNSSCOPE: SAT GPS prn=4 band=L1 bands=L1+L5 cn0=44.0 el=52 az=130 freq=1575.42 used=true eph=true alm=true
```

- `band`: primary band reported by `GnssStatus`
- `bands`: all bands observed by `GnssMeasurement` or NMEA GSV signal IDs, e.g. `L1+L5`

### NMEA

```text
I GNSSCOPE_NMEA: $GPGGA,...
I GNSSCOPE_NMEA: $GPRMC,...
```

## NDJSON files

Each capture session creates:

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs/session_YYYYMMDD_HHMMSS.ndjson
```

Pull it:

```powershell
adb pull /sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs ./gnss_logs
```

Each line is a JSON object:

```json
{"type":"session_start","utc":"...","device":"Xiaomi Mi 10","android":"13","timezone_offset_min":480,"tag":"gps_l1_20261127","systems":["GPS"]}
{"type":"state","utc":"...","fix":3,"visible":9,"used":7,"speed_kmh":43.1,"bearing_deg":90.0,"bearing_cardinal":"E","satellites":[...]}
{"type":"nmea","utc":"...","line":"$GPGGA,..."}
{"type":"session_end","utc":"..."}
```

### jq examples

Latest 3D fix:

```bash
tail -n 200 session_*.ndjson | jq -c 'select(.type=="state" and .fix==3)' | tail -1
```

Speed history:

```bash
jq -r 'select(.type=="state") | [.utc,.speed_kmh,.bearing_cardinal] | @tsv' session_*.ndjson
```

## Snapshots

**Save snapshot** writes:

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/snapshots/gnss_*.json
```

## Notes

- `logcat` is best for live monitoring; NDJSON is best for long sessions and replay.
- NMEA time comes from the receiver, not from the phone clock.
- Timezone only affects display; raw UTC/NMEA time is never rewritten.
