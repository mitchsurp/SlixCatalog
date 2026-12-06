package dev.slixcatalog.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "catalog_items",
    indices = [Index("language"), Index("seriesPath")],
)
data class CatalogItemEntity(
    @PrimaryKey val uid: String,
    val repoPath: String,
    val language: String,
    val seriesPath: String,
    val fileName: String,
    val blockCount: Int,
    val blockSize: Int,
    val dataHex: String,
    val autoMatchedModel: String?,
    val autoMatchedLanguage: String?,
    val autoMatchScore: Double,
    val syncedAt: Long,
)

@Entity(tableName = "custom_items")
data class CustomItemEntity(
    @PrimaryKey val uid: String,
    val originalFileName: String,
    val blockCount: Int,
    val blockSize: Int,
    val dataHex: String,
    val rawNfcContent: String,
    val autoMatchedModel: String?,
    val autoMatchedLanguage: String?,
    val importedAt: Long,
)

@Entity(
    tableName = "tonie_metadata",
    indices = [Index("language"), Index("model")],
)
data class TonieMetadataEntity(
    @PrimaryKey val compositeKey: String,
    val model: String,
    val language: String,
    val title: String,
    val series: String,
    val episodes: String,
    val tracksJson: String,
    val picUrl: String?,
) {
    companion object {
        fun key(model: String, language: String): String = "${model}|${language.lowercase()}"
    }
}

@Entity(tableName = "match_overrides")
data class MatchOverrideEntity(
    @PrimaryKey val uid: String,
    val matchedModel: String?,
    val matchedLanguage: String?,
    val customTitle: String?,
    val customImageFileName: String?,
    val updatedAt: Long,
)

@Entity(tableName = "user_activity")
data class UserActivityEntity(
    @PrimaryKey val uid: String,
    val isFavorite: Boolean = false,
    val lastWrittenAt: Long = 0L,
    val writeCount: Int = 0,
)
