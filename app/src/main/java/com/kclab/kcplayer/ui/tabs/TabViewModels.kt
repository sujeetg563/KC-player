package com.kclab.kcplayer.ui.tabs

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.kclab.kcplayer.HomeSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

enum class HomeTabKey(val pageIndex: Int) {
    VIDEO(0),
    MUSIC(1),
    TOOLS(2),
    SETTINGS(3);

    fun toHomeSection(isVideoFolderLayoutLocked: Boolean): HomeSection = when (this) {
        VIDEO -> if (isVideoFolderLayoutLocked) HomeSection.FOLDERS else HomeSection.VIDEOS
        MUSIC -> HomeSection.MUSIC
        TOOLS -> HomeSection.TOOLS
        SETTINGS -> HomeSection.SETTINGS
    }

    companion object {
        val entriesList = listOf(VIDEO, MUSIC, TOOLS, SETTINGS)

        fun fromPageIndex(index: Int): HomeTabKey =
            entriesList.getOrElse(index.coerceIn(0, entriesList.lastIndex)) { VIDEO }

        fun fromHomeSection(section: HomeSection): HomeTabKey = when (section) {
            HomeSection.HOME, HomeSection.VIDEOS, HomeSection.FOLDERS -> VIDEO
            HomeSection.MUSIC -> MUSIC
            HomeSection.TOOLS, HomeSection.OTHERS, HomeSection.MEDIA_TOOLS -> TOOLS
            HomeSection.SETTINGS -> SETTINGS
        }

        fun fromNameOrDefault(name: String?): HomeTabKey =
            entriesList.firstOrNull { it.name == name } ?: VIDEO
    }
}

@Immutable
data class SavedScrollPosition(
    val index: Int = 0,
    val offset: Int = 0
)

/**
 * Coordinates the active bottom tab index across rotation and system process death via
 * [SavedStateHandle]. Individual tab states live exclusively in their own per-tab ViewModels.
 */
class HomeTabCoordinatorViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val KEY_CURRENT_TAB = "kc_current_tab"
    }

    val wasRestoredFromSavedState: Boolean = savedStateHandle.contains(KEY_CURRENT_TAB)

    private val _currentTab = MutableStateFlow(
        HomeTabKey.fromNameOrDefault(savedStateHandle.get<String>(KEY_CURRENT_TAB))
    )
    val currentTab: StateFlow<HomeTabKey> = _currentTab.asStateFlow()

    fun selectTab(tab: HomeTabKey) {
        if (_currentTab.value != tab || !savedStateHandle.contains(KEY_CURRENT_TAB)) {
            _currentTab.value = tab
            savedStateHandle[KEY_CURRENT_TAB] = tab.name
        }
    }

    fun selectSection(section: HomeSection) {
        selectTab(HomeTabKey.fromHomeSection(section))
    }

    fun switchByDelta(delta: Int): HomeTabKey {
        val next = HomeTabKey.fromPageIndex(_currentTab.value.pageIndex + delta)
        selectTab(next)
        return next
    }
}

@Immutable
data class VideoTabState(
    val currentFolderPath: String? = null,
    val folderStack: List<String> = emptyList(),
    val subTabName: String = "",
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false,
    val sortOptionName: String? = null,
    val selectedMediaIds: Set<String> = emptySet(),
    val selectedFolderNames: Set<String> = emptySet()
) {
    val hasSelection: Boolean get() = selectedMediaIds.isNotEmpty() || selectedFolderNames.isNotEmpty()
    val hasActiveSearch: Boolean get() = isSearchOpen || searchQuery.isNotEmpty()
    val isInsideFolder: Boolean get() = currentFolderPath != null
}

/**
 * Dedicated ViewModel for the Video/Folders tab.
 * Persists critical navigation state (folder path, folder stack, sub-tab, search query, sort,
 * and active scroll position) in [SavedStateHandle] across rotation and process death.
 */
class VideoTabViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val KEY_FOLDER_PATH = "video_tab_folder_path"
        private const val KEY_FOLDER_STACK = "video_tab_folder_stack"
        private const val KEY_SUB_TAB = "video_tab_sub_tab"
        private const val KEY_SEARCH_QUERY = "video_tab_search_query"
        private const val KEY_SEARCH_OPEN = "video_tab_search_open"
        private const val KEY_SORT_OPTION = "video_tab_sort_option"
        private const val KEY_SCROLL_KEY = "video_tab_scroll_key"
        private const val KEY_SCROLL_INDEX = "video_tab_scroll_index"
        private const val KEY_SCROLL_OFFSET = "video_tab_scroll_offset"
    }

    private val scrollPositions = mutableMapOf<String, SavedScrollPosition>()

    init {
        val savedScrollKey = savedStateHandle.get<String>(KEY_SCROLL_KEY)
        if (!savedScrollKey.isNullOrBlank()) {
            scrollPositions[savedScrollKey] = SavedScrollPosition(
                index = savedStateHandle.get<Int>(KEY_SCROLL_INDEX) ?: 0,
                offset = savedStateHandle.get<Int>(KEY_SCROLL_OFFSET) ?: 0
            )
        }
    }

    private val _state = MutableStateFlow(
        VideoTabState(
            currentFolderPath = savedStateHandle.get<String>(KEY_FOLDER_PATH),
            folderStack = savedStateHandle.get<ArrayList<String>>(KEY_FOLDER_STACK)?.toList() ?: emptyList(),
            subTabName = savedStateHandle.get<String>(KEY_SUB_TAB) ?: "",
            searchQuery = savedStateHandle.get<String>(KEY_SEARCH_QUERY) ?: "",
            isSearchOpen = savedStateHandle.get<Boolean>(KEY_SEARCH_OPEN) ?: false,
            sortOptionName = savedStateHandle.get<String>(KEY_SORT_OPTION)
        )
    )
    val state: StateFlow<VideoTabState> = _state.asStateFlow()

    fun openFolder(folderPath: String) {
        val prev = _state.value
        val nextStack = if (prev.currentFolderPath != null && prev.currentFolderPath != folderPath) {
            prev.folderStack + prev.currentFolderPath
        } else {
            prev.folderStack
        }
        _state.value = prev.copy(
            currentFolderPath = folderPath,
            folderStack = nextStack,
            selectedMediaIds = emptySet(),
            selectedFolderNames = emptySet()
        )
        savedStateHandle[KEY_FOLDER_PATH] = folderPath
        savedStateHandle[KEY_FOLDER_STACK] = ArrayList(nextStack)
    }

    fun navigateUpFolder(): Boolean {
        val prev = _state.value
        if (prev.currentFolderPath == null) return false
        val parentFolder = prev.folderStack.lastOrNull()
        val remainingStack = if (prev.folderStack.isNotEmpty()) prev.folderStack.dropLast(1) else emptyList()
        _state.value = prev.copy(
            currentFolderPath = parentFolder,
            folderStack = remainingStack,
            subTabName = if (parentFolder == null) "FOLDERS" else prev.subTabName,
            selectedMediaIds = emptySet()
        )
        savedStateHandle[KEY_FOLDER_PATH] = parentFolder
        savedStateHandle[KEY_FOLDER_STACK] = ArrayList(remainingStack)
        if (parentFolder == null) {
            savedStateHandle[KEY_SUB_TAB] = "FOLDERS"
        }
        return true
    }

    fun clearFolder() {
        val prev = _state.value
        _state.value = prev.copy(
            currentFolderPath = null,
            folderStack = emptyList()
        )
        savedStateHandle[KEY_FOLDER_PATH] = null
        savedStateHandle[KEY_FOLDER_STACK] = ArrayList<String>()
    }

    fun setSubTab(subTabName: String) {
        val prev = _state.value
        _state.value = prev.copy(subTabName = subTabName)
        savedStateHandle[KEY_SUB_TAB] = subTabName
    }

    fun setSearchOpen(open: Boolean) {
        val prev = _state.value
        _state.value = prev.copy(
            isSearchOpen = open,
            searchQuery = if (open) prev.searchQuery else ""
        )
        savedStateHandle[KEY_SEARCH_OPEN] = open
        if (!open) savedStateHandle[KEY_SEARCH_QUERY] = ""
    }

    fun setSearchQuery(query: String) {
        val prev = _state.value
        _state.value = prev.copy(
            searchQuery = query,
            isSearchOpen = prev.isSearchOpen || query.isNotEmpty()
        )
        savedStateHandle[KEY_SEARCH_QUERY] = query
        if (query.isNotEmpty()) savedStateHandle[KEY_SEARCH_OPEN] = true
    }

    fun closeSearch(): Boolean {
        val prev = _state.value
        if (!prev.hasActiveSearch) return false
        _state.value = prev.copy(isSearchOpen = false, searchQuery = "")
        savedStateHandle[KEY_SEARCH_OPEN] = false
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        return true
    }

    fun setSortOption(sortOptionName: String) {
        _state.value = _state.value.copy(sortOptionName = sortOptionName)
        savedStateHandle[KEY_SORT_OPTION] = sortOptionName
    }

    fun toggleMediaSelection(mediaId: String) {
        val updated = _state.value.selectedMediaIds.toMutableSet()
        if (!updated.add(mediaId)) updated.remove(mediaId)
        _state.value = _state.value.copy(selectedMediaIds = updated)
    }

    fun selectAllMedia(mediaIds: List<String>) {
        _state.value = _state.value.copy(selectedMediaIds = mediaIds.toSet())
    }

    fun clearMediaSelection() {
        if (_state.value.selectedMediaIds.isNotEmpty()) {
            _state.value = _state.value.copy(selectedMediaIds = emptySet())
        }
    }

    fun toggleFolderSelection(folderName: String) {
        val updated = _state.value.selectedFolderNames.toMutableSet()
        if (!updated.add(folderName)) updated.remove(folderName)
        _state.value = _state.value.copy(selectedFolderNames = updated)
    }

    fun selectAllFolders(names: List<String>) {
        _state.value = _state.value.copy(selectedFolderNames = names.toSet())
    }

    fun clearFolderSelection() {
        if (_state.value.selectedFolderNames.isNotEmpty()) {
            _state.value = _state.value.copy(selectedFolderNames = emptySet())
        }
    }

    fun clearAllSelections(): Boolean {
        val prev = _state.value
        if (!prev.hasSelection) return false
        _state.value = prev.copy(selectedMediaIds = emptySet(), selectedFolderNames = emptySet())
        return true
    }

    fun getScrollPosition(key: String): SavedScrollPosition =
        scrollPositions[key] ?: SavedScrollPosition()

    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        val pos = SavedScrollPosition(index.coerceAtLeast(0), offset.coerceAtLeast(0))
        scrollPositions[key] = pos
        savedStateHandle[KEY_SCROLL_KEY] = key
        savedStateHandle[KEY_SCROLL_INDEX] = pos.index
        savedStateHandle[KEY_SCROLL_OFFSET] = pos.offset
    }
}

@Immutable
data class MusicTabState(
    val subTabName: String = "ALL",
    val currentCategoryValue: String? = null,
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false,
    val sortOptionName: String? = null,
    val selectedMediaIds: Set<String> = emptySet(),
    val selectedFolderNames: Set<String> = emptySet()
) {
    val hasSelection: Boolean get() = selectedMediaIds.isNotEmpty() || selectedFolderNames.isNotEmpty()
    val hasActiveSearch: Boolean get() = isSearchOpen || searchQuery.isNotEmpty()
    val isInsideFolderOrCategory: Boolean get() = currentCategoryValue != null
}

/**
 * Dedicated ViewModel for the Music tab (Tracks, Folders, Favorites, Artists, Albums, Genres).
 */
class MusicTabViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val KEY_SUB_TAB = "music_tab_sub_tab"
        private const val KEY_CATEGORY_VALUE = "music_tab_category_value"
        private const val KEY_SEARCH_QUERY = "music_tab_search_query"
        private const val KEY_SEARCH_OPEN = "music_tab_search_open"
        private const val KEY_SORT_OPTION = "music_tab_sort_option"
        private const val KEY_SCROLL_KEY = "music_tab_scroll_key"
        private const val KEY_SCROLL_INDEX = "music_tab_scroll_index"
        private const val KEY_SCROLL_OFFSET = "music_tab_scroll_offset"
    }

    private val scrollPositions = mutableMapOf<String, SavedScrollPosition>()

    init {
        val savedScrollKey = savedStateHandle.get<String>(KEY_SCROLL_KEY)
        if (!savedScrollKey.isNullOrBlank()) {
            scrollPositions[savedScrollKey] = SavedScrollPosition(
                index = savedStateHandle.get<Int>(KEY_SCROLL_INDEX) ?: 0,
                offset = savedStateHandle.get<Int>(KEY_SCROLL_OFFSET) ?: 0
            )
        }
    }

    private val _state = MutableStateFlow(
        MusicTabState(
            subTabName = savedStateHandle.get<String>(KEY_SUB_TAB) ?: "ALL",
            currentCategoryValue = savedStateHandle.get<String>(KEY_CATEGORY_VALUE),
            searchQuery = savedStateHandle.get<String>(KEY_SEARCH_QUERY) ?: "",
            isSearchOpen = savedStateHandle.get<Boolean>(KEY_SEARCH_OPEN) ?: false,
            sortOptionName = savedStateHandle.get<String>(KEY_SORT_OPTION)
        )
    )
    val state: StateFlow<MusicTabState> = _state.asStateFlow()

    fun setSubTab(subTabName: String) {
        val prev = _state.value
        val changed = prev.subTabName != subTabName
        _state.value = prev.copy(
            subTabName = subTabName,
            currentCategoryValue = if (changed) null else prev.currentCategoryValue,
            selectedFolderNames = if (changed) emptySet() else prev.selectedFolderNames
        )
        savedStateHandle[KEY_SUB_TAB] = subTabName
        if (changed) savedStateHandle[KEY_CATEGORY_VALUE] = null
    }

    fun openCategory(value: String?) {
        _state.value = _state.value.copy(
            currentCategoryValue = value,
            selectedMediaIds = emptySet(),
            selectedFolderNames = emptySet()
        )
        savedStateHandle[KEY_CATEGORY_VALUE] = value
    }

    fun navigateUpCategory(): Boolean {
        if (_state.value.currentCategoryValue == null) return false
        _state.value = _state.value.copy(
            currentCategoryValue = null,
            selectedMediaIds = emptySet()
        )
        savedStateHandle[KEY_CATEGORY_VALUE] = null
        return true
    }

    fun setSearchOpen(open: Boolean) {
        val prev = _state.value
        _state.value = prev.copy(
            isSearchOpen = open,
            searchQuery = if (open) prev.searchQuery else ""
        )
        savedStateHandle[KEY_SEARCH_OPEN] = open
        if (!open) savedStateHandle[KEY_SEARCH_QUERY] = ""
    }

    fun setSearchQuery(query: String) {
        val prev = _state.value
        _state.value = prev.copy(
            searchQuery = query,
            isSearchOpen = prev.isSearchOpen || query.isNotEmpty()
        )
        savedStateHandle[KEY_SEARCH_QUERY] = query
        if (query.isNotEmpty()) savedStateHandle[KEY_SEARCH_OPEN] = true
    }

    fun closeSearch(): Boolean {
        val prev = _state.value
        if (!prev.hasActiveSearch) return false
        _state.value = prev.copy(isSearchOpen = false, searchQuery = "")
        savedStateHandle[KEY_SEARCH_OPEN] = false
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        return true
    }

    fun setSortOption(sortOptionName: String) {
        _state.value = _state.value.copy(sortOptionName = sortOptionName)
        savedStateHandle[KEY_SORT_OPTION] = sortOptionName
    }

    fun toggleMediaSelection(mediaId: String) {
        val updated = _state.value.selectedMediaIds.toMutableSet()
        if (!updated.add(mediaId)) updated.remove(mediaId)
        _state.value = _state.value.copy(selectedMediaIds = updated)
    }

    fun selectAllMedia(mediaIds: List<String>) {
        _state.value = _state.value.copy(selectedMediaIds = mediaIds.toSet())
    }

    fun clearMediaSelection() {
        if (_state.value.selectedMediaIds.isNotEmpty()) {
            _state.value = _state.value.copy(selectedMediaIds = emptySet())
        }
    }

    fun toggleFolderSelection(folderName: String) {
        val updated = _state.value.selectedFolderNames.toMutableSet()
        if (!updated.add(folderName)) updated.remove(folderName)
        _state.value = _state.value.copy(selectedFolderNames = updated)
    }

    fun selectAllFolders(names: List<String>) {
        _state.value = _state.value.copy(selectedFolderNames = names.toSet())
    }

    fun clearFolderSelection() {
        if (_state.value.selectedFolderNames.isNotEmpty()) {
            _state.value = _state.value.copy(selectedFolderNames = emptySet())
        }
    }

    fun clearAllSelections(): Boolean {
        val prev = _state.value
        if (!prev.hasSelection) return false
        _state.value = prev.copy(selectedMediaIds = emptySet(), selectedFolderNames = emptySet())
        return true
    }

    fun getScrollPosition(key: String): SavedScrollPosition =
        scrollPositions[key] ?: SavedScrollPosition()

    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        val pos = SavedScrollPosition(index.coerceAtLeast(0), offset.coerceAtLeast(0))
        scrollPositions[key] = pos
        savedStateHandle[KEY_SCROLL_KEY] = key
        savedStateHandle[KEY_SCROLL_INDEX] = pos.index
        savedStateHandle[KEY_SCROLL_OFFSET] = pos.offset
    }
}

@Immutable
data class ToolsTabState(
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false,
    val isRearranging: Boolean = false
) {
    val hasActiveSearch: Boolean get() = isSearchOpen || searchQuery.isNotEmpty()
}

/**
 * Dedicated ViewModel for the Tools tab.
 */
class ToolsTabViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val KEY_SEARCH_QUERY = "tools_tab_search_query"
        private const val KEY_SEARCH_OPEN = "tools_tab_search_open"
        private const val KEY_SCROLL_INDEX = "tools_tab_scroll_index"
        private const val KEY_SCROLL_OFFSET = "tools_tab_scroll_offset"
    }

    private var savedScroll = SavedScrollPosition(
        index = savedStateHandle.get<Int>(KEY_SCROLL_INDEX) ?: 0,
        offset = savedStateHandle.get<Int>(KEY_SCROLL_OFFSET) ?: 0
    )

    private val _state = MutableStateFlow(
        ToolsTabState(
            searchQuery = savedStateHandle.get<String>(KEY_SEARCH_QUERY) ?: "",
            isSearchOpen = savedStateHandle.get<Boolean>(KEY_SEARCH_OPEN) ?: false
        )
    )
    val state: StateFlow<ToolsTabState> = _state.asStateFlow()

    fun setRearranging(rearranging: Boolean) {
        _state.value = _state.value.copy(isRearranging = rearranging)
    }

    fun stopRearranging(): Boolean {
        if (!_state.value.isRearranging) return false
        _state.value = _state.value.copy(isRearranging = false)
        return true
    }

    fun setSearchOpen(open: Boolean) {
        val prev = _state.value
        _state.value = prev.copy(
            isSearchOpen = open,
            searchQuery = if (open) prev.searchQuery else ""
        )
        savedStateHandle[KEY_SEARCH_OPEN] = open
        if (!open) savedStateHandle[KEY_SEARCH_QUERY] = ""
    }

    fun setSearchQuery(query: String) {
        val prev = _state.value
        _state.value = prev.copy(
            searchQuery = query,
            isSearchOpen = prev.isSearchOpen || query.isNotEmpty()
        )
        savedStateHandle[KEY_SEARCH_QUERY] = query
        if (query.isNotEmpty()) savedStateHandle[KEY_SEARCH_OPEN] = true
    }

    fun closeSearch(): Boolean {
        val prev = _state.value
        if (!prev.hasActiveSearch) return false
        _state.value = prev.copy(isSearchOpen = false, searchQuery = "")
        savedStateHandle[KEY_SEARCH_OPEN] = false
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        return true
    }

    fun getScrollPosition(@Suppress("UNUSED_PARAMETER") key: String = "tools"): SavedScrollPosition = savedScroll

    fun saveScrollPosition(@Suppress("UNUSED_PARAMETER") key: String = "tools", index: Int, offset: Int) {
        savedScroll = SavedScrollPosition(index.coerceAtLeast(0), offset.coerceAtLeast(0))
        savedStateHandle[KEY_SCROLL_INDEX] = savedScroll.index
        savedStateHandle[KEY_SCROLL_OFFSET] = savedScroll.offset
    }
}

@Immutable
data class SettingsTabState(
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false
) {
    val hasActiveSearch: Boolean get() = isSearchOpen || searchQuery.isNotEmpty()
}

/**
 * Dedicated ViewModel for the Settings tab.
 */
class SettingsTabViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val KEY_SEARCH_QUERY = "settings_tab_search_query"
        private const val KEY_SEARCH_OPEN = "settings_tab_search_open"
        private const val KEY_SCROLL_INDEX = "settings_tab_scroll_index"
        private const val KEY_SCROLL_OFFSET = "settings_tab_scroll_offset"
    }

    private var savedScroll = SavedScrollPosition(
        index = savedStateHandle.get<Int>(KEY_SCROLL_INDEX) ?: 0,
        offset = savedStateHandle.get<Int>(KEY_SCROLL_OFFSET) ?: 0
    )

    private val _state = MutableStateFlow(
        SettingsTabState(
            searchQuery = savedStateHandle.get<String>(KEY_SEARCH_QUERY) ?: "",
            isSearchOpen = savedStateHandle.get<Boolean>(KEY_SEARCH_OPEN) ?: false
        )
    )
    val state: StateFlow<SettingsTabState> = _state.asStateFlow()

    fun setSearchOpen(open: Boolean) {
        val prev = _state.value
        _state.value = prev.copy(
            isSearchOpen = open,
            searchQuery = if (open) prev.searchQuery else ""
        )
        savedStateHandle[KEY_SEARCH_OPEN] = open
        if (!open) savedStateHandle[KEY_SEARCH_QUERY] = ""
    }

    fun setSearchQuery(query: String) {
        val prev = _state.value
        _state.value = prev.copy(
            searchQuery = query,
            isSearchOpen = prev.isSearchOpen || query.isNotEmpty()
        )
        savedStateHandle[KEY_SEARCH_QUERY] = query
        if (query.isNotEmpty()) savedStateHandle[KEY_SEARCH_OPEN] = true
    }

    fun closeSearch(): Boolean {
        val prev = _state.value
        if (!prev.hasActiveSearch) return false
        _state.value = prev.copy(isSearchOpen = false, searchQuery = "")
        savedStateHandle[KEY_SEARCH_OPEN] = false
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        return true
    }

    fun getScrollPosition(@Suppress("UNUSED_PARAMETER") key: String = "settings"): SavedScrollPosition = savedScroll

    fun saveScrollPosition(@Suppress("UNUSED_PARAMETER") key: String = "settings", index: Int, offset: Int) {
        savedScroll = SavedScrollPosition(index.coerceAtLeast(0), offset.coerceAtLeast(0))
        savedStateHandle[KEY_SCROLL_INDEX] = savedScroll.index
        savedStateHandle[KEY_SCROLL_OFFSET] = savedScroll.offset
    }
}

/**
 * ViewModel-backed [LazyListState] with `PREVENT_WHEN_EMPTY` restoration semantics:
 * - Initializes with the last saved `(index, offset)` from the tab ViewModel.
 * - Restores saved position once `itemCount > 0` if items loaded asynchronously after process death.
 * - Never overwrites saved position with `(0, 0)` while `itemCount == 0`.
 */
@Composable
fun rememberTabLazyListState(
    key: String,
    itemCount: Int,
    getSaved: (String) -> SavedScrollPosition,
    onSave: (String, Int, Int) -> Unit
): LazyListState {
    val initial = remember(key) { getSaved(key) }
    val listState = remember(key) {
        LazyListState(
            firstVisibleItemIndex = initial.index,
            firstVisibleItemScrollOffset = initial.offset
        )
    }
    var restoredAfterData by remember(key) { mutableStateOf(false) }
    val latestItemCount by rememberUpdatedState(itemCount)
    val latestOnSave by rememberUpdatedState(onSave)

    LaunchedEffect(key, itemCount) {
        if (itemCount > 0 && !restoredAfterData) {
            val saved = getSaved(key)
            if ((saved.index > 0 || saved.offset > 0) &&
                listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0
            ) {
                listState.scrollToItem(
                    index = saved.index.coerceAtMost((itemCount - 1).coerceAtLeast(0)),
                    scrollOffset = saved.offset
                )
            }
            restoredAfterData = true
        }
    }

    LaunchedEffect(key, listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                if (latestItemCount > 0) {
                    latestOnSave(key, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                }
            }
    }

    DisposableEffect(key, listState) {
        onDispose {
            if (latestItemCount > 0) {
                latestOnSave(key, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            }
        }
    }

    return listState
}

/**
 * ViewModel-backed [LazyGridState] with `PREVENT_WHEN_EMPTY` restoration semantics.
 */
@Composable
fun rememberTabLazyGridState(
    key: String,
    itemCount: Int,
    getSaved: (String) -> SavedScrollPosition,
    onSave: (String, Int, Int) -> Unit
): LazyGridState {
    val initial = remember(key) { getSaved(key) }
    val gridState = remember(key) {
        LazyGridState(
            firstVisibleItemIndex = initial.index,
            firstVisibleItemScrollOffset = initial.offset
        )
    }
    var restoredAfterData by remember(key) { mutableStateOf(false) }
    val latestItemCount by rememberUpdatedState(itemCount)
    val latestOnSave by rememberUpdatedState(onSave)

    LaunchedEffect(key, itemCount) {
        if (itemCount > 0 && !restoredAfterData) {
            val saved = getSaved(key)
            if ((saved.index > 0 || saved.offset > 0) &&
                gridState.firstVisibleItemIndex == 0 &&
                gridState.firstVisibleItemScrollOffset == 0
            ) {
                gridState.scrollToItem(
                    index = saved.index.coerceAtMost((itemCount - 1).coerceAtLeast(0)),
                    scrollOffset = saved.offset
                )
            }
            restoredAfterData = true
        }
    }

    LaunchedEffect(key, gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                if (latestItemCount > 0) {
                    latestOnSave(key, gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
                }
            }
    }

    DisposableEffect(key, gridState) {
        onDispose {
            if (latestItemCount > 0) {
                latestOnSave(key, gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
            }
        }
    }

    return gridState
}
