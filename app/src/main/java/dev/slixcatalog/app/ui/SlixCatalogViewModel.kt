package dev.slixcatalog.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.slixcatalog.app.SlixCatalogApp
import dev.slixcatalog.app.data.matching.MetadataRecord
import dev.slixcatalog.app.data.prefs.AccentPalette
import dev.slixcatalog.app.data.prefs.CatalogViewMode
import dev.slixcatalog.app.data.prefs.ThemeMode
import dev.slixcatalog.app.data.prefs.UserSettings
import dev.slixcatalog.app.data.repository.FigurineItem
import dev.slixcatalog.app.nfc.HexCodec
import dev.slixcatalog.app.nfc.WriteHardwareMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CatalogFilter {
    ALL,
    FAVORITES,
    RECENT,
}

data class SyncUiState(
    val isSyncing: Boolean = false,
    val statusMessage: String = "",
)

class SlixCatalogViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SlixCatalogApp
    private val repository = app.repository
    private val prefs = app.preferences

    val settings: StateFlow<UserSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val languages: StateFlow<List<String>> = repository.languagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val catalogItems: StateFlow<List<FigurineItem>> = repository.catalogItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customItems: StateFlow<List<FigurineItem>> = repository.customItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val metadataRecords: StateFlow<List<MetadataRecord>> = repository.metadataRecordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allItemsByUid: StateFlow<Map<String, FigurineItem>> = combine(
        catalogItems,
        customItems,
    ) { catalog, custom ->
        buildMap {
            for (item in catalog) put(item.uid, item)
            for (item in custom) put(item.uid, item)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedLanguage = MutableStateFlow<String?>(null)
    val selectedLanguage: StateFlow<String?> = _selectedLanguage.asStateFlow()

    private val _catalogFilter = MutableStateFlow(CatalogFilter.ALL)
    val catalogFilter: StateFlow<CatalogFilter> = _catalogFilter.asStateFlow()

    private val _viewModeOverride = MutableStateFlow<CatalogViewMode?>(null)
    val effectiveViewMode: StateFlow<CatalogViewMode> = combine(
        _viewModeOverride,
        settings,
    ) { override, prefsValue ->
        override ?: prefsValue.defaultViewMode
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogViewMode.GRID)

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _imageCacheSizeBytes = MutableStateFlow(0L)
    val imageCacheSizeBytes: StateFlow<Long> = _imageCacheSizeBytes.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    init {
        refreshImageCacheSize()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectLanguage(language: String?) {
        // null means "use default language", "ALL" means all languages
        _selectedLanguage.value = language
    }

    fun selectCatalogFilter(filter: CatalogFilter) {
        _catalogFilter.value = filter
    }

    fun toggleCatalogViewMode() {
        val next = if (effectiveViewMode.value == CatalogViewMode.GRID) {
            CatalogViewMode.SERIES
        } else {
            CatalogViewMode.GRID
        }
        _viewModeOverride.value = next
    }

    fun syncCatalog() {
        if (_syncState.value.isSyncing) return
        viewModelScope.launch {
            _syncState.value = SyncUiState(isSyncing = true, statusMessage = "Starting sync...")
            runCatching {
                repository.syncFromGitHub { status ->
                    _syncState.value = SyncUiState(isSyncing = true, statusMessage = status)
                }
            }.onSuccess { result ->
                _syncState.value = SyncUiState(isSyncing = false, statusMessage = "")
                val msg = "Synced ${result.totalFigures} figurines (${result.matchedFigures} matched across ${result.languages.size} languages)"
                _snackbarEvents.tryEmit(msg)
            }.onFailure { err ->
                _syncState.value = SyncUiState(isSyncing = false, statusMessage = "")
                _snackbarEvents.tryEmit("Sync failed: ${err.message ?: "Unknown network error"}")
            }
        }
    }

    fun importCustomNfcFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                repository.importCustomFiles(uris)
            }.onSuccess { result ->
                val msg = buildString {
                    append("Imported ${result.importedCount} .nfc file(s)")
                    if (result.skippedCount > 0) append(" (${result.skippedCount} skipped)")
                }
                _snackbarEvents.tryEmit(msg)
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Import failed: ${err.message}")
            }
        }
    }

    fun deleteCustomItem(uid: String) {
        viewModelScope.launch {
            repository.deleteCustomItem(uid)
            _snackbarEvents.tryEmit("Removed custom .nfc file")
        }
    }

    fun applyCatalogMatch(uid: String, record: MetadataRecord) {
        viewModelScope.launch {
            repository.applyCatalogMatch(uid, record)
            _snackbarEvents.tryEmit("Matched to ${record.displayTitle}")
        }
    }

    fun applyCustomDetails(uid: String, customTitle: String, imageUri: Uri?) {
        viewModelScope.launch {
            repository.applyCustomDetails(uid, customTitle, imageUri)
            _snackbarEvents.tryEmit("Saved custom details")
        }
    }

    fun clearManualOverride(uid: String) {
        viewModelScope.launch {
            repository.clearManualOverride(uid)
            _snackbarEvents.tryEmit("Reset match override")
        }
    }

    fun toggleFavorite(uid: String) {
        viewModelScope.launch {
            repository.toggleFavorite(uid)
        }
    }

    fun recordWriteSuccess(uid: String) {
        viewModelScope.launch {
            repository.recordWriteSuccess(uid)
        }
    }

    suspend fun lookupUid(compactUid: String): FigurineItem? {
        return repository.findByUid(compactUid)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { prefs.setAccentPalette(palette) }
    }

    fun setHardwareMode(mode: WriteHardwareMode) {
        viewModelScope.launch { prefs.setHardwareMode(mode) }
    }

    fun setFactoryUidHex(rawHex: String) {
        viewModelScope.launch {
            val clean = HexCodec.sanitizeHex(rawHex)
            prefs.setFactoryUidHex(clean)
            if (clean.length == 16) {
                _snackbarEvents.tryEmit("Saved Factory UID: ${HexCodec.formatUidSpaced(clean)}")
            }
        }
    }

    fun setDefaultLanguage(language: String) {
        viewModelScope.launch {
            prefs.setDefaultLanguage(language)
            _selectedLanguage.value = null
        }
    }

    fun setDefaultViewMode(mode: CatalogViewMode) {
        viewModelScope.launch {
            prefs.setDefaultViewMode(mode)
            _viewModeOverride.value = null
        }
    }

    fun setRepoConfig(ownerAndName: String, branch: String) {
        viewModelScope.launch {
            prefs.setRepoConfig(ownerAndName, branch)
            _snackbarEvents.tryEmit("Repository updated — tap Update Library to sync")
        }
    }

    fun refreshImageCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _imageCacheSizeBytes.value = app.getImageCacheSizeBytes()
        }
    }

    fun clearImageCache() {
        viewModelScope.launch(Dispatchers.IO) {
            app.clearImageCache()
            _imageCacheSizeBytes.value = app.getImageCacheSizeBytes()
            withContext(Dispatchers.Main) {
                _snackbarEvents.tryEmit("Image cache cleared")
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.exportBackupToUri(uri)
            }.onSuccess {
                _snackbarEvents.tryEmit("Backup exported successfully")
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Backup export failed: ${err.message}")
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.importBackupFromUri(uri)
            }.onSuccess { result ->
                _snackbarEvents.tryEmit(
                    "Restored ${result.customImported} custom files, ${result.overridesRestored} matches & ${result.activitiesRestored} stars",
                )
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Backup restore failed: ${err.message}")
            }
        }
    }
}
