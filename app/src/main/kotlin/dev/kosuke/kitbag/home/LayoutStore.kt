package dev.kosuke.kitbag.home

import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.HomeLayout
import dev.kosuke.kitbag.support.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reactive store persisting [HomeLayout] ordering and visibility for tools and Today sections.
 */
class LayoutStore(
    private val storage: KeyValueStore,
) {
    private var toolsLayout: HomeLayout = loadLayout(KEY_TOOLS).sanitizedTools()
    private var sectionsLayout: HomeLayout = loadLayout(KEY_SECTIONS)

    private val _orderedTools = MutableStateFlow(resolveOrderedTools())
    val orderedTools: StateFlow<List<ModuleId>> = _orderedTools.asStateFlow()

    private val _visibleTools = MutableStateFlow(resolveVisibleTools())
    val visibleTools: StateFlow<List<ModuleId>> = _visibleTools.asStateFlow()

    private val _orderedSections = MutableStateFlow(resolveOrderedSections())
    val orderedSections: StateFlow<List<TodaySection>> = _orderedSections.asStateFlow()

    private val _visibleSections = MutableStateFlow(resolveVisibleSections())
    val visibleSections: StateFlow<List<TodaySection>> = _visibleSections.asStateFlow()

    fun isToolHidden(tool: ModuleId): Boolean =
        if (!tool.canHide) false else toolsLayout.isHidden(tool.rawValue)

    fun setToolHidden(tool: ModuleId, hidden: Boolean) {
        if (!tool.canHide) return
        toolsLayout = toolsLayout
            .withHidden(tool.rawValue, hidden, knownToolIds)
            .sanitizedTools()
        persistLayout(KEY_TOOLS, toolsLayout)
        emitTools()
    }

    fun moveTools(fromOffsets: Set<Int>, toOffset: Int) {
        toolsLayout = toolsLayout
            .moved(fromOffsets, toOffset, knownToolIds)
            .sanitizedTools()
        persistLayout(KEY_TOOLS, toolsLayout)
        emitTools()
    }

    fun resetTools() {
        toolsLayout = HomeLayout()
        storage.remove(KEY_TOOLS)
        emitTools()
    }

    fun isSectionHidden(section: TodaySection): Boolean =
        sectionsLayout.isHidden(section.rawValue)

    fun setSectionHidden(section: TodaySection, hidden: Boolean) {
        sectionsLayout = sectionsLayout.withHidden(section.rawValue, hidden, knownSectionIds)
        persistLayout(KEY_SECTIONS, sectionsLayout)
        emitSections()
    }

    fun moveSections(fromOffsets: Set<Int>, toOffset: Int) {
        sectionsLayout = sectionsLayout.moved(fromOffsets, toOffset, knownSectionIds)
        persistLayout(KEY_SECTIONS, sectionsLayout)
        emitSections()
    }

    fun resetSections() {
        sectionsLayout = HomeLayout()
        storage.remove(KEY_SECTIONS)
        emitSections()
    }

    fun reload() {
        toolsLayout = loadLayout(KEY_TOOLS).sanitizedTools()
        sectionsLayout = loadLayout(KEY_SECTIONS)
        emitTools()
        emitSections()
    }

    private fun emitTools() {
        _orderedTools.value = resolveOrderedTools()
        _visibleTools.value = resolveVisibleTools()
    }

    private fun emitSections() {
        _orderedSections.value = resolveOrderedSections()
        _visibleSections.value = resolveVisibleSections()
    }

    private fun resolveOrderedTools(): List<ModuleId> =
        toolsLayout.ordered(knownToolIds).mapNotNull(ModuleId::fromRawValue)

    private fun resolveVisibleTools(): List<ModuleId> =
        toolsLayout.visible(knownToolIds).mapNotNull(ModuleId::fromRawValue)

    private fun resolveOrderedSections(): List<TodaySection> =
        sectionsLayout.ordered(knownSectionIds).mapNotNull(TodaySection::fromRawValue)

    private fun resolveVisibleSections(): List<TodaySection> =
        sectionsLayout.visible(knownSectionIds).mapNotNull(TodaySection::fromRawValue)

    private fun HomeLayout.sanitizedTools(): HomeLayout =
        copy(hidden = hidden - ModuleId.SETTINGS.rawValue)

    private fun loadLayout(key: String): HomeLayout {
        val raw = storage.getString(key) ?: return HomeLayout()
        return try {
            CoreJson.json.decodeFromString(HomeLayout.serializer(), raw)
        } catch (_: Exception) {
            HomeLayout()
        }
    }

    private fun persistLayout(key: String, layout: HomeLayout) {
        val encoded = CoreJson.json.encodeToString(HomeLayout.serializer(), layout)
        storage.putString(key, encoded)
    }

    companion object {
        const val KEY_TOOLS = "kitbag.layout.tools"
        const val KEY_SECTIONS = "kitbag.layout.todaySections"

        private val knownToolIds = ModuleId.entries.map { it.rawValue }
        private val knownSectionIds = TodaySection.entries.map { it.rawValue }
    }
}
