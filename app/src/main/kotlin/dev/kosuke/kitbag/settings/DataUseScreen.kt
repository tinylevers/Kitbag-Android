package dev.kosuke.kitbag.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Connection
import dev.kosuke.kitbag.core.DataSource
import dev.kosuke.kitbag.core.DataUsage
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.RefreshChoice
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val MOBILE_LIMIT_PRESETS: List<Pair<Long?, String?>> = listOf(
    null to null,
    5_000_000L to "5 MB",
    10_000_000L to "10 MB",
    25_000_000L to "25 MB",
    50_000_000L to "50 MB",
    100_000_000L to "100 MB",
)

/**
 * Displays active connection status, per-network refresh policy controls, monthly mobile cap,
 * usage breakdown by source, and meter reset confirmation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataUseScreen(
    dataUseStore: DataUseStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    val settings by dataUseStore.settings.collectAsState()
    val usage by dataUseStore.usage.collectAsState()
    val connection by dataUseStore.connectionFlow.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }

    val mobileThisMonth = remember(usage, now, zone) {
        usage.mobileBytes(inMonthOf = now, zone = zone)
    }
    val prevMonthInstant = remember(now, zone) {
        now.atZone(zone).minusMonths(1).toInstant()
    }
    val thisMonthTotal = remember(usage, now, zone) {
        usage.tally(inMonthOf = now, zone = zone)
    }
    val lastMonthTotal = remember(usage, prevMonthInstant, zone) {
        usage.tally(inMonthOf = prevMonthInstant, zone = zone)
    }
    val allTimeTotal = remember(usage) {
        usage.tally()
    }
    val sinceDateText = remember(usage.since, zone) {
        LocalDate.from(usage.since, zone)
            .toJavaLocalDate()
            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 70.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = colors.ink,
                )
            }
            Text(
                text = stringResource(R.string.data_use_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = titleFont),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Connection now
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.data_use_connection_now),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = when (connection) {
                                Connection.WIFI -> Icons.Rounded.Wifi
                                Connection.MOBILE -> Icons.Rounded.SignalCellularAlt
                                Connection.LOW_DATA -> Icons.Rounded.DataSaverOn
                            },
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = connectionLabel(connection),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                        )
                    }
                }
            }

            // Save mobile data
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.data_use_save_mobile),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = settings.saveMobileData,
                        onCheckedChange = { checked ->
                            dataUseStore.updateSettings { it.copy(saveMobileData = checked) }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.data_use_save_mobile_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }

            // Monthly mobile limit
            SectionHeading(title = stringResource(R.string.data_use_mobile_limit))
            ThemedCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for ((limitBytes, sizeLabel) in MOBILE_LIMIT_PRESETS) {
                        val chipText = if (sizeLabel == null) {
                            stringResource(R.string.data_use_no_limit)
                        } else {
                            stringResource(R.string.data_use_limit_per_month_fmt, sizeLabel)
                        }
                        FilterChip(
                            selected = settings.monthlyMobileLimit == limitBytes,
                            onClick = {
                                dataUseStore.updateSettings { it.copy(monthlyMobileLimit = limitBytes) }
                            },
                            label = { Text(chipText) },
                        )
                    }
                }
                val limit = settings.monthlyMobileLimit
                if (limit != null && limit > 0L) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val ratio = (mobileThisMonth.toFloat() / limit.toFloat())
                        .takeIf { it.isFinite() }
                        ?.coerceIn(0f, 1f)
                        ?: 0f
                    Text(
                        text = stringResource(
                            R.string.data_use_used_of_limit_fmt,
                            formatByteCount(mobileThisMonth),
                            formatByteCount(limit),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (mobileThisMonth >= limit) colors.danger else colors.inkSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (mobileThisMonth >= limit) colors.danger else colors.accent,
                        trackColor = colors.rule,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.data_use_limit_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }

            // Weather forecast refresh cadence
            SectionHeading(title = stringResource(R.string.data_use_source_weather))
            ThemedCard {
                RefreshChoiceRow(
                    label = stringResource(R.string.data_use_on_wifi),
                    selected = settings.weatherOnWiFi,
                    choices = RefreshChoice.entries.filter { it != RefreshChoice.NOT_ON_MOBILE },
                    onSelect = { choice ->
                        dataUseStore.updateSettings { it.copy(weatherOnWiFi = choice) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                RefreshChoiceRow(
                    label = stringResource(R.string.data_use_on_mobile),
                    selected = settings.weatherOnMobile,
                    choices = RefreshChoice.entries,
                    onSelect = { choice ->
                        dataUseStore.updateSettings { it.copy(weatherOnMobile = choice) }
                    },
                )
            }

            // Calendar subscriptions refresh cadence
            SectionHeading(title = stringResource(R.string.data_use_source_calendars))
            ThemedCard {
                RefreshChoiceRow(
                    label = stringResource(R.string.data_use_on_wifi),
                    selected = settings.calendarsOnWiFi,
                    choices = RefreshChoice.entries.filter { it != RefreshChoice.NOT_ON_MOBILE },
                    onSelect = { choice ->
                        dataUseStore.updateSettings { it.copy(calendarsOnWiFi = choice) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                RefreshChoiceRow(
                    label = stringResource(R.string.data_use_on_mobile),
                    selected = settings.calendarsOnMobile,
                    choices = RefreshChoice.entries,
                    onSelect = { choice ->
                        dataUseStore.updateSettings { it.copy(calendarsOnMobile = choice) }
                    },
                )
            }

            // Used this month breakdown
            SectionHeading(title = stringResource(R.string.data_use_used_this_month))
            ThemedCard {
                val sources = listOf(
                    DataSource.WEATHER to stringResource(R.string.data_use_source_weather),
                    DataSource.CALENDARS to stringResource(R.string.data_use_source_calendars),
                    DataSource.PLACES to stringResource(R.string.data_use_source_places),
                )
                for ((source, label) in sources) {
                    val tally = usage.tally(source = source, inMonthOf = now, zone = zone)
                    UsageBreakdownRow(title = label, tally = tally)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                }
                UsageBreakdownRow(
                    title = stringResource(R.string.data_use_total),
                    tally = thisMonthTotal,
                    emphasized = true,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                Text(
                    text = stringResource(
                        R.string.data_use_last_month_fmt,
                        formatByteCount(lastMonthTotal.wifi),
                        formatByteCount(lastMonthTotal.mobile),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.data_use_since_fmt,
                        sinceDateText,
                        formatByteCount(allTimeTotal.wifi),
                        formatByteCount(allTimeTotal.mobile),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.data_use_meter_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }

            // Reset meter
            OutlinedButton(
                onClick = { confirmReset = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.data_use_reset_button),
                    color = colors.danger,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.data_use_reset_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        dataUseStore.reset()
                    },
                ) {
                    Text(stringResource(R.string.data_use_reset_action), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun RefreshChoiceRow(
    label: String,
    selected: RefreshChoice,
    choices: List<RefreshChoice>,
    onSelect: (RefreshChoice) -> Unit,
) {
    val colors = LocalKitbagColors.current
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(
                    text = refreshChoiceLabel(selected),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                for (choice in choices) {
                    DropdownMenuItem(
                        text = { Text(refreshChoiceLabel(choice)) },
                        onClick = {
                            expanded = false
                            onSelect(choice)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageBreakdownRow(
    title: String,
    tally: DataUsage.Tally,
    emphasized: Boolean = false,
) {
    val colors = LocalKitbagColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
                color = colors.ink,
            )
            Text(
                text = formatByteCount(tally.total),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
                color = colors.ink,
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(
                R.string.data_use_tally_detail_fmt,
                formatByteCount(tally.wifi),
                formatByteCount(tally.mobile),
                tally.requests,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
        )
    }
}

@Composable
private fun connectionLabel(connection: Connection): String = when (connection) {
    Connection.WIFI -> stringResource(R.string.data_use_conn_wifi)
    Connection.MOBILE -> stringResource(R.string.data_use_conn_mobile)
    Connection.LOW_DATA -> stringResource(R.string.data_use_conn_low_data)
}

@Composable
private fun refreshChoiceLabel(choice: RefreshChoice): String = when (choice) {
    RefreshChoice.AUTOMATIC -> stringResource(R.string.data_use_choice_automatic)
    RefreshChoice.EVERY_15_MINUTES -> stringResource(R.string.data_use_choice_every_15_minutes)
    RefreshChoice.EVERY_30_MINUTES -> stringResource(R.string.data_use_choice_every_30_minutes)
    RefreshChoice.EVERY_HOUR -> stringResource(R.string.data_use_choice_every_hour)
    RefreshChoice.EVERY_3_HOURS -> stringResource(R.string.data_use_choice_every_3_hours)
    RefreshChoice.EVERY_6_HOURS -> stringResource(R.string.data_use_choice_every_6_hours)
    RefreshChoice.MANUAL -> stringResource(R.string.data_use_choice_manual)
    RefreshChoice.NOT_ON_MOBILE -> stringResource(R.string.data_use_choice_not_on_mobile)
}

internal fun formatByteCount(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1_000L) return "$safe B"
    if (safe < 1_000_000L) {
        val kb = safe / 1_000.0
        return if (kb >= 100.0) {
            String.format(Locale.ROOT, "%.0f KB", kb)
        } else {
            String.format(Locale.ROOT, "%.1f KB", kb)
        }
    }
    if (safe < 1_000_000_000L) {
        val mb = safe / 1_000_000.0
        return if (safe % 1_000_000L == 0L) {
            String.format(Locale.ROOT, "%.0f MB", mb)
        } else {
            String.format(Locale.ROOT, "%.1f MB", mb)
        }
    }
    val gb = safe / 1_000_000_000.0
    return String.format(Locale.ROOT, "%.2f GB", gb)
}
