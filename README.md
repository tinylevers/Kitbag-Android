# Kitbag (Android)

An Android app (Kotlin + Jetpack Compose) that gathers a student's everyday tools behind a Today screen: Timetable (with A4 PDF export), GPA & custom grading scales, Calendar & Deadlines (with `.ics` import/export, calendar subscriptions, and actionable reminders), live-formatted Markdown Notes (with photos and files), Open-Meteo Weather, `.kitbag` backups, Home Screen Widgets, and quick-launch links to the author's other apps (`Routeline`, `Mantissa`).

> **Status: In development.** Porting from the canonical iOS app ([`tinylevers/Kitbag`](https://github.com/tinylevers/Kitbag)).
>
> **iOS Baseline:** `v0.8.5` (commit `1466144`, `main`, 2026-11-22, `CURRENT_PROJECT_VERSION: 20`).

## Privacy

No account, no analytics, no advertising, no location permission, and no server of its own. All timetables, deadlines, notes, and grades stay on your device. Network access is used only for Open-Meteo weather (by chosen place name), place name search, and calendar URLs you explicitly subscribe to (stored encrypted via Android Keystore). See [`PRIVACY.md`](PRIVACY.md).

## Backups and the iOS app

A `.kitbag` backup made on Android restores on Android. A backup made by the iOS app can be restored on Android, but the
iOS app cannot open a backup made on Android. Kitbag does not use Google's cloud backup, so make a `.kitbag` backup (or
turn on the daily one) before changing phones.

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
