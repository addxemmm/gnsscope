# 构建与发布

[English](BUILD.en.md) · **简体中文**

## 环境

- JDK 17 或更高
- Android SDK Platform 35
- Android Build Tools 36.1
- Windows / Linux / macOS

## Debug 构建

```powershell
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

输出：

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Release 构建

根目录创建 `keystore.properties`：

```properties
storeFile=C:/Users/<you>/.android/gnsscope-release.jks
storePassword=***
keyAlias=gnsscope
keyPassword=***
```

`keystore.properties` 和 `*.jks` 已在 `.gitignore` 中排除，不要提交。

```powershell
.\gradlew.bat assembleRelease
```

输出：

```text
app/build/outputs/apk/release/app-release.apk
```

重命名后放入发布目录：

```text
dist/GNSScope-1.0.0.apk
```

## 版本号

在 `app/build.gradle` 修改：

```gradle
versionCode 1
versionName '1.0.0'
```

规则：

- `versionCode` 每次发布递增
- `versionName` 使用语义化版本：`1.0.0`、`1.1.0`、`1.1.1`

## GitHub Release

```powershell
git tag v1.0.0
git push origin v1.0.0
gh release create v1.0.0 dist/GNSScope-1.0.0.apk `
  --title "GNSScope v1.0.0" `
  --notes-file CHANGELOG.md
```

## CI

`.github/workflows/android.yml` 会在 push / PR 时构建 debug APK 并上传 artifact。

## 签名密钥

发布密钥需要长期备份。丢失后无法用同一包名覆盖安装新版本。

建议保存在仓库外的安全位置：

```text
~/.android/gnsscope-release.jks
```
