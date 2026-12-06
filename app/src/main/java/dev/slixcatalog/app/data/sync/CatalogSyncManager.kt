package dev.slixcatalog.app.data.sync

import dev.slixcatalog.app.data.matching.MetadataRecord
import dev.slixcatalog.app.data.matching.TonieMatcher
import dev.slixcatalog.app.nfc.FlipperNfcFile
import dev.slixcatalog.app.nfc.FlipperNfcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.IOException
import java.util.zip.ZipInputStream

data class SyncedNfcEntry(
    val repoPath: String,
    val language: String,
    val seriesPath: String,
    val fileName: String,
    val nfcFile: FlipperNfcFile,
    val autoMatchedModel: String?,
    val autoMatchedLanguage: String?,
    val autoMatchScore: Double,
)

data class SyncPayload(
    val entries: List<SyncedNfcEntry>,
    val metadata: List<MetadataRecord>,
    val languagesFound: List<String>,
    val matchedCount: Int,
    val skippedInvalidFiles: Int,
)

class CatalogSyncManager(
    private val httpClient: OkHttpClient,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    suspend fun fetchAndBuildCatalog(
        repoOwnerAndName: String,
        branch: String,
        toniesJsonUrl: String = DEFAULT_TONIES_JSON_URL,
        onStatus: (String) -> Unit = {},
    ): SyncPayload = withContext(Dispatchers.IO) {
        val cleanRepo = repoOwnerAndName.trim().removePrefix("https://github.com/").trim('/')
        val cleanBranch = branch.trim()
        val candidateUrls = buildList {
            if (cleanBranch.isNotEmpty() && !cleanBranch.equals("HEAD", ignoreCase = true)) {
                add("https://github.com/$cleanRepo/archive/refs/heads/$cleanBranch.zip")
            }
            add("https://github.com/$cleanRepo/archive/HEAD.zip")
        }

        onStatus("Downloading artwork & metadata database...")
        val metadata = downloadToniesJson(toniesJsonUrl)

        onStatus("Downloading .nfc repository archive...")
        val rawEntries = downloadAndExtractRepoZip(candidateUrls, onStatus)

        onStatus("Indexing ${metadata.size} metadata records...")
        val metadataIndex = TonieMatcher.buildIndex(metadata)

        val totalRaw = rawEntries.first.size
        onStatus("Matching 0 / $totalRaw figurines...")
        val languages = rawEntries.first.map { it.language }.distinct().sorted()
        var matchedCount = 0

        val synced = rawEntries.first.mapIndexed { idx, raw ->
            val match = metadataIndex.autoMatch(
                languageFolder = raw.language,
                seriesPath = raw.seriesPath,
                fileName = raw.fileName,
            )
            if (match != null) matchedCount++
            if ((idx + 1) % 100 == 0 || idx + 1 == totalRaw) {
                onStatus("Matching ${idx + 1} / $totalRaw figurines...")
            }
            SyncedNfcEntry(
                repoPath = raw.repoPath,
                language = raw.language,
                seriesPath = raw.seriesPath,
                fileName = raw.fileName,
                nfcFile = raw.nfcFile,
                autoMatchedModel = match?.record?.model,
                autoMatchedLanguage = match?.record?.language,
                autoMatchScore = match?.score ?: 0.0,
            )
        }

        SyncPayload(
            entries = synced,
            metadata = metadata,
            languagesFound = languages,
            matchedCount = matchedCount,
            skippedInvalidFiles = rawEntries.second,
        )
    }

    private fun downloadToniesJson(url: String): List<MetadataRecord> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SlixCatalog-Android")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Failed to download tonies.json (HTTP ${resp.code})")
            }
            val body = resp.body?.string()
                ?: throw IOException("Empty response body for tonies.json")
            val parsed = json.decodeFromString<List<TonieJsonEntry>>(body)

            return parsed.mapNotNull { entry ->
                val category = entry.category?.lowercase().orEmpty()
                if (category == "system" || category == "demo tonie") return@mapNotNull null

                val model = entry.model?.trim().orEmpty()
                val title = entry.title?.trim().orEmpty()
                val series = entry.series?.trim().orEmpty()
                val episodes = entry.episodes?.trim().orEmpty()
                val lang = entry.language?.trim()?.lowercase().orEmpty()

                if (model.isEmpty() || (title.isEmpty() && series.isEmpty() && episodes.isEmpty())) {
                    return@mapNotNull null
                }
                MetadataRecord(
                    model = model,
                    language = lang.ifEmpty { "unknown" },
                    title = title,
                    series = series,
                    episodes = episodes,
                    tracks = entry.tracks.filter { it.isNotBlank() },
                    picUrl = entry.pic?.trim()?.takeIf { it.startsWith("http") },
                )
            }
        }
    }

    private data class RawZipNfc(
        val repoPath: String,
        val language: String,
        val seriesPath: String,
        val fileName: String,
        val nfcFile: FlipperNfcFile,
    )

    private fun downloadAndExtractRepoZip(
        candidateUrls: List<String>,
        onStatus: (String) -> Unit,
    ): Pair<List<RawZipNfc>, Int> {
        var lastCode = 0
        for ((index, zipUrl) in candidateUrls.withIndex()) {
            val req = Request.Builder()
                .url(zipUrl)
                .header("User-Agent", "SlixCatalog-Android")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404 && index < candidateUrls.lastIndex) {
                    lastCode = resp.code
                    return@use
                }
                if (!resp.isSuccessful) {
                    throw IOException("Failed to download repository archive (HTTP ${resp.code})")
                }
                val stream = resp.body?.byteStream()
                    ?: throw IOException("Empty response body for repository archive")
                return extractZipStream(stream, onStatus)
            }
        }
        throw IOException("Failed to download repository archive (HTTP $lastCode)")
    }

    private fun extractZipStream(
        stream: java.io.InputStream,
        onStatus: (String) -> Unit,
    ): Pair<List<RawZipNfc>, Int> {
        val results = mutableListOf<RawZipNfc>()
        val seenUids = mutableSetOf<String>()
        var skipped = 0

        ZipInputStream(BufferedInputStream(stream)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".nfc", ignoreCase = true)) {
                        // GitHub zipball prefixes all paths with "<repo>-<branch>/"
                        val slashIndex = entry.name.indexOf('/')
                        val relativePath = if (slashIndex >= 0) {
                            entry.name.substring(slashIndex + 1)
                        } else {
                            entry.name
                        }

                        val segments = relativePath.split('/').filter { it.isNotEmpty() }
                        // Dynamically discover any top-level language folder containing .nfc files
                        if (segments.size >= 2 && !segments[0].startsWith(".")) {
                            val language = segments[0]
                            val fileName = segments.last()
                            val seriesPath = if (segments.size > 2) {
                                segments.subList(1, segments.size - 1).joinToString("/")
                            } else {
                                "General"
                            }

                            val content = zis.readBytes().toString(Charsets.UTF_8)
                            val parsed = runCatching { FlipperNfcParser.parse(content) }.getOrNull()
                            if (parsed != null && seenUids.add(parsed.uidHexCompact)) {
                                results += RawZipNfc(
                                    repoPath = relativePath,
                                    language = language,
                                    seriesPath = seriesPath,
                                    fileName = fileName,
                                    nfcFile = parsed,
                                )
                                if (results.size % 150 == 0) {
                                    onStatus("Extracted ${results.size} .nfc files...")
                                }
                            } else {
                                skipped++
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
        }
        return Pair(results, skipped)
    }

    companion object {
        const val DEFAULT_REPO = "nortakales/flipper-zero-tonies"
        const val DEFAULT_BRANCH = "master"
        const val DEFAULT_TONIES_JSON_URL =
            "https://raw.githubusercontent.com/toniebox-reverse-engineering/tonies-json/release/tonies.json"
    }
}
