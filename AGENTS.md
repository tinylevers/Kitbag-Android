# Kitbag (Android)

Native Android port (Kotlin + Jetpack Compose) of Kitbag: a student's everyday tools behind a customizable Today screen (Timetable + A4 PDF export, GPA + grade-list import, Calendar/Deadlines + `.ics` + subscriptions + actionable notifications, live Markdown Notes + attachments, Open-Meteo Weather, `.kitbag` backups, Home Widgets, 5 themes × 5 styles, and quick-launch tiles for `Routeline` and `Mantissa`).

Workspace rules live in `~/Developer/AGENTS.md`; this file adds project-specific rules.

## iOS Baseline & Coordination

- **Canonical iOS reference**: `../../iOS/Kitbag/` (label `K-0057`; read-only — never edit files in the iOS repository).
- **iOS Baseline**: **`v0.8.5`** (commit `1466144`, branch `main`, 2026-11-22, `CURRENT_PROJECT_VERSION: 20`). Record any later iOS sync commit here and in `README.md` whenever updated.
- **Planning & Coordinator thread**: Antigravity conversation `e8f50de9-37d9-4831-8a0a-5358b1a32472`. Report milestone completion, blockers, or architectural changes back to the coordinator thread.
- **Detailed port roadmap**: [`docs/android-port-spec.md`](docs/android-port-spec.md).

## Technical Context

- **Application ID / Namespace**: `dev.kosuke.kitbag`
- **Licence**: GPL-3.0 (`Copyright (c) 2026 Kosuke Satake`). Keep the app free of proprietary Google Play Services SDKs and free of any location permission (`ACCESS_*_LOCATION` must NOT be declared).
- **Toolchain**: Align with `Mantissa-Android` & `Routeline-Android` — JDK 21, Gradle `9.1.0`, AGP `9.0.1`, Kotlin `2.3.20`, Compose BOM `2026.03.01`, `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`, `android` CLI (`~/.local/bin/android`), AVD `medium_phone`.
- **Module architecture**:
  - `:core` — Pure Kotlin/JVM library (`kotlin("jvm")`, zero Android SDK dependencies) porting `Sources/KitbagCore/` (Timetable, Grades & GradeReport, Calendar/ICalendar/ICSWriter/Deadlines/NotificationPlan, Notes/Markdown, Weather/OpenMeteo/PlaceCandidate, DataUse, BackupArchive/BackupNaming, HomeLayout/LayoutWidth/ColumnPlacement, Language, AuthorApp).
  - `:app` — Android Jetpack Compose + Material 3 + Jetpack Glance AppWidgets (`dev.kosuke.kitbag.*`).
- **Deliberate Android platform adaptations (vs iOS v0.8.5)**:
  - **No 7-day signing / provisioning expiry UI**: `Signature.swift` is an iOS free-Apple-ID sideloading concept and is not applicable on Android. Omit the signing-expiry footer and signing reminders from Android UI.
  - **Companion apps (`AuthorApp`)**: Follows iOS v0.8.5's standalone-app architecture (no embedded guests!). Declare `<queries>` strictly for `dev.kosuke.routeline` and `dev.kosuke.mantissa` and launch via `PackageManager.getLaunchIntentForPackage`.
  - **Keychain -> Android Keystore**: Store calendar subscription secret URLs encrypted via Android Keystore AES-GCM (never plaintext, never included in `.kitbag` backups).
  - **File/Photo access**: Use Android system Photo Picker & Storage Access Framework (`OpenDocument`, `CreateDocument`, `OpenDocumentTree` with persistable URI permissions for the daily backup folder).
  - **Wire compatibility**: `.kitbag` archive format (`BackupArchive`), `timetables.json`, `deadlines.json`, `notes.json`, and `weather-v3.json` schemas should remain compatible with iOS v0.8.5 where practical so backups can transfer across devices.
  - **Personal data hygiene**: Never commit personal university timetables, real grade reports, or calendar secret URLs (`Local/` is git-ignored). Use invented test data only.

## Verification & Harness Policy

- Run implementation tasks inside `closed-loop-harness` (`~/Developer/Projects/Software/ai-tools/agy-harness/agy_harness.py` with `--auto-mode` and `--parent-id` session isolation) using the model policy in `models_config.json`.
- Protect test suites with `--protect` during harness runs so workers cannot weaken assertions.
- UI verification uses `compose-preview` and `android-device-hub` / `android layout` / `android screen` on `medium_phone`.

## Commands

- Core unit tests: `./gradlew :core:test`
- App unit tests: `./gradlew :app:testDebugUnitTest`
- Full debug build & lint: `./gradlew :app:assembleDebug :app:lintDebug`
- Launch on emulator: `android emulator start medium_phone` then `android run`

## Definition of Done

- All ported `KitbagCore` suites pass 100% on JVM (API 26 compatible, zero Android SDK imports in `:core`).
- All 5 themes × 5 styles, Today, Timetable (including A4 PDF export), GPA (including grade-list PDF import), Calendar/ICS/Subscriptions/Notification actions, Markdown Notes (safe with Japanese IME composition), Open-Meteo Weather, `.kitbag` Backup/Restore, Glance Widgets, and EN/JA in-app localization work end-to-end.
- No location permission declared; no Google Play Services dependency; Open-Meteo CC BY 4.0 and GPL-3.0 credited in-app.
- Verified on `medium_phone` AVD (Light/Dark, EN/JA, zero crashes in `logcat`).
- Never commit local home-directory absolute paths, personal emails, `.label.toml`, `Local/`, or build caches. Keep `push-guard` hook active.
