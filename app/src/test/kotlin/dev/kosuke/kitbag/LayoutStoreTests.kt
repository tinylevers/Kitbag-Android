package dev.kosuke.kitbag

import dev.kosuke.kitbag.home.LayoutStore
import dev.kosuke.kitbag.home.ModuleId
import dev.kosuke.kitbag.home.TodaySection
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LayoutStoreTests {
    @Test
    fun settingsToolCanNeverBeHidden() {
        val store = LayoutStore(InMemoryKeyValueStore())
        store.setToolHidden(ModuleId.SETTINGS, true)
        assertFalse(store.isToolHidden(ModuleId.SETTINGS))
        assertTrue(store.visibleTools.value.contains(ModuleId.SETTINGS))
    }

    @Test
    fun reordersHidesAndPersistsToolsAndTodaySections() {
        val storage = InMemoryKeyValueStore()
        val store = LayoutStore(storage)
        assertEquals(ModuleId.entries, store.orderedTools.value)
        assertEquals(TodaySection.entries, store.orderedSections.value)

        store.setToolHidden(ModuleId.WEATHER, true)
        assertTrue(store.isToolHidden(ModuleId.WEATHER))
        assertFalse(store.visibleTools.value.contains(ModuleId.WEATHER))
        assertTrue(store.orderedTools.value.contains(ModuleId.WEATHER))

        store.moveTools(setOf(0), 3)
        assertEquals(ModuleId.CALENDAR, store.orderedTools.value[0])
        assertEquals(ModuleId.TIMETABLE, store.orderedTools.value[2])

        store.setSectionHidden(TodaySection.PINNED_NOTES, true)
        store.moveSections(setOf(1), 0)
        assertEquals(TodaySection.NEXT_CLASS, store.orderedSections.value[0])
        assertFalse(store.visibleSections.value.contains(TodaySection.PINNED_NOTES))

        val reloaded = LayoutStore(storage)
        assertEquals(store.orderedTools.value, reloaded.orderedTools.value)
        assertEquals(store.visibleTools.value, reloaded.visibleTools.value)
        assertEquals(store.orderedSections.value, reloaded.orderedSections.value)
        assertEquals(store.visibleSections.value, reloaded.visibleSections.value)
    }
}
