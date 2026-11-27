# 日志与动态分析

[English](LOGGING.en.md) · **简体中文**

GNSScope 提供三层日志：

1. `logcat` 实时结构化日志
2. 机内 NDJSON 会话文件
3. 手动 JSON 快照 / NMEA 导出

## logcat

清空并监听：

```powershell
adb logcat -c
adb logcat -s GNSSCOPE GNSSCOPE_NMEA
```

### STATE

每秒一行 JSON：

```text
I GNSSCOPE: STATE {"utc":"2026-11-24 09:19:23 UTC","fix":0,"visible":0,"used":0,"timezone_offset_min":-480,"nmea_utc":"","nmea_type":"$GPRMC","systems":{}}
```

定位后包含：

```text
lat, lon, alt_m, hacc_m, vacc_m, speed_mps, speed_kmh,
bearing_deg, bearing_cardinal, cn0_max, cn0_avg, systems,
fix_quality, fix_mode, gga_sats, hdop, rmc_mode, used_bands
```

1.2.0 起另有：

- `tag`：本次会话的关联标签（由 ADB `START` Intent 传入）
- `solution`：`3d` / `2d` / `none`，按参与定位卫星数判断
- `location_fix`：Android `Location` 是否仍在更新（15 s 内）
- `gga_fix`：NMEA GGA quality > 0
- `last_location_age_ms`：最近一次 Location 回调距今毫秒数

> `fix` 字段保留旧语义（参与卫星数 ≥4 为 3、≥3 为 2），做自动判定时优先看
> `location_fix` / `gga_fix`，避免把“卫星够多但还没有解算”误判为定位成功。

`used_bands` 按参与定位卫星的上报频点统计，例如：

```json
{"GPS L1":5,"GPS L5":2,"BDS B1I":4}
```

### SAT

每两秒输出每颗卫星：

```text
I GNSSCOPE: SAT GPS prn=4 band=L1 bands=L1+L5 cn0=44.0 el=52 az=130 freq=1575.42 used=true eph=true alm=true
```

字段：

- `sys`：GPS / GAL / BDS / GLO / QZS / SBA / NAV / UNK
- `prn`：PRN 或 SVID
- `band`：GnssStatus 上报的主频段，例如 L1 / L5 / E1 / B1I
- `bands`：GnssMeasurement / NMEA GSV Signal ID 观测到的该卫星全部频段，例如 `L1+L5`
- `cn0`：dB-Hz
- `el` / `az`：度
- `freq`：MHz
- `used`：是否参与定位
- `eph` / `alm`：是否有星历/历书

### NMEA

```text
I GNSSCOPE_NMEA: $GPGGA,...
I GNSSCOPE_NMEA: $GPRMC,...
```

## NDJSON 文件

App 每次开始采集会自动创建：

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs/session_YYYYMMDD_HHMMSS.ndjson
```

拉取：

```powershell
adb pull /sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs ./gnss_logs
```

每行一个 JSON：

```json
{"type":"session_start","utc":"...","device":"Xiaomi Mi 10","android":"13","timezone_offset_min":480,"tag":"gps_l1_20261127","systems":["GPS"]}
{"type":"state","utc":"...","fix":3,"visible":9,"used":7,"fix_mode":"RTK 固定","gga_sats":18,"used_bands":{"GPS L1":5,"GPS L5":2},"speed_kmh":43.1,"bearing_deg":90.0,"bearing_cardinal":"E","satellites":[{"sys":"GPS","prn":4,"band":"L1","bands":"L1+L5","signals":[{"band":"L1","freq_mhz":1575.42,"cn0":44.0}]}]}
{"type":"nmea","utc":"...","line":"$GPGGA,..."}
{"type":"session_end","utc":"..."}
```

### jq 示例

查看最近一次定位：

```bash
tail -n 200 session_*.ndjson | jq -c 'select(.type=="state" and .fix==3)' | tail -1
```

查看速度变化：

```bash
jq -r 'select(.type=="state") | [.utc,.speed_kmh,.bearing_cardinal] | @tsv' session_*.ndjson
```

## 快照

「保存快照」写入：

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/snapshots/gnss_*.json
```

适合保存某一个时刻的完整状态。

## 注意事项

- `logcat` 适合实时监听；NDJSON 适合长时间回放分析。
- NMEA 时间来自接收机，不是手机系统时间。
- 时区只影响显示字段，UTC 和 NMEA 原始时间不会被改写。
