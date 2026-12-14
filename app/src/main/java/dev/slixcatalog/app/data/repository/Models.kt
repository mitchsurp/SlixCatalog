package dev.slixcatalog.app.data.repository

import dev.slixcatalog.app.nfc.FlipperNfcFile
import dev.slixcatalog.app.nfc.HexCodec
import java.io.File

enum class FigurineSource {
    CATALOG,
    CUSTOM,
}

data class FigurineItem(
    val uid: String,
    val source: FigurineSource,
    val displayTitle: String,
    val seriesLabel: String,
    val language: String,
    val originalFileName: String,
    val repoPath: String?,
    val blockCount: Int,
    val blockSize: Int,
    val dataHex: String,
    val imageUrl: String?,
    val localImageFile: File?,
    val tracks: List<String>,
    val isMatched: Boolean,
    val isManualMatch: Boolean,
    val matchedModel: String?,
    val matchedMetadataTitle: String?,
    val isFavorite: Boolean,
    val lastWrittenAt: Long,
    val writeCount: Int,
) {
    val uidSpaced: String
        get() = HexCodec.formatUidSpaced(uid)

    fun toFlipperNfcFile(): FlipperNfcFile = FlipperNfcFile(
        uidMsb = HexCodec.parseUid8Bytes(uid),
        blockCount = blockCount,
        blockSize = blockSize,
        data = HexCodec.hexToBytes(dataHex),
    )
}

data class SyncResultSummary(
    val totalFigures: Int,
    val matchedFigures: Int,
    val languages: List<String>,
    val skippedFiles: Int,
)

data class CustomImportSummary(
    val importedCount: Int,
    val skippedCount: Int,
)

data class BackupRestoreSummary(
    val customImported: Int,
    val overridesRestored: Int,
    val activitiesRestored: Int,
)
