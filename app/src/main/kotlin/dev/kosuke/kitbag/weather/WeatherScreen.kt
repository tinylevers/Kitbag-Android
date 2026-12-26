package dev.kosuke.kitbag.weather

import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Cyclone
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Air
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import android.text.format.DateFormat
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Connection
import dev.kosuke.kitbag.core.FetchBlock
import dev.kosuke.kitbag.core.Forecast
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.MonthGrid
import dev.kosuke.kitbag.core.Place
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as JavaTextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringArrayResource

private const val OPEN_METEO_URL = "https://open-meteo.com/"
private const val CC_BY_URL = "https://creativecommons.org/licenses/by/4.0/"
private val RAIN_CYAN = Color(0xFF06B6D4)

/**
 * Full single-screen Weather module with named place picker (zero location permissions),
 * -7..+10 day strip, draggable Compose Canvas hourly chart, 12-row hourly table,
 * 8 interactive metric detail sheets, and Open-Meteo CC BY 4.0 attribution.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    weatherStore: WeatherStore,
    dataUseStore: DataUseStore,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val scope = rememberCoroutineScope()

    val place by weatherStore.place.collectAsState()
    val forecast by weatherStore.forecast.collectAsState()
    val phase by weatherStore.phase.collectAsState()
    val blocked by weatherStore.blocked.collectAsState()
    val unitPreference by weatherStore.unitPreference.collectAsState()
    val connection by dataUseStore.connectionFlow.collectAsState()

    val locale = Locale.getDefault()
    val format = remember(unitPreference, locale) {
        WeatherFormat(usesUSUnits = unitPreference.usesUSUnits(locale))
    }

    var showPlacePicker by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var selectedMetric by remember { mutableStateOf<WeatherMetric?>(null) }

    val forecastToday = remember(forecast, now) {
        forecast?.let { LocalDate.from(now, it.zone) }
    }
    var selectedDate by remember(forecast?.place, forecastToday) {
        mutableStateOf(
            forecastToday?.takeIf { today -> forecast?.day(today) != null }
                ?: forecast?.daily?.firstOrNull()?.date,
        )
    }

    LaunchedEffect(place) {
        if (place != null && forecast == null && phase == WeatherStore.Phase.IDLE && blocked == null) {
            weatherStore.refresh(force = false)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ModuleTopBar(
            title = stringResource(R.string.module_weather),
            actions = {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.weather_options),
                            tint = colors.ink,
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.weather_change_place)) },
                            onClick = {
                                showMenu = false
                                showPlacePicker = true
                            },
                        )
                        if (place != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.weather_refresh)) },
                                onClick = {
                                    showMenu = false
                                    scope.launch { weatherStore.refresh(force = true) }
                                },
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.weather_units_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkSecondary,
                                )
                            },
                            enabled = false,
                            onClick = {},
                        )
                        for (pref in UnitPreference.entries) {
                            DropdownMenuItem(
                                text = { Text(stringResource(pref.labelRes)) },
                                trailingIcon = if (unitPreference == pref) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = colors.accent,
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    showMenu = false
                                    weatherStore.setUnitPreference(pref)
                                },
                            )
                        }
                    }
                }
            },
        )

        val currentPlace = place
        val currentForecast = forecast

        when {
            currentPlace == null -> {
                EmptyWeatherState(
                    onChoosePlace = { showPlacePicker = true },
                    modifier = Modifier.weight(1f),
                )
            }

            currentForecast == null && phase == WeatherStore.Phase.LOADING -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = colors.accent)
                        Text(
                            text = currentPlace.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.inkSecondary,
                        )
                    }
                }
            }

            currentForecast == null && blocked != null -> {
                BlockedWeatherState(
                    place = currentPlace,
                    block = blocked!!,
                    connection = connection,
                    onUpdateNow = { scope.launch { weatherStore.refresh(force = true) } },
                    onChangePlace = { showPlacePicker = true },
                    modifier = Modifier.weight(1f),
                )
            }

            currentForecast == null && phase == WeatherStore.Phase.FAILED -> {
                FailedWeatherState(
                    place = currentPlace,
                    onTryAgain = { scope.launch { weatherStore.refresh(force = true) } },
                    onChangePlace = { showPlacePicker = true },
                    modifier = Modifier.weight(1f),
                )
            }

            currentForecast != null -> {
                val activeDate = selectedDate?.takeIf { d -> currentForecast.day(d) != null }
                    ?: forecastToday?.takeIf { d -> currentForecast.day(d) != null }
                    ?: currentForecast.daily.firstOrNull()?.date
                    ?: LocalDate.from(now, currentForecast.zone)

                PullToRefreshBox(
                    isRefreshing = phase == WeatherStore.Phase.LOADING,
                    onRefresh = { scope.launch { weatherStore.refresh(force = true) } },
                    modifier = Modifier.weight(1f),
                ) {
                    WeatherForecastContent(
                        forecast = currentForecast,
                        selectedDate = activeDate,
                        todayDate = forecastToday ?: LocalDate.from(now, currentForecast.zone),
                        now = now,
                        format = format,
                        phase = phase,
                        blocked = blocked,
                        connection = connection,
                        onSelectDate = { selectedDate = it },
                        onChangePlace = { showPlacePicker = true },
                        onRefreshNow = { scope.launch { weatherStore.refresh(force = true) } },
                        onOpenMetricDetail = { selectedMetric = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            else -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colors.accent)
                }
            }
        }
    }

    if (showPlacePicker) {
        PlacePickerDialog(
            weatherStore = weatherStore,
            connection = connection,
            onChoosePlace = { chosen ->
                weatherStore.clearSearchNotices()
                showPlacePicker = false
                scope.launch {
                    weatherStore.choose(chosen)
                }
            },
            onDismiss = {
                weatherStore.clearSearchNotices()
                showPlacePicker = false
            },
        )
    }

    val metricToShow = selectedMetric
    val currentForecast = forecast
    if (metricToShow != null && currentForecast != null) {
        val activeDate = selectedDate?.takeIf { d -> currentForecast.day(d) != null }
            ?: forecastToday?.takeIf { d -> currentForecast.day(d) != null }
            ?: currentForecast.daily.firstOrNull()?.date
            ?: LocalDate.from(now, currentForecast.zone)
        WeatherMetricDetailDialog(
            metric = metricToShow,
            forecast = currentForecast,
            initialDate = activeDate,
            todayDate = forecastToday ?: LocalDate.from(now, currentForecast.zone),
            now = now,
            format = format,
            onDismiss = { selectedMetric = null },
        )
    }
}

@Composable
private fun EmptyWeatherState(
    onChoosePlace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        ThemedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.weather_choose_place_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.weather_choose_place_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(onClick = onChoosePlace) {
                    Text(stringResource(R.string.weather_choose_place_action))
                }
            }
        }
    }
}

@Composable
private fun FailedWeatherState(
    place: Place,
    onTryAgain: () -> Unit,
    onChangePlace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        ThemedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accent,
                )
                Text(
                    text = stringResource(R.string.weather_load_failed_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.weather_load_failed_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onTryAgain) {
                        Text(stringResource(R.string.weather_try_again))
                    }
                    OutlinedButton(onClick = onChangePlace) {
                        Text(stringResource(R.string.weather_place_title))
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockedWeatherState(
    place: Place,
    block: FetchBlock,
    connection: Connection,
    onUpdateNow: () -> Unit,
    onChangePlace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        ThemedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accent,
                )
                Text(
                    text = stringResource(R.string.weather_not_loaded_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    // "Pull down" would point at nothing here: there is no forecast to pull.
                    text = if (block == FetchBlock.MANUAL_ONLY) {
                        stringResource(R.string.weather_manual_hint)
                    } else {
                        blockMessage(block, connection)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (block != FetchBlock.NOT_ON_MOBILE) {
                        Button(onClick = onUpdateNow) {
                            Text(stringResource(R.string.weather_update_now))
                        }
                    }
                    OutlinedButton(onClick = onChangePlace) {
                        Text(stringResource(R.string.weather_place_title))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherForecastContent(
    forecast: Forecast,
    selectedDate: LocalDate,
    todayDate: LocalDate,
    now: Instant,
    format: WeatherFormat,
    phase: WeatherStore.Phase,
    blocked: FetchBlock?,
    connection: Connection,
    onSelectDate: (LocalDate) -> Unit,
    onChangePlace: () -> Unit,
    onRefreshNow: () -> Unit,
    onOpenMetricDetail: (WeatherMetric) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val zone = forecast.zone
    val todaySummary = forecast.day(todayDate)
    val selectedHours = remember(forecast, selectedDate) { forecast.hours(on = selectedDate) }
    val selectedDay = forecast.day(selectedDate)
    val currentHourData = remember(forecast, now) {
        forecast.hours(from = now.minusSeconds(1800L), count = 1).firstOrNull()
            ?: forecast.hourly.lastOrNull { !it.time.isAfter(now) }
            ?: forecast.hourly.firstOrNull()
    }

    var scrubbedIndex by remember(selectedDate) { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (phase == WeatherStore.Phase.FAILED || blocked != null) {
            ThemedCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = colors.warning.copy(alpha = 0.14f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (blocked != null) {
                            blockMessage(blocked, connection)
                        } else {
                            stringResource(R.string.weather_refresh_failed_banner)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    if (blocked == null || blocked != FetchBlock.NOT_ON_MOBILE) {
                        TextButton(onClick = onRefreshNow) {
                            Text(
                                text = stringResource(
                                    if (blocked != null) R.string.weather_update_now else R.string.weather_try_again,
                                ),
                            )
                        }
                    }
                }
            }
        }

        CurrentHeader(forecast = forecast, today = todaySummary, format = format, onChangePlace = onChangePlace)

        // 6 current stats grid
        CurrentStatsGrid(
            current = forecast.current,
            currentHour = currentHourData,
            format = format,
        )

        // -7..+10 DayStrip
        if (forecast.daily.isNotEmpty()) {
            DayStrip(
                days = forecast.daily,
                selectedDate = selectedDate,
                todayDate = todayDate,
                format = format,
                onSelectDate = onSelectDate,
            )
        }

        // Draggable Compose Canvas hourly chart
        ThemedCard(modifier = Modifier.fillMaxWidth()) {
            ChartHeading(date = selectedDate, todayDate = todayDate)
            Spacer(modifier = Modifier.height(6.dp))
            HourChartSection(
                hours = selectedHours,
                zone = zone,
                now = now,
                isToday = selectedDate == todayDate,
                format = format,
                scrubbedIndex = scrubbedIndex,
                onScrubIndexChange = { scrubbedIndex = it },
            )
        }

        // 12-row scrollable hourly table
        if (selectedHours.isNotEmpty()) {
            ThemedCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 0.dp),
            ) {
                HourlyTable(
                    hours = selectedHours,
                    zone = zone,
                    now = now,
                    isToday = selectedDate == todayDate,
                    format = format,
                )
            }
        }

        // 8 daily summary metric tiles
        if (selectedDay != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (selectedDate == todayDate) {
                            stringResource(R.string.weather_today_label)
                        } else {
                            weekdayAndDate(selectedDate)
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink,
                    )
                    Text(
                        text = stringResource(R.string.weather_tap_figure_hint),
                        fontSize = 11.sp,
                        color = colors.inkSecondary,
                    )
                }
                DailyMetricTilesGrid(
                    forecast = forecast,
                    day = selectedDay,
                    format = format,
                    onOpenMetricDetail = onOpenMetricDetail,
                )
            }
        }

        // Updated timestamp & Open-Meteo CC BY 4.0 credit footer
        WeatherCreditFooter(
            fetchedAt = forecast.fetchedAt,
            zone = zone,
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

/** The place and the weather now: small, because the rest of the screen needs the room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurrentHeader(
    forecast: Forecast,
    today: Forecast.Day?,
    format: WeatherFormat,
    onChangePlace: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val current = forecast.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = current.kind.icon(current.isDay),
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(34.dp),
        )
        Column {
            Text(
                text = format.temperature(current.temperature),
                fontFamily = LocalKitbagTitleFont.current,
                fontSize = 34.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
            )
            Text(stringResource(current.kind.labelRes()), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Column {
            if (today != null) {
                Text(
                    text = stringResource(
                        R.string.weather_high_low_fmt,
                        format.temperature(today.maxTemperature),
                        format.temperature(today.minTemperature),
                    ),
                    fontSize = 13.sp,
                )
            }
            Text(
                text = stringResource(R.string.weather_feels_like_fmt, format.temperature(current.apparentTemperature)),
                fontSize = 13.sp,
                color = colors.inkSecondary,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 110.dp)
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = stringResource(R.string.weather_change_place), onClick = onChangePlace),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = forecast.place.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            if (forecast.place.detail.isNotBlank()) {
                Text(
                    text = forecast.place.detail,
                    fontSize = 11.sp,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Now, in small figures: wind, pressure, humidity, gusts, visibility and UV. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurrentStatsGrid(
    current: Forecast.Current,
    currentHour: Forecast.Hour?,
    format: WeatherFormat,
) {
    val colors = LocalKitbagColors.current
    val compassPoints = stringArrayResource(R.array.compass_points)
    val windText = buildString {
        append(format.wind(current.windSpeed))
        current.windDirection?.let { deg ->
            append(" ")
            append(WeatherFormat.compassIndex(deg)?.let { compassPoints[it] } ?: "—")
        }
    }
    val uvText = currentHour?.uvIndex?.let { "UV ${MetricReader.formatUv(it)}" } ?: "—"

    val stats = listOf(
        Triple(Icons.Rounded.Air, R.string.weather_row_wind, windText),
        Triple(Icons.Rounded.Speed, R.string.weather_row_pressure, current.pressure?.let(format::pressure) ?: "—"),
        Triple(Icons.Rounded.Opacity, R.string.weather_row_humidity, current.humidity?.let(format::percent) ?: "—"),
        Triple(Icons.Rounded.Cyclone, R.string.weather_row_gusts, current.windGusts?.let(format::wind) ?: "—"),
        Triple(
            Icons.Rounded.Visibility,
            R.string.weather_detail_visibility_min,
            currentHour?.visibility?.let(format::distance) ?: "—",
        ),
        Triple(Icons.Rounded.WbSunny, R.string.weather_row_uv, uvText),
    )
    val columns = if (LocalDensity.current.fontScale >= 1.6f) 2 else 3

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in stats.chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((icon, label, value) in row) {
                    val name = stringResource(label)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clearAndSetSemantics {
                                contentDescription = if (value.startsWith(name)) value else "$name $value"
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(icon, contentDescription = null, tint = colors.heading, modifier = Modifier.size(15.dp))
                        Text(value, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun weekdayAndDate(date: LocalDate): String {
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMd")
    return date.toJavaLocalDate().format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

/** The day whose hours the chart shows, marked when it is past. */
@Composable
private fun ChartHeading(date: LocalDate, todayDate: LocalDate) {
    val colors = LocalKitbagColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(weekdayAndDate(date), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (date.toJavaLocalDate().isBefore(todayDate.toJavaLocalDate())) {
            Text(
                text = stringResource(R.string.weather_past_badge),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(colors.inkSecondary.copy(alpha = 0.2f), CircleShape)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun DayStrip(
    days: List<Forecast.Day>,
    selectedDate: LocalDate,
    todayDate: LocalDate,
    format: WeatherFormat,
    onSelectDate: (LocalDate) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    val listState = rememberLazyListState()

    LaunchedEffect(days, todayDate) {
        val todayIndex = days.indexOfFirst { it.date == todayDate }
        if (todayIndex > 0) {
            listState.scrollToItem((todayIndex - 1).coerceAtLeast(0))
        }
    }

    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(days, key = { it.date.text }) { day ->
            val selected = day.date == selectedDate
            val isToday = day.date == todayDate
            val isPast = day.date < todayDate
            val dayLabel = if (isToday) {
                stringResource(R.string.weather_today_label)
            } else {
                day.date.toJavaLocalDate().dayOfWeek.getDisplayName(JavaTextStyle.SHORT, locale)
            }
            val dateLabel = "${day.date.month}/${day.date.day}"

            Surface(
                onClick = { onSelectDate(day.date) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) colors.accentSoft else colors.surface,
                contentColor = colors.ink,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) colors.accent else colors.rule,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .width(74.dp)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.accent else colors.ink,
                        maxLines = 1,
                    )
                    Text(
                        text = if (isPast) stringResource(R.string.weather_past_badge) else dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = day.kind.icon(isDay = true),
                        contentDescription = stringResource(day.kind.labelRes()),
                        tint = if (selected) colors.accent else colors.inkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = format.temperature(day.maxTemperature),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink,
                    )
                    Text(
                        text = format.temperature(day.minTemperature),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun HourChartSection(
    hours: List<Forecast.Hour>,
    zone: ZoneId,
    now: Instant,
    isToday: Boolean,
    format: WeatherFormat,
    scrubbedIndex: Int?,
    onScrubIndexChange: (Int?) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()

    if (hours.isEmpty()) {
        Text(
            text = stringResource(R.string.weather_no_hourly),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
        return
    }

    val activeIndex = scrubbedIndex?.coerceIn(0, hours.lastIndex)
    val scrubbedHour = activeIndex?.let { hours[it] }

    // Top readout bar
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = activeIndex != null) { onScrubIndexChange(null) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (scrubbedHour != null) {
            val timeStr = MetricReader.formatTime(scrubbedHour.time, zone, locale)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = scrubbedHour.kind.icon(scrubbedHour.isDay),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "$timeStr · ${format.temperature(scrubbedHour.temperature)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.ink,
                )
                Text(
                    text = stringResource(
                        R.string.weather_feels_short_fmt,
                        format.temperature(scrubbedHour.apparentTemperature),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
                scrubbedHour.precipitationProbability?.let { pop ->
                    Text(
                        text = stringResource(R.string.weather_rain_short_fmt, format.percent(pop)),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_dismiss),
                tint = colors.inkMuted,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Text(
                text = stringResource(R.string.weather_chart_hint),
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary,
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    HourChartCanvas(
        hours = hours,
        zone = zone,
        now = now,
        isToday = isToday,
        format = format,
        scrubbedIndex = activeIndex,
        onScrubIndexChange = onScrubIndexChange,
    )

    Spacer(modifier = Modifier.height(10.dp))

    // Legend row
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChartLegendItem(color = colors.accent, label = stringResource(R.string.weather_legend_temp), dashed = false)
        ChartLegendItem(color = colors.inkSecondary, label = stringResource(R.string.weather_legend_feels), dashed = true)
        ChartLegendItem(color = RAIN_CYAN.copy(alpha = 0.65f), label = stringResource(R.string.weather_legend_rain), isBar = true)
        if (isToday) {
            ChartLegendItem(color = colors.accent, label = stringResource(R.string.weather_legend_now), isVertical = true)
        }
    }
}

@Composable
private fun ChartLegendItem(
    color: Color,
    label: String,
    dashed: Boolean = false,
    isBar: Boolean = false,
    isVertical: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(modifier = Modifier.size(width = 14.dp, height = 10.dp)) {
            when {
                isBar -> drawRect(color = color, topLeft = Offset(3f, 1f), size = Size(size.width - 6f, size.height - 2f))
                isVertical -> drawLine(
                    color = color,
                    start = Offset(size.width / 2f, 0f),
                    end = Offset(size.width / 2f, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
                dashed -> drawLine(
                    color = color,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
                )
                else -> drawLine(
                    color = color,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalKitbagColors.current.inkSecondary,
        )
    }
}

@Composable
private fun HourChartCanvas(
    hours: List<Forecast.Hour>,
    zone: ZoneId,
    now: Instant,
    isToday: Boolean,
    format: WeatherFormat,
    scrubbedIndex: Int?,
    onScrubIndexChange: (Int?) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val textMeasurer = rememberTextMeasurer()
    val chartA11y = stringResource(R.string.weather_chart_a11y)
    val currentScrubbedIndex by rememberUpdatedState(scrubbedIndex)

    val allTemps = remember(hours, format.usesUSUnits) {
        hours.flatMap { listOf(format.temperatureValue(it.temperature), format.temperatureValue(it.apparentTemperature)) }
    }
    val rawMin = allTemps.minOrNull() ?: 0.0
    val rawMax = allTemps.maxOrNull() ?: 1.0
    val minTemp = (rawMin - 1.5)
    val maxTemp = if (rawMax - rawMin < 2.0) rawMin + 2.5 else (rawMax + 1.5)
    val tempSpan = (maxTemp - minTemp).coerceAtLeast(1.0)

    val nowFraction = remember(hours, now, isToday) {
        if (!isToday || hours.size < 2) {
            null
        } else {
            val firstSec = hours.first().time.epochSecond
            val lastSec = hours.last().time.epochSecond
            val nowSec = now.epochSecond
            if (lastSec > firstSec && nowSec in firstSec..lastSec) {
                (nowSec - firstSec).toFloat() / (lastSec - firstSec).toFloat()
            } else {
                null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .semantics { contentDescription = chartA11y }
            .pointerInput(hours) {
                detectTapGestures { offset ->
                    if (hours.isEmpty()) return@detectTapGestures
                    if (currentScrubbedIndex != null) {
                        onScrubIndexChange(null)
                    } else {
                        val leftPad = 36.dp.toPx()
                        val rightPad = 10.dp.toPx()
                        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val fraction = ((offset.x - leftPad) / plotW).coerceIn(0f, 1f)
                        val idx = if (hours.size == 1) 0 else (fraction * (hours.size - 1)).roundToInt()
                        onScrubIndexChange(idx.coerceIn(0, hours.lastIndex))
                    }
                }
            }
            .pointerInput(hours) {
                detectHorizontalDragGestures { change, _ ->
                    if (hours.isEmpty()) return@detectHorizontalDragGestures
                    change.consume()
                    val leftPad = 36.dp.toPx()
                    val rightPad = 10.dp.toPx()
                    val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val fraction = ((change.position.x - leftPad) / plotW).coerceIn(0f, 1f)
                    val idx = if (hours.size == 1) 0 else (fraction * (hours.size - 1)).roundToInt()
                    onScrubIndexChange(idx.coerceIn(0, hours.lastIndex))
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val leftPad = 36.dp.toPx()
            val rightPad = 10.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            val labelStyle = TextStyle(
                color = colors.inkMuted,
                fontSize = 10.dp.toSp(),
            )

            // Horizontal grid & Y temperature labels
            val steps = 3
            for (step in 0..steps) {
                val frac = step.toFloat() / steps.toFloat()
                val y = topPad + frac * plotH
                drawLine(
                    color = colors.rule,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotW, y),
                    strokeWidth = 1.dp.toPx(),
                )
                val tempAtLine = maxTemp - frac * tempSpan
                val tempText = "${tempAtLine.roundToInt()}°"
                val layout = textMeasurer.measure(tempText, style = labelStyle)
                val maxLabelY = (size.height - layout.size.height).coerceAtLeast(0f)
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(
                        x = (leftPad - layout.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                        y = (y - layout.size.height / 2f).coerceIn(0f, maxLabelY),
                    ),
                )
            }

            fun xForIndex(i: Int): Float =
                if (hours.size <= 1) leftPad + plotW / 2f else leftPad + (i.toFloat() / (hours.size - 1)) * plotW

            fun yForTemp(celsius: Double): Float {
                val display = format.temperatureValue(celsius)
                val norm = ((display - minTemp) / tempSpan).toFloat().coerceIn(0f, 1f)
                return topPad + (1f - norm) * plotH
            }

            // Rain % bars in cyan
            val barWidth = (plotW / hours.size.coerceAtLeast(1) * 0.55f).coerceIn(3.dp.toPx(), 16.dp.toPx())
            for (i in hours.indices) {
                val pop = hours[i].precipitationProbability ?: continue
                if (pop <= 0.0) continue
                val barH = ((pop / 100.0).toFloat().coerceIn(0f, 1f)) * plotH
                val cx = xForIndex(i)
                drawRoundRect(
                    color = RAIN_CYAN.copy(alpha = 0.28f),
                    topLeft = Offset(cx - barWidth / 2f, topPad + plotH - barH),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }

            // Dashed apparent temperature line
            if (hours.size >= 2) {
                val apparentPath = Path().apply {
                    for (i in hours.indices) {
                        val pt = Offset(xForIndex(i), yForTemp(hours[i].apparentTemperature))
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }
                drawPath(
                    path = apparentPath,
                    color = colors.inkSecondary.copy(alpha = 0.78f),
                    style = Stroke(
                        width = 1.75.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    ),
                )

                // Solid theme-accent temperature line
                val tempPath = Path().apply {
                    for (i in hours.indices) {
                        val pt = Offset(xForIndex(i), yForTemp(hours[i].temperature))
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }
                drawPath(
                    path = tempPath,
                    color = colors.accent,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            } else if (hours.size == 1) {
                drawCircle(
                    color = colors.accent,
                    radius = 4.dp.toPx(),
                    center = Offset(xForIndex(0), yForTemp(hours[0].temperature)),
                )
            }

            // Vertical now line + now dot on today
            if (nowFraction != null && hours.size >= 2) {
                val nowX = leftPad + nowFraction * plotW
                drawLine(
                    color = colors.accent.copy(alpha = 0.65f),
                    start = Offset(nowX, topPad),
                    end = Offset(nowX, topPad + plotH),
                    strokeWidth = 1.5.dp.toPx(),
                )
                val exactIdx = nowFraction * (hours.size - 1)
                val lo = exactIdx.toInt().coerceIn(0, hours.lastIndex)
                val hi = (lo + 1).coerceIn(0, hours.lastIndex)
                val tFrac = exactIdx - lo
                val interpTemp = hours[lo].temperature * (1f - tFrac) + hours[hi].temperature * tFrac
                val nowY = yForTemp(interpTemp)
                drawCircle(
                    color = colors.accent,
                    radius = 4.5.dp.toPx(),
                    center = Offset(nowX, nowY),
                )
                drawCircle(
                    color = colors.surface,
                    radius = 2.dp.toPx(),
                    center = Offset(nowX, nowY),
                )
            }

            // Scrubber highlight
            if (scrubbedIndex != null && scrubbedIndex in hours.indices) {
                val sx = xForIndex(scrubbedIndex)
                val sy = yForTemp(hours[scrubbedIndex].temperature)
                drawLine(
                    color = colors.ink.copy(alpha = 0.45f),
                    start = Offset(sx, topPad),
                    end = Offset(sx, topPad + plotH),
                    strokeWidth = 1.5.dp.toPx(),
                )
                drawCircle(
                    color = colors.accent,
                    radius = 5.dp.toPx(),
                    center = Offset(sx, sy),
                )
                drawCircle(
                    color = colors.surface,
                    radius = 2.dp.toPx(),
                    center = Offset(sx, sy),
                )
            }

            // X-axis hour labels (every ~4-6 hours)
            val labelIndices = if (hours.size <= 4) {
                hours.indices.toList()
            } else {
                listOf(0, hours.size / 4, hours.size / 2, (hours.size * 3) / 4, hours.lastIndex).distinct()
            }
            for (idx in labelIndices) {
                val hourZdt = hours[idx].time.atZone(zone)
                val label = String.format(Locale.ROOT, "%02d:00", hourZdt.hour)
                val measured = textMeasurer.measure(label, style = labelStyle)
                val cx = xForIndex(idx)
                val maxLabelX = (leftPad + plotW - measured.size.width).coerceAtLeast(leftPad)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (cx - measured.size.width / 2f).coerceIn(leftPad, maxLabelX),
                        y = topPad + plotH + 6.dp.toPx(),
                    ),
                )
            }
        }
    }
}

@Composable
private fun HourlyTable(
    hours: List<Forecast.Hour>,
    zone: ZoneId,
    now: Instant,
    isToday: Boolean,
    format: WeatherFormat,
) {
    val colors = LocalKitbagColors.current
    val currentHourValue = remember(now, zone, isToday) {
        if (isToday) now.atZone(zone).hour else null
    }

    val temps = remember(hours) { hours.map { it.temperature } }
    val minT = temps.minOrNull() ?: 0.0
    val maxT = temps.maxOrNull() ?: 1.0
    val winds = remember(hours) { hours.map { it.windSpeed } }
    val maxW = (winds.maxOrNull() ?: 1.0).coerceAtLeast(1.0)

    val rowLabels = listOf(
        R.string.weather_row_time,
        R.string.weather_row_sky,
        R.string.weather_row_temp,
        R.string.weather_row_feels,
        R.string.weather_row_rain_chance,
        R.string.weather_row_precip,
        R.string.weather_row_wind,
        R.string.weather_row_gusts,
        R.string.weather_row_humidity,
        R.string.weather_row_cloud,
        R.string.weather_row_uv,
        R.string.weather_row_pressure,
    )

    val cellHeight = 34.dp
    val colWidth = 68.dp

    Row(modifier = Modifier.fillMaxWidth()) {
        // Fixed left label column (12 rows)
        Column(
            modifier = Modifier
                .width(76.dp)
                .padding(start = 12.dp),
        ) {
            for (labelRes in rowLabels) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cellHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Scrollable hour columns
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (hour in hours) {
                val zdt = hour.time.atZone(zone)
                val isCurrentHour = currentHourValue != null && zdt.hour == currentHourValue

                val tempNorm = if (maxT > minT) ((hour.temperature - minT) / (maxT - minT)).toFloat().coerceIn(0f, 1f) else 0.5f
                val tempTint = colors.accent.copy(alpha = 0.04f + tempNorm * 0.14f)
                val popNorm = ((hour.precipitationProbability ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                val rainTint = if (popNorm > 0f) RAIN_CYAN.copy(alpha = 0.05f + popNorm * 0.17f) else Color.Transparent
                val precipNorm = ((hour.precipitation ?: 0.0) / 10.0).toFloat().coerceIn(0f, 1f)
                val precipTint = if (precipNorm > 0f) RAIN_CYAN.copy(alpha = 0.06f + precipNorm * 0.18f) else Color.Transparent
                val windNorm = (hour.windSpeed / maxW).toFloat().coerceIn(0f, 1f)
                val windTint = colors.accent.copy(alpha = 0.03f + windNorm * 0.11f)
                val humNorm = ((hour.humidity ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                val humTint = if (hour.humidity != null) RAIN_CYAN.copy(alpha = 0.03f + humNorm * 0.12f) else Color.Transparent
                val cloudNorm = ((hour.cloudCover ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                val cloudTint = if (hour.cloudCover != null) colors.inkMuted.copy(alpha = 0.03f + cloudNorm * 0.13f) else Color.Transparent
                val uvNorm = ((hour.uvIndex ?: 0.0) / 11.0).toFloat().coerceIn(0f, 1f)
                val uvTint = if ((hour.uvIndex ?: 0.0) > 0.0) colors.warning.copy(alpha = 0.04f + uvNorm * 0.16f) else Color.Transparent

                Column(
                    modifier = Modifier
                        .width(colWidth)
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (isCurrentHour) {
                                Modifier.border(1.5.dp, colors.accent, RoundedCornerShape(8.dp))
                            } else {
                                Modifier
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 1. Time
                    TableCell(height = cellHeight) {
                        Text(
                            text = String.format(Locale.ROOT, "%02d:00", zdt.hour),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrentHour) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrentHour) colors.accent else colors.ink,
                        )
                    }
                    // 2. Sky
                    TableCell(height = cellHeight) {
                        Icon(
                            imageVector = hour.kind.icon(hour.isDay),
                            contentDescription = stringResource(hour.kind.labelRes()),
                            tint = colors.ink,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    // 3. Temp
                    TableCell(height = cellHeight, tint = tempTint) {
                        Text(
                            text = format.temperature(hour.temperature),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink,
                        )
                    }
                    // 4. Feels
                    TableCell(height = cellHeight, tint = tempTint.copy(alpha = tempTint.alpha * 0.6f)) {
                        Text(
                            text = format.temperature(hour.apparentTemperature),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary,
                        )
                    }
                    // 5. Rain %
                    TableCell(height = cellHeight, tint = rainTint) {
                        Text(
                            text = hour.precipitationProbability?.let(format::percent) ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.ink,
                        )
                    }
                    // 6. Precip.
                    TableCell(height = cellHeight, tint = precipTint) {
                        Text(
                            text = hour.precipitation?.let(format::rainShort) ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary,
                        )
                    }
                    // 7. Wind + arrow
                    TableCell(height = cellHeight, tint = windTint) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "${format.windValue(hour.windSpeed).roundToInt()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.ink,
                            )
                            hour.windDirection?.let { deg ->
                                Icon(
                                    imageVector = Icons.Rounded.Navigation,
                                    contentDescription = WeatherFormat.compassIndex(deg)
                                        ?.let { stringArrayResource(R.array.compass_points)[it] },
                                    tint = colors.inkSecondary,
                                    modifier = Modifier
                                        .size(11.dp)
                                        .rotate(((deg + 180.0) % 360.0).toFloat()),
                                )
                            }
                        }
                    }
                    // 8. Gusts
                    TableCell(height = cellHeight) {
                        Text(
                            text = hour.windGusts?.let { "${format.windValue(it).roundToInt()}" } ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary,
                        )
                    }
                    // 9. Humidity
                    TableCell(height = cellHeight, tint = humTint) {
                        Text(
                            text = hour.humidity?.let(format::percent) ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.ink,
                        )
                    }
                    // 10. Cloud
                    TableCell(height = cellHeight, tint = cloudTint) {
                        Text(
                            text = hour.cloudCover?.let(format::percent) ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary,
                        )
                    }
                    // 11. UV
                    TableCell(height = cellHeight, tint = uvTint) {
                        Text(
                            text = hour.uvIndex?.let(MetricReader::formatUv) ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.ink,
                        )
                    }
                    // 12. Pressure
                    TableCell(height = cellHeight) {
                        Text(
                            text = hour.pressure?.let(format::pressureShort) ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TableCell(
    height: androidx.compose.ui.unit.Dp,
    tint: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(tint)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private val WeatherMetric.symbol: ImageVector
    get() = when (this) {
        WeatherMetric.TEMPERATURE -> Icons.Rounded.Thermostat
        WeatherMetric.SUN -> Icons.Rounded.WbTwilight
        WeatherMetric.UV -> Icons.Rounded.WbSunny
        WeatherMetric.RAIN -> Icons.Rounded.WaterDrop
        WeatherMetric.WIND -> Icons.Rounded.Air
        WeatherMetric.HUMIDITY -> Icons.Rounded.Opacity
        WeatherMetric.PRESSURE -> Icons.Rounded.Speed
        WeatherMetric.CLOUD -> Icons.Rounded.Cloud
    }

private val WeatherMetric.tint: Color
    get() = when (this) {
        WeatherMetric.TEMPERATURE, WeatherMetric.UV -> Color(0xFFF08A24)
        WeatherMetric.SUN -> Color(0xFFE0A800)
        WeatherMetric.RAIN -> Color(0xFF1EA7C9)
        WeatherMetric.WIND -> Color(0xFF1F9E93)
        WeatherMetric.HUMIDITY -> Color(0xFF2F7DE1)
        WeatherMetric.PRESSURE -> Color(0xFF5A5FD0)
        WeatherMetric.CLOUD -> Color(0xFF8A8A8E)
    }

@Composable
private fun DailyMetricTilesGrid(
    forecast: Forecast,
    day: Forecast.Day,
    format: WeatherFormat,
    onOpenMetricDetail: (WeatherMetric) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val columns = if (LocalDensity.current.fontScale >= 1.3f) 2 else 4

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in WeatherMetric.entries.chunked(columns)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (metric in row) {
                    val reading = MetricReader.reading(metric, forecast, day, format)
                    val title = stringResource(metric.titleRes)
                    val spoken = listOfNotNull(title, reading?.primary, reading?.secondary).joinToString(", ")
                    ThemedCard(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clearAndSetSemantics {
                                contentDescription = spoken
                                onClick { onOpenMetricDetail(metric); true }
                            },
                        onClick = { onOpenMetricDetail(metric) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(metric.symbol, contentDescription = null, tint = metric.tint, modifier = Modifier.size(18.dp))
                            Text(
                                text = reading?.primary ?: "—",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = reading?.secondary ?: " ",
                                fontSize = 10.sp,
                                color = colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherMetricDetailDialog(
    metric: WeatherMetric,
    forecast: Forecast,
    initialDate: LocalDate,
    todayDate: LocalDate,
    now: Instant,
    format: WeatherFormat,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val zone = forecast.zone
    var activeDate by remember(initialDate) { mutableStateOf(initialDate) }
    val selectedDay = forecast.day(activeDate) ?: forecast.daily.firstOrNull()
    val dayHours = remember(forecast, activeDate) { forecast.hours(on = activeDate) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(20.dp),
            color = colors.background,
            contentColor = colors.ink,
            border = BorderStroke(1.dp, colors.ruleStrong),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(metric.titleRes),
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.ink,
                        )
                        val dateText = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                            .withLocale(locale)
                            .format(activeDate.toJavaLocalDate())
                        Text(
                            text = if (activeDate == todayDate) {
                                "${stringResource(R.string.weather_today_label)} · $dateText"
                            } else {
                                dateText
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_dismiss),
                            tint = colors.ink,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Multi-day Canvas bar/line chart
                    if (forecast.daily.isNotEmpty()) {
                        SectionHeading(title = stringResource(R.string.weather_every_day))
                        ThemedCard(modifier = Modifier.fillMaxWidth()) {
                            MultiDayMetricChart(
                                metric = metric,
                                forecast = forecast,
                                selectedDate = activeDate,
                                format = format,
                                onSelectDate = { activeDate = it },
                            )
                        }

                        // Calendar grid covering all forecast days
                        MetricCalendarGrid(
                            metric = metric,
                            forecast = forecast,
                            selectedDate = activeDate,
                            todayDate = todayDate,
                            format = format,
                            onSelectDate = { activeDate = it },
                        )
                    }

                    // Hourly chart or SunStrip
                    SectionHeading(title = stringResource(R.string.weather_through_day))
                    ThemedCard(modifier = Modifier.fillMaxWidth()) {
                        if (metric == WeatherMetric.SUN) {
                            SunStrip(
                                day = selectedDay,
                                zone = zone,
                                now = now,
                                isToday = activeDate == todayDate,
                            )
                        } else {
                            HourlyMetricCanvas(
                                metric = metric,
                                hours = dayHours,
                                zone = zone,
                                format = format,
                            )
                        }
                    }

                    // Figures list
                    if (selectedDay != null) {
                        val figures = buildMetricFigures(
                            metric = metric,
                            forecast = forecast,
                            day = selectedDay,
                            format = format,
                            context = context,
                            locale = locale,
                        )
                        if (figures.isNotEmpty()) {
                            ThemedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    figures.forEachIndexed { index, (label, value) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.inkSecondary,
                                            )
                                            Text(
                                                text = value,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.ink,
                                            )
                                        }
                                        if (index < figures.lastIndex) {
                                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiDayMetricChart(
    metric: WeatherMetric,
    forecast: Forecast,
    selectedDate: LocalDate,
    format: WeatherFormat,
    onSelectDate: (LocalDate) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val days = forecast.daily
    val textMeasurer = rememberTextMeasurer()

    val readings = remember(days, metric, format.usesUSUnits) {
        days.map { day -> day to MetricReader.reading(metric, forecast, day, format) }
    }
    val values = readings.mapNotNull { it.second?.numericValue } +
        readings.mapNotNull { it.second?.secondaryNumericValue }
    val minVal = (values.minOrNull() ?: 0.0).let { if (metric == WeatherMetric.RAIN || metric == WeatherMetric.UV) 0.0 else it }
    val maxVal = (values.maxOrNull() ?: 1.0).let { if (it <= minVal) minVal + 1.0 else it }
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .pointerInput(days) {
                detectTapGestures { offset ->
                    if (days.isEmpty()) return@detectTapGestures
                    val leftPad = 8.dp.toPx()
                    val rightPad = 8.dp.toPx()
                    val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val colW = plotW / days.size
                    val idx = ((offset.x - leftPad) / colW).toInt().coerceIn(0, days.lastIndex)
                    onSelectDate(days[idx].date)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val leftPad = 8.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 22.dp.toPx()
            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val colW = plotW / days.size.coerceAtLeast(1)

            val labelStyle = TextStyle(color = colors.inkMuted, fontSize = 10.dp.toSp())

            for (i in days.indices) {
                val (day, reading) = readings[i]
                val cx = leftPad + (i + 0.5f) * colW
                val selected = day.date == selectedDate

                if (selected) {
                    drawRoundRect(
                        color = colors.accentSoft,
                        topLeft = Offset(cx - colW * 0.45f, topPad),
                        size = Size(colW * 0.9f, plotH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                }

                val primaryVal = reading?.numericValue
                if (primaryVal != null) {
                    if (metric == WeatherMetric.TEMPERATURE && reading.secondaryNumericValue != null) {
                        val hiY = topPad + (1f - ((primaryVal - minVal) / span).toFloat().coerceIn(0f, 1f)) * plotH
                        val loY = topPad + (1f - ((reading.secondaryNumericValue - minVal) / span).toFloat().coerceIn(0f, 1f)) * plotH
                        val barH = (loY - hiY).coerceAtLeast(6.dp.toPx())
                        drawRoundRect(
                            color = if (selected) colors.accent else colors.accent.copy(alpha = 0.55f),
                            topLeft = Offset(cx - 4.dp.toPx(), hiY),
                            size = Size(8.dp.toPx(), barH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    } else {
                        val norm = ((primaryVal - minVal) / span).toFloat().coerceIn(0.05f, 1f)
                        val barH = norm * plotH
                        val barColor = if (metric == WeatherMetric.RAIN) RAIN_CYAN else colors.accent
                        drawRoundRect(
                            color = if (selected) barColor else barColor.copy(alpha = 0.5f),
                            topLeft = Offset(cx - (colW * 0.28f), topPad + plotH - barH),
                            size = Size(colW * 0.56f, barH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                    }
                }

                if (i == 0 || i == days.lastIndex || selected) {
                    val text = "${day.date.month}/${day.date.day}"
                    val measured = textMeasurer.measure(text, style = labelStyle)
                    val maxLabelX = (size.width - measured.size.width).coerceAtLeast(0f)
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = (cx - measured.size.width / 2f).coerceIn(0f, maxLabelX),
                            y = topPad + plotH + 4.dp.toPx(),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricCalendarGrid(
    metric: WeatherMetric,
    forecast: Forecast,
    selectedDate: LocalDate,
    todayDate: LocalDate,
    format: WeatherFormat,
    onSelectDate: (LocalDate) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    val firstWeekday = remember(locale) {
        Weekday.from(WeekFields.of(locale).firstDayOfWeek)
    }
    val orderedWeekdays = remember(firstWeekday) { MonthGrid.columnOrder(firstWeekday) }
    val daysByDate = remember(forecast.daily) { forecast.daily.associateBy { it.date } }

    val startDate = forecast.daily.first().date
    val endDate = forecast.daily.last().date
    val leadOffset = ((startDate.weekday().rawValue - firstWeekday.rawValue) + 7) % 7
    val gridStart = startDate.addingDays(-leadOffset)
    val totalDays = endDate.daysSince(gridStart) + 1
    val weekCount = (totalDays + 6) / 7

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (wd in orderedWeekdays) {
                    Text(
                        text = wd.toJavaDayOfWeek().getDisplayName(JavaTextStyle.NARROW, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            for (w in 0 until weekCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (d in 0 until 7) {
                        val date = gridStart.addingDays(w * 7 + d)
                        val forecastDay = daysByDate[date]
                        val selected = date == selectedDate
                        val isToday = date == todayDate
                        val reading = forecastDay?.let { MetricReader.reading(metric, forecast, it, format) }

                        Surface(
                            onClick = { if (forecastDay != null) onSelectDate(date) },
                            enabled = forecastDay != null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                selected -> colors.accentSoft
                                isToday -> colors.surfaceElevated
                                else -> Color.Transparent
                            },
                            border = if (selected) BorderStroke(1.dp, colors.accent) else null,
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = date.day.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Normal,
                                    color = if (forecastDay != null) colors.ink else colors.inkMuted.copy(alpha = 0.35f),
                                )
                                if (reading != null) {
                                    Text(
                                        text = reading.primary.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) colors.accent else colors.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SunStrip(
    day: Forecast.Day?,
    zone: ZoneId,
    now: Instant,
    isToday: Boolean,
) {
    val colors = LocalKitbagColors.current
    val sunrise = day?.sunrise
    val sunset = day?.sunset
    if (sunrise == null || sunset == null) {
        Text(
            text = stringResource(R.string.weather_no_sun),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
        return
    }

    val startOfDay = day.date.atStartOfDay(zone).epochSecond
    val daySpan = 86400f
    val riseFrac = ((sunrise.epochSecond - startOfDay).toFloat() / daySpan).coerceIn(0f, 1f)
    val setFrac = ((sunset.epochSecond - startOfDay).toFloat() / daySpan).coerceIn(riseFrac, 1f)
    val nowFrac = if (isToday) ((now.epochSecond - startOfDay).toFloat() / daySpan).coerceIn(0f, 1f) else null

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
        ) {
            val pad = 10.dp.toPx()
            val w = (size.width - pad * 2f).coerceAtLeast(1f)
            val horizonY = size.height * 0.68f

            // Night baseline
            drawLine(
                color = colors.ruleStrong,
                start = Offset(pad, horizonY),
                end = Offset(pad + w, horizonY),
                strokeWidth = 2.dp.toPx(),
            )

            // Daylight arc
            val riseX = pad + riseFrac * w
            val setX = pad + setFrac * w
            val arcPath = Path().apply {
                moveTo(riseX, horizonY)
                quadraticTo(
                    (riseX + setX) / 2f,
                    pad - size.height * 0.12f,
                    setX,
                    horizonY,
                )
            }
            drawPath(
                path = arcPath,
                color = colors.warning,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )

            drawCircle(color = colors.warning, radius = 4.dp.toPx(), center = Offset(riseX, horizonY))
            drawCircle(color = colors.accent, radius = 4.dp.toPx(), center = Offset(setX, horizonY))

            if (nowFrac != null) {
                val nowX = pad + nowFrac * w
                drawLine(
                    color = colors.accent,
                    start = Offset(nowX, pad * 0.5f),
                    end = Offset(nowX, size.height - pad * 0.3f),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${stringResource(R.string.weather_detail_sunrise)}: ${MetricReader.formatTime(sunrise, zone)}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.ink,
            )
            Text(
                text = "${stringResource(R.string.weather_detail_sunset)}: ${MetricReader.formatTime(sunset, zone)}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.ink,
            )
        }
    }
}

@Composable
private fun HourlyMetricCanvas(
    metric: WeatherMetric,
    hours: List<Forecast.Hour>,
    zone: ZoneId,
    format: WeatherFormat,
) {
    val colors = LocalKitbagColors.current
    val textMeasurer = rememberTextMeasurer()

    val points = remember(hours, metric, format.usesUSUnits) {
        hours.map { h -> h to MetricReader.hourlyValue(metric, h, format) }
    }
    val nonNull = points.mapNotNull { it.second }
    if (nonNull.isEmpty()) {
        Text(
            text = stringResource(R.string.weather_no_hourly),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
        return
    }

    val minVal = if (metric == WeatherMetric.RAIN || metric == WeatherMetric.UV || metric == WeatherMetric.HUMIDITY || metric == WeatherMetric.CLOUD) {
        0.0
    } else {
        (nonNull.minOrNull() ?: 0.0) - 1.0
    }
    val maxVal = (nonNull.maxOrNull() ?: 1.0).let {
        when (metric) {
            WeatherMetric.HUMIDITY, WeatherMetric.CLOUD -> 100.0
            else -> if (it <= minVal) minVal + 1.0 else it
        }
    }
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp),
    ) {
        val leftPad = 8.dp.toPx()
        val rightPad = 8.dp.toPx()
        val topPad = 8.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val labelStyle = TextStyle(color = colors.inkMuted, fontSize = 10.dp.toSp())

        fun xFor(i: Int): Float =
            if (points.size <= 1) leftPad + plotW / 2f else leftPad + (i.toFloat() / (points.size - 1)) * plotW

        val path = Path()
        var started = false
        for (i in points.indices) {
            val v = points[i].second ?: continue
            val norm = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
            val x = xFor(i)
            val y = topPad + (1f - norm) * plotH
            if (metric == WeatherMetric.RAIN) {
                val barW = (plotW / points.size.coerceAtLeast(1) * 0.55f).coerceIn(3.dp.toPx(), 12.dp.toPx())
                drawRect(
                    color = RAIN_CYAN.copy(alpha = 0.6f),
                    topLeft = Offset(x - barW / 2f, y),
                    size = Size(barW, topPad + plotH - y),
                )
            } else {
                if (!started) {
                    path.moveTo(x, y)
                    started = true
                } else {
                    path.lineTo(x, y)
                }
            }
        }
        if (metric != WeatherMetric.RAIN && started) {
            drawPath(
                path = path,
                color = colors.accent,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        val labelIndices = listOf(0, points.size / 2, points.lastIndex).distinct()
        for (idx in labelIndices) {
            val hour = points[idx].first.time.atZone(zone).hour
            val measured = textMeasurer.measure(String.format(Locale.ROOT, "%02d:00", hour), style = labelStyle)
            val maxLabelX = (size.width - measured.size.width).coerceAtLeast(0f)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = (xFor(idx) - measured.size.width / 2f).coerceIn(0f, maxLabelX),
                    y = topPad + plotH + 4.dp.toPx(),
                ),
            )
        }
    }
}

private fun buildMetricFigures(
    metric: WeatherMetric,
    forecast: Forecast,
    day: Forecast.Day,
    format: WeatherFormat,
    context: android.content.Context,
    locale: Locale,
): List<Pair<String, String>> {
    val zone = forecast.zone
    val avgs = forecast.averages(day.date)
    return when (metric) {
        WeatherMetric.TEMPERATURE -> listOf(
            context.getString(R.string.weather_detail_high) to format.temperature(day.maxTemperature),
            context.getString(R.string.weather_detail_low) to format.temperature(day.minTemperature),
        )

        WeatherMetric.SUN -> buildList {
            day.sunrise?.let {
                add(context.getString(R.string.weather_detail_sunrise) to MetricReader.formatTime(it, zone, locale))
            }
            day.sunset?.let {
                add(context.getString(R.string.weather_detail_sunset) to MetricReader.formatTime(it, zone, locale))
            }
            MetricReader.daylightMinutes(day.sunrise, day.sunset)?.let { mins ->
                val hrs = mins / 60L
                val rem = mins % 60L
                add(
                    context.getString(R.string.weather_detail_daylight) to
                        context.getString(R.string.weather_duration_fmt, hrs, rem),
                )
            }
        }

        WeatherMetric.UV -> {
            val uv = day.uvIndexMax ?: avgs.uvIndex ?: return emptyList()
            listOf(
                context.getString(R.string.weather_detail_uv_max) to MetricReader.formatUv(uv),
                context.getString(R.string.weather_detail_level) to context.getString(MetricReader.uvLevelRes(uv)),
            )
        }

        WeatherMetric.RAIN -> buildList {
            day.precipitationSum?.let {
                add(context.getString(R.string.weather_detail_total) to format.rain(it))
            }
            day.precipitationProbabilityMax?.let {
                add(context.getString(R.string.weather_detail_chance) to format.percent(it))
            }
        }

        WeatherMetric.WIND -> buildList {
            (day.windSpeedMax ?: avgs.windSpeed)?.let {
                add(context.getString(R.string.weather_detail_wind_max) to format.wind(it))
            }
            day.windGustsMax?.let {
                add(context.getString(R.string.weather_detail_gust_max) to format.wind(it))
            }
        }

        WeatherMetric.HUMIDITY -> listOfNotNull(
            avgs.humidity?.let { context.getString(R.string.weather_detail_humidity_avg) to format.percent(it) },
        )

        WeatherMetric.PRESSURE -> listOfNotNull(
            avgs.pressure?.let { context.getString(R.string.weather_detail_pressure_avg) to format.pressure(it) },
        )

        WeatherMetric.CLOUD -> buildList {
            avgs.cloudCover?.let {
                add(context.getString(R.string.weather_detail_cloud_avg) to format.percent(it))
            }
            avgs.minVisibility?.let {
                add(context.getString(R.string.weather_detail_visibility_min) to format.distance(it))
            }
        }
    }
}

@Composable
private fun WeatherCreditFooter(
    fetchedAt: Instant,
    zone: ZoneId,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val updatedStr = remember(fetchedAt, zone, locale) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(locale)
            .format(fetchedAt.atZone(zone))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.weather_updated_fmt, updatedStr),
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkMuted,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.weather_credit_open_meteo),
                style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.Underline),
                color = colors.accent,
                modifier = Modifier.clickable {
                    openUrlSafely(context, OPEN_METEO_URL)
                },
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
            )
            Text(
                text = stringResource(R.string.weather_credit_cc_by),
                style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.Underline),
                color = colors.accent,
                modifier = Modifier.clickable {
                    openUrlSafely(context, CC_BY_URL)
                },
            )
        }
    }
}

@Composable
private fun PlacePickerDialog(
    weatherStore: WeatherStore,
    connection: Connection,
    onChoosePlace: (Place) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val scope = rememberCoroutineScope()
    val searchBlocked by weatherStore.searchBlocked.collectAsState()
    val searchFailed by weatherStore.searchFailed.collectAsState()

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            searching = true
            hasSearched = true
            results = weatherStore.search(q)
            searching = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 28.dp),
            shape = RoundedCornerShape(20.dp),
            color = colors.background,
            contentColor = colors.ink,
            border = BorderStroke(1.dp, colors.ruleStrong),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.weather_place_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = colors.ink,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.weather_place_search_hint)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = colors.inkSecondary,
                            )
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Button(
                        onClick = { runSearch() },
                        enabled = query.isNotBlank() && !searching,
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.weather_place_search_action))
                    }
                }

                when {
                    searching -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.accent)
                        }
                    }

                    searchBlocked != null -> {
                        Text(
                            text = blockMessage(searchBlocked!!, connection),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.warning,
                        )
                    }

                    searchFailed -> {
                        Text(
                            text = stringResource(R.string.weather_place_search_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.danger,
                        )
                    }

                    hasSearched && results.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.weather_place_not_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(maxHeight = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(results, key = { "${it.name}_${it.latitude}_${it.longitude}" }) { candidate ->
                                Surface(
                                    onClick = { onChoosePlace(candidate) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.surface,
                                    contentColor = colors.ink,
                                    border = BorderStroke(1.dp, colors.rule),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                    ) {
                                        Text(
                                            text = candidate.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.ink,
                                        )
                                        if (candidate.detail.isNotBlank()) {
                                            Text(
                                                text = candidate.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.inkSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun blockMessage(block: FetchBlock, connection: Connection): String = when (block) {
    FetchBlock.NOT_ON_MOBILE -> stringResource(R.string.data_use_blocked_not_on_mobile)
    FetchBlock.MONTHLY_LIMIT -> stringResource(R.string.data_use_blocked_monthly_limit)
    FetchBlock.MANUAL_ONLY -> stringResource(
        if (connection == Connection.WIFI) {
            R.string.data_use_blocked_manual_wifi
        } else {
            R.string.data_use_blocked_manual_mobile
        },
    )
}

private fun openUrlSafely(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        // No browser installed.
    }
}
