package dev.slixcatalog.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.slixcatalog.app.data.matching.TextNormalizer
import dev.slixcatalog.app.data.prefs.CatalogViewMode
import dev.slixcatalog.app.data.repository.FigurineItem
import dev.slixcatalog.app.ui.CatalogFilter
import dev.slixcatalog.app.ui.SyncUiState
import dev.slixcatalog.app.ui.components.FigurineArtwork
import dev.slixcatalog.app.ui.components.HardwareExplainerCard
import dev.slixcatalog.app.ui.theme.StarGold

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    items: List<FigurineItem>,
    languages: List<String>,
    defaultLanguage: String,
    selectedLanguage: String?,
    searchQuery: String,
    activeFilter: CatalogFilter,
    viewMode: CatalogViewMode,
    syncState: SyncUiState,
    onSearchChange: (String) -> Unit,
    onSelectLanguage: (String?) -> Unit,
    onSelectFilter: (CatalogFilter) -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenIdentify: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    val activeLanguage = selectedLanguage ?: defaultLanguage
    var showLanguageMenu by remember { mutableStateOf(false) }
    var selectedSeriesDrilldown by remember { mutableStateOf<String?>(null) }

    val filtered = remember(items, activeLanguage, searchQuery, activeFilter) {
        val normQuery = TextNormalizer.normalize(searchQuery)
        items
            .asSequence()
            .filter { item ->
                activeLanguage == "ALL" || item.language.equals(activeLanguage, ignoreCase = true)
            }
            .filter { item ->
                when (activeFilter) {
                    CatalogFilter.ALL -> true
                    CatalogFilter.FAVORITES -> item.isFavorite
                    CatalogFilter.RECENT -> item.lastWrittenAt > 0L
                }
            }
            .filter { item ->
                if (normQuery.isEmpty()) {
                    true
                } else {
                    TextNormalizer.normalize(item.displayTitle).contains(normQuery) ||
                        TextNormalizer.normalize(item.seriesLabel).contains(normQuery) ||
                        TextNormalizer.normalize(item.originalFileName).contains(normQuery) ||
                        TextNormalizer.normalize(item.matchedMetadataTitle).contains(normQuery) ||
                        item.tracks.any { TextNormalizer.normalize(it).contains(normQuery) }
                }
            }
            .let { seq ->
                if (activeFilter == CatalogFilter.RECENT) {
                    seq.sortedByDescending { it.lastWrittenAt }
                } else {
                    seq
                }
            }
            .toList()
    }

    val seriesGroups = remember(filtered) {
        filtered.groupBy { it.seriesLabel.substringBefore('/').ifBlank { "General" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "SlixCatalog",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (items.isNotEmpty()) {
                            val langText = if (activeLanguage == "ALL") "All Languages" else activeLanguage
                            Text(
                                text = "${filtered.size} figurines · $langText",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    FilledTonalIconButton(onClick = onOpenIdentify) {
                        Icon(
                            imageVector = Icons.Rounded.Nfc,
                            contentDescription = "Identify Tag",
                        )
                    }
                    IconButton(onClick = onToggleViewMode) {
                        Icon(
                            imageVector = if (viewMode == CatalogViewMode.GRID) {
                                Icons.Rounded.ViewList
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = "Toggle Grid or Series view",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (syncState.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = syncState.statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            if (items.isEmpty() && !syncState.isSyncing) {
                EmptyCatalogWelcome(
                    onSyncNow = onSyncNow,
                    onOpenIdentify = onOpenIdentify,
                )
            } else {
                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        selectedSeriesDrilldown = null
                        onSearchChange(it)
                    },
                    placeholder = { Text("Search figurines, series, or songs...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(imageVector = Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )

                // Filter chips row (Language + Favorites + Recent)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        FilterChip(
                            selected = activeLanguage != "ALL",
                            onClick = { showLanguageMenu = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            label = {
                                Text(if (activeLanguage == "ALL") "All Languages" else activeLanguage)
                            },
                        )
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Languages") },
                                onClick = {
                                    selectedSeriesDrilldown = null
                                    onSelectLanguage("ALL")
                                    showLanguageMenu = false
                                },
                            )
                            languages.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang) },
                                    onClick = {
                                        selectedSeriesDrilldown = null
                                        onSelectLanguage(lang)
                                        showLanguageMenu = false
                                    },
                                )
                            }
                        }
                    }

                    FilterChip(
                        selected = activeFilter == CatalogFilter.ALL,
                        onClick = { onSelectFilter(CatalogFilter.ALL) },
                        label = { Text("All") },
                    )
                    FilterChip(
                        selected = activeFilter == CatalogFilter.FAVORITES,
                        onClick = { onSelectFilter(CatalogFilter.FAVORITES) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (activeFilter == CatalogFilter.FAVORITES) {
                                    StarGold
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        label = { Text("Favorites") },
                    )
                    FilterChip(
                        selected = activeFilter == CatalogFilter.RECENT,
                        onClick = { onSelectFilter(CatalogFilter.RECENT) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("Recently Written") },
                    )
                }

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when (activeFilter) {
                                CatalogFilter.FAVORITES -> "No starred figurines yet. Tap the star on any figurine to keep your favorites handy."
                                CatalogFilter.RECENT -> "No tags written yet. Tap a figurine and press Write to Tag to get started."
                                CatalogFilter.ALL -> "No figurines matched your search."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else if (viewMode == CatalogViewMode.SERIES && searchQuery.isBlank() && selectedSeriesDrilldown == null) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(seriesGroups.entries.toList(), key = { it.key }) { (seriesName, groupItems) ->
                            SeriesFolderCard(
                                seriesName = seriesName,
                                items = groupItems,
                                onClick = { selectedSeriesDrilldown = seriesName },
                            )
                        }
                    }
                } else {
                    val gridItems = if (viewMode == CatalogViewMode.SERIES && selectedSeriesDrilldown != null) {
                        seriesGroups[selectedSeriesDrilldown].orEmpty()
                    } else {
                        filtered
                    }

                    if (viewMode == CatalogViewMode.SERIES && selectedSeriesDrilldown != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "$selectedSeriesDrilldown (${gridItems.size})",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            TextButton(onClick = { selectedSeriesDrilldown = null }) {
                                Text("All Series")
                            }
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 152.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(gridItems, key = { it.uid }) { item ->
                            FigurineGridCard(
                                item = item,
                                onToggleFavorite = { onToggleFavorite(item.uid) },
                                onClick = { onOpenDetail(item.uid) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCatalogWelcome(
    onSyncNow: () -> Unit,
    onOpenIdentify: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(84.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Toys,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Welcome to SlixCatalog",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Sync the community .nfc repository and figurine artwork database to browse, search, and write Magic SLIX-L tags.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onSyncNow,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sync Catalog from GitHub")
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onOpenIdentify) {
            Icon(imageVector = Icons.Rounded.Nfc, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Or Identify an Existing Tag")
        }
        Spacer(modifier = Modifier.height(20.dp))
        HardwareExplainerCard()
    }
}

@Composable
fun FigurineGridCard(
    item: FigurineItem,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box {
                FigurineArtwork(
                    imageUrl = item.imageUrl,
                    localImageFile = item.localImageFile,
                    contentDescription = item.displayTitle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    cornerRadius = 16.dp,
                    innerPadding = 10.dp,
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(34.dp),
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = if (item.isFavorite) "Unstar" else "Star",
                        tint = if (item.isFavorite) StarGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.displayTitle,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.seriesLabel.substringBefore('/'),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SeriesFolderCard(
    seriesName: String,
    items: List<FigurineItem>,
    onClick: () -> Unit,
) {
    val preview = items.firstOrNull { it.imageUrl != null || it.localImageFile != null } ?: items.first()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FigurineArtwork(
                imageUrl = preview.imageUrl,
                localImageFile = preview.localImageFile,
                contentDescription = seriesName,
                modifier = Modifier.size(56.dp),
                cornerRadius = 14.dp,
                innerPadding = 6.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = seriesName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${items.size} ${if (items.size == 1) "figurine" else "figurines"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
