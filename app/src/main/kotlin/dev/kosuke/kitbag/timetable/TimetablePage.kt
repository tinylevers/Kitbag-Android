package dev.kosuke.kitbag.timetable

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.withSave
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.support.hourLabel
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.MatchDialogBars
import dev.kosuke.kitbag.theme.blockColor
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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

/**
 * [PAPER] follows the printed timetable it was modelled on: A4, everything written in every block, and a legend of the
 * courses. [SCREEN] keeps the A4 proportions but writes in each block only what fits, in sizes that stay readable.
 */
enum class TimetablePageStyle {
    SCREEN,
    PAPER,
}

/**
 * Every measure of the page, from the A4 sizes of the printed original. [unit] is what one of those sizes is in pixels
 * (or points): the width's share of A4 on paper, the screen's density on the screen.
 */
data class TimetablePageLayout(
    val width: Float,
    val height: Float,
    val style: TimetablePageStyle,
    val hourCount: Int,
    val dayCount: Int,
    val unit: Float,
    val legendRows: Int,
) {
    val isPaper: Boolean get() = style == TimetablePageStyle.PAPER

    /** The width of the page compared with A4's. */
    val scale: Float get() = width / Paper.A4_WIDTH

    val margin: Float get() = (if (isPaper) 36f else 10f) * unit
    val titleHeight: Float get() = (if (isPaper) 28f else 24f) * unit
    private val gap: Float get() = (if (isPaper) 14f else 8f) * unit
    val gridTop: Float get() = margin + titleHeight + gap
    val headerHeight: Float get() = 18f * unit
    val timeColumnWidth: Float get() = (if (isPaper) 50f else 32f) * unit
    val gridWidth: Float get() = (width - 2 * margin).coerceAtLeast(1f)
    val columnWidth: Float get() = ((gridWidth - timeColumnWidth) / dayCount).coerceAtLeast(1f)

    val legendHeight: Float get() = if (legendRows == 0) 0f else (30f + legendRows * 62f) * scale
    val rowHeight: Float
        get() {
            val legendGap = if (legendRows > 0) 12f * scale else 0f
            val spare = height - gridTop - headerHeight - legendHeight - legendGap - margin
            val fitted = (spare / hourCount).coerceAtLeast(1f)
            return if (isPaper) min(58.5f * scale, fitted) else fitted
        }
    val gridHeight: Float get() = headerHeight + rowHeight * hourCount
    val legendTop: Float get() = gridTop + gridHeight + 12f * scale

    val titleFont: Float get() = if (isPaper) 21f * scale else 12.5f * unit
    val dayFont: Float get() = if (isPaper) 10.5f * scale else 10f * unit
    val hourFont: Float get() = if (isPaper) 9.5f * scale else 8.5f * unit
    val codeFont: Float get() = if (isPaper) 10.5f * scale else max(9f, 10f * width / unit / Paper.A4_WIDTH) * unit
    val detailFont: Float get() = if (isPaper) 7.6f * scale else max(7.5f, 7.6f * width / unit / Paper.A4_WIDTH) * unit

    /** Whether a block is wide enough to write the section and the time on one line. */
    val wide: Boolean get() = isPaper || columnWidth >= 100f * unit

    fun columnX(dayIndex: Int): Float = margin + timeColumnWidth + dayIndex * columnWidth

    fun yForMinutes(minutes: Int, startHour: Int): Float =
        gridTop + headerHeight + (minutes - startHour * 60) / 60f * rowHeight

    companion object {
        const val LEGEND_COLUMNS = 5

        fun compute(
            width: Float,
            height: Float,
            style: TimetablePageStyle,
            hourCount: Int,
            dayCount: Int,
            courseCount: Int,
            showsLegend: Boolean,
            density: Float = 1f,
        ) = TimetablePageLayout(
            width = width,
            height = height,
            style = style,
            hourCount = hourCount.coerceAtLeast(1),
            dayCount = dayCount.coerceAtLeast(1),
            unit = if (style == TimetablePageStyle.PAPER) (width / Paper.A4_WIDTH).coerceAtLeast(0.1f) else density,
            legendRows = if (showsLegend) (courseCount + LEGEND_COLUMNS - 1) / LEGEND_COLUMNS else 0,
        )
    }
}

private data class PlacedSlot(
    val slot: Timetable.Slot,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/** Where each class goes. Classes at the same time of the same day stand side by side, so that none is hidden. */
private fun placeSlots(timetable: Timetable, layout: TimetablePageLayout): List<PlacedSlot> {
    val startHour = timetable.hourRange.first
    val inset = if (layout.isPaper) 0f else layout.unit
    val result = ArrayList<PlacedSlot>()
    timetable.visibleDays.forEachIndexed { dayIndex, weekday ->
        // Group the classes that overlap one another, then give each group as many columns as it needs.
        val clusters = ArrayList<MutableList<Timetable.Slot>>()
        var clusterEnd = -1
        for (slot in timetable.slots(on = weekday).sortedBy { it.meeting.start.minutes }) {
            if (clusters.isEmpty() || slot.meeting.start.minutes >= clusterEnd) {
                clusters.add(mutableListOf(slot))
                clusterEnd = slot.meeting.end.minutes
            } else {
                clusters.last().add(slot)
                clusterEnd = max(clusterEnd, slot.meeting.end.minutes)
            }
        }
        for (cluster in clusters) {
            val columnEnds = ArrayList<Int>()
            val columns = cluster.map { slot ->
                val free = columnEnds.indexOfFirst { it <= slot.meeting.start.minutes }
                if (free >= 0) {
                    columnEnds[free] = slot.meeting.end.minutes
                    free
                } else {
                    columnEnds.add(slot.meeting.end.minutes)
                    columnEnds.lastIndex
                }
            }
            val columnWidth = layout.columnWidth / columnEnds.size
            cluster.zip(columns).forEach { (slot, column) ->
                val top = layout.yForMinutes(slot.meeting.start.minutes, startHour)
                val bottom = layout.yForMinutes(slot.meeting.end.minutes, startHour)
                result.add(
                    PlacedSlot(
                        slot = slot,
                        left = layout.columnX(dayIndex) + column * columnWidth + inset,
                        top = top + inset,
                        width = (columnWidth - 2 * inset).coerceAtLeast(1f),
                        height = (bottom - top - 2 * inset).coerceAtLeast(10f * layout.unit),
                    ),
                )
            }
        }
    }
    return result
}

private class PageColors(
    val background: Int,
    val ink: Int,
    val inkSoft: Int,
    val line: Int,
    val titleBackground: Int,
    val accent: Int,
    val isDark: Boolean,
) {
    companion object {
        val paper = PageColors(
            background = 0xFFFFFFFF.toInt(),
            ink = 0xFF000000.toInt(),
            inkSoft = 0xFF545454.toInt(),
            line = 0xFF9E9E9E.toInt(),
            titleBackground = 0xFFD9D9D9.toInt(),
            accent = 0xFF000000.toInt(),
            isDark = false,
        )

        fun screen(isDark: Boolean, accent: Int): PageColors {
            val ink = if (isDark) 0xFFFFFF else 0x000000
            return PageColors(
                background = if (isDark) 0xFF1F1F1F.toInt() else 0xFFFFFFFF.toInt(),
                ink = ink or 0xFF000000.toInt(),
                inkSoft = ink or 0xB3000000.toInt(),
                line = ink or 0x38000000,
                titleBackground = ink or 0x14000000,
                accent = accent,
                isDark = isDark,
            )
        }
    }
}

/** When it is, for the mark on today's column. */
private class PageClock(val today: LocalDate, val minutes: Int)

/** Draws the page on the screen and into the PDF, so that both are the same. */
private class PagePainter(
    private val canvas: android.graphics.Canvas,
    private val timetable: Timetable,
    private val layout: TimetablePageLayout,
    private val colors: PageColors,
    private val locale: Locale,
) {
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val bold = Typeface.create("sans-serif", Typeface.BOLD)
    private val days = timetable.visibleDays

    private fun textPaint(size: Float, color: Int, face: Typeface = regular) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = face
        }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = if (layout.isPaper) 0.5f * layout.scale else 0.5f * layout.unit
    }

    /** One line in the middle of a box, made smaller when it does not fit (but not below [smallest] of its size). */
    private fun oneLine(text: String, paint: TextPaint, left: Float, top: Float, width: Float, height: Float, smallest: Float = 0.6f) {
        val full = paint.textSize
        val measured = paint.measureText(text)
        if (measured > width && measured > 0f) paint.textSize = full * max(width / measured, smallest)
        val line = TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()
        val baseline = top + height / 2 - (paint.ascent() + paint.descent()) / 2
        canvas.drawText(line, left + (width - paint.measureText(line)) / 2, baseline, paint)
        paint.textSize = full
    }

    private fun centered(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .build()

    fun draw(heading: String, notesHeading: String, showsLegend: Boolean, clock: PageClock?) {
        canvas.drawRect(0f, 0f, layout.width, layout.height, fill(colors.background))
        title(heading)
        lines()
        dayHeaders(clock)
        hourLabels()
        for (placed in placeSlots(timetable, layout)) block(placed)
        if (clock != null) nowLine(clock)
        if (showsLegend && timetable.courses.isNotEmpty()) legend(notesHeading)
    }

    private fun title(heading: String) {
        val paint = textPaint(layout.titleFont, colors.ink)
        val padding = 6f * layout.scale
        val available = layout.gridWidth - 2 * padding
        val textWidth = min(paint.measureText(heading), available)
        val left = layout.margin + (layout.gridWidth - textWidth) / 2 - padding
        canvas.drawRect(
            left,
            layout.margin,
            left + textWidth + 2 * padding,
            layout.margin + layout.titleHeight,
            fill(colors.titleBackground),
        )
        oneLine(heading, paint, layout.margin + padding, layout.margin, available, layout.titleHeight, smallest = 0.5f)
    }

    private fun lines() {
        val paint = stroke(colors.line)
        val right = layout.margin + layout.gridWidth
        val bottom = layout.gridTop + layout.gridHeight
        // The outer frame includes the header row and the empty cell at its left, as in the printed original.
        canvas.drawLine(layout.margin, layout.gridTop, right, layout.gridTop, paint)
        for (row in 0..layout.hourCount) {
            val y = layout.gridTop + layout.headerHeight + row * layout.rowHeight
            canvas.drawLine(layout.margin, y, right, y, paint)
        }
        for (column in 0..layout.dayCount) {
            val x = layout.columnX(column)
            canvas.drawLine(x, layout.gridTop, x, bottom, paint)
        }
        canvas.drawLine(layout.margin, layout.gridTop, layout.margin, bottom, paint)
    }

    private fun dayName(day: Weekday): String {
        val width = if (layout.columnWidth >= 80f * layout.unit) TextStyle.FULL else TextStyle.SHORT
        return day.toJavaDayOfWeek().getDisplayName(width, locale)
    }

    private fun dayHeaders(clock: PageClock?) {
        val today = clock?.today?.weekday()
        days.forEachIndexed { index, day ->
            val isToday = day == today
            val paint = textPaint(layout.dayFont, if (isToday) colors.accent else colors.ink, if (isToday) bold else regular)
            oneLine(dayName(day), paint, layout.columnX(index), layout.gridTop, layout.columnWidth, layout.headerHeight)
        }
    }

    private fun hourLabels() {
        val paint = textPaint(layout.hourFont, colors.inkSoft)
        val first = timetable.hourRange.first
        for (row in 0 until layout.hourCount) {
            oneLine(
                hourLabel(first + row, locale),
                paint,
                layout.margin,
                layout.gridTop + layout.headerHeight + row * layout.rowHeight,
                layout.timeColumnWidth,
                layout.rowHeight,
            )
        }
    }

    /**
     * One class: the course code, then as much of section, time, room and instructor as the block has room for (on
     * paper, all of it).
     */
    private fun block(placed: PlacedSlot) {
        val course = placed.slot.course
        val meeting = placed.slot.meeting
        val right = placed.left + placed.width
        val bottom = placed.top + placed.height
        canvas.drawRect(placed.left, placed.top, right, bottom, fill(course.color.blockColor(colors.isDark).toArgb()))
        canvas.drawRect(placed.left, placed.top, right, bottom, stroke(colors.line))

        val padding = if (layout.isPaper) 2f * layout.scale else 2f * layout.unit
        val spacing = if (layout.isPaper) 1f * layout.scale else 1f * layout.unit
        val width = (placed.width - 2 * padding).toInt()
        val code = textPaint(layout.codeFont, colors.ink, medium)
        val detail = textPaint(layout.detailFont, colors.inkSoft)
        val time = "${meeting.start.twelveHourText}–${meeting.end.twelveHourText}"

        // Level 3 shows everything, 2 drops section and instructor, 1 keeps the time, 0 only the code.
        fun content(level: Int): List<StaticLayout> {
            val result = mutableListOf(centered(course.code.ifBlank { course.title }, code, width))
            fun add(text: String) = result.add(centered(text, detail, width))
            if (level >= 3 && layout.wide && meeting.label.isNotEmpty()) {
                add("${meeting.label}  $time")
            } else {
                if (level >= 3 && meeting.label.isNotEmpty()) add(meeting.label)
                if (level >= 1) add(time)
            }
            if (level >= 2 && meeting.location.isNotEmpty()) add(meeting.location)
            if (level >= 3 && meeting.instructor.isNotEmpty()) add(meeting.instructor)
            return result
        }

        fun height(parts: List<StaticLayout>) = parts.sumOf { it.height } + spacing * (parts.size - 1)

        val room = placed.height - 2 * padding
        // Everything fits an ordinary class on paper; a very short one, or one beside another, shows what there is room for.
        val parts = (3 downTo 0).asSequence().map { content(it) }.firstOrNull { height(it) <= room } ?: content(0)

        canvas.withSave {
            clipRect(placed.left, placed.top, right, bottom)
            translate(placed.left + padding, placed.top + max(padding, (placed.height - height(parts)) / 2))
            for (part in parts) {
                part.draw(this)
                translate(0f, part.height + spacing)
            }
        }
    }

    /** A thin line across today's column at the current time, as a calendar app draws it. */
    private fun nowLine(clock: PageClock) {
        val hours = timetable.hourRange
        val column = days.indexOf(clock.today.weekday())
        if (column < 0 || !timetable.contains(clock.today)) return
        if (clock.minutes < hours.first * 60 || clock.minutes >= (hours.last + 1) * 60) return
        val y = layout.yForMinutes(clock.minutes, hours.first)
        val red = fill(0xFFFF3B30.toInt())
        val x = layout.columnX(column)
        canvas.drawRect(x, y - 0.6f * layout.unit, x + layout.columnWidth, y + 0.6f * layout.unit, red)
        canvas.drawCircle(x, y, 2.5f * layout.unit, red)
    }

    /** "Notes:" and a box per course: its color, code, title and the sections taken (the printed original's legend). */
    private fun legend(notesHeading: String) {
        val scale = layout.scale
        val boxWidth = layout.gridWidth / TimetablePageLayout.LEGEND_COLUMNS
        val boxHeight = 62f * scale
        val headingPaint = textPaint(19f * scale, colors.ink)
        val headingWidth = headingPaint.measureText(notesHeading) + 8f * scale
        val headingHeight = headingPaint.fontSpacing
        canvas.drawRect(
            layout.margin,
            layout.legendTop,
            layout.margin + headingWidth,
            layout.legendTop + headingHeight,
            fill(colors.titleBackground),
        )
        oneLine(notesHeading, headingPaint, layout.margin, layout.legendTop, headingWidth, headingHeight)

        timetable.courses.forEachIndexed { index, course ->
            val left = layout.margin + (index % TimetablePageLayout.LEGEND_COLUMNS) * boxWidth
            val top = layout.legendTop + 30f * scale + (index / TimetablePageLayout.LEGEND_COLUMNS) * boxHeight
            canvas.drawRect(left, top, left + boxWidth, top + boxHeight, fill(course.color.blockColor(false).toArgb()))
            canvas.drawRect(left, top, left + boxWidth, top + boxHeight, stroke(colors.line))

            val width = (boxWidth - 6f * scale).toInt()
            val parts = mutableListOf(centered(course.code, textPaint(11f * scale, colors.ink, medium), width))
            if (course.title.isNotEmpty()) {
                parts.add(centered(course.title, textPaint(9f * scale, colors.ink, medium), width))
            }
            if (course.sectionsSummary.isNotEmpty()) {
                parts.add(centered(course.sectionsSummary, textPaint(6.5f * scale, 0xFF666666.toInt()), width))
            }
            val total = parts.sumOf { it.height } + 2f * scale * (parts.size - 1)
            canvas.withSave {
                clipRect(left, top, left + boxWidth, top + boxHeight)
                translate(left + 3f * scale, top + max(2f * scale, (boxHeight - total) / 2))
                for (part in parts) {
                    part.draw(this)
                    translate(0f, part.height + 2f * scale)
                }
            }
        }
    }
}

/** The week as an A4 page on the screen. A tap on a class chooses its course. */
@Composable
fun TimetablePageCanvas(
    timetable: Timetable,
    now: Instant,
    zone: ZoneId,
    modifier: Modifier = Modifier,
    onSelectCourse: ((Course) -> Unit)? = null,
) {
    val colors = LocalKitbagColors.current
    val density = LocalDensity.current.density
    val locale = Locale.getDefault()
    val heading = timetable.pageHeading(LocalContext.current)
    val hours = timetable.hourRange
    val clock = remember(now, zone) {
        val local = ZonedDateTime.ofInstant(now, zone)
        PageClock(LocalDate.from(now, zone), local.hour * 60 + local.minute)
    }
    val pageColors = PageColors.screen(colors.isDark, colors.accent.toArgb())

    fun layout(width: Float, height: Float) = TimetablePageLayout.compute(
        width = width,
        height = height,
        style = TimetablePageStyle.SCREEN,
        hourCount = hours.count(),
        dayCount = timetable.visibleDays.size,
        courseCount = timetable.courses.size,
        showsLegend = false,
        density = density,
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(Paper.ASPECT_RATIO)
            .clip(RoundedCornerShape(10.dp))
            .semantics { contentDescription = heading }
            .pointerInput(timetable, onSelectCourse) {
                detectTapGestures { offset ->
                    val placed = placeSlots(timetable, layout(size.width.toFloat(), size.height.toFloat()))
                    val hit = placed.lastOrNull {
                        offset.x in it.left..(it.left + it.width) && offset.y in it.top..(it.top + it.height)
                    }
                    if (hit != null) onSelectCourse?.invoke(hit.slot.course)
                }
            },
    ) {
        drawIntoCanvas { canvas ->
            PagePainter(canvas.nativeCanvas, timetable, layout(size.width, size.height), pageColors, locale)
                .draw(heading, notesHeading = "", showsLegend = false, clock = clock)
        }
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
            val pageInfo = PdfDocument.PageInfo.Builder(Paper.A4_WIDTH_INT, Paper.A4_HEIGHT_INT, 1).create()
            val page = document.startPage(pageInfo)
            val layout = TimetablePageLayout.compute(
                width = Paper.A4_WIDTH,
                height = Paper.A4_HEIGHT,
                style = TimetablePageStyle.PAPER,
                hourCount = timetable.hourRange.count(),
                dayCount = timetable.visibleDays.size,
                courseCount = timetable.courses.size,
                showsLegend = true,
            )
            PagePainter(page.canvas, timetable, layout, PageColors.paper, locale)
                .draw(pageHeading, notesLegendHeading, showsLegend = true, clock = null)
            document.finishPage(page)
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }
}

/** The page, large and zoomable: pinch or use the buttons; tap a class to open its course. */
@Composable
fun ZoomableTimetableDialog(
    timetable: Timetable,
    now: Instant,
    zone: ZoneId,
    onSelectCourse: (Course) -> Unit,
    onExportPdf: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        MatchDialogBars()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(colors.background, colors.backgroundSecondary)))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            TextButton(onClick = onDismiss, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.action_done))
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) {
                val width = maxWidth - 16.dp
                val pageWidth = width * zoom
                val pageHeight = pageWidth / Paper.ASPECT_RATIO
                val density = LocalDensity.current
                // How far the page can be moved: by as much as it sticks out.
                val reachX = with(density) { ((pageWidth - width) / 2).toPx() }.coerceAtLeast(0f)
                val reachY = with(density) { (pageHeight - maxHeight).toPx() }.coerceAtLeast(0f)
                // A page that fits is in the middle; a taller one starts at its top.
                val place = if (reachY > 0f) Alignment.TopCenter else Alignment.Center
                fun within(candidate: Offset) =
                    Offset(candidate.x.coerceIn(-reachX, reachX), candidate.y.coerceIn(-reachY, 0f))
                val shown = within(offset)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(reachX, reachY) {
                            detectTransformGestures { _, pan, change, _ ->
                                zoom = (zoom * change).coerceIn(1f, 4f)
                                offset = within(offset + pan)
                            }
                        },
                    contentAlignment = place,
                ) {
                    TimetablePageCanvas(
                        timetable = timetable,
                        now = now,
                        zone = zone,
                        onSelectCourse = onSelectCourse,
                        modifier = Modifier
                            .offset { IntOffset(shown.x.roundToInt(), shown.y.roundToInt()) }
                            // The page may be larger than the room, and then runs past it at the sides and below.
                            .wrapContentSize(place, unbounded = true)
                            .size(pageWidth, pageHeight),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { zoom = (zoom - 0.5f).coerceIn(1f, 4f) }, enabled = zoom > 1f) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = stringResource(R.string.timetable_zoom_out))
                }
                IconButton(onClick = { zoom = (zoom + 0.5f).coerceIn(1f, 4f) }, enabled = zoom < 4f) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = stringResource(R.string.timetable_zoom_in))
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onExportPdf) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.timetable_export_pdf))
                }
            }
        }
    }
}
