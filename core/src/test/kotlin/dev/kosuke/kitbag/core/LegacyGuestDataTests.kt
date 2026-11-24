package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LegacyGuestDataTests {
    @Test
    fun neverNamesAnythingKitbagOwns() {
        for (key in LegacyGuestData.defaultsKeys) {
            assertFalse(key.startsWith("kitbag."), "$key looks like a Kitbag setting")
            assertFalse(key.startsWith("weather."), "$key looks like a Kitbag setting")
        }
        for (name in LegacyGuestData.applicationSupportFiles) {
            assertFalse(name.contains("/"))
            assertTrue(name != "Kitbag")
        }
    }

    @Test
    fun recognisesOnlyHeadwaysNotifications() {
        assertTrue(LegacyGuestData.isGuestNotification("headway.reminder.1234"))
        assertTrue(LegacyGuestData.isGuestNotification("headway.watch.late"))
        assertFalse(LegacyGuestData.isGuestNotification("kitbag.deadline.abc.def"))
        assertFalse(LegacyGuestData.isGuestNotification("kitbag.signing.3"))
        assertFalse(LegacyGuestData.isGuestNotification("1E5A62A3-5A10-4C54-9B35-3CC50DC47E1D"))
    }

    @Test
    fun leavesMantissasHistoryAlone() {
        assertFalse(LegacyGuestData.applicationSupportFiles.contains("history.json"))
    }
}
