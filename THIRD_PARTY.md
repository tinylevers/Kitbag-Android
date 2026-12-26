# Third-party material

Kitbag's own code is licensed under GPL-3.0 (`LICENSE`, Copyright (c) 2026 Kosuke Satake).

All shipped AndroidX/Kotlin libraries and data attributions are recorded here with exact versions and licences, and displayed in Settings > About > Licences. No proprietary Google Play Services SDKs are used.

## Data sources (over the network)

| What | Where | Licence |
|---|---|---|
| [Open-Meteo](https://open-meteo.com/) | `:core` `Weather` / `:app` `weather/` | Data CC BY 4.0 (credited in the Weather screen and in Settings > About > Licences; free tier used strictly for non-commercial, ad-free, free software) |

## Core library (`:core`)

| Component | Artifact | Version | Licence |
|---|---|---|---|
| Kotlin Standard Library | `org.jetbrains.kotlin:kotlin-stdlib` | `2.3.20` | Apache-2.0 |
| Kotlinx Coroutines Core | `org.jetbrains.kotlinx:kotlinx-coroutines-core` | `1.11.0` | Apache-2.0 |
| Kotlinx Serialization JSON | `org.jetbrains.kotlinx:kotlinx-serialization-json` | `1.11.0` | Apache-2.0 |

## Android app (`:app`)

| Component | Artifact | Version | Licence |
|---|---|---|---|
| Kotlinx Coroutines Android | `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `1.11.0` | Apache-2.0 |
| AndroidX Core KTX | `androidx.core:core-ktx` | `1.18.0` | Apache-2.0 |
| AndroidX AppCompat | `androidx.appcompat:appcompat` | `1.8.0` | Apache-2.0 |
| AndroidX Activity Compose | `androidx.activity:activity-compose` | `1.13.0` | Apache-2.0 |
| AndroidX Lifecycle Runtime / Compose / ViewModel | `androidx.lifecycle:lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose` | `2.10.0` | Apache-2.0 |
| Jetpack Compose BOM | `androidx.compose:compose-bom` (`ui`, `ui-tooling-preview`, `material3`, `material-icons-extended`) | `2026.03.01` | Apache-2.0 |
| AndroidX DocumentFile (SAF backup folder access) | `androidx.documentfile:documentfile` | `1.0.1` | Apache-2.0 |
| Jetpack Glance AppWidget & Material 3 (Home Screen widgets) | `androidx.glance:glance-appwidget`, `androidx.glance:glance-material3` | `1.1.1` | Apache-2.0 |
| AndroidX WorkManager (scheduled daily backups) | `androidx.work:work-runtime-ktx` | `2.12.0` | Apache-2.0 |
| OkHttp (ephemeral diskless HTTP client) | `com.squareup.okhttp3:okhttp` | `4.12.0` | Apache-2.0 |
| Okio (transitive via OkHttp) | `com.squareup.okio:okio` | `3.6.0` | Apache-2.0 |
| PDFBox-Android (grade-list PDF text extraction) | `com.tom-roush:pdfbox-android` | `2.0.27.0` | Apache-2.0 |
| Bouncy Castle Provider (transitive via PDFBox-Android) | `org.bouncycastle:bcprov-jdk15to18` | `1.72` | MIT |
| Bouncy Castle PKIX (transitive via PDFBox-Android) | `org.bouncycastle:bcpkix-jdk15to18` | `1.72` | MIT |
| Bouncy Castle ASN.1/Util (transitive via PDFBox-Android) | `org.bouncycastle:bcutil-jdk15to18` | `1.72` | MIT |

## Used to build and test, not shipped

| What | Where / Artifact | Version | Licence |
|---|---|---|---|
| Gradle Wrapper | `gradle/wrapper/` | `9.1.0` | Apache-2.0 |
| Android Gradle Plugin | `com.android.application` | `9.0.1` | Apache-2.0 |
| Kotlin Gradle Plugins | `org.jetbrains.kotlin.jvm`, `org.jetbrains.kotlin.plugin.serialization`, `org.jetbrains.kotlin.plugin.compose` | `2.3.20` | Apache-2.0 |
| Jetpack Compose UI Tooling (debug only) | `androidx.compose.ui:ui-tooling` | via Compose BOM `2026.03.01` | Apache-2.0 |
| Kotlinx Coroutines Test | `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.11.0` | Apache-2.0 |
| JUnit 5 (Jupiter & Platform Launcher) | `org.junit.jupiter:junit-jupiter`, `org.junit.platform:junit-platform-launcher` | `5.11.4` / `1.11.4` | EPL-2.0 |
