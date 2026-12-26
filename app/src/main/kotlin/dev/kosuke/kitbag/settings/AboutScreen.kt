package dev.kosuke.kitbag.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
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
import dev.kosuke.kitbag.BuildConfig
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

/** A licence or notice that must travel with the APK, stored under `assets/`. */
data class LicenceText(
    @param:StringRes val titleRes: Int,
    val asset: String,
)

/** The texts for what ships besides Kitbag's own GPL-3.0 code. */
object LicenceTexts {
    val all: List<LicenceText> = listOf(
        LicenceText(R.string.licence_apache, "licenses/apache-2.0.txt"),
        LicenceText(R.string.licence_bouncy_castle, "licenses/bouncy-castle.txt"),
        LicenceText(R.string.licence_protobuf, "licenses/protobuf.txt"),
        LicenceText(R.string.licence_pdfbox, "licenses/pdfbox.txt"),
        LicenceText(R.string.licence_liberation, "licenses/liberation-fonts.txt"),
        LicenceText(R.string.licence_unicode, "licenses/unicode.txt"),
        LicenceText(R.string.licence_mpl, "licenses/mpl-2.0.txt"),
    )
}

/**
 * Every library in the release runtime classpath, matching `THIRD_PARTY.md`. Version alignment (BOM) entries
 * and the platform variants of multiplatform artifacts are left out.
 * Zero proprietary Google Play Services or Firebase SDKs are shipped.
 */
object ThirdPartyLicenses {
    val libraries: List<LibraryLicense> = listOf(
        LibraryLicense(
            name = "AndroidX activity",
            artifact = "androidx.activity: activity, activity-compose, activity-ktx",
            version = "1.13.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX annotation",
            artifact = "androidx.annotation: annotation-experimental",
            version = "1.4.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX annotation",
            artifact = "androidx.annotation: annotation",
            version = "1.9.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX appcompat",
            artifact = "androidx.appcompat: appcompat, appcompat-resources",
            version = "1.8.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX arch.core",
            artifact = "androidx.arch.core: core-common, core-runtime",
            version = "2.2.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX autofill",
            artifact = "androidx.autofill: autofill",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX collection",
            artifact = "androidx.collection: collection, collection-ktx",
            version = "1.5.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX compose.animation",
            artifact = "androidx.compose.animation: animation, animation-core",
            version = "1.10.6",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX compose.foundation",
            artifact = "androidx.compose.foundation: foundation, foundation-layout",
            version = "1.10.6",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX compose.material",
            artifact = "androidx.compose.material: material-ripple",
            version = "1.10.6",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX compose.material",
            artifact = "androidx.compose.material: material-icons-core, material-icons-extended",
            version = "1.7.8",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX compose.material3",
            artifact = "androidx.compose.material3: material3",
            version = "1.4.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX compose.runtime",
            artifact = "androidx.compose.runtime: runtime, runtime-annotation, runtime-retain, runtime-saveable",
            version = "1.10.6",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX compose.ui",
            artifact = "androidx.compose.ui: ui, ui-geometry, ui-graphics, ui-text, ui-tooling-preview, ui-unit, ui-util",
            version = "1.10.6",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX concurrent",
            artifact = "androidx.concurrent: concurrent-futures, concurrent-futures-ktx",
            version = "1.1.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX core",
            artifact = "androidx.core: core-viewtree",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX core",
            artifact = "androidx.core: core-remoteviews",
            version = "1.1.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX core",
            artifact = "androidx.core: core, core-ktx",
            version = "1.18.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX cursoradapter",
            artifact = "androidx.cursoradapter: cursoradapter",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX customview",
            artifact = "androidx.customview: customview, customview-poolingcontainer",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX datastore",
            artifact = "androidx.datastore: datastore, datastore-core, datastore-preferences",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX datastore",
            artifact = "androidx.datastore: datastore-preferences-core",
            version = "1.0.0",
            license = "Apache-2.0, BSD-3-Clause",
        ),
        LibraryLicense(
            name = "AndroidX documentfile",
            artifact = "androidx.documentfile: documentfile",
            version = "1.0.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX drawerlayout",
            artifact = "androidx.drawerlayout: drawerlayout",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX dynamicanimation",
            artifact = "androidx.dynamicanimation: dynamicanimation",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX emoji2",
            artifact = "androidx.emoji2: emoji2, emoji2-views-helper",
            version = "1.4.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX fragment",
            artifact = "androidx.fragment: fragment",
            version = "1.5.4",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX glance",
            artifact = "androidx.glance: glance, glance-appwidget, glance-appwidget-proto, glance-material3",
            version = "1.1.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX glance",
            artifact = "androidx.glance: glance-appwidget-external-protobuf",
            version = "1.1.1",
            license = "BSD-3-Clause",
        ),
        LibraryLicense(
            name = "AndroidX graphics",
            artifact = "androidx.graphics: graphics-path",
            version = "1.0.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX interpolator",
            artifact = "androidx.interpolator: interpolator",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX legacy",
            artifact = "androidx.legacy: legacy-support-core-utils",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX lifecycle",
            artifact = "androidx.lifecycle: lifecycle-common, lifecycle-common-java8, lifecycle-livedata, lifecycle-livedata-core, lifecycle-livedata-core-ktx, lifecycle-process, lifecycle-runtime, lifecycle-runtime-compose, lifecycle-runtime-ktx, lifecycle-service, lifecycle-viewmodel, lifecycle-viewmodel-compose, lifecycle-viewmodel-ktx, lifecycle-viewmodel-savedstate",
            version = "2.10.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX loader",
            artifact = "androidx.loader: loader",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX localbroadcastmanager",
            artifact = "androidx.localbroadcastmanager: localbroadcastmanager",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX navigationevent",
            artifact = "androidx.navigationevent: navigationevent, navigationevent-compose",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX print",
            artifact = "androidx.print: print",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX profileinstaller",
            artifact = "androidx.profileinstaller: profileinstaller",
            version = "1.4.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX resourceinspection",
            artifact = "androidx.resourceinspection: resourceinspection-annotation",
            version = "1.0.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX room",
            artifact = "androidx.room: room-common, room-runtime",
            version = "2.7.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX savedstate",
            artifact = "androidx.savedstate: savedstate, savedstate-compose, savedstate-ktx",
            version = "1.4.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX sqlite",
            artifact = "androidx.sqlite: sqlite, sqlite-framework",
            version = "2.5.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX startup",
            artifact = "androidx.startup: startup-runtime",
            version = "1.1.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX tracing",
            artifact = "androidx.tracing: tracing, tracing-ktx",
            version = "1.2.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX transition",
            artifact = "androidx.transition: transition",
            version = "1.6.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX vectordrawable",
            artifact = "androidx.vectordrawable: vectordrawable, vectordrawable-animated",
            version = "1.1.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX versionedparcelable",
            artifact = "androidx.versionedparcelable: versionedparcelable",
            version = "1.1.1",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX viewpager",
            artifact = "androidx.viewpager: viewpager",
            version = "1.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX window",
            artifact = "androidx.window: window, window-core",
            version = "1.5.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "AndroidX work",
            artifact = "androidx.work: work-runtime, work-runtime-ktx",
            version = "2.12.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Guava ListenableFuture",
            artifact = "com.google.guava: listenablefuture",
            version = "1.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "OkHttp",
            artifact = "com.squareup.okhttp3: okhttp",
            version = "4.12.0",
            license = "Apache-2.0, MPL-2.0",
        ),
        LibraryLicense(
            name = "Okio",
            artifact = "com.squareup.okio: okio",
            version = "3.6.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "PDFBox-Android",
            artifact = "com.tom-roush: pdfbox-android",
            version = "2.0.27.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Bouncy Castle",
            artifact = "org.bouncycastle: bcpkix-jdk15to18, bcprov-jdk15to18, bcutil-jdk15to18",
            version = "1.72",
            license = "MIT",
        ),
        LibraryLicense(
            name = "JetBrains Annotations",
            artifact = "org.jetbrains: annotations",
            version = "23.0.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Kotlin Standard Library",
            artifact = "org.jetbrains.kotlin: kotlin-stdlib-jdk7, kotlin-stdlib-jdk8",
            version = "1.9.10",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Kotlin Standard Library",
            artifact = "org.jetbrains.kotlin: kotlin-stdlib",
            version = "2.3.20",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "Kotlin Coroutines and Serialization",
            artifact = "org.jetbrains.kotlinx: kotlinx-coroutines-android, kotlinx-coroutines-core, kotlinx-serialization-core, kotlinx-serialization-json",
            version = "1.11.0",
            license = "Apache-2.0",
        ),
        LibraryLicense(
            name = "JSpecify",
            artifact = "org.jspecify: jspecify",
            version = "1.0.0",
            license = "Apache-2.0",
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

    var openAsset by rememberSaveable { mutableStateOf<String?>(null) }
    var openText by remember { mutableStateOf<Pair<String, String>?>(null) }

    BackHandler(onBack = onBack)

    LaunchedEffect(openAsset) {
        val asset = openAsset ?: return@LaunchedEffect
        openText = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() } }
                .getOrNull()
                ?.let { asset to it }
        }
    }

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
                                text = stringResource(R.string.about_version_fmt, BuildConfig.VERSION_NAME),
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

                SectionHeading(title = stringResource(R.string.about_licence_texts_heading))
                ThemedCard {
                    Column {
                        LicenceTexts.all.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            }
                            val expanded = openAsset == entry.asset
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sizeIn(minHeight = 48.dp)
                                    .clickable { openAsset = if (expanded) null else entry.asset }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(entry.titleRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.inkMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            val loaded = openText
                            if (expanded && loaded != null && loaded.first == entry.asset) {
                                Text(
                                    text = loaded.second,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.inkSecondary,
                                )
                            }
                        }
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

internal fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No browser installed to handle the link.
    }
}
