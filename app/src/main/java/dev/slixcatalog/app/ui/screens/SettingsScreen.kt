package dev.slixcatalog.app.ui.screens

import android.net.Uri
import android.nfc.Tag
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.slixcatalog.app.BuildConfig
import dev.slixcatalog.app.data.backup.BackupManager
import dev.slixcatalog.app.data.prefs.AccentPalette
import dev.slixcatalog.app.data.prefs.CatalogViewMode
import dev.slixcatalog.app.data.prefs.ThemeMode
import dev.slixcatalog.app.data.prefs.UserSettings
import dev.slixcatalog.app.nfc.HexCodec
import dev.slixcatalog.app.nfc.NfcSessionManager
import dev.slixcatalog.app.nfc.WriteHardwareMode
import dev.slixcatalog.app.ui.SyncUiState
import dev.slixcatalog.app.ui.components.HardwareExplainerCard
import dev.slixcatalog.app.ui.components.NfcReaderEffect
import dev.slixcatalog.app.ui.components.PulsingNfcBadge
import dev.slixcatalog.app.ui.theme.toAccentColors
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    languages: List<String>,
    syncState: SyncUiState,
    imageCacheBytes: Long,
    nfcSessionManager: NfcSessionManager,
    onRefreshCacheSize: () -> Unit,
    onSyncNow: () -> Unit,
    onUpdateRepoConfig: (String, String) -> Unit,
    onClearImageCache: () -> Unit,
    onSetHardwareMode: (WriteHardwareMode) -> Unit,
    onSetFactoryUidHex: (String) -> Unit,
    onSetDefaultLanguage: (String) -> Unit,
    onSetDefaultViewMode: (CatalogViewMode) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPalette: (AccentPalette) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
) {
    LaunchedEffect(Unit) {
        onRefreshCacheSize()
    }

    var showRepoDialog by remember { mutableStateOf(false) }
    var showFactoryUidDialog by remember { mutableStateOf(false) }
    var showFactoryScanSheet by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Catalog Sync & Cache
            SettingsSectionCard(title = "Catalog & Artwork Sync") {
                Text(
                    text = "Repository: ${settings.repoOwnerAndName} (${settings.repoBranch})",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val lastSyncedText = if (settings.lastSyncedAt > 0L) {
                    val formatted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(settings.lastSyncedAt))
                    "Last updated: $formatted\n${settings.lastSyncSummary}"
                } else {
                    "Not synced yet"
                }
                Text(
                    text = lastSyncedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (syncState.isSyncing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = syncState.statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onSyncNow,
                        enabled = !syncState.isSyncing,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Update Library")
                    }
                    OutlinedButton(
                        onClick = { showRepoDialog = true },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Repo")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Image cache: ${formatBytes(imageCacheBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onClearImageCache) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear Cache")
                    }
                }
            }

            // 2. Tag Hardware Mode + Explicit Magic Tag Explainer Box
            SettingsSectionCard(title = "NFC Tag Hardware Mode") {
                HardwareModeOption(
                    selected = settings.hardwareMode == WriteHardwareMode.NORMAL,
                    title = "Normal Mode (Recommended)",
                    subtitle = "Magic SLIX-L & Magic SLIX2 tags from rfidfriend.com",
                    onClick = { onSetHardwareMode(WriteHardwareMode.NORMAL) },
                )

                HardwareModeOption(
                    selected = settings.hardwareMode == WriteHardwareMode.SPECIAL,
                    title = "Special Mode (Factory UID Required)",
                    subtitle = "AliExpress / PiSwords TAG-it magic tags that require restoring their original UID before writing",
                    onClick = { onSetHardwareMode(WriteHardwareMode.SPECIAL) },
                )

                if (settings.hardwareMode == WriteHardwareMode.SPECIAL) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val uidDisplay = if (settings.factoryUidHex.length == 16) {
                            HexCodec.formatUidSpaced(settings.factoryUidHex)
                        } else {
                            "Not set yet"
                        }
                        Text(
                            text = "Saved Factory UID: $uidDisplay",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        )
                        Text(
                            text = "Back up this UID before overwriting a new Special tag — if lost, the tag cannot be rewritten.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { showFactoryScanSheet = true }) {
                                Icon(imageVector = Icons.Rounded.Nfc, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan Factory UID")
                            }
                            OutlinedButton(onClick = { showFactoryUidDialog = true }) {
                                Icon(imageVector = Icons.Rounded.Edit, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit Hex")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                HardwareExplainerCard()
            }

            // 3. Default Language & View
            SettingsSectionCard(title = "Browsing Defaults") {
                Text(
                    text = "Default Language Folder",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val availableLangs = (if (languages.isEmpty()) listOf("English", "French", "German") else languages)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableLangs.forEach { lang ->
                        FilterChip(
                            selected = settings.defaultLanguage.equals(lang, ignoreCase = true),
                            onClick = { onSetDefaultLanguage(lang) },
                            label = { Text(lang) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Default Catalog Layout",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.defaultViewMode == CatalogViewMode.GRID,
                        onClick = { onSetDefaultViewMode(CatalogViewMode.GRID) },
                        label = { Text("Figurine Grid") },
                    )
                    FilterChip(
                        selected = settings.defaultViewMode == CatalogViewMode.SERIES,
                        onClick = { onSetDefaultViewMode(CatalogViewMode.SERIES) },
                        label = { Text("By Series") },
                    )
                }
            }

            // 4. Appearance (Light default + Dark/System toggle + Playful Accent Swatches)
            SettingsSectionCard(title = "Appearance") {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = {
                                Text(
                                    when (mode) {
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                        ThemeMode.SYSTEM -> "System"
                                    },
                                )
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Accent Color",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AccentPalette.entries.forEach { palette ->
                        val swatchColor = palette.toAccentColors().primary
                        val selected = settings.accentPalette == palette
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (selected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { onSetAccentPalette(palette) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = palette.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 5. Backup & Restore
            SettingsSectionCard(title = "Backup & Restore") {
                Text(
                    text = "Export your imported Custom .nfc files, Plex-style manual matches, custom photos, and Favorites to a timestamped zip file (SlixCatalog_backup_YYYYMMDD_HHmmss.zip).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            exportLauncher.launch(BackupManager.suggestBackupFileName())
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(imageVector = Icons.Rounded.Upload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export")
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import")
                    }
                }
            }

            // 6. About & Credits
            SettingsSectionCard(title = "About SlixCatalog") {
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Inspired by Julienbxl/SLI-Writer's ISO15693 magic UID workflow. Syncs user-configured .nfc catalogs (default: nortakales/flipper-zero-tonies) and community metadata from toniebox-reverse-engineering/tonies-json.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showRepoDialog) {
        RepoConfigDialog(
            currentRepo = settings.repoOwnerAndName,
            currentBranch = settings.repoBranch,
            onDismiss = { showRepoDialog = false },
            onSave = { repo, branch ->
                showRepoDialog = false
                onUpdateRepoConfig(repo, branch)
            },
        )
    }

    if (showFactoryUidDialog) {
        FactoryUidEditDialog(
            currentHex = settings.factoryUidHex,
            onDismiss = { showFactoryUidDialog = false },
            onSave = { hex ->
                showFactoryUidDialog = false
                onSetFactoryUidHex(hex)
            },
        )
    }

    if (showFactoryScanSheet) {
        FactoryUidScanSheet(
            nfcSessionManager = nfcSessionManager,
            onCaptured = { compactHex ->
                showFactoryScanSheet = false
                onSetFactoryUidHex(compactHex)
            },
            onDismiss = { showFactoryScanSheet = false },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            content()
        }
    }
}

@Composable
private fun HardwareModeOption(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 8.dp, end = 8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RepoConfigDialog(
    currentRepo: String,
    currentBranch: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var repo by remember { mutableStateOf(currentRepo) }
    var branch by remember { mutableStateOf(currentBranch) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GitHub Repository") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = repo,
                    onValueChange = { repo = it },
                    label = { Text("owner/repository") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("Branch") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(repo, branch) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun FactoryUidEditDialog(
    currentHex: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var input by remember {
        mutableStateOf(if (currentHex.length == 16) HexCodec.formatUidSpaced(currentHex) else currentHex)
    }
    val cleanLen = HexCodec.sanitizeHex(input).length

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Factory UID (8 bytes MSB)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("e.g. E0 07 81 2B 4F 10 4B 15") },
                    singleLine = true,
                )
                Text(
                    text = "$cleanLen / 16 hex characters",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (cleanLen == 16) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(input) },
                enabled = cleanLen == 16,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FactoryUidScanSheet(
    nfcSessionManager: NfcSessionManager,
    onCaptured: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val onTag: (Tag) -> Unit = remember(onCaptured) {
        { tag ->
            val uidMsb = HexCodec.reverseBytes(tag.id)
            val compact = HexCodec.bytesToCompactHex(uidMsb)
            scope.launch { onCaptured(compact) }
        }
    }

    NfcReaderEffect(
        nfcSessionManager = nfcSessionManager,
        onTagDiscovered = onTag,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Scan Factory UID", style = MaterialTheme.typography.titleLarge)
            PulsingNfcBadge()
            Text(
                text = "Hold a fresh AliExpress / PiSwords tag to the back of your phone to save its original Factory UID.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Cancel")
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 0.1) "< 0.1 MB" else "%.1f MB".format(mb)
}
