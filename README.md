# ZCode Remote

An Android full-screen embedded browser for ZCode Web Remote Control. Tapping the icon opens the remote page directly; there is no app chrome.

## Features

- Opens `https://zcode.z.ai/remote/v4?app_version=4.0.0` directly, full screen
- Login and OAuth happen inside the embedded WebView; cookies persist
- Supports `zcode://remote` and `https://zcode.z.ai/remote` deep links
- Tablet-friendly layout
- In-app update check against GitHub Releases

## Build

Requirements: JDK 17+, Android SDK 36, Android SDK Build-Tools 36.1.0.

```sh
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Release / update channel

The app checks the latest release of `Key-rs/zcode-remote` on GitHub. A release must contain:

- `zcode-<version>.apk`
- `zcode-<version>.apk.sha256` (sha256 followed by the file name)

Example:

```sh
./gradlew :app:assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk zcode-1.1.apk
sha256sum zcode-1.1.apk > zcode-1.1.apk.sha256
gh release create v1.1 zcode-1.1.apk zcode-1.1.apk.sha256 --title "ZCode Remote v1.1"
```

Bump `versionCode` and `versionName` in `app/build.gradle.kts` before each release. The APK must be signed with the same key as the installed app.
