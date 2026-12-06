package dev.slixcatalog.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.slixcatalog.app.data.matching.MetadataRecord
import dev.slixcatalog.app.data.matching.TextNormalizer
import dev.slixcatalog.app.data.matching.TonieMatcher
import dev.slixcatalog.app.data.repository.FigurineItem
import dev.slixcatalog.app.ui.components.FigurineArtwork

/**
 * Plex-style Match screen: search the tonies.json metadata catalog to bind artwork
 * and tracklists to any Repo or Custom `.nfc` file, or assign a custom title & photo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchScreen(
    item: FigurineItem?,
    metadataRecords: List<MetadataRecord>,
    onBack: () -> Unit,
    onSelectCandidate: (String, MetadataRecord) -> Unit,
    onSaveCustomDetails: (String, String, Uri?) -> Unit,
    onClearOverride: (String) -> Unit,
) {
    if (item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var query by remember(item.uid) {
        mutableStateOf(TextNormalizer.cleanFilenameForQuery(item.originalFileName))
    }
    var languagePrefix by remember(item.uid) {
        mutableStateOf(TonieMatcher.languagePrefixForFolder(item.language))
    }
    var showCustomDialog by remember { mutableStateOf(false) }

    val metadataIndex = remember(metadataRecords) {
        TonieMatcher.buildIndex(metadataRecords)
    }

    val candidates = remember(query, languagePrefix, metadataIndex) {
        metadataIndex.searchCandidates(
            query = query,
            languagePrefix = languagePrefix,
            limit = 60,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Match Figurine") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (item.isManualMatch) {
                        IconButton(
                            onClick = {
                                onClearOverride(item.uid)
                                onBack()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Reset manual match",
                            )
                        }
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
            // File context banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = item.originalFileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "UID: ${item.uidSpaced}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search title, character, series, or song...") },
                leadingIcon = { Icon(imageVector = Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(imageVector = Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            // Language quick filters + Custom Name/Photo button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = languagePrefix == null,
                    onClick = { languagePrefix = null },
                    label = { Text("All Languages") },
                )
                FilterChip(
                    selected = languagePrefix == "en-",
                    onClick = { languagePrefix = "en-" },
                    label = { Text("English") },
                )
                FilterChip(
                    selected = languagePrefix == "de-",
                    onClick = { languagePrefix = "de-" },
                    label = { Text("German") },
                )
                FilterChip(
                    selected = languagePrefix == "fr-",
                    onClick = { languagePrefix = "fr-" },
                    label = { Text("French") },
                )
            }

            OutlinedButton(
                onClick = { showCustomDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(imageVector = Icons.Rounded.Edit, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Not in Catalog? Set Custom Name & Photo")
            }

            if (metadataRecords.isEmpty()) {
                Text(
                    text = "Sync the catalog in Settings first to download the figurine artwork database, or use Custom Name & Photo above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = candidates,
                        key = { "${it.record.model}_${it.record.language}_${it.record.title}" },
                    ) { candidate ->
                        val rec = candidate.record
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectCandidate(item.uid, rec)
                                    onBack()
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FigurineArtwork(
                                    imageUrl = rec.picUrl,
                                    localImageFile = null,
                                    contentDescription = rec.displayTitle,
                                    modifier = Modifier.size(64.dp),
                                    cornerRadius = 12.dp,
                                    innerPadding = 4.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = rec.displayTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${rec.series} · ${rec.language.uppercase()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (rec.tracks.isNotEmpty()) {
                                        Text(
                                            text = rec.tracks.take(3).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomDetailsDialog(
            initialTitle = item.displayTitle,
            onDismiss = { showCustomDialog = false },
            onSave = { title, uri ->
                showCustomDialog = false
                onSaveCustomDetails(item.uid, title, uri)
                onBack()
            },
        )
    }
}

@Composable
private fun CustomDetailsDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onSave: (String, Uri?) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) pickedPhotoUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Name & Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Display Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (pickedPhotoUri != null) "Photo Selected (Change)" else "Pick Photo from Gallery")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, pickedPhotoUri) },
                enabled = title.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
