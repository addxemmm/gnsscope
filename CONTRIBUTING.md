# Contributing

[简体中文](#简体中文) · [English](#english)

## English

1. Fork the repository and create a feature branch.
2. Keep changes focused; one feature/fix per pull request.
3. Build and test before opening a PR:

   ```powershell
   .\gradlew.bat assembleDebug
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```

4. Include:
   - what changed
   - how it was tested (device, Android version, GNSS setup)
   - relevant `logcat` / NDJSON excerpts for GNSS behavior changes

Please do not commit `local.properties`, `keystore.properties`, `*.jks`, `build/` or captured logs.

## 简体中文

1. Fork 仓库并创建功能分支。
2. 一个 PR 只做一件事。
3. 提交前构建并测试：

   ```powershell
   .\gradlew.bat assembleDebug
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```

4. PR 描述包含：
   - 修改内容
   - 测试设备、Android 版本、GNSS 环境
   - GNSS 行为变化时附 `logcat` / NDJSON 片段

不要提交 `local.properties`、`keystore.properties`、`*.jks`、`build/` 或测试日志。
