package dev.kosuke.kitbag.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.blockColor

/** One class on one line: a color dot, the time, the course and the room. A class that is over has a paler dot. */
@Composable
fun ClassLine(slot: Timetable.Slot, isOver: Boolean = false) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .alpha(if (isOver) 0.4f else 1f)
                .clip(CircleShape)
                .background(slot.course.color.blockColor(colors.isDark))
                .border(0.5.dp, colors.ink.copy(alpha = 0.25f), CircleShape),
        )
        Text(
            text = "${slot.meeting.start.twelveHourText}–${slot.meeting.end.twelveHourText}",
            style = TextStyle(fontFeatureSettings = "tnum"),
            fontSize = 13.sp,
            color = colors.inkSecondary,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 80.dp),
        )
        Text(
            text = slot.course.code.ifBlank { slot.course.title },
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = if (isOver) colors.inkSecondary else colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = slot.meeting.location,
            fontSize = 13.sp,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 120.dp),
        )
    }
}
