package dev.kosuke.kitbag.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.kosuke.kitbag.BuildConfig
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.AndroidReminderAlarmBackend
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.core.LanguageChoice
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.openNotificationSettings
import dev.kosuke.kitbag.theme.AppearanceMode
import dev.kosuke.kitbag.theme.KitbagThemeSpec
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.SegmentedControl
import dev.kosuke.kitbag.theme.StyleId
import dev.kosuke.kitbag.theme.ThemeId
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.theme.ThemedCard
import java.time.Instant
import java.time.ZoneId

private const val ASKED_PREFS = "kitbag.settings-screen"
private const val ASKED_KEY = "askedForNotifications"

/**
 * The settings, in the order of the iOS app: language, theme and style, app icon, the Today screen and the tools,
 * notifications, data usage, backups and About.
 */
@Composable
fun SettingsScreen(
    themeStore: ThemeStore,
    now: Instant,
    onOpenTools: () -> Unit,
    onOpenToday: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
    languageStore: LanguageStore? = null,
    dataUseStore: DataUseStore? = null,
    scrollState: ScrollState = rememberScrollState(),
    onSyncReminders: () -> Unit = {},
    onOpenDataUse: (() -> Unit)? = null,
    onOpenReminders: (() -> Unit)? = null,
    onOpenBackup: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxSize()) {
        ModuleTopBar(title = stringResource(R.string.module_settings))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (languageStore != null) LanguageSection(languageStore, onSyncReminders)
                ThemeSection(themeStore)
                AppIconSection()

                SectionHeading(title = stringResource(R.string.settings_today_and_tools))
                ThemedCard {
                    Column {
                        NavRow(Icons.Rounded.GridView, stringResource(R.string.settings_tools), onClick = onOpenTools)
                        Rule()
                        NavRow(Icons.Rounded.WbSunny, stringResource(R.string.today_heading_today), onClick = onOpenToday)
                    }
                }

                NotificationSection(onSyncReminders, onOpenReminders)

                if (onOpenDataUse != null && dataUseStore != null) {
                    val usage by dataUseStore.usage.collectAsState()
                    val mobile = usage.mobileBytes(inMonthOf = now, zone = ZoneId.systemDefault())
                    ThemedCard {
                        NavRow(
                            Icons.Rounded.DataUsage,
                            stringResource(R.string.settings_data_usage),
                            value = stringResource(R.string.settings_mobile_used_fmt, formatByteCount(mobile)),
                            onClick = onOpenDataUse,
                        )
                    }
                }

                if (onOpenBackup != null) {
                    SectionHeading(title = stringResource(R.string.settings_data))
                    ThemedCard {
                        NavRow(Icons.Rounded.Backup, stringResource(R.string.settings_backup), onClick = onOpenBackup)
                    }
                }

                AboutSection(onOpenAbout)
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun LanguageSection(languageStore: LanguageStore, onSyncReminders: () -> Unit) {
    val colors = LocalKitbagColors.current
    val choice by languageStore.choice.collectAsState()
    var open by remember { mutableStateOf(false) }

    fun labelOf(option: LanguageChoice) = when (option) {
        LanguageChoice.SYSTEM -> R.string.settings_language_system
        LanguageChoice.ENGLISH -> R.string.settings_language_en
        LanguageChoice.JAPANESE -> R.string.settings_language_ja
    }

    SectionHeading(title = stringResource(R.string.settings_language))
    ThemedCard {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { open = true }
                    .heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.settings_language), fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(stringResource(labelOf(choice)), fontSize = 16.sp, color = colors.accent)
                Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = colors.accent)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (option in LanguageChoice.entries) {
                    DropdownMenuItem(
                        text = { Text(stringResource(labelOf(option))) },
                        onClick = {
                            open = false
                            languageStore.setChoice(option)
                            onSyncReminders()
                        },
                    )
                }
            }
        }
    }
    Footer(stringResource(R.string.settings_language_footer))
}

@Composable
private fun ThemeSection(themeStore: ThemeStore) {
    val colors = LocalKitbagColors.current
    val themeId by themeStore.themeId.collectAsState()
    val appearance by themeStore.appearance.collectAsState()
    val styleId by themeStore.styleId.collectAsState()
    val forced = KitbagThemeSpec.of(themeId).forcedDark != null
    // Each theme as it would look with the appearance chosen below, not the one on screen.
    val dark = when (appearance) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }

    SectionHeading(title = stringResource(R.string.settings_theme))
    ThemedCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (id in ThemeId.entries) {
                    Choice(
                        name = stringResource(id.labelRes),
                        selected = themeId == id,
                        onSelect = { themeStore.setTheme(id) },
                    ) {
                        ThemePreview(id, dark)
                    }
                }
            }
            Rule()
            Text(stringResource(R.string.settings_style), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (id in StyleId.entries) {
                    Choice(
                        name = stringResource(id.labelRes),
                        selected = styleId == id,
                        onSelect = { themeStore.setStyle(id) },
                    ) {
                        StylePreview(id)
                    }
                }
            }
            Text(stringResource(styleId.summaryRes), fontSize = 13.sp, color = colors.inkSecondary)
            Rule()
            SegmentedControl(
                options = AppearanceMode.entries,
                selected = appearance,
                label = { stringResource(it.labelRes) },
                onSelect = themeStore::setAppearance,
                enabled = !forced,
            )
        }
    }
    if (forced) Footer(stringResource(R.string.settings_theme_always_dark))
}

/** A small drawing to choose, with its name under it. */
@Composable
private fun Choice(name: String, selected: Boolean, onSelect: () -> Unit, preview: @Composable () -> Unit) {
    val colors = LocalKitbagColors.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(shape)
                .border(
                    width = if (selected) 2.5.dp else 0.75.dp,
                    color = if (selected) colors.accent else colors.ink.copy(alpha = 0.12f),
                    shape = shape,
                ),
        ) {
            preview()
        }
        Text(name, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun Block(height: Dp, radius: Dp, color: Color, stroke: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier = modifier
            .height(height)
            .background(color, shape)
            .border(0.5.dp, stroke, shape),
    )
}

@Composable
private fun Line(width: Dp, height: Dp, color: Color) {
    Box(
        Modifier
            .width(width)
            .height(height)
            .background(color, CircleShape),
    )
}

@Composable
private fun ThemePreview(id: ThemeId, dark: Boolean) {
    val spec = KitbagThemeSpec.of(id)
    val palette = if (spec.forcedDark ?: dark) spec.dark else spec.light
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.background, palette.backgroundSecondary)))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
    ) {
        Line(30.dp, 5.dp, palette.accent)
        Block(22.dp, 5.dp, palette.surface, palette.rule, Modifier.fillMaxWidth())
        Block(14.dp, 5.dp, palette.surface, palette.rule, Modifier.fillMaxWidth())
    }
}

/** A drawing of Today in one style: the date, then the parts of the day. */
@Composable
private fun StylePreview(id: StyleId) {
    val colors = LocalKitbagColors.current
    val compact = id == StyleId.COMPACT

    @Composable
    fun card(height: Dp, radius: Dp, modifier: Modifier = Modifier.fillMaxWidth()) =
        Block(height, radius, colors.surface, colors.rule, modifier)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.background, colors.backgroundSecondary)))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp),
    ) {
        Line(18.dp, 3.dp, colors.heading)
        Line(if (compact) 30.dp else 42.dp, if (compact) 5.dp else 8.dp, colors.ink.copy(alpha = 0.85f))
        when (id) {
            StyleId.CLASSIC -> {
                card(18.dp, 5.dp)
                card(18.dp, 5.dp)
                card(12.dp, 5.dp)
            }
            StyleId.GLASS -> {
                card(20.dp, 9.dp)
                card(20.dp, 9.dp)
                card(12.dp, 9.dp)
            }
            StyleId.BENTO -> {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    card(26.dp, 6.dp, Modifier.weight(1f))
                    Block(26.dp, 6.dp, colors.accent.copy(alpha = 0.75f), Color.Transparent, Modifier.weight(1f))
                }
                card(14.dp, 6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    card(11.dp, 6.dp, Modifier.weight(1f))
                    card(11.dp, 6.dp, Modifier.weight(1f))
                }
            }
            StyleId.EDITORIAL -> {
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(colors.accent))
                Line(22.dp, 6.dp, colors.ink.copy(alpha = 0.8f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.ruleStrong))
                Line(50.dp, 3.dp, colors.ink.copy(alpha = 0.35f))
                Line(36.dp, 3.dp, colors.ink.copy(alpha = 0.35f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.ruleStrong))
                Line(44.dp, 3.dp, colors.ink.copy(alpha = 0.35f))
            }
            StyleId.COMPACT -> {
                card(9.dp, 3.dp)
                card(9.dp, 3.dp)
                card(13.dp, 3.dp)
                card(13.dp, 3.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(4) {
                        Block(8.dp, 3.dp, colors.accent.copy(alpha = 0.6f), Color.Transparent, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppIconSection() {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    var selected by remember { mutableStateOf(AppIcons.selected(context)) }
    var changed by remember { mutableStateOf(false) }

    SectionHeading(title = stringResource(R.string.settings_app_icon))
    ThemedCard {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for (choice in AppIconChoice.entries) {
                val chosen = selected == choice
                val shape = RoundedCornerShape(14.dp)
                Column(
                    modifier = Modifier
                        .width(72.dp)
                        .selectable(selected = chosen, role = Role.RadioButton) {
                            AppIcons.choose(context, choice)
                            selected = choice
                            changed = true
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .border(3.dp, if (chosen) colors.accent else Color.Transparent, RoundedCornerShape(17.dp))
                            .padding(3.dp),
                    ) {
                        Image(
                            painter = painterResource(choice.preview),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().clip(shape),
                        )
                    }
                    Text(
                        text = stringResource(choice.labelRes),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    if (changed) Footer(stringResource(R.string.settings_app_icon_footer))
}

/** Whether notifications are allowed, a button that sends one, and what to be reminded of. */
@Composable
private fun NotificationSection(onSyncReminders: () -> Unit, onOpenReminders: (() -> Unit)?) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val asked = remember { context.getSharedPreferences(ASKED_PREFS, Context.MODE_PRIVATE) }
    var allowed by remember { mutableStateOf(AndroidReminderAlarmBackend.canPostNotifications(context)) }
    var hasAsked by remember { mutableStateOf(asked.getBoolean(ASKED_KEY, false)) }
    var testSent by remember { mutableStateOf(false) }

    fun refresh() {
        val now = AndroidReminderAlarmBackend.canPostNotifications(context)
        if (now && !allowed) onSyncReminders()
        allowed = now
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasAsked &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

    SectionHeading(title = stringResource(R.string.settings_notifications))
    ThemedCard {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.settings_notifications), fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(
                        when {
                            allowed -> R.string.settings_notifications_on
                            canAsk -> R.string.settings_notifications_not_set_up
                            else -> R.string.settings_notifications_off
                        },
                    ),
                    fontSize = 16.sp,
                    color = if (allowed) colors.inkSecondary else colors.danger,
                )
            }
            Rule()
            ActionRow(
                label = stringResource(
                    when {
                        allowed -> R.string.settings_notifications_test
                        canAsk -> R.string.reminders_allow_notifications
                        else -> R.string.settings_notifications_open_settings
                    },
                ),
                onClick = {
                    when {
                        allowed -> {
                            AndroidReminderAlarmBackend.scheduleTest(context)
                            testSent = true
                        }
                        canAsk -> {
                            asked.edit().putBoolean(ASKED_KEY, true).apply()
                            hasAsked = true
                            request.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        else -> openNotificationSettings(context)
                    }
                },
            )
            if (onOpenReminders != null) {
                Rule()
                NavRow(Icons.Rounded.Tune, stringResource(R.string.settings_choose_reminders), onClick = onOpenReminders)
            }
        }
    }
    when {
        testSent && allowed -> Footer(stringResource(R.string.settings_notifications_test_sent))
        !allowed && !canAsk -> Footer(stringResource(R.string.settings_notifications_denied))
    }
}

@Composable
private fun AboutSection(onOpenAbout: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    SectionHeading(title = stringResource(R.string.settings_about_heading))
    ThemedCard {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.settings_version), fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(
                    text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    fontSize = 16.sp,
                    color = colors.inkSecondary,
                )
            }
            Rule()
            ActionRow(stringResource(R.string.about_privacy_policy)) {
                openExternalUrl(context, AboutLinks.PRIVACY_POLICY)
            }
            Rule()
            ActionRow(stringResource(R.string.about_support)) { openExternalUrl(context, AboutLinks.SUPPORT) }
            Rule()
            NavRow(icon = null, label = stringResource(R.string.settings_about), onClick = onOpenAbout)
        }
    }
}

@Composable
private fun Rule() {
    HorizontalDivider(thickness = 1.dp, color = LocalKitbagColors.current.rule)
}

/** One line under a card, only where it is needed to understand the card. */
@Composable
private fun Footer(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = LocalKitbagColors.current.inkSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, fontSize = 16.sp, color = LocalKitbagColors.current.accent)
    }
}

@Composable
private fun NavRow(icon: ImageVector?, label: String, onClick: () -> Unit, value: String? = null) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (value != null) Text(value, fontSize = 14.sp, color = colors.inkSecondary)
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}
