# 使用说明

[English](USAGE.en.md) · **简体中文**

## 启动

1. 打开 GNSScope。
2. 允许定位权限。
3. 确保系统位置开关已打开。
4. 底部点击「开始采集」。

## 五个页签

### 概览

- 4×2 紧凑指标：定位状态、使用/可见卫星、解算模式、GGA 卫星、速度、方向、C/N0、精度
- 定位 / 运动：经纬度、高度、水平/垂直精度、速度/航向及其精度、Provider
- 时间 / 信号质量：接收机 NMEA 时间、接收机 Location 时间、本机时间、C/N0 最大/平均、NMEA 类型
- 星座 / 信号：各系统参与/可见卫星数、参与定位频点、GGA 解算模式/HDOP
- 内容压缩为单屏，正常手机上一页即可看完，无需滚动

### 卫星

- 按系统筛选：GPS / Galileo / BeiDou / GLONASS / QZSS / SBAS / NavIC / 未知
- 「全选」「全不选」
- 每颗卫星显示：系统、PRN、C/N0、仰角、方位、协议/频段、参与定位、星历/历书标志

### 信号

- 最终定位信号统计：可见/参与卫星数、NMEA 解算模式、GGA 卫星数、HDOP
- 参与定位卫星的上报频点统计，例如 `GPS L1 ×5 · GPS L5 ×2 · BDS B1I ×4`
- 多频卫星列表，例如 `GPS 5 L1+L5`
- 每颗卫星每个频点的明细：协议/频段、频率、C/N0、仰角、方位、状态
- 状态：`FIX` = Android 明确标记该卫星参与定位；`SAT` = 卫星参与定位但 Android 未单独标记该频点；`-` = 未参与
- 频段包括 GPS L1/L2/L5、Galileo E1/E5a/E5b/E6、BeiDou B1I/B1C/B2a/B2b/B3I、GLONASS G1/G2/G3、QZSS L1/L2/L5/L6、NavIC L5/S、SBAS L1/L5

### 日志

- 最近 60 行 NMEA
- 导出 NMEA
- 复制 logcat 命令
- 当前 NDJSON 日志路径

### 设置

- 显示时区，默认跟随系统时区（国内为 UTC+8），可手动修改
- 日志目录和 logcat 标签说明

## 手势

- 在任意页面向左滑动：切换到右侧页签
- 在任意页面向右滑动：切换到左侧页签
- 第一个/最后一个页签处不会越界
- 底部按钮、列表滚动和文本选择仍然可用

## 时区

时区只影响界面显示，不改变导航电文中的时间。

App 同时显示：

```text
接收机本地（所选时区）
接收机 UTC（NMEA）
本机本地（所选时区）
本机 UTC
```

## ADB / 自动化

```powershell
adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.START --es tag gps_l1_01
adb shell am start -W -n io.github.addxemmm.gnsscope/.MainActivity `
  -a io.github.addxemmm.gnsscope.action.STOP
```

- `START` 会自动开始采集；如果还没有定位权限会先弹权限框。
- `STOP` 会写入 `session_end` 并关闭 NDJSON。
- `SNAPSHOT` / `EXPORT_NMEA` 分别对应「保存快照」「导出 NMEA」。
- `tag` 会进入 `session_start` 和每条 `state`，便于与发射任务/`truth.csv` 对齐。
- 锁屏或切到其他 App 后，前台服务会继续采集；需要屏幕常亮可加
  `--ez keep_screen_on true`。

## 保存快照

底部「保存快照」会写入：

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/snapshots/gnss_*.json
```

内容包括：

- 位置、高度、精度、速度、航向
- 解算模式、GGA 卫星数、HDOP、RMC mode
- 可见/参与卫星数、参与定位频点统计
- 卫星数组（含协议/频段、频率、多频信号明细）
- NMEA 最近记录
- 当前时区设置

## 建议

- 测试远端模拟点时，手机开启飞行模式，关闭网络辅助定位。
- 清 aiding data 后如果长时间不出星，重启手机。
- 只勾选当前发射系统，避免真实星座干扰判断。
- 参与卫星 ≥ 4 才可能 3D Fix。
