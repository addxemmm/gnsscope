# 常见问题

[English](FAQ.en.md) · **简体中文**

## 可见卫星很多，但参与定位是 0

常见原因：

- 星历/时间还没解出来
- 只勾选了其他星座
- 接收机还在冷启动
- 信号时间与接收机当前时间差太大

先看 NMEA GGA/RMC 是否有时间，再看 `eph` 标志。

## 清 aiding data 后一直不出星

部分手机会在清辅助数据后停止扫描。重启手机后再试。

## 3D Fix 很慢

- 使用飞行模式，关闭网络辅助
- 等待 2–5 分钟冷启动
- 使用 B1I 时给更长保持时间
- 保持手机和发射端距离/衰减稳定

## 速度和方向为空

需要至少一次有效 Location。App 会优先使用 `Location.getSpeed()/getBearing()`，没有时回退到 NMEA RMC。

## 时间显示不是北京时间

设置页修改显示时区，默认 UTC-8。导航电文时间不会被时区改写。

## 如何只看 GPS

「卫星」页点「全不选」，再勾选 GPS。

## logcat 没有输出

确认 App 正在采集：

```powershell
adb logcat -s GNSSCOPE GNSSCOPE_NMEA
```

如果 App 被系统暂停，重新打开并点击开始采集。
