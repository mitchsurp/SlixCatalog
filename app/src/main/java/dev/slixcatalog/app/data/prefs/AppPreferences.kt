package dev.slixcatalog.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.slixcatalog.app.data.sync.CatalogSyncManager
import dev.slixcatalog.app.nfc.WriteHardwareMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "slix_catalog_prefs")

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

enum class AccentPalette(val label: String) {
    WARM_RED("Box Red"),
    OCEAN_BLUE("Sky Blue"),
    BERRY_PINK("Berry Pink"),
    GRAPE_PURPLE("Grape"),
    LEAF_GREEN("Meadow Green"),
    SLATE_GRAY("Anthracite"),
}

enum class CatalogViewMode {
    GRID,
    SERIES,
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentPalette: AccentPalette = AccentPalette.WARM_RED,
    val hardwareMode: WriteHardwareMode = WriteHardwareMode.NORMAL,
    val factoryUidHex: String = "",
    val defaultLanguage: String = "English",
    val defaultViewMode: CatalogViewMode = CatalogViewMode.GRID,
    val repoOwnerAndName: String = CatalogSyncManager.DEFAULT_REPO,
    val repoBranch: String = CatalogSyncManager.DEFAULT_BRANCH,
    val lastSyncedAt: Long = 0L,
    val lastSyncSummary: String = "",
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val HARDWARE_MODE = stringPreferencesKey("hardware_mode")
        val FACTORY_UID_HEX = stringPreferencesKey("factory_uid_hex")
        val DEFAULT_LANGUAGE = stringPreferencesKey("default_language")
        val DEFAULT_VIEW_MODE = stringPreferencesKey("default_view_mode")
        val REPO_SLUG = stringPreferencesKey("repo_slug")
        val REPO_BRANCH = stringPreferencesKey("repo_branch")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
        val LAST_SYNC_SUMMARY = stringPreferencesKey("last_sync_summary")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.LIGHT,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { runCatching { AccentPalette.valueOf(it) }.getOrNull() }
                ?: AccentPalette.WARM_RED,
            hardwareMode = prefs[Keys.HARDWARE_MODE]?.let { runCatching { WriteHardwareMode.valueOf(it) }.getOrNull() }
                ?: WriteHardwareMode.NORMAL,
            factoryUidHex = prefs[Keys.FACTORY_UID_HEX] ?: "",
            defaultLanguage = prefs[Keys.DEFAULT_LANGUAGE] ?: "English",
            defaultViewMode = prefs[Keys.DEFAULT_VIEW_MODE]?.let { runCatching { CatalogViewMode.valueOf(it) }.getOrNull() }
                ?: CatalogViewMode.GRID,
            repoOwnerAndName = prefs[Keys.REPO_SLUG] ?: CatalogSyncManager.DEFAULT_REPO,
            repoBranch = prefs[Keys.REPO_BRANCH] ?: CatalogSyncManager.DEFAULT_BRANCH,
            lastSyncedAt = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
            lastSyncSummary = prefs[Keys.LAST_SYNC_SUMMARY] ?: "",
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setHardwareMode(mode: WriteHardwareMode) {
        context.dataStore.edit { it[Keys.HARDWARE_MODE] = mode.name }
    }

    suspend fun setFactoryUidHex(hex: String) {
        context.dataStore.edit { it[Keys.FACTORY_UID_HEX] = hex }
    }

    suspend fun setDefaultLanguage(language: String) {
        context.dataStore.edit { it[Keys.DEFAULT_LANGUAGE] = language }
    }

    suspend fun setDefaultViewMode(mode: CatalogViewMode) {
        context.dataStore.edit { it[Keys.DEFAULT_VIEW_MODE] = mode.name }
    }

    suspend fun setRepoConfig(ownerAndName: String, branch: String) {
        context.dataStore.edit {
            it[Keys.REPO_SLUG] = ownerAndName.trim().ifEmpty { CatalogSyncManager.DEFAULT_REPO }
            it[Keys.REPO_BRANCH] = branch.trim().ifEmpty { CatalogSyncManager.DEFAULT_BRANCH }
        }
    }

    suspend fun recordSyncSuccess(timestampMs: Long, summary: String) {
        context.dataStore.edit {
            it[Keys.LAST_SYNCED_AT] = timestampMs
            it[Keys.LAST_SYNC_SUMMARY] = summary
        }
    }
}
