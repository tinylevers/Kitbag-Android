package dev.kosuke.kitbag.calendar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kosuke.kitbag.core.DeadlineKind

/** The symbol of a kind of deadline, as on iOS. */
fun DeadlineKind.icon(): ImageVector = when (this) {
    DeadlineKind.ASSIGNMENT -> Icons.Rounded.Description
    DeadlineKind.EXAM -> Icons.AutoMirrored.Rounded.Assignment
    DeadlineKind.QUIZ -> Icons.AutoMirrored.Rounded.HelpOutline
    DeadlineKind.PROJECT -> Icons.Rounded.Folder
    DeadlineKind.OTHER -> Icons.Rounded.Flag
}

/** Exams stand out in red, as the dots on the month page should. */
fun DeadlineKind.color(isDark: Boolean): Color = when (this) {
    DeadlineKind.ASSIGNMENT -> if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    DeadlineKind.EXAM -> if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)
    DeadlineKind.QUIZ -> if (isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    DeadlineKind.PROJECT -> if (isDark) Color(0xFFBF5AF2) else Color(0xFFAF52DE)
    DeadlineKind.OTHER -> Color(0xFF8E8E93)
}
