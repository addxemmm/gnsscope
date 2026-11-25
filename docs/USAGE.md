# 使用说明

[English](USAGE.en.md) · **简体中文**

## 启动

1. 打开 GNSScope。
2. 允许定位权限。
3. 确保系统位置开关已打开。
4. 底部点击「开始采集」。

## 四个页签

### 概览

- 定位状态：3D / 2D / NO
- 使用卫星 / 可见卫星
- 速度：km/h，详情卡片同时显示 m/s
- 运动方向：角度 + N/NE/E/SE/S/SW/W/NW
- C/N0 最大值、水平精度
- 定位结果、时间、星座统计

### 卫星

- 按系统筛选：GPS / Galileo / BeiDou / GLONASS / QZSS / SBAS / NavIC / 未知
- 「全选」「全不选」
- 每颗卫星显示：系统、PRN、C/N0、仰角、方位、频点、参与定位、星历/历书标志

### 日志

- 最近 60 行 NMEA
- 导出 NMEA
- 复制 logcat 命令
- 当前 NDJSON 日志路径

### 设置

- 显示时区，默认 UTC-8
- 日志目录和 logcat 标签说明

## 时区

时区只影响界面显示，不改变导航电文中的时间。

App 同时显示：

```text
接收机本地（所选时区）
接收机 UTC（NMEA）
本机本地（所选时区）
本机 UTC
```

## 保存快照

底部「保存快照」会写入：

```text
/sdcard/Android/data/io.github.addxemmm.gnsscope/files/snapshots/gnss_*.json
```

内容包括：

- 位置、高度、精度、速度、航向
- 可见/参与卫星数
- 卫星数组
- NMEA 最近记录
- 当前时区设置

## 建议

- 测试远端模拟点时，手机开启飞行模式，关闭网络辅助定位。
- 清 aiding data 后如果长时间不出星，重启手机。
- 只勾选当前发射系统，避免真实星座干扰判断。
- 参与卫星 ≥ 4 才可能 3D Fix。
