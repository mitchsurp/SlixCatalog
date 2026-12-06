package dev.slixcatalog.app.data.backup

import dev.slixcatalog.app.nfc.FlipperNfcFile
import dev.slixcatalog.app.nfc.FlipperNfcParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(
    val schemaVersion: Int = 1,
    val appName: String = "SlixCatalog",
    val exportedAtEpochMs: Long,
)

@Serializable
data class BackupMatchOverride(
    val uid: String,
    val matchedModel: String? = null,
    val matchedLanguage: String? = null,
    val customTitle: String? = null,
    val customImageName: String? = null,
    val updatedAt: Long = 0L,
)

@Serializable
data class BackupActivity(
    val uid: String,
    val isFavorite: Boolean = false,
    val lastWrittenAt: Long = 0L,
    val writeCount: Int = 0,
)

@Serializable
data class BackupCustomMeta(
    val uid: String,
    val originalFileName: String,
    val importedAt: Long,
    val nfcZipEntry: String,
)

data class BackupBundle(
    val manifest: BackupManifest,
    val overrides: List<BackupMatchOverride>,
    val activities: List<BackupActivity>,
    val customItems: List<Pair<BackupCustomMeta, FlipperNfcFile>>,
    val customImages: Map<String, ByteArray>,
)

object BackupManager {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun suggestBackupFileName(now: LocalDateTime = LocalDateTime.now()): String {
        return "SlixCatalog_backup_${now.format(FILE_TIMESTAMP)}.zip"
    }

    fun writeBackupZip(
        output: OutputStream,
        bundle: BackupBundle,
    ) {
        ZipOutputStream(output).use { zos ->
            writeJsonEntry(zos, "manifest.json", json.encodeToString(bundle.manifest))
            writeJsonEntry(zos, "overrides.json", json.encodeToString(bundle.overrides))
            writeJsonEntry(zos, "activity.json", json.encodeToString(bundle.activities))
            writeJsonEntry(
                zos,
                "custom_meta.json",
                json.encodeToString(bundle.customItems.map { it.first }),
            )

            for ((meta, nfc) in bundle.customItems) {
                zos.putNextEntry(ZipEntry(meta.nfcZipEntry))
                zos.write(FlipperNfcParser.serialize(nfc).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            for ((imageName, bytes) in bundle.customImages) {
                zos.putNextEntry(ZipEntry("custom_images/$imageName"))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    fun readBackupZip(input: InputStream): BackupBundle {
        var manifest = BackupManifest(exportedAtEpochMs = System.currentTimeMillis())
        var overrides = emptyList<BackupMatchOverride>()
        var activities = emptyList<BackupActivity>()
        var customMetas = emptyList<BackupCustomMeta>()
        val nfcContents = mutableMapOf<String, String>()
        val images = mutableMapOf<String, ByteArray>()

        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name
                    val bytes = zis.readBytes()
                    when {
                        name == "manifest.json" ->
                            manifest = json.decodeFromString(bytes.toString(Charsets.UTF_8))
                        name == "overrides.json" ->
                            overrides = json.decodeFromString(bytes.toString(Charsets.UTF_8))
                        name == "activity.json" ->
                            activities = json.decodeFromString(bytes.toString(Charsets.UTF_8))
                        name == "custom_meta.json" ->
                            customMetas = json.decodeFromString(bytes.toString(Charsets.UTF_8))
                        name.startsWith("custom_nfc/") && name.endsWith(".nfc", ignoreCase = true) ->
                            nfcContents[name] = bytes.toString(Charsets.UTF_8)
                        name.startsWith("custom_images/") -> {
                            val fileName = name.removePrefix("custom_images/")
                            if (fileName.isNotBlank() && !fileName.contains('/')) {
                                images[fileName] = bytes
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val customItems = customMetas.mapNotNull { meta ->
            val raw = nfcContents[meta.nfcZipEntry] ?: return@mapNotNull null
            val parsed = runCatching { FlipperNfcParser.parse(raw) }.getOrNull() ?: return@mapNotNull null
            Pair(meta, parsed)
        }

        return BackupBundle(
            manifest = manifest,
            overrides = overrides,
            activities = activities,
            customItems = customItems,
            customImages = images,
        )
    }

    private fun writeJsonEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }
}
