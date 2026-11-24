package dev.kosuke.kitbag.core

/**
 * LegacyGuestData identifiers for pre-0.7.0 embedded guest cleanup compatibility.
 */
object LegacyGuestData {
    val defaultsKeys: List<String> = listOf(
        "headway.tasks",
        "headway.preferences",
        "headway.watchState",
    )

    val applicationSupportFiles: List<String> = listOf(
        "headway.json",
    )

    fun isGuestNotification(identifier: String): Boolean =
        identifier.startsWith("headway.")
}
