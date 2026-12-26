# Kitbag Android Port Specification

- **Canonical iOS Reference**: [tinylevers/Kitbag](https://github.com/tinylevers/Kitbag)
- **iOS Baseline**: **`v0.8.5`** (commit `1466144`, branch `main`, 2026-11-22, `CURRENT_PROJECT_VERSION: 20`)

## Milestones

### K1-0: Project Skeleton & Toolchain Setup
- Scaffold Gradle multi-module project matching `Mantissa-Android` & `Routeline-Android` (Gradle `9.1.0`, AGP `9.0.1`, Kotlin `2.3.20`, Compose BOM `2026.03.01`, JDK 21, `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`).
- `:core` (`kotlin("jvm")`, JUnit 5, `kotlinx-serialization-json`, `kotlinx-coroutines-core`).
- `:app` (`com.android.application`, `applicationId = "dev.kosuke.kitbag"`, `<queries>` for `dev.kosuke.routeline` & `dev.kosuke.mantissa`, EN/JA `strings.xml`, no location permission).
- Verify `./gradlew :core:test :app:assembleDebug :app:lintDebug` PASS and update `THIRD_PARTY.md`.

### K1-1: `:core` Part 1 — Timetable, Grades, GradeReport & Layout
Port from [`Sources/KitbagCore/`](https://github.com/tinylevers/Kitbag/tree/main/Sources/KitbagCore):
- `Weekday.kt`, `TimeOfDay.kt`, `LocalDate.kt`, `MonthGrid.kt`
- `Course.kt`, `Timetable.kt`, `TimetableLibrary.kt`
- `Grades.kt` (`GradeScale` + `legacyIDs` migration, `GPAMode`, `GPA.cumulative`, `GPA.earnedCredits`, what-if & target calculations)
- `GradeReport.kt` (`GradeReportParser`, `ReportedTerm.group` — invented test fixtures only, never personal data)
- `HomeLayout.kt`, `LayoutWidth.kt`, `ColumnPlacement.kt`, `Language.kt`, `AuthorApp.kt` (Android package IDs), `LegacyGuestData.kt` (optional migration compat)
- *(Deliberate omission: `Signature.swift` is iOS 7-day free-ID provisioning specific and omitted on Android.)*
- **Acceptance Gate**: Ported unit suites (`TimetableTests`, `TermTests`, `GPAOptionsTests`, `GradeScaleMigrationTests`, `GradeReportTests`, `HomeLayoutTests`, `LayoutWidthTests`, `ColumnPlacementTests`, `LanguageTests`, `AuthorAppTests`) pass 100%.

### K1-2: `:core` Part 2 — Calendar/ICS, Deadlines, Notes/Markdown, Weather, DataUse & Backup
Port from [`Sources/KitbagCore/`](https://github.com/tinylevers/Kitbag/tree/main/Sources/KitbagCore):
- `Deadline.kt`, `DeadlineAlert.kt`, `NotificationPlan.kt` (`NotificationPreferences`, `NotificationPlanner` — quiet hours, follow-ups, class reminders)
- `CalendarEvent.kt` (recurrence), `ICalendar.kt` (RFC 5545 unfolding, TZ, VTODO, RRULE), `ICSWriter.kt`, `DeadlineImport.kt`
- `Note.kt`, `Markdown.kt` (`MarkdownBlock`, `MarkdownEditing` on UTF-16 offsets)
- `Weather.kt` (`Place`, `WeatherKind` WMO codes, `Forecast`, `OpenMeteo` URLs & JSON decoding), `PlaceCandidate.kt`
- `DataUse.kt` (`DataUsage`, `DataUseSettings`, `DataUsePolicy`, `NetworkCondition`)
- `BackupArchive.kt` (streaming `.kitbag` archive wire-compatible with iOS v0.8.5, path traversal guards), `BackupNaming.kt`
- **Acceptance Gate**: Ported unit suites (`DeadlineTests`, `NotificationPlanTests`, `CalendarFileTests`, `NoteTests`, `MarkdownTests`, `WeatherTests`, `PlaceCandidateTests`, `DataUseTests`, `BackupArchiveTests`, `BackupNamingTests`) pass 100% alongside K1-1.

### K1-3: `:app` Theme/Style Engine, Today Home, Timetable (+ A4 PDF) & GPA (+ PDF Import)
- 5 Themes (`Ivory`, `Slate`, `Midnight`, `Forest`, `System`, Light/Dark) × 5 Styles (`Classic`, `Glass`, `Bento`, `Editorial`, `Compact`) via `CompositionLocal` (`ThemedCard`, `SectionHeading`).
- `HomeScreen` + `TodayView` (Stack / Bento / Editorial / Compact, pinned date header, customizable part order/visibility, `AuthorApp` tiles via `PackageManager`).
- `TimetableScreen`: A4 `TimetablePage` (`.screen` & `.paper` Compose Canvas), Android `PdfDocument` A4 export + share, zoomable viewer, term & course editors, JSON import/export.
- `GPAScreen`: cumulative GPA, per-term custom scales (`GradeScalesView`), what-if & target calculators, grade-list PDF import (Apache-2.0/MIT PDF text extractor + preview sheet).

### K1-4: `:app` Calendar/Subscriptions, Actionable Reminders, Markdown Notes & Open-Meteo Weather
- `CalendarScreen`: month page + upcoming list, deadline editor with multiple alerts, `.ics` import preview & export, Canvas/Google calendar subscription (secret URLs encrypted via Android Keystore AES-GCM, ephemeral cache-free OkHttp requests routed through `DataUseStore`).
- Reminders: `AlarmManager` / `WorkManager` + `NotificationCompat` with **Done / Snooze 1h / Tomorrow** (Android shows at most three actions) `BroadcastReceiver` actions + "Scheduled on this device" inspector.
- `NotesScreen`: live-styled Markdown editor safe for Japanese IME composition, scrolling format toolbar above keyboard, Photo Picker + SAF file attachments, search/pin/course filter.
- `WeatherScreen` & `WeatherDetail`: Open-Meteo fetch + `weather-v3.json` cache via `DataUseStore`, day strip, draggable Compose Canvas hourly chart, 12-measure hourly table, metric detail view, named place picker (no location permission), Open-Meteo CC BY 4.0 credit.

### K1-5: `:app` Backup & SAF Auto-Backup, Glance Widgets, Settings, Tablet Layout, Localization & AVD Verification
- `BackupManager`: export/restore `.kitbag` archives via SAF & file-open intent (with pre-restore safety snapshot), daily auto-backup into user-picked SAF folder (`OpenDocumentTree` + `WorkManager`, pruning to newest 10).
- **Jetpack Glance Home Widgets**: Timetable widget (next class / day list / week) & Deadlines widget (with one-tap Done toggle).
- `SettingsScreen`: theme/style picker, Today & tools order/visibility, notification preferences, `DataUseView`, in-app EN/JA language switcher (`AppCompatDelegate.setApplicationLocales`), About & Licences (`GPL-3.0` + Open-Meteo CC BY 4.0 + library licences).
- Adaptive tablet layout (`LayoutWidth` / `ColumnPlacement`), TalkBack accessibility audit, EN/JA 100% key parity, `medium_phone` AVD full verification (Light/Dark, EN→JA, all core tools, zero crashes in `logcat`).
