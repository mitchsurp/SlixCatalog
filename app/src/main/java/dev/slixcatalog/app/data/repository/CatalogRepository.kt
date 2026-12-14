package dev.slixcatalog.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.slixcatalog.app.data.backup.BackupActivity
import dev.slixcatalog.app.data.backup.BackupBundle
import dev.slixcatalog.app.data.backup.BackupCustomMeta
import dev.slixcatalog.app.data.backup.BackupManager
import dev.slixcatalog.app.data.backup.BackupManifest
import dev.slixcatalog.app.data.backup.BackupMatchOverride
import dev.slixcatalog.app.data.db.CatalogItemEntity
import dev.slixcatalog.app.data.db.CustomItemEntity
import dev.slixcatalog.app.data.db.MatchOverrideEntity
import dev.slixcatalog.app.data.db.SlixCatalogDatabase
import dev.slixcatalog.app.data.db.TonieMetadataEntity
import dev.slixcatalog.app.data.db.UserActivityEntity
import dev.slixcatalog.app.data.matching.MetadataRecord
import dev.slixcatalog.app.data.matching.TextNormalizer
import dev.slixcatalog.app.data.matching.TonieMatcher
import dev.slixcatalog.app.data.prefs.AppPreferences
import dev.slixcatalog.app.data.sync.CatalogSyncManager
import dev.slixcatalog.app.nfc.FlipperNfcFile
import dev.slixcatalog.app.nfc.FlipperNfcParser
import dev.slixcatalog.app.nfc.HexCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class CatalogRepository(
    private val context: Context,
    private val db: SlixCatalogDatabase,
    private val prefs: AppPreferences,
    private val syncManager: CatalogSyncManager,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val customImagesDir: File
        get() = File(context.filesDir, "custom_images").apply { mkdirs() }

    val languagesFlow: Flow<List<String>> = db.catalogDao().observeLanguages()

    val metadataRecordsFlow: Flow<List<MetadataRecord>> =
        db.metadataDao().observeAllMetadata().map { list -> list.map { it.toRecord() } }

    val catalogItemsFlow: Flow<List<FigurineItem>> = combine(
        db.catalogDao().observeAllCatalog(),
        db.metadataDao().observeAllMetadata(),
        db.matchOverrideDao().observeAllOverrides(),
        db.userActivityDao().observeAllActivity(),
    ) { catalog, metadata, overrides, activities ->
        val metaMap = metadata.associateBy { it.compositeKey }
        val overrideMap = overrides.associateBy { it.uid }
        val activityMap = activities.associateBy { it.uid }

        catalog.map { entity ->
            resolveCatalogItem(entity, metaMap, overrideMap[entity.uid], activityMap[entity.uid])
        }
    }

    val customItemsFlow: Flow<List<FigurineItem>> = combine(
        db.customDao().observeAllCustom(),
        db.metadataDao().observeAllMetadata(),
        db.matchOverrideDao().observeAllOverrides(),
        db.userActivityDao().observeAllActivity(),
    ) { custom, metadata, overrides, activities ->
        val metaMap = metadata.associateBy { it.compositeKey }
        val overrideMap = overrides.associateBy { it.uid }
        val activityMap = activities.associateBy { it.uid }

        custom.map { entity ->
            resolveCustomItem(entity, metaMap, overrideMap[entity.uid], activityMap[entity.uid])
        }
    }

    suspend fun syncFromGitHub(onStatus: (String) -> Unit): SyncResultSummary {
        val settings = prefs.settingsFlow.first()
        val payload = syncManager.fetchAndBuildCatalog(
            repoOwnerAndName = settings.repoOwnerAndName,
            branch = settings.repoBranch,
            onStatus = onStatus,
        )

        val now = System.currentTimeMillis()
        onStatus("Saving ${payload.entries.size} figurines locally...")

        val metadataEntities = payload.metadata.map { record ->
            TonieMetadataEntity(
                compositeKey = TonieMetadataEntity.key(record.model, record.language),
                model = record.model,
                language = record.language,
                title = record.title,
                series = record.series,
                episodes = record.episodes,
                tracksJson = json.encodeToString(record.tracks),
                picUrl = record.picUrl,
            )
        }
        db.metadataDao().replaceMetadata(metadataEntities)

        val catalogEntities = payload.entries.map { entry ->
            CatalogItemEntity(
                uid = entry.nfcFile.uidHexCompact,
                repoPath = entry.repoPath,
                language = entry.language,
                seriesPath = entry.seriesPath,
                fileName = entry.fileName,
                blockCount = entry.nfcFile.blockCount,
                blockSize = entry.nfcFile.blockSize,
                dataHex = entry.nfcFile.dataHexCompact,
                autoMatchedModel = entry.autoMatchedModel,
                autoMatchedLanguage = entry.autoMatchedLanguage,
                autoMatchScore = entry.autoMatchScore,
                syncedAt = now,
            )
        }
        db.catalogDao().replaceCatalog(catalogEntities)

        // Re-attempt auto-matching for unmatched custom items now that metadata is fresh
        val customItems = db.customDao().getAllCustom()
        if (customItems.isNotEmpty()) {
            val metadataIndex = TonieMatcher.buildIndex(payload.metadata)
            val updatedCustom = customItems.map { item ->
                if (item.autoMatchedModel == null) {
                    val match = metadataIndex.autoMatch(
                        languageFolder = settings.defaultLanguage,
                        seriesPath = null,
                        fileName = item.originalFileName,
                    )
                    if (match != null) {
                        item.copy(
                            autoMatchedModel = match.record.model,
                            autoMatchedLanguage = match.record.language,
                        )
                    } else {
                        item
                    }
                } else {
                    item
                }
            }
            db.customDao().upsertAllCustom(updatedCustom)
        }

        val summaryText = "${payload.entries.size} figurines · ${payload.languagesFound.joinToString(", ")}"
        prefs.recordSyncSuccess(now, summaryText)

        // If the saved default language doesn't exist in the synced repo, keep English if available
        if (payload.languagesFound.isNotEmpty() && settings.defaultLanguage !in payload.languagesFound) {
            val fallback = if ("English" in payload.languagesFound) "English" else payload.languagesFound.first()
            prefs.setDefaultLanguage(fallback)
        }

        return SyncResultSummary(
            totalFigures = payload.entries.size,
            matchedFigures = payload.matchedCount,
            languages = payload.languagesFound,
            skippedFiles = payload.skippedInvalidFiles,
        )
    }

    suspend fun importCustomFiles(uris: List<Uri>): CustomImportSummary = withContext(Dispatchers.IO) {
        val metadata = db.metadataDao().getAllMetadata().map { it.toRecord() }
        val metadataIndex = TonieMatcher.buildIndex(metadata)
        val defaultLang = prefs.settingsFlow.first().defaultLanguage
        var imported = 0
        var skipped = 0

        for (uri in uris) {
            val fileName = queryDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.nfc"
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()

            if (text.isNullOrBlank()) {
                skipped++
                continue
            }

            val parsed = runCatching { FlipperNfcParser.parse(text) }.getOrNull()
            if (parsed == null) {
                skipped++
                continue
            }

            val auto = metadataIndex.autoMatch(
                languageFolder = defaultLang,
                seriesPath = null,
                fileName = fileName,
            )

            db.customDao().upsertCustom(
                CustomItemEntity(
                    uid = parsed.uidHexCompact,
                    originalFileName = fileName,
                    blockCount = parsed.blockCount,
                    blockSize = parsed.blockSize,
                    dataHex = parsed.dataHexCompact,
                    rawNfcContent = text,
                    autoMatchedModel = auto?.record?.model,
                    autoMatchedLanguage = auto?.record?.language,
                    importedAt = System.currentTimeMillis(),
                ),
            )
            imported++
        }

        CustomImportSummary(importedCount = imported, skippedCount = skipped)
    }

    suspend fun deleteCustomItem(uid: String) = withContext(Dispatchers.IO) {
        db.customDao().deleteCustom(uid)
    }

    suspend fun applyCatalogMatch(uid: String, record: MetadataRecord) = withContext(Dispatchers.IO) {
        db.matchOverrideDao().upsertOverride(
            MatchOverrideEntity(
                uid = uid,
                matchedModel = record.model,
                matchedLanguage = record.language,
                customTitle = null,
                customImageFileName = null,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun applyCustomDetails(
        uid: String,
        customTitle: String,
        pickedImageUri: Uri?,
    ) = withContext(Dispatchers.IO) {
        val existing = db.matchOverrideDao().getAllOverrides().firstOrNull { it.uid == uid }
        var imageFileName = existing?.customImageFileName

        if (pickedImageUri != null) {
            val targetName = "img_${uid.lowercase()}.jpg"
            val dest = File(customImagesDir, targetName)
            context.contentResolver.openInputStream(pickedImageUri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            imageFileName = targetName
        }

        db.matchOverrideDao().upsertOverride(
            MatchOverrideEntity(
                uid = uid,
                matchedModel = null,
                matchedLanguage = null,
                customTitle = customTitle.trim().ifEmpty { null },
                customImageFileName = imageFileName,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearManualOverride(uid: String) = withContext(Dispatchers.IO) {
        db.matchOverrideDao().deleteOverride(uid)
    }

    suspend fun toggleFavorite(uid: String) = withContext(Dispatchers.IO) {
        val current = db.userActivityDao().getByUid(uid) ?: UserActivityEntity(uid = uid)
        db.userActivityDao().upsertActivity(current.copy(isFavorite = !current.isFavorite))
    }

    suspend fun recordWriteSuccess(uid: String) = withContext(Dispatchers.IO) {
        val current = db.userActivityDao().getByUid(uid) ?: UserActivityEntity(uid = uid)
        db.userActivityDao().upsertActivity(
            current.copy(
                lastWrittenAt = System.currentTimeMillis(),
                writeCount = current.writeCount + 1,
            ),
        )
    }

    /**
     * Read-only UID lookup across both Custom and Catalog libraries.
     */
    suspend fun findByUid(uidMsbHexCompact: String): FigurineItem? = withContext(Dispatchers.IO) {
        val normalizedUid = HexCodec.sanitizeHex(uidMsbHexCompact)
        val metaMap = db.metadataDao().getAllMetadata().associateBy { it.compositeKey }
        val override = db.matchOverrideDao().getAllOverrides().firstOrNull { it.uid == normalizedUid }
        val activity = db.userActivityDao().getByUid(normalizedUid)

        db.customDao().getCustomByUid(normalizedUid)?.let {
            return@withContext resolveCustomItem(it, metaMap, override, activity)
        }
        db.catalogDao().getCatalogByUid(normalizedUid)?.let {
            return@withContext resolveCatalogItem(it, metaMap, override, activity)
        }
        null
    }

    suspend fun exportBackupToUri(uri: Uri) = withContext(Dispatchers.IO) {
        val overrides = db.matchOverrideDao().getAllOverrides().map {
            BackupMatchOverride(
                uid = it.uid,
                matchedModel = it.matchedModel,
                matchedLanguage = it.matchedLanguage,
                customTitle = it.customTitle,
                customImageName = it.customImageFileName,
                updatedAt = it.updatedAt,
            )
        }
        val activities = db.userActivityDao().getAllActivity().map {
            BackupActivity(
                uid = it.uid,
                isFavorite = it.isFavorite,
                lastWrittenAt = it.lastWrittenAt,
                writeCount = it.writeCount,
            )
        }
        val customItems = db.customDao().getAllCustom().mapIndexed { index, entity ->
            val safeEntry = "custom_nfc/${index}_${entity.uid}.nfc"
            val meta = BackupCustomMeta(
                uid = entity.uid,
                originalFileName = entity.originalFileName,
                importedAt = entity.importedAt,
                nfcZipEntry = safeEntry,
            )
            val nfc = FlipperNfcFile(
                uidMsb = HexCodec.parseUid8Bytes(entity.uid),
                blockCount = entity.blockCount,
                blockSize = entity.blockSize,
                data = HexCodec.hexToBytes(entity.dataHex),
                rawContent = entity.rawNfcContent,
            )
            Pair(meta, nfc)
        }
        val customImages = mutableMapOf<String, ByteArray>()
        customImagesDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                customImages[file.name] = file.readBytes()
            }
        }

        val bundle = BackupBundle(
            manifest = BackupManifest(exportedAtEpochMs = System.currentTimeMillis()),
            overrides = overrides,
            activities = activities,
            customItems = customItems,
            customImages = customImages,
        )

        context.contentResolver.openOutputStream(uri)?.use { out ->
            BackupManager.writeBackupZip(out, bundle)
        } ?: error("Could not open backup destination for writing")
    }

    suspend fun importBackupFromUri(uri: Uri): BackupRestoreSummary = withContext(Dispatchers.IO) {
        val bundle = context.contentResolver.openInputStream(uri)?.use { input ->
            BackupManager.readBackupZip(input)
        } ?: error("Could not open backup file for reading")

        for ((name, bytes) in bundle.customImages) {
            File(customImagesDir, name).writeBytes(bytes)
        }

        val customEntities = bundle.customItems.map { (meta, nfc) ->
            CustomItemEntity(
                uid = nfc.uidHexCompact,
                originalFileName = meta.originalFileName,
                blockCount = nfc.blockCount,
                blockSize = nfc.blockSize,
                dataHex = nfc.dataHexCompact,
                rawNfcContent = FlipperNfcParser.serialize(nfc),
                autoMatchedModel = null,
                autoMatchedLanguage = null,
                importedAt = meta.importedAt,
            )
        }
        db.customDao().upsertAllCustom(customEntities)

        val overrideEntities = bundle.overrides.map {
            MatchOverrideEntity(
                uid = it.uid,
                matchedModel = it.matchedModel,
                matchedLanguage = it.matchedLanguage,
                customTitle = it.customTitle,
                customImageFileName = it.customImageName,
                updatedAt = it.updatedAt,
            )
        }
        db.matchOverrideDao().upsertOverrides(overrideEntities)

        val activityEntities = bundle.activities.map {
            UserActivityEntity(
                uid = it.uid,
                isFavorite = it.isFavorite,
                lastWrittenAt = it.lastWrittenAt,
                writeCount = it.writeCount,
            )
        }
        db.userActivityDao().upsertActivities(activityEntities)

        BackupRestoreSummary(
            customImported = customEntities.size,
            overridesRestored = overrideEntities.size,
            activitiesRestored = activityEntities.size,
        )
    }

    private fun resolveCatalogItem(
        entity: CatalogItemEntity,
        metaMap: Map<String, TonieMetadataEntity>,
        override: MatchOverrideEntity?,
        activity: UserActivityEntity?,
    ): FigurineItem {
        val manualMeta = if (override?.matchedModel != null && override.matchedLanguage != null) {
            metaMap[TonieMetadataEntity.key(override.matchedModel, override.matchedLanguage)]
        } else {
            null
        }
        val autoMeta = if (override == null && entity.autoMatchedModel != null && entity.autoMatchedLanguage != null) {
            metaMap[TonieMetadataEntity.key(entity.autoMatchedModel, entity.autoMatchedLanguage)]
        } else {
            null
        }
        val resolvedMeta = manualMeta ?: autoMeta
        val tracks = resolvedMeta?.let { parseTracks(it.tracksJson) } ?: emptyList()

        val fallbackTitle = TextNormalizer.cleanFilenameForQuery(entity.fileName)
        // Catalog repo filenames are already curated per-figurine names (e.g., Bingo, Muffin,
        // Arise and Shine), so matching to a pack/multipack image must never overwrite the title.
        val displayTitle = override?.customTitle ?: fallbackTitle
        val matchedMetaTitle = resolvedMeta?.title?.ifBlank {
            resolvedMeta.episodes.ifBlank { resolvedMeta.series }
        }

        val localImage = override?.customImageFileName
            ?.let { File(customImagesDir, it) }
            ?.takeIf { it.exists() }

        return FigurineItem(
            uid = entity.uid,
            source = FigurineSource.CATALOG,
            displayTitle = displayTitle,
            seriesLabel = entity.seriesPath,
            language = entity.language,
            originalFileName = entity.fileName,
            repoPath = entity.repoPath,
            blockCount = entity.blockCount,
            blockSize = entity.blockSize,
            dataHex = entity.dataHex,
            imageUrl = if (localImage == null) resolvedMeta?.picUrl else null,
            localImageFile = localImage,
            tracks = tracks,
            isMatched = resolvedMeta != null || override?.customTitle != null,
            isManualMatch = override != null,
            matchedModel = resolvedMeta?.model,
            matchedMetadataTitle = matchedMetaTitle,
            isFavorite = activity?.isFavorite == true,
            lastWrittenAt = activity?.lastWrittenAt ?: 0L,
            writeCount = activity?.writeCount ?: 0,
        )
    }

    private fun resolveCustomItem(
        entity: CustomItemEntity,
        metaMap: Map<String, TonieMetadataEntity>,
        override: MatchOverrideEntity?,
        activity: UserActivityEntity?,
    ): FigurineItem {
        val manualMeta = if (override?.matchedModel != null && override.matchedLanguage != null) {
            metaMap[TonieMetadataEntity.key(override.matchedModel, override.matchedLanguage)]
        } else {
            null
        }
        val autoMeta = if (override == null && entity.autoMatchedModel != null && entity.autoMatchedLanguage != null) {
            metaMap[TonieMetadataEntity.key(entity.autoMatchedModel, entity.autoMatchedLanguage)]
        } else {
            null
        }
        val resolvedMeta = manualMeta ?: autoMeta
        val tracks = resolvedMeta?.let { parseTracks(it.tracksJson) } ?: emptyList()

        val fallbackTitle = TextNormalizer.cleanFilenameForQuery(entity.originalFileName)
        // For custom files, only adopt tonies.json's title when matched to an individual figurine;
        // if matched to a pack/multipack (e.g. "4 Pack"), keep the file's own name instead.
        val isPackMatch = resolvedMeta != null && TonieMatcher.isPackMetadata(
            title = resolvedMeta.title,
            series = resolvedMeta.series,
            episodes = resolvedMeta.episodes,
        )
        val displayTitle = override?.customTitle
            ?: if (resolvedMeta != null && !isPackMatch) {
                resolvedMeta.episodes.ifBlank { resolvedMeta.title.ifBlank { resolvedMeta.series } }
            } else {
                fallbackTitle
            }
        val matchedMetaTitle = resolvedMeta?.title?.ifBlank {
            resolvedMeta.episodes.ifBlank { resolvedMeta.series }
        }

        val localImage = override?.customImageFileName
            ?.let { File(customImagesDir, it) }
            ?.takeIf { it.exists() }

        return FigurineItem(
            uid = entity.uid,
            source = FigurineSource.CUSTOM,
            displayTitle = displayTitle,
            seriesLabel = resolvedMeta?.series?.ifBlank { "Custom Library" } ?: "Custom Library",
            language = resolvedMeta?.language ?: "Custom",
            originalFileName = entity.originalFileName,
            repoPath = null,
            blockCount = entity.blockCount,
            blockSize = entity.blockSize,
            dataHex = entity.dataHex,
            imageUrl = if (localImage == null) resolvedMeta?.picUrl else null,
            localImageFile = localImage,
            tracks = tracks,
            isMatched = resolvedMeta != null || override?.customTitle != null,
            isManualMatch = override != null,
            matchedModel = resolvedMeta?.model,
            matchedMetadataTitle = matchedMetaTitle,
            isFavorite = activity?.isFavorite == true,
            lastWrittenAt = activity?.lastWrittenAt ?: 0L,
            writeCount = activity?.writeCount ?: 0,
        )
    }

    private fun TonieMetadataEntity.toRecord(): MetadataRecord = MetadataRecord(
        model = model,
        language = language,
        title = title,
        series = series,
        episodes = episodes,
        tracks = parseTracks(tracksJson),
        picUrl = picUrl,
    )

    private fun parseTracks(tracksJson: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(tracksJson) }.getOrDefault(emptyList())

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }
}
