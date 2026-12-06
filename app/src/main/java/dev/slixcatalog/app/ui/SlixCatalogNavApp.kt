package dev.slixcatalog.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.slixcatalog.app.data.repository.FigurineItem
import dev.slixcatalog.app.nfc.NfcSessionManager
import dev.slixcatalog.app.ui.components.NfcIdentifySheet
import dev.slixcatalog.app.ui.components.NfcWriteSheet
import dev.slixcatalog.app.ui.screens.CatalogScreen
import dev.slixcatalog.app.ui.screens.CustomScreen
import dev.slixcatalog.app.ui.screens.DetailScreen
import dev.slixcatalog.app.ui.screens.MatchScreen
import dev.slixcatalog.app.ui.screens.SettingsScreen
import dev.slixcatalog.app.ui.theme.SlixCatalogTheme

private object Routes {
    const val CATALOG = "catalog"
    const val CUSTOM = "custom"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{uid}"
    const val MATCH = "match/{uid}"

    fun detail(uid: String) = "detail/$uid"
    fun match(uid: String) = "match/$uid"
}

@Composable
fun SlixCatalogNavApp(
    viewModel: SlixCatalogViewModel,
    nfcSessionManager: NfcSessionManager,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val catalogItems by viewModel.catalogItems.collectAsStateWithLifecycle()
    val customItems by viewModel.customItems.collectAsStateWithLifecycle()
    val allByUid by viewModel.allItemsByUid.collectAsStateWithLifecycle()
    val metadataRecords by viewModel.metadataRecords.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val activeFilter by viewModel.catalogFilter.collectAsStateWithLifecycle()
    val viewMode by viewModel.effectiveViewMode.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val imageCacheBytes by viewModel.imageCacheSizeBytes.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var writeTarget by remember { mutableStateOf<FigurineItem?>(null) }
    var isIdentifyOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    SlixCatalogTheme(
        themeMode = settings.themeMode,
        accentPalette = settings.accentPalette,
    ) {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val showBottomBar = currentRoute in setOf(Routes.CATALOG, Routes.CUSTOM, Routes.SETTINGS)

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.CATALOG,
                            onClick = {
                                navController.navigate(Routes.CATALOG) {
                                    popUpTo(Routes.CATALOG) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = Icons.Rounded.Toys, contentDescription = null) },
                            label = { Text("Catalog") },
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.CUSTOM,
                            onClick = {
                                navController.navigate(Routes.CUSTOM) {
                                    popUpTo(Routes.CATALOG) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = Icons.Rounded.FolderOpen, contentDescription = null) },
                            label = { Text("Custom") },
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.SETTINGS,
                            onClick = {
                                navController.navigate(Routes.SETTINGS) {
                                    popUpTo(Routes.CATALOG) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = Icons.Rounded.Settings, contentDescription = null) },
                            label = { Text("Settings") },
                        )
                    }
                }
            },
        ) { outerPadding ->
            Box(modifier = Modifier.padding(outerPadding)) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.CATALOG,
                ) {
                    composable(Routes.CATALOG) {
                        CatalogScreen(
                            items = catalogItems,
                            languages = languages,
                            defaultLanguage = settings.defaultLanguage,
                            selectedLanguage = selectedLanguage,
                            searchQuery = searchQuery,
                            activeFilter = activeFilter,
                            viewMode = viewMode,
                            syncState = syncState,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSelectLanguage = viewModel::selectLanguage,
                            onSelectFilter = viewModel::selectCatalogFilter,
                            onToggleViewMode = viewModel::toggleCatalogViewMode,
                            onOpenIdentify = { isIdentifyOpen = true },
                            onSyncNow = viewModel::syncCatalog,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onOpenDetail = { uid -> navController.navigate(Routes.detail(uid)) },
                        )
                    }

                    composable(Routes.CUSTOM) {
                        CustomScreen(
                            items = customItems,
                            onImportUris = viewModel::importCustomNfcFiles,
                            onOpenIdentify = { isIdentifyOpen = true },
                            onOpenDetail = { uid -> navController.navigate(Routes.detail(uid)) },
                            onOpenMatch = { uid -> navController.navigate(Routes.match(uid)) },
                            onToggleFavorite = viewModel::toggleFavorite,
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            languages = languages,
                            syncState = syncState,
                            imageCacheBytes = imageCacheBytes,
                            nfcSessionManager = nfcSessionManager,
                            onRefreshCacheSize = viewModel::refreshImageCacheSize,
                            onSyncNow = viewModel::syncCatalog,
                            onUpdateRepoConfig = viewModel::setRepoConfig,
                            onClearImageCache = viewModel::clearImageCache,
                            onSetHardwareMode = viewModel::setHardwareMode,
                            onSetFactoryUidHex = viewModel::setFactoryUidHex,
                            onSetDefaultLanguage = viewModel::setDefaultLanguage,
                            onSetDefaultViewMode = viewModel::setDefaultViewMode,
                            onSetThemeMode = viewModel::setThemeMode,
                            onSetAccentPalette = viewModel::setAccentPalette,
                            onExportBackup = viewModel::exportBackup,
                            onImportBackup = viewModel::importBackup,
                        )
                    }

                    composable(
                        route = Routes.DETAIL,
                        arguments = listOf(navArgument("uid") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val uid = backStackEntry.arguments?.getString("uid").orEmpty()
                        DetailScreen(
                            item = allByUid[uid],
                            onBack = { navController.popBackStack() },
                            onWriteToTag = { target -> writeTarget = target },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onFixMatch = { targetUid -> navController.navigate(Routes.match(targetUid)) },
                            onDeleteCustom = viewModel::deleteCustomItem,
                        )
                    }

                    composable(
                        route = Routes.MATCH,
                        arguments = listOf(navArgument("uid") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val uid = backStackEntry.arguments?.getString("uid").orEmpty()
                        MatchScreen(
                            item = allByUid[uid],
                            metadataRecords = metadataRecords,
                            onBack = { navController.popBackStack() },
                            onSelectCandidate = viewModel::applyCatalogMatch,
                            onSaveCustomDetails = viewModel::applyCustomDetails,
                            onClearOverride = viewModel::clearManualOverride,
                        )
                    }
                }
            }

            writeTarget?.let { target ->
                NfcWriteSheet(
                    item = target,
                    hardwareMode = settings.hardwareMode,
                    factoryUidHex = settings.factoryUidHex,
                    nfcSessionManager = nfcSessionManager,
                    onWriteSucceeded = viewModel::recordWriteSuccess,
                    onDismiss = { writeTarget = null },
                )
            }

            if (isIdentifyOpen) {
                NfcIdentifySheet(
                    nfcSessionManager = nfcSessionManager,
                    onLookupUid = viewModel::lookupUid,
                    onOpenFigurine = { uid -> navController.navigate(Routes.detail(uid)) },
                    onDismiss = { isIdentifyOpen = false },
                )
            }
        }
    }
}
