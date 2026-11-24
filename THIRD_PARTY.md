# Third-party material

Kitbag's own code is licensed under GPL-3.0 (`LICENSE`, Copyright (c) 2026 Kosuke Satake).

All shipped AndroidX/Kotlin libraries and data attributions will be recorded here with exact versions and licences, and displayed in Settings > About > Licences. No proprietary Google Play Services SDKs are required.

## Data sources (over the network)

| What | Where | Licence |
|---|---|---|
| [Open-Meteo](https://open-meteo.com/) | `:core` `Weather` / `:app` `weather/` | Data CC BY 4.0 (credited in the Weather screen and in Settings > About > Licences; free tier used strictly for non-commercial, ad-free, free software) |

## Shipped libraries (recorded as added in Gradle)

- Kotlin standard library, `kotlinx-coroutines`, `kotlinx-serialization` (Apache License 2.0)
- AndroidX Core, AppCompat, Lifecycle, Activity Compose, Jetpack Compose, Material 3, WorkManager, Jetpack Glance AppWidget (Apache License 2.0)
- OkHttp (Apache License 2.0)
- PDF text extraction library for grade-list import (if used, Apache-2.0 / MIT only — exact coordinate & version recorded upon adoption)

## Used to build and test, not shipped

| What | Where | Licence |
|---|---|---|
| JUnit 5 / Kotlin Test | `:core` and `:app` test targets | EPL-2.0 / Apache-2.0 |
