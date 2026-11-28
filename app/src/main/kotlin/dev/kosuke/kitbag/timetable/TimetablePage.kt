package dev.kosuke.kitbag.timetable

import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.withSave
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.blockColor
import dev.kosuke.kitbag.theme.inkColor
import dev.kosuke.kitbag.theme.strongColor
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.ceil

/**
 * Standard PostScript point dimensions for A4 portrait output (595 x 842 pt).
 */
object Paper {
    const val A4_WIDTH: Float = 595f
    const val A4_HEIGHT: Float = 842f
    const val A4_WIDTH_INT: Int = 595
    const val A4_HEIGHT_INT: Int = 842
    const val ASPECT_RATIO: Float = A4_WIDTH / A4_HEIGHT
}

enum class TimetablePageStyle {
    SCREEN,
    PAPER,
}

/**
 * Geometric measurements for rendering a timetable page onto Compose Canvas or Android PdfDocument.
 */
data class TimetablePageLayout(
    val width: Float,
    val height: Float,
    val style: TimetablePageStyle,
    val hourCount: Int,
    val dayCount: Int,
    val marginX: Float,
    val marginTop: Float,
    val marginBottom: Float,
    val titleHeight: Float,
    val dayHeaderTop: Float,
    val dayHeaderHeight: Float,
    val timeColumnWidth: Float,
    val gridLeft: Float,
    val gridTop: Float,
    val gridWidth: Float,
    val gridHeight: Float,
    val columnWidth: Float,
    val rowHeight: Float,
    val legendColumns: Int,
    val legendRows: Int,
    val legendTop: Float,
    val legendHeight: Float,
    val legendRowHeight: Float,
    val legendHeaderHeight: Float,
) {
    fun columnX(dayIndex: Int): Float = gridLeft + dayIndex * columnWidth

    fun yForMinutes(minutes: Int, startHour: Int): Float {
        val elapsedHours = (minutes - startHour * 60) / 60f
        return gridTop + elapsedHours * rowHeight
    }

    companion object {
        private const val LEGEND_COLUMNS = 5

        fun compute(
            width: Float,
            height: Float,
            style: TimetablePageStyle,
            hourCount: Int,
            dayCount: Int,
            courseCount: Int,
            showsLegend: Boolean,
        ): TimetablePageLayout {
            val scale = (width / Paper.A4_WIDTH).coerceAtLeast(0.1f)
            val safeHours = hourCount.coerceAtLeast(1)
            val safeDays = dayCount.coerceAtLeast(1)
            val legendRows = if (!showsLegend || courseCount <= 0) {
                0
            } else {
                ceil(courseCount.toDouble() / LEGEND_COLUMNS.toDouble()).toInt()
            }

            val marginX = (if (style == TimetablePageStyle.PAPER) 28f else 14f) * scale
            val marginTop = (if (style == TimetablePageStyle.PAPER) 26f else 12f) * scale
            val marginBottom = (if (style == TimetablePageStyle.PAPER) 22f else 12f) * scale
            val titleHeight = (if (style == TimetablePageStyle.PAPER) 30f else 22f) * scale
            val dayHeaderHeight = 18f * scale
            val timeColumnWidth = 34f * scale

            val legendRowHeight = 15f * scale
            val legendHeaderHeight = if (legendRows > 0) 15f * scale else 0f
            val legendGap = if (legendRows > 0) 10f * scale else 0f
            val legendHeight = if (legendRows > 0) {
                legendHeaderHeight + legendRows * legendRowHeight
            } else {
                0f
            }

            val legendTop = (height - marginBottom - legendHeight).coerceAtLeast(marginTop + titleHeight + dayHeaderHeight + 40f * scale)
            val dayHeaderTop = marginTop + titleHeight
            val gridLeft = marginX + timeColumnWidth
            val gridTop = dayHeaderTop + dayHeaderHeight
            val gridWidth = (width - marginX - gridLeft).coerceAtLeast(1f)
            val gridBottom = (legendTop - legendGap).coerceAtLeast(gridTop + 1f)
            val gridHeight = (gridBottom - gridTop).coerceAtLeast(1f)

            return TimetablePageLayout(
                width = width,
                height = height,
                style = style,
                hourCount = safeHours,
                dayCount = safeDays,
                marginX = marginX,
                marginTop = marginTop,
                marginBottom = marginBottom,
                titleHeight = titleHeight,
                dayHeaderTop = dayHeaderTop,
                dayHeaderHeight = dayHeaderHeight,
                timeColumnWidth = timeColumnWidth,
                gridLeft = gridLeft,
                gridTop = gridTop,
                gridWidth = gridWidth,
                gridHeight = gridHeight,
                columnWidth = gridWidth / safeDays,
                rowHeight = gridHeight / safeHours,
                legendColumns = LEGEND_COLUMNS,
                legendRows = legendRows,
                legendTop = legendTop,
                legendHeight = legendHeight,
                legendRowHeight = legendRowHeight,
                legendHeaderHeight = legendHeaderHeight,
            )
        }
    }
}

private data class PlacedSlot(
    val slot: Timetable.Slot,
    val dayIndex: Int,
    val subColumn: Int,
    val subColumnCount: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private fun placeSlots(
    timetable: Timetable,
    visibleDays: List<Weekday>,
    startHour: Int,
    layout: TimetablePageLayout,
): List<PlacedSlot> {
    val result = ArrayList<PlacedSlot>()
    visibleDays.forEachIndexed { dayIndex, weekday ->
        val daySlots = timetable.slots(on = weekday)
        if (daySlots.isEmpty()) return@forEachIndexed

        // Cluster overlapping slots to assign side-by-side columns cleanly.
        val clusters = ArrayList<MutableList<Timetable.Slot>>()
        var currentCluster = ArrayList<Timetable.Slot>()
        var clusterMaxEnd = -1
        for (slot in daySlots) {
            if (currentCluster.isEmpty() || slot.meeting.start.minutes < clusterMaxEnd) {
                currentCluster.add(slot)
                clusterMaxEnd = maxOf(clusterMaxEnd, slot.meeting.end.minutes)
            } else {
                clusters.add(currentCluster)
                currentCluster = arrayListOf(slot)
                clusterMaxEnd = slot.meeting.end.minutes
            }
        }
        if (currentCluster.isNotEmpty()) {
            clusters.add(currentCluster)
        }

        val colLeft = layout.columnX(dayIndex)
        val inset = 1.5f * (layout.width / Paper.A4_WIDTH)
        for (cluster in clusters) {
            val columnEnds = ArrayList<Int>()
            val assigned = ArrayList<Pair<Timetable.Slot, Int>>()
            for (slot in cluster) {
                var placedCol = -1
                for (c in columnEnds.indices) {
                    if (columnEnds[c] <= slot.meeting.start.minutes) {
                        placedCol = c
                        columnEnds[c] = slot.meeting.end.minutes
                        break
                    }
                }
                if (placedCol < 0) {
                    placedCol = columnEnds.size
                    columnEnds.add(slot.meeting.end.minutes)
                }
                assigned.add(slot to placedCol)
            }
            val subCols = columnEnds.size.coerceAtLeast(1)
            val subWidth = (layout.columnWidth - inset * 2f) / subCols
            for ((slot, subCol) in assigned) {
                val top = layout.yForMinutes(slot.meeting.start.minutes, startHour) + inset * 0.5f
                val bottom = layout.yForMinutes(slot.meeting.end.minutes, startHour) - inset * 0.5f
                val left = colLeft + inset + subCol * subWidth
                result.add(
                    PlacedSlot(
                        slot = slot,
                        dayIndex = dayIndex,
                        subColumn = subCol,
                        subColumnCount = subCols,
                        left = left,
                        top = top,
                        width = (subWidth - inset * 0.5f).coerceAtLeast(4f),
                        height = (bottom - top).coerceAtLeast(4f),
                    ),
                )
            }
        }
    }
    return result
}

/**
 * Interactive or print-styled A4 timetable canvas supporting SCREEN nowLine and PAPER 5-column Notes legend.
 */
@Composable
fun TimetablePageCanvas(
    timetable: Timetable,
    style: TimetablePageStyle,
    now: Instant,
    zone: ZoneId,
    modifier: Modifier = Modifier,
    onSelectCourse: ((Course) -> Unit)? = null,
) {
    val colors = LocalKitbagColors.current
    val textMeasurer = rememberTextMeasurer()
    val locale = Locale.getDefault()

    val hourRange = timetable.hourRange
    val startHour = hourRange.first
    val hourCount = (hourRange.last - hourRange.first + 1).coerceAtLeast(1)
    val visibleDays = timetable.visibleDays
    val courses = timetable.courses
    val showsLegend = style == TimetablePageStyle.PAPER && courses.isNotEmpty()
    val isDarkCanvas = style == TimetablePageStyle.SCREEN && colors.isDark

    val termTitle = timetable.title.ifBlank { stringResource(R.string.timetable_untitled_term) }
    val pageHeading = stringResource(R.string.timetable_page_heading_fmt, termTitle)
    val notesHeading = stringResource(R.string.timetable_notes_legend)

    val paperBg = if (style == TimetablePageStyle.PAPER) Color.White else colors.surface
    val ink = if (style == TimetablePageStyle.PAPER) Color(0xFF1F1A17) else colors.ink
    val secondaryInk = if (style == TimetablePageStyle.PAPER) Color(0xFF5A524B) else colors.inkSecondary
    val gridRule = if (style == TimetablePageStyle.PAPER) Color(0xFFD9D3C8) else colors.rule
    val strongRule = if (style == TimetablePageStyle.PAPER) Color(0xFFAFA79B) else colors.ruleStrong
    val accentColor = if (style == TimetablePageStyle.PAPER) Color(0xFF8C2F39) else colors.accent

    val zonedNow = remember(now, zone) { ZonedDateTime.ofInstant(now, zone) }
    val todayDate = remember(now, zone) { LocalDate.from(now, zone) }
    val todayWeekday = remember(todayDate) { todayDate.weekday() }
    val nowMinutes = zonedNow.hour * 60 + zonedNow.minute

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val tapModifier = if (onSelectCourse != null) {
        Modifier.pointerInput(timetable, style, canvasSize) {
            detectTapGestures { offset ->
                if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                val layout = TimetablePageLayout.compute(
                    width = canvasSize.width.toFloat(),
                    height = canvasSize.height.toFloat(),
                    style = style,
                    hourCount = hourCount,
                    dayCount = visibleDays.size,
                    courseCount = courses.size,
                    showsLegend = showsLegend,
                )
                val placed = placeSlots(timetable, visibleDays, startHour, layout)
                val hit = placed.lastOrNull { slot ->
                    offset.x >= slot.left &&
                        offset.x <= slot.left + slot.width &&
                        offset.y >= slot.top &&
                        offset.y <= slot.top + slot.height
                }
                if (hit != null) {
                    onSelectCourse(hit.slot.course)
                }
            }
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(Paper.ASPECT_RATIO)
            .clip(RoundedCornerShape(if (style == TimetablePageStyle.PAPER) 4.dp else 12.dp))
            .background(paperBg)
            .onSizeChanged { canvasSize = it }
            .then(tapModifier),
    ) {
        val layout = TimetablePageLayout.compute(
            width = size.width,
            height = size.height,
            style = style,
            hourCount = hourCount,
            dayCount = visibleDays.size,
            courseCount = courses.size,
            showsLegend = showsLegend,
        )
        val scale = (size.width / Paper.A4_WIDTH).coerceAtLeast(0.1f)

        drawRect(color = paperBg, size = size)

        // Page title
        val titleMaxWidth = (layout.width - layout.marginX * 2f).toInt().coerceAtLeast(1)
        val titleMaxHeight = layout.titleHeight.toInt().coerceAtLeast(1)
        val titleMeasured = textMeasurer.measure(
            text = pageHeading,
            style = TextStyle(
                color = ink,
                fontSize = (13f * scale).toSp(),
                fontWeight = FontWeight.SemiBold,
            ),
            constraints = Constraints(maxWidth = titleMaxWidth, maxHeight = titleMaxHeight),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        drawText(
            textLayoutResult = titleMeasured,
            topLeft = Offset(layout.marginX, layout.marginTop),
        )

        // Day headers
        visibleDays.forEachIndexed { dayIndex, weekday ->
            val label = weekday.toJavaDayOfWeek().getDisplayName(JavaTextStyle.SHORT, locale)
            val isToday = style == TimetablePageStyle.SCREEN && weekday == todayWeekday
            val x = layout.columnX(dayIndex)
            val measured = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = if (isToday) accentColor else secondaryInk,
                    fontSize = (9.5f * scale).toSp(),
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
                constraints = Constraints(maxWidth = layout.columnWidth.toInt().coerceAtLeast(1)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x + (layout.columnWidth - measured.size.width) / 2f,
                    layout.dayHeaderTop + (layout.dayHeaderHeight - measured.size.height) / 2f,
                ),
            )
        }

        // Hour gridlines & axis labels
        for (h in 0..hourCount) {
            val y = layout.gridTop + h * layout.rowHeight
            drawLine(
                color = if (h == 0 || h == hourCount) strongRule else gridRule,
                start = Offset(layout.gridLeft, y),
                end = Offset(layout.gridLeft + layout.gridWidth, y),
                strokeWidth = (if (h == 0 || h == hourCount) 1.2f else 0.7f) * scale,
            )
            if (h < hourCount) {
                val hourLabel = "${startHour + h}:00"
                val measured = textMeasurer.measure(
                    text = hourLabel,
                    style = TextStyle(
                        color = secondaryInk,
                        fontSize = (8f * scale).toSp(),
                    ),
                    maxLines = 1,
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        (layout.gridLeft - measured.size.width - 5f * scale).coerceAtLeast(layout.marginX),
                        y - measured.size.height * 0.45f,
                    ),
                )
            }
        }

        // Day column borders
        for (d in 0..visibleDays.size) {
            val x = layout.columnX(d)
            drawLine(
                color = if (d == 0 || d == visibleDays.size) strongRule else gridRule,
                start = Offset(x, layout.gridTop),
                end = Offset(x, layout.gridTop + layout.gridHeight),
                strokeWidth = (if (d == 0 || d == visibleDays.size) 1.2f else 0.7f) * scale,
            )
        }

        // Course meeting blocks
        val placed = placeSlots(timetable, visibleDays, startHour, layout)
        for (block in placed) {
            drawCourseBlock(
                block = block,
                isDark = isDarkCanvas,
                scale = scale,
                textMeasurer = textMeasurer,
            )
        }

        // Current-time indicator line in SCREEN style
        if (style == TimetablePageStyle.SCREEN) {
            val minGridMinutes = startHour * 60
            val maxGridMinutes = (startHour + hourCount) * 60
            val withinDates = !timetable.hasDates || timetable.contains(todayDate)
            if (withinDates && nowMinutes in minGridMinutes..maxGridMinutes) {
                val nowY = layout.yForMinutes(nowMinutes, startHour)
                drawLine(
                    color = accentColor.copy(alpha = 0.45f),
                    start = Offset(layout.gridLeft, nowY),
                    end = Offset(layout.gridLeft + layout.gridWidth, nowY),
                    strokeWidth = 1f * scale,
                )
                val todayIdx = visibleDays.indexOf(todayWeekday)
                if (todayIdx >= 0) {
                    val colStart = layout.columnX(todayIdx)
                    drawLine(
                        color = accentColor,
                        start = Offset(colStart, nowY),
                        end = Offset(colStart + layout.columnWidth, nowY),
                        strokeWidth = 2f * scale,
                    )
                }
                drawCircle(
                    color = accentColor,
                    radius = 3.2f * scale,
                    center = Offset(layout.gridLeft, nowY),
                )
            }
        }

        // 5-column Notes legend in PAPER style
        if (showsLegend) {
            drawLegendOnCanvas(
                courses = courses,
                notesHeading = notesHeading,
                layout = layout,
                ink = ink,
                secondaryInk = secondaryInk,
                scale = scale,
                textMeasurer = textMeasurer,
            )
        }
    }
}

private fun DrawScope.drawCourseBlock(
    block: PlacedSlot,
    isDark: Boolean,
    scale: Float,
    textMeasurer: TextMeasurer,
) {
    val course = block.slot.course
    val fill = course.color.blockColor(isDark)
    val accent = course.color.strongColor()
    val textInk = course.color.inkColor(isDark)
    val radius = 3.5f * scale

    drawRoundRect(
        color = fill,
        topLeft = Offset(block.left, block.top),
        size = Size(block.width, block.height),
        cornerRadius = CornerRadius(radius, radius),
    )
    drawRect(
        color = accent,
        topLeft = Offset(block.left, block.top),
        size = Size((3f * scale).coerceAtMost(block.width * 0.25f), block.height),
    )

    val padX = 5f * scale
    val padY = 2.5f * scale
    val availWidth = (block.width - padX - 2f * scale).toInt().coerceAtLeast(1)
    val availHeight = (block.height - padY * 2f).toInt().coerceAtLeast(1)
    if (availWidth < 8 || availHeight < 8) return

    val codeText = course.code.ifBlank { course.title }
    val codeMeasure = textMeasurer.measure(
        text = codeText,
        style = TextStyle(
            color = textInk,
            fontSize = (8.2f * scale).toSp(),
            fontWeight = FontWeight.Bold,
        ),
        constraints = Constraints(maxWidth = availWidth, maxHeight = availHeight),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    drawText(
        textLayoutResult = codeMeasure,
        topLeft = Offset(block.left + padX, block.top + padY),
    )

    val nextY = block.top + padY + codeMeasure.size.height + 1f * scale
    val remainingHeight = (block.top + block.height - padY - nextY).toInt()
    if (remainingHeight > 10) {
        val detail = listOfNotNull(
            block.slot.meeting.label.takeIf { it.isNotBlank() },
            block.slot.meeting.location.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (detail.isNotBlank()) {
            val detailMeasure = textMeasurer.measure(
                text = detail,
                style = TextStyle(
                    color = textInk.copy(alpha = 0.85f),
                    fontSize = (7f * scale).toSp(),
                ),
                constraints = Constraints(maxWidth = availWidth, maxHeight = remainingHeight),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            drawText(
                textLayoutResult = detailMeasure,
                topLeft = Offset(block.left + padX, nextY),
            )
        }
    }
}

private fun DrawScope.drawLegendOnCanvas(
    courses: List<Course>,
    notesHeading: String,
    layout: TimetablePageLayout,
    ink: Color,
    secondaryInk: Color,
    scale: Float,
    textMeasurer: TextMeasurer,
) {
    val contentWidth = layout.width - layout.marginX * 2f
    val headingMeasured = textMeasurer.measure(
        text = notesHeading,
        style = TextStyle(
            color = ink,
            fontSize = (8.5f * scale).toSp(),
            fontWeight = FontWeight.SemiBold,
        ),
        constraints = Constraints(maxWidth = contentWidth.toInt().coerceAtLeast(1)),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    drawText(
        textLayoutResult = headingMeasured,
        topLeft = Offset(layout.marginX, layout.legendTop),
    )
    val colWidth = contentWidth / layout.legendColumns
    val startY = layout.legendTop + layout.legendHeaderHeight

    courses.forEachIndexed { index, course ->
        val col = index % layout.legendColumns
        val row = index / layout.legendColumns
        val cellX = layout.marginX + col * colWidth
        val cellY = startY + row * layout.legendRowHeight
        val swatchSize = 6.5f * scale

        drawRoundRect(
            color = course.color.strongColor(),
            topLeft = Offset(cellX, cellY + (layout.legendRowHeight - swatchSize) / 2f),
            size = Size(swatchSize, swatchSize),
            cornerRadius = CornerRadius(1.5f * scale, 1.5f * scale),
        )

        val label = listOfNotNull(
            course.code.takeIf { it.isNotBlank() },
            course.title.takeIf { it.isNotBlank() },
        ).joinToString(" ")
        val textLeft = cellX + swatchSize + 3.5f * scale
        val maxTextW = (colWidth - swatchSize - 7f * scale).toInt().coerceAtLeast(1)
        val measured = textMeasurer.measure(
            text = label,
            style = TextStyle(
                color = secondaryInk,
                fontSize = (7f * scale).toSp(),
            ),
            constraints = Constraints(maxWidth = maxTextW),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(textLeft, cellY + (layout.legendRowHeight - measured.size.height) / 2f),
        )
    }
}

/**
 * Renders an A4 portrait (595 x 842 pt) PDF document via [android.graphics.pdf.PdfDocument].
 */
object TimetablePdfRenderer {
    fun writeA4Pdf(
        timetable: Timetable,
        pageHeading: String,
        notesLegendHeading: String,
        outputStream: OutputStream,
        locale: Locale = Locale.getDefault(),
    ) {
        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(
                Paper.A4_WIDTH_INT,
                Paper.A4_HEIGHT_INT,
                1,
            ).create()
            val page = document.startPage(pageInfo)
            drawA4Page(
                canvas = page.canvas,
                timetable = timetable,
                pageHeading = pageHeading,
                notesLegendHeading = notesLegendHeading,
                locale = locale,
            )
            document.finishPage(page)
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun drawA4Page(
        canvas: android.graphics.Canvas,
        timetable: Timetable,
        pageHeading: String,
        notesLegendHeading: String,
        locale: Locale,
    ) {
        val hourRange = timetable.hourRange
        val startHour = hourRange.first
        val hourCount = (hourRange.last - hourRange.first + 1).coerceAtLeast(1)
        val visibleDays = timetable.visibleDays
        val courses = timetable.courses
        val layout = TimetablePageLayout.compute(
            width = Paper.A4_WIDTH,
            height = Paper.A4_HEIGHT,
            style = TimetablePageStyle.PAPER,
            hourCount = hourCount,
            dayCount = visibleDays.size,
            courseCount = courses.size,
            showsLegend = courses.isNotEmpty(),
        )

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
        canvas.drawRect(0f, 0f, Paper.A4_WIDTH, Paper.A4_HEIGHT, bgPaint)

        val inkColor = 0xFF1F1A17.toInt()
        val secondaryColor = 0xFF5A524B.toInt()
        val gridRuleColor = 0xFFD9D3C8.toInt()
        val strongRuleColor = 0xFFAFA79B.toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 14f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val titleWidth = (layout.width - layout.marginX * 2f).toInt().coerceAtLeast(4)
        val titleLayout = StaticLayout.Builder
            .obtain(pageHeading, 0, pageHeading.length, titlePaint, titleWidth)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.withSave {
            clipRect(layout.marginX, layout.marginTop, layout.width - layout.marginX, layout.dayHeaderTop)
            translate(layout.marginX, layout.marginTop + 2f)
            titleLayout.draw(this)
        }

        val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        visibleDays.forEachIndexed { dayIndex, weekday ->
            val label = weekday.toJavaDayOfWeek().getDisplayName(JavaTextStyle.SHORT, locale)
            val centerX = layout.columnX(dayIndex) + layout.columnWidth / 2f
            val baselineY = layout.dayHeaderTop + layout.dayHeaderHeight * 0.68f
            canvas.drawText(label, centerX, baselineY, dayPaint)
        }

        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 0.7f }
        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = 8f
            textAlign = Paint.Align.RIGHT
        }
        for (h in 0..hourCount) {
            val y = layout.gridTop + h * layout.rowHeight
            rulePaint.color = if (h == 0 || h == hourCount) strongRuleColor else gridRuleColor
            rulePaint.strokeWidth = if (h == 0 || h == hourCount) 1.2f else 0.7f
            canvas.drawLine(layout.gridLeft, y, layout.gridLeft + layout.gridWidth, y, rulePaint)
            if (h < hourCount) {
                canvas.drawText("${startHour + h}:00", layout.gridLeft - 5f, y + 3f, hourPaint)
            }
        }
        for (d in 0..visibleDays.size) {
            val x = layout.columnX(d)
            rulePaint.color = if (d == 0 || d == visibleDays.size) strongRuleColor else gridRuleColor
            rulePaint.strokeWidth = if (d == 0 || d == visibleDays.size) 1.2f else 0.7f
            canvas.drawLine(x, layout.gridTop, x, layout.gridTop + layout.gridHeight, rulePaint)
        }

        val blockFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val blockAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val codeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val detailTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 7f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val placed = placeSlots(timetable, visibleDays, startHour, layout)
        for (block in placed) {
            val course = block.slot.course
            blockFillPaint.color = course.color.blockColor(isDark = false).toArgb()
            blockAccentPaint.color = course.color.strongColor().toArgb()
            val textColor = course.color.inkColor(isDark = false).toArgb()

            val rect = RectF(block.left, block.top, block.left + block.width, block.top + block.height)
            canvas.drawRoundRect(rect, 3.5f, 3.5f, blockFillPaint)
            canvas.drawRect(
                block.left,
                block.top,
                block.left + minOf(3f, block.width * 0.25f),
                block.top + block.height,
                blockAccentPaint,
            )

            val padX = 5f
            val padY = 2.5f
            val innerWidth = (block.width - padX - 2f).toInt().coerceAtLeast(4)
            codeTextPaint.color = textColor
            val codeText = course.code.ifBlank { course.title }
            val codeLayout = StaticLayout.Builder
                .obtain(codeText, 0, codeText.length, codeTextPaint, innerWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

            canvas.withSave {
                clipRect(block.left, block.top, block.left + block.width, block.top + block.height)
                translate(block.left + padX, block.top + padY)
                codeLayout.draw(this)
                val detail = listOfNotNull(
                    block.slot.meeting.label.takeIf { it.isNotBlank() },
                    block.slot.meeting.location.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (detail.isNotBlank() && block.height - codeLayout.height - padY * 2 > 10f) {
                    translate(0f, codeLayout.height + 1.5f)
                    detailTextPaint.color = textColor
                    val detailLayout = StaticLayout.Builder
                        .obtain(detail, 0, detail.length, detailTextPaint, innerWidth)
                        .setMaxLines(2)
                        .setEllipsize(TextUtils.TruncateAt.END)
                        .build()
                    detailLayout.draw(this)
                }
            }
        }

        if (courses.isNotEmpty()) {
            val legendHeadingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 8.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(notesLegendHeading, layout.marginX, layout.legendTop + 10f, legendHeadingPaint)

            val contentWidth = layout.width - layout.marginX * 2f
            val colWidth = contentWidth / layout.legendColumns
            val startY = layout.legendTop + layout.legendHeaderHeight
            val legendTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondaryColor
                textSize = 7f
            }

            courses.forEachIndexed { index, course ->
                val col = index % layout.legendColumns
                val row = index / layout.legendColumns
                val cellX = layout.marginX + col * colWidth
                val cellY = startY + row * layout.legendRowHeight
                val swatchSize = 6.5f
                blockAccentPaint.color = course.color.strongColor().toArgb()
                canvas.drawRoundRect(
                    cellX,
                    cellY + (layout.legendRowHeight - swatchSize) / 2f,
                    cellX + swatchSize,
                    cellY + (layout.legendRowHeight + swatchSize) / 2f,
                    1.5f,
                    1.5f,
                    blockAccentPaint,
                )
                val label = listOfNotNull(
                    course.code.takeIf { it.isNotBlank() },
                    course.title.takeIf { it.isNotBlank() },
                ).joinToString(" ")
                val textWidth = (colWidth - swatchSize - 7f).toInt().coerceAtLeast(4)
                val itemLayout = StaticLayout.Builder
                    .obtain(label, 0, label.length, legendTextPaint, textWidth)
                    .setMaxLines(1)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .build()
                canvas.withSave {
                    clipRect(cellX + swatchSize + 3.5f, cellY, cellX + colWidth - 2f, cellY + layout.legendRowHeight)
                    translate(cellX + swatchSize + 3.5f, cellY + (layout.legendRowHeight - itemLayout.height) / 2f)
                    itemLayout.draw(this)
                }
            }
        }
    }
}

/**
 * Full-screen zoomable timetable viewer supporting 1x..4x pinch/pan and zoom buttons.
 */
@Composable
fun ZoomableTimetableDialog(
    timetable: Timetable,
    now: Instant,
    zone: ZoneId,
    onSharePdf: () -> Unit,
    onSavePdf: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(candidate: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || viewportSize.width <= 0 || viewportSize.height <= 0) {
            return Offset.Zero
        }
        val maxX = viewportSize.width * (targetScale - 1f) * 0.5f
        val maxY = viewportSize.height * (targetScale - 1f) * 0.5f
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY),
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = colors.background,
            contentColor = colors.ink,
            border = BorderStroke(1.dp, colors.ruleStrong),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${(scale * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkSecondary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val next = (scale - 0.5f).coerceIn(1f, 4f)
                                scale = next
                                offset = clampOffset(offset, next)
                            },
                            enabled = scale > 1f,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomOut,
                                contentDescription = stringResource(R.string.timetable_zoom_out),
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = (scale + 0.5f).coerceIn(1f, 4f)
                                scale = next
                                offset = clampOffset(offset, next)
                            },
                            enabled = scale < 4f,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomIn,
                                contentDescription = stringResource(R.string.timetable_zoom_in),
                            )
                        }
                        IconButton(onClick = onSharePdf) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.timetable_export_pdf),
                            )
                        }
                        IconButton(onClick = onSavePdf) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(R.string.action_save),
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_dismiss),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp)
                        .clipToBounds()
                        .onSizeChanged { viewportSize = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                val nextOffset = clampOffset(offset + pan, nextScale)
                                scale = nextScale
                                offset = nextOffset
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    TimetablePageCanvas(
                        timetable = timetable,
                        style = TimetablePageStyle.PAPER,
                        now = now,
                        zone = zone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            }
        }
    }
}
