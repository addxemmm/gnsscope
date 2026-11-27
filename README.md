# GNSScope · 星镜

**一个面向 GNSS 信号测试的 Android 实时探针。**

[English](README.en.md) · **简体中文**

[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Android CI](https://github.com/addxemmm/gnsscope/actions/workflows/android.yml/badge.svg)](https://github.com/addxemmm/gnsscope/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/addxemmm/gnsscope)](https://github.com/addxemmm/gnsscope/releases)

GNSScope 用来观察 Android 设备实际收到的 GNSS 信号：星座、卫星、C/N0、仰角/方位、定位结果、速度和航向，以及接收机解出的时间。它不修改定位、不注入 mock location，只读取 Android GNSS HAL 的原始输出。

适合配合 GNSS 信号源、SDR 发射器、屏蔽箱/传导测试和自研接收机调试使用。

![概览](docs/images/overview.png)

## 功能

- 自动识别 GPS、Galileo、BeiDou、GLONASS、QZSS、SBAS、NavIC
- 星座筛选：只看当前测试的系统
- 卫星信号频段/协议：GPS L1/L2/L5、Galileo E1/E5a/E5b/E6、BeiDou B1I/B1C/B2a/B2b/B3I、GLONASS G1/G2/G3、QZSS L1/L2/L5/L6、NavIC L5/S、SBAS L1/L5
- 每颗卫星显示已跟踪频段（多频机型通过 GnssMeasurement / NMEA GSV Signal ID 补充）
- 最终定位信号：参与定位卫星的上报频点统计、多频卫星列表
- NMEA 解算质量：单点 / DGPS / RTK 固定 / RTK 浮动、GGA 卫星数、HDOP
- 概览页单屏布局：定位、卫星、解算、时间、星座/频段一页看完
- 手势：左右滑动切换「概览 / 卫星 / 信号 / 日志 / 设置」
- 实时定位：经纬度、高度、水平/垂直精度
- 运动信息：速度（km/h、m/s）、航向角、八方向、速度/航向精度
- 时间：接收机 NMEA UTC、接收机本地时间、本机 UTC、本机本地时间
- 每颗卫星：PRN/SVID、C/N0、仰角、方位、协议/频段、是否参与定位、星历/历书标志
- 原始 NMEA 实时窗口
- 时区可配置，默认 **UTC-8**
- 一键保存 JSON 快照、导出 NMEA
- 自动写入 NDJSON 会话日志
- 前台采集服务：锁屏 / 切到其他 App 后继续记录
- ADB 控制：开始/停止会话、快照、导出 NMEA，可带 `tag` 与发射任务对齐
- `logcat` 结构化输出，便于脚本化动态分析

## 界面

| 卫星 | 日志 |
|---|---|
| ![卫星](docs/images/satellites.png) | ![日志](docs/images/logs.png) |

| 设置 | 概览 |
|---|---|
| ![设置](docs/images/settings.png) | ![概览](docs/images/overview.png) |

## 安装

从 [Releases](https://github.com/addxemmm/gnsscope/releases) 下载：

```text
GNSScope-1.2.0.apk
```

或使用 ADB：

```powershell
adb install -r GNSScope-1.2.0.apk
adb shell pm grant io.github.addxemmm.gnsscope android.permission.ACCESS_FINE_LOCATION
adb shell pm grant io.github.addxemmm.gnsscope android.permission.ACCESS_COARSE_LOCATION
```

首次启动也可以直接在 App 内授予定位权限。

> 小米/MIUI 如果提示 `INSTALL_FAILED_USER_RESTRICTED`，请允许“通过 USB 安装”或执行：
>
> ```powershell
> adb shell settings put global install_non_market_apps 1
> adb shell settings put global adb_install_need_confirm 0
> ```

## 使用建议

1. 打开系统定位和 GPS provider。
2. 测试远端模拟点时建议开启飞行模式，关闭网络辅助定位。
3. 冷启动测试前可清除 aiding data；如果 GNSS 引擎不出星，重启手机。
4. 在 App 的「卫星」页只勾选当前发射系统，避免其他星座干扰判断。
5. 打开「信号」页查看每颗卫星的协议/频段，以及最终参与定位的频点统计。
6. 看「参与」是否 ≥ 4；达到 3D Fix 后检查时间、速度、航向。

## ADB / 自动化控制

GNSScope 接受显式 Intent，便于用脚本把「发射开始 → 手机采集 → 停止 → 拉日志」串起来：

```powershell
# 开始采集，并给本次会话打 tag
adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.START --es tag gps_l1_20261127

# 锁屏/切后台仍会继续采集（前台服务 + partial wake lock）
adb shell input keyevent 26

# 停止采集（写入 session_end）
adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.STOP

# 其它动作
adb shell am start -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.SNAPSHOT
adb shell am start -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.EXPORT_NMEA
```

- `tag` 会写入 `session_start` 以及每条 `state`，可用它把手机日志和某次 B210 发射的 `truth.csv` 对齐。
- 需要保持屏幕常亮时追加 `--ez keep_screen_on true`。
- 完整的一键验证脚本在 `gnss-b210/python/phone_validate.py`。

## 日志与动态分析

### logcat

```powershell
adb logcat -c
adb logcat -s GNSSCOPE GNSSCOPE_NMEA
```

- `GNSSCOPE`：每秒 `STATE {json}`，以及每 2 秒的 `SAT` 卫星行
- `GNSSCOPE_NMEA`：Android GNSS HAL 原始 NMEA

示例：

```text
I GNSSCOPE: STATE {"utc":"...","fix":3,"visible":9,"used":7,"fix_mode":"RTK 固定","gga_sats":18,"used_bands":{"GPS L1":5,"GPS L5":2,"BDS B1I":4},"speed_kmh":43.1,...}
I GNSSCOPE: SAT GPS prn=4 band=L1 bands=L1+L5 cn0=44.0 el=52 az=130 freq=1575.42 used=true eph=true alm=true
I GNSSCOPE_NMEA: $GPGGA,...
```

### NDJSON 文件

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs/session_*.ndjson
```

拉取：

```powershell
adb pull /sdcard/Android/data/io.github.addxemmm.gnsscope/files/logs ./gnss_logs
```

事件类型：

- `session_start` / `session_end`
- `state`：每秒完整状态，包含卫星数组
- `nmea`：每一条 NMEA

详细说明见 [docs/LOGGING.md](docs/LOGGING.md)。

## 构建

环境：JDK 17+、Android SDK Platform 35、Build Tools 36.1。

```powershell
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

APK：

```text
app/build/outputs/apk/debug/app-debug.apk
```

发布签名构建需要根目录 `keystore.properties`（已在 `.gitignore` 中排除）：

```properties
storeFile=C:/path/to/gnsscope-release.jks
storePassword=***
keyAlias=gnsscope
keyPassword=***
```

然后：

```powershell
.\gradlew.bat assembleRelease
```

## 项目结构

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

## 文档

- [使用说明](docs/USAGE.md) · [Usage](docs/USAGE.en.md)
- [日志与动态分析](docs/LOGGING.md) · [Logging](docs/LOGGING.en.md)
- [构建与发布](docs/BUILD.md) · [Build](docs/BUILD.en.md)
- [常见问题](docs/FAQ.md) · [FAQ](docs/FAQ.en.md)

## License

MIT © 2026 [addxemmm](https://github.com/addxemmm)
