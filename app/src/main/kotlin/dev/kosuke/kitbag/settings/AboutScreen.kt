package dev.kosuke.kitbag.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * External web links for the Android app shown on the About screen.
 */
object AboutLinks {
    const val SOURCE_CODE = "https://github.com/tinylevers/Kitbag-Android"
    const val PRIVACY_POLICY = "https://github.com/tinylevers/Kitbag-Android/blob/main/PRIVACY.md"
    const val SUPPORT = "https://github.com/tinylevers/Kitbag-Android/issues"
}

/**
 * Shipped third-party dependency metadata displayed in About & Licences.
 */
data class LibraryLicense(
    val name: String,
    val artifact: String,
    val version: String,
    val license: String,
)

/**
 * Complete list of shipped Kotlin/AndroidX/third-party libraries matching `THIRD_PARTY.md`.
 * Zero proprietary Google Play Services or Firebase SDKs are shipped.
 */
object ThirdPartyLicenses {
    val libraries: List<LibraryLicense> = listOf(
        LibraryLicense(
            name = "Kotlin Standard Library",
            artifact = "org.jetbrains.kotlin:kotlin-stdlib",
            version = "2.3.20",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Kotlinx Coroutines Core",
            artifact = "org.jetbrains.kotlinx:kotlinx-coroutines-core",
            version = "1.11.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Kotlinx Coroutines Android",
            artifact = "org.jetbrains.kotlinx:kotlinx-coroutines-android",
            version = "1.11.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Kotlinx Serialization JSON",
            artifact = "org.jetbrains.kotlinx:kotlinx-serialization-json",
            version = "1.11.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX Core KTX",
            artifact = "androidx.core:core-ktx",
            version = "1.18.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX AppCompat",
            artifact = "androidx.appcompat:appcompat",
            version = "1.8.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX Activity Compose",
            artifact = "androidx.activity:activity-compose",
            version = "1.13.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX Lifecycle Runtime / Compose / ViewModel",
            artifact = "androidx.lifecycle:lifecycle-runtime-ktx / lifecycle-runtime-compose / lifecycle-viewmodel-compose",
            version = "2.10.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Jetpack Compose BOM",
            artifact = "androidx.compose:compose-bom (ui, ui-tooling-preview, material3, material-icons-extended)",
            version = "2026.03.01",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX DocumentFile",
            artifact = "androidx.documentfile:documentfile",
            version = "1.0.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Jetpack Glance AppWidget",
            artifact = "androidx.glance:glance-appwidget",
            version = "1.1.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Jetpack Glance Material 3",
            artifact = "androidx.glance:glance-material3",
            version = "1.1.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX WorkManager",
            artifact = "androidx.work:work-runtime-ktx",
            version = "2.12.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "OkHttp",
            artifact = "com.squareup.okhttp3:okhttp",
            version = "4.12.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Okio",
            artifact = "com.squareup.okio:okio",
            version = "3.6.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "PDFBox-Android",
            artifact = "com.tom-roush:pdfbox-android",
            version = "2.0.27.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Bouncy Castle Provider",
            artifact = "org.bouncycastle:bcprov-jdk15to18",
            version = "1.72",
            license = "MIT",
        ),
        LibraryLicense(
            name = "Bouncy Castle PKIX",
            artifact = "org.bouncycastle:bcpkix-jdk15to18",
            version = "1.72",
            license = "MIT",
        ),
        LibraryLicense(
            name = "Bouncy Castle ASN.1/Util",
            artifact = "org.bouncycastle:bcutil-jdk15to18",
            version = "1.72",
            license = "MIT",
        ),
    )
}

/**
 * Displays Kitbag version, privacy commitment, GPL-3.0 licence with expandable full text from
 * `assets/LICENSE`, Open-Meteo CC BY 4.0 attribution, and open-source library licences.
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current

    var showFullLicense by rememberSaveable { mutableStateOf(false) }
    var licenseText by remember { mutableStateOf<String?>(null) }

    val appVersion = remember(context) { readAppVersionName(context) }

    BackHandler(onBack = onBack)

    LaunchedEffect(showFullLicense) {
        if (showFullLicense && licenseText == null) {
            licenseText = withContext(Dispatchers.IO) {
                try {
                    context.assets.open("LICENSE").bufferedReader(Charsets.UTF_8).use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 68.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = colors.ink,
                )
            }
            Text(
                text = stringResource(R.string.about_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = titleFont),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // App identity card
                ThemedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF2B4180), Color(0xFF0E1738)),
                                    ),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier.size(64.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = titleFont),
                                color = colors.ink,
                            )
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary,
                            )
                            Text(
                                text = stringResource(R.string.about_version_fmt, appVersion),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkMuted,
                            )
                            Text(
                                text = stringResource(R.string.about_copyright),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted,
                            )
                        }
                    }
                }

                // Links
                SectionHeading(title = stringResource(R.string.about_links_heading))
                ThemedCard {
                    Column {
                        AboutLinkRow(
                            label = stringResource(R.string.about_source_code),
                            onClick = { openExternalUrl(context, AboutLinks.SOURCE_CODE) },
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        AboutLinkRow(
                            label = stringResource(R.string.about_privacy_policy),
                            onClick = { openExternalUrl(context, AboutLinks.PRIVACY_POLICY) },
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        AboutLinkRow(
                            label = stringResource(R.string.about_support),
                            onClick = { openExternalUrl(context, AboutLinks.SUPPORT) },
                        )
                    }
                }

                // Privacy
                SectionHeading(title = stringResource(R.string.about_privacy_heading))
                ThemedCard {
                    Text(
                        text = stringResource(R.string.about_privacy_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                }

                // GPL-3.0 Licence
                SectionHeading(title = stringResource(R.string.about_license_heading))
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.about_license_summary),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                        TextButton(onClick = { showFullLicense = !showFullLicense }) {
                            Text(
                                text = stringResource(
                                    if (showFullLicense) R.string.about_license_hide_full else R.string.about_license_show_full,
                                ),
                            )
                        }
                        if (showFullLicense) {
                            val text = licenseText
                            if (text != null) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.inkSecondary,
                                )
                            }
                        }
                    }
                }

                // Data Sources (Open-Meteo)
                SectionHeading(title = stringResource(R.string.about_data_heading))
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.about_open_meteo_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                            )
                            Surface(
                                color = colors.accentSoft,
                                contentColor = colors.accent,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.weather_credit_cc_by),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.about_open_meteo_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                }

                // Open-Source Libraries
                SectionHeading(title = stringResource(R.string.about_libraries_heading))
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThirdPartyLicenses.libraries.forEachIndexed { index, lib ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = lib.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = "${lib.artifact} (${lib.version})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkSecondary,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = colors.surfaceElevated,
                                    contentColor = colors.inkSecondary,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = lib.license,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (index < ThirdPartyLicenses.libraries.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.ruleStrong)
                        Text(
                            text = stringResource(R.string.about_libraries_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkMuted,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AboutLinkRow(
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No browser installed to handle the link.
    }
}

private fun readAppVersionName(context: Context): String = try {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, 0)
    }
    info.versionName?.takeIf { it.isNotBlank() } ?: "0.1.1"
} catch (_: Exception) {
    "0.1.1"
}
