# Build & Release

**English** · [简体中文](BUILD.md)

## Requirements

- JDK 17+
- Android SDK Platform 35
- Android Build Tools 36.1
- Windows / Linux / macOS

## Debug build

```powershell
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

Output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Release build

Create `keystore.properties` in the project root:

```properties
storeFile=C:/Users/<you>/.android/gnsscope-release.jks
storePassword=***
keyAlias=gnsscope
keyPassword=***
```

`keystore.properties` and `*.jks` are excluded by `.gitignore`; never commit them.

```powershell
.\gradlew.bat assembleRelease
```

Output:

```text
app/build/outputs/apk/release/app-release.apk
```

Rename it for the release:

```text
dist/GNSScope-1.0.0.apk
```

## Versioning

In `app/build.gradle`:

```gradle
versionCode 1
versionName '1.0.0'
```

- Increment `versionCode` for every release.
- Use semantic versioning for `versionName`.

## GitHub release

```powershell
git tag v1.0.0
git push origin v1.0.0
gh release create v1.0.0 dist/GNSScope-1.0.0.apk `
  --title "GNSScope v1.0.0" `
  --notes-file CHANGELOG.md
```

## CI

`.github/workflows/android.yml` builds a debug APK on push / pull request and uploads it as an artifact.

## Signing key

Back up the release keystore outside the repository. Losing it prevents future updates under the same package name.
