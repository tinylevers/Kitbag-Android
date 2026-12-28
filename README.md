# Kitbag (Android)

An Android app (Kotlin + Jetpack Compose) that gathers a student's everyday tools behind a Today screen: Timetable (with A4 PDF export), GPA & custom grading scales, Calendar & Deadlines (with `.ics` import/export, calendar subscriptions, and actionable reminders), live-formatted Markdown Notes (with photos and files), Open-Meteo Weather, `.kitbag` backups, Home Screen Widgets, and quick-launch links to the author's other apps (`Routeline`, `Mantissa`).

> **Status: early releases.** Ported from the iOS app ([`tinylevers/Kitbag`](https://github.com/tinylevers/Kitbag)).
> Checked on an Android 16 emulator only, not yet on a physical phone or an older Android version.
>
> **iOS Baseline:** `v0.8.5` (commit `1466144`, `main`, 2026-11-22, `CURRENT_PROJECT_VERSION: 20`).

## Install

Kitbag runs on Android 8.0 or newer. It is not on an app store; install the APK from GitHub.

1. Download the `.apk` file from the [latest release](https://github.com/tinylevers/Kitbag-Android/releases/latest).
2. To check the download, compare its SHA-256 with the one in the release notes: `shasum -a 256 <file>` on macOS,
   `sha256sum <file>` on Linux.
3. Open the file on the phone. The first time, Android asks you to let the app that opened it (the browser or the file
   manager) install unknown apps. Allow it, then install.

To update, install the newer APK over the old one; your data stays. Uninstalling deletes it, so make a backup
(Settings > Backups) before you do.

## Privacy

No account, no analytics, no advertising, no location permission, and no server of its own. All timetables, deadlines, notes, and grades stay on your device. Network access is used only for Open-Meteo weather (by chosen place name), place name search, and calendar URLs you explicitly subscribe to (stored encrypted via Android Keystore). See [`PRIVACY.md`](PRIVACY.md).

## Data and the iOS app

Data moves both ways between the two apps: `.kitbag` backups, a term's JSON file, the deadlines as JSON or `.ics`, and
the classes as `.ics` are written in the same form. Calendar subscription addresses are not in a backup on either
platform. Kitbag does not use Google's cloud backup, so make a `.kitbag` backup (or turn on the daily one) before
changing phones.

`tools/ios-interop/run.sh <Kitbag iOS checkout>` checks this on a Mac: it compiles the iOS app's own reading and writing
code, writes the fixtures the Android tests read, and reads back what Android writes.

Where the app differs from the iOS app, and why, is in [`docs/differences-from-ios.md`](docs/differences-from-ios.md).

## Build and test

Requires JDK 21 and the Android SDK (`ANDROID_HOME`).

```bash
./gradlew :core:test               # Pure Kotlin/JVM KitbagCore unit tests
./gradlew :app:testDebugUnitTest   # Android app unit tests
./gradlew :app:assembleDebug :app:lintDebug  # Debug APK build & lint
./gradlew :app:assembleRelease     # R8-shrunk release APK build
```

## Licence

GPL-3.0, Copyright (c) 2026 Kosuke Satake ([`LICENSE`](LICENSE)). Third-party libraries and data attributions (Open-Meteo CC BY 4.0) are documented in [`THIRD_PARTY.md`](THIRD_PARTY.md).

Built with AI assistance; design, review, and verification are by Kosuke Satake.
