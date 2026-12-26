# Third-party material

Kitbag's own code is licensed under GPL-3.0 (`LICENSE`, Copyright (c) 2026 Kosuke Satake).

All shipped libraries and data attributions are recorded here with exact versions and licences, and listed in Settings > About. No proprietary Google Play Services SDKs are used.

## Data sources (over the network)

| What | Where | Licence |
|---|---|---|
| [Open-Meteo](https://open-meteo.com/) | `:core` `Weather` / `:app` `weather/` | Data CC BY 4.0 (credited in the Weather screen and in Settings > About > Licences; free tier used strictly for non-commercial, ad-free, free software) |

## Shipped libraries

Everything in `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`, without version alignment
(BOM) entries and the platform variants of multiplatform artifacts.

| Component | Artifacts | Version | Licence |
|---|---|---|---|
| AndroidX activity | `androidx.activity`: `activity`, `activity-compose`, `activity-ktx` | `1.13.0` | Apache-2.0 |
| AndroidX annotation | `androidx.annotation`: `annotation-experimental` | `1.4.1` | Apache-2.0 |
| AndroidX annotation | `androidx.annotation`: `annotation` | `1.9.1` | Apache-2.0 |
| AndroidX appcompat | `androidx.appcompat`: `appcompat`, `appcompat-resources` | `1.8.0` | Apache-2.0 |
| AndroidX arch.core | `androidx.arch.core`: `core-common`, `core-runtime` | `2.2.0` | Apache-2.0 |
| AndroidX autofill | `androidx.autofill`: `autofill` | `1.0.0` | Apache-2.0 |
| AndroidX collection | `androidx.collection`: `collection`, `collection-ktx` | `1.5.0` | Apache-2.0 |
| AndroidX compose.animation | `androidx.compose.animation`: `animation`, `animation-core` | `1.10.6` | Apache-2.0 |
| AndroidX compose.foundation | `androidx.compose.foundation`: `foundation`, `foundation-layout` | `1.10.6` | Apache-2.0 |
| AndroidX compose.material | `androidx.compose.material`: `material-ripple` | `1.10.6` | Apache-2.0 |
| AndroidX compose.material | `androidx.compose.material`: `material-icons-core`, `material-icons-extended` | `1.7.8` | Apache-2.0 |
| AndroidX compose.material3 | `androidx.compose.material3`: `material3` | `1.4.0` | Apache-2.0 |
| AndroidX compose.runtime | `androidx.compose.runtime`: `runtime`, `runtime-annotation`, `runtime-retain`, `runtime-saveable` | `1.10.6` | Apache-2.0 |
| AndroidX compose.ui | `androidx.compose.ui`: `ui`, `ui-geometry`, `ui-graphics`, `ui-text`, `ui-tooling-preview`, `ui-unit`, `ui-util` | `1.10.6` | Apache-2.0 |
| AndroidX concurrent | `androidx.concurrent`: `concurrent-futures`, `concurrent-futures-ktx` | `1.1.0` | Apache-2.0 |
| AndroidX core | `androidx.core`: `core-viewtree` | `1.0.0` | Apache-2.0 |
| AndroidX core | `androidx.core`: `core-remoteviews` | `1.1.0` | Apache-2.0 |
| AndroidX core | `androidx.core`: `core`, `core-ktx` | `1.18.0` | Apache-2.0 |
| AndroidX cursoradapter | `androidx.cursoradapter`: `cursoradapter` | `1.0.0` | Apache-2.0 |
| AndroidX customview | `androidx.customview`: `customview`, `customview-poolingcontainer` | `1.0.0` | Apache-2.0 |
| AndroidX datastore | `androidx.datastore`: `datastore`, `datastore-core`, `datastore-preferences` | `1.0.0` | Apache-2.0 |
| AndroidX datastore | `androidx.datastore`: `datastore-preferences-core` | `1.0.0` | Apache-2.0, BSD-3-Clause |
| AndroidX documentfile | `androidx.documentfile`: `documentfile` | `1.0.1` | Apache-2.0 |
| AndroidX drawerlayout | `androidx.drawerlayout`: `drawerlayout` | `1.0.0` | Apache-2.0 |
| AndroidX dynamicanimation | `androidx.dynamicanimation`: `dynamicanimation` | `1.0.0` | Apache-2.0 |
| AndroidX emoji2 | `androidx.emoji2`: `emoji2`, `emoji2-views-helper` | `1.4.0` | Apache-2.0 |
| AndroidX fragment | `androidx.fragment`: `fragment` | `1.5.4` | Apache-2.0 |
| AndroidX glance | `androidx.glance`: `glance`, `glance-appwidget`, `glance-appwidget-proto`, `glance-material3` | `1.1.1` | Apache-2.0 |
| AndroidX glance | `androidx.glance`: `glance-appwidget-external-protobuf` | `1.1.1` | BSD-3-Clause |
| AndroidX graphics | `androidx.graphics`: `graphics-path` | `1.0.1` | Apache-2.0 |
| AndroidX interpolator | `androidx.interpolator`: `interpolator` | `1.0.0` | Apache-2.0 |
| AndroidX legacy | `androidx.legacy`: `legacy-support-core-utils` | `1.0.0` | Apache-2.0 |
| AndroidX lifecycle | `androidx.lifecycle`: `lifecycle-common`, `lifecycle-common-java8`, `lifecycle-livedata`, `lifecycle-livedata-core`, `lifecycle-livedata-core-ktx`, `lifecycle-process`, `lifecycle-runtime`, `lifecycle-runtime-compose`, `lifecycle-runtime-ktx`, `lifecycle-service`, `lifecycle-viewmodel`, `lifecycle-viewmodel-compose`, `lifecycle-viewmodel-ktx`, `lifecycle-viewmodel-savedstate` | `2.10.0` | Apache-2.0 |
| AndroidX loader | `androidx.loader`: `loader` | `1.0.0` | Apache-2.0 |
| AndroidX localbroadcastmanager | `androidx.localbroadcastmanager`: `localbroadcastmanager` | `1.0.0` | Apache-2.0 |
| AndroidX navigationevent | `androidx.navigationevent`: `navigationevent`, `navigationevent-compose` | `1.0.0` | Apache-2.0 |
| AndroidX print | `androidx.print`: `print` | `1.0.0` | Apache-2.0 |
| AndroidX profileinstaller | `androidx.profileinstaller`: `profileinstaller` | `1.4.0` | Apache-2.0 |
| AndroidX resourceinspection | `androidx.resourceinspection`: `resourceinspection-annotation` | `1.0.1` | Apache-2.0 |
| AndroidX room | `androidx.room`: `room-common`, `room-runtime` | `2.7.0` | Apache-2.0 |
| AndroidX savedstate | `androidx.savedstate`: `savedstate`, `savedstate-compose`, `savedstate-ktx` | `1.4.0` | Apache-2.0 |
| AndroidX sqlite | `androidx.sqlite`: `sqlite`, `sqlite-framework` | `2.5.0` | Apache-2.0 |
| AndroidX startup | `androidx.startup`: `startup-runtime` | `1.1.1` | Apache-2.0 |
| AndroidX tracing | `androidx.tracing`: `tracing`, `tracing-ktx` | `1.2.0` | Apache-2.0 |
| AndroidX transition | `androidx.transition`: `transition` | `1.6.0` | Apache-2.0 |
| AndroidX vectordrawable | `androidx.vectordrawable`: `vectordrawable`, `vectordrawable-animated` | `1.1.0` | Apache-2.0 |
| AndroidX versionedparcelable | `androidx.versionedparcelable`: `versionedparcelable` | `1.1.1` | Apache-2.0 |
| AndroidX viewpager | `androidx.viewpager`: `viewpager` | `1.0.0` | Apache-2.0 |
| AndroidX window | `androidx.window`: `window`, `window-core` | `1.5.0` | Apache-2.0 |
| AndroidX work | `androidx.work`: `work-runtime`, `work-runtime-ktx` | `2.12.0` | Apache-2.0 |
| Guava ListenableFuture | `com.google.guava`: `listenablefuture` | `1.0` | Apache-2.0 |
| OkHttp | `com.squareup.okhttp3`: `okhttp` | `4.12.0` | Apache-2.0, MPL-2.0 |
| Okio | `com.squareup.okio`: `okio` | `3.6.0` | Apache-2.0 |
| PDFBox-Android | `com.tom-roush`: `pdfbox-android` | `2.0.27.0` | Apache-2.0 |
| Bouncy Castle | `org.bouncycastle`: `bcpkix-jdk15to18`, `bcprov-jdk15to18`, `bcutil-jdk15to18` | `1.72` | MIT |
| JetBrains Annotations | `org.jetbrains`: `annotations` | `23.0.0` | Apache-2.0 |
| Kotlin Standard Library | `org.jetbrains.kotlin`: `kotlin-stdlib-jdk7`, `kotlin-stdlib-jdk8` | `1.9.10` | Apache-2.0 |
| Kotlin Standard Library | `org.jetbrains.kotlin`: `kotlin-stdlib` | `2.3.20` | Apache-2.0 |
| Kotlin Coroutines and Serialization | `org.jetbrains.kotlinx`: `kotlinx-coroutines-android`, `kotlinx-coroutines-core`, `kotlinx-serialization-core`, `kotlinx-serialization-json` | `1.11.0` | Apache-2.0 |
| JSpecify | `org.jspecify`: `jspecify` | `1.0.0` | Apache-2.0 |

## Material bundled inside libraries

| What | Inside | Licence |
|---|---|---|
| Protocol Buffers Java Lite (repackaged) | `datastore-preferences-core`, `glance-appwidget-external-protobuf` | BSD-3-Clause |
| Public Suffix List | `okhttp` | MPL-2.0 |
| Liberation Sans font | `pdfbox-android` | SIL OFL 1.1 |
| Adobe CMaps and glyph lists | `pdfbox-android` | BSD-3-Clause |
| Adobe Core 14 font metrics | `pdfbox-android` | Adobe AFM licence |
| Unicode data files | `pdfbox-android` | Unicode data files licence |

The licence texts ship in `app/src/main/assets/licenses/` and can be read in Settings > About.

## Used to build and test, not shipped

| What | Where / Artifact | Version | Licence |
|---|---|---|---|
| Gradle Wrapper | `gradle/wrapper/` | `9.1.0` | Apache-2.0 |
| Android Gradle Plugin | `com.android.application` | `9.0.1` | Apache-2.0 |
| Kotlin Gradle Plugins | `org.jetbrains.kotlin.jvm`, `org.jetbrains.kotlin.plugin.serialization`, `org.jetbrains.kotlin.plugin.compose` | `2.3.20` | Apache-2.0 |
| Jetpack Compose UI Tooling (debug only) | `androidx.compose.ui:ui-tooling` | via Compose BOM `2026.03.01` | Apache-2.0 |
| Kotlinx Coroutines Test | `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.11.0` | Apache-2.0 |
| JUnit 5 (Jupiter & Platform Launcher) | `org.junit.jupiter:junit-jupiter`, `org.junit.platform:junit-platform-launcher` | `5.11.4` / `1.11.4` | EPL-2.0 |
