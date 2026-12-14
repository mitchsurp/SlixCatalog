package dev.slixcatalog.app.data.matching

data class MetadataRecord(
    val model: String,
    val language: String,
    val title: String,
    val series: String,
    val episodes: String,
    val tracks: List<String>,
    val picUrl: String?,
) {
    val displayTitle: String
        get() = episodes.ifBlank { title.ifBlank { series } }
}

data class MatchCandidate(
    val record: MetadataRecord,
    val score: Double,
    val isPackFallback: Boolean = false,
)

/**
 * Pre-normalized metadata entry so Unicode NFKD + regex normalization runs once per sync
 * instead of millions of times during batch matching or interactive search.
 */
data class PreparedMetadata(
    val record: MetadataRecord,
    val langLower: String,
    val normEpisodes: String,
    val normSeries: String,
    val normTitle: String,
    val primaryName: String,
    val combinedSearch: String,
    val primaryTokens: Set<String>,
    val titleTokens: Set<String>,
    val seriesTokens: Set<String>,
    val entryTokens: Set<String>,
    val cleanPackTokens: Set<String>,
    val normTracks: List<String>,
    val hasPic: Boolean,
    val isPackEntry: Boolean,
)

class MetadataIndex(
    val allPrepared: List<PreparedMetadata>,
) {
    private val byPrimaryName: Map<String, List<PreparedMetadata>>
    private val byTitle: Map<String, List<PreparedMetadata>>
    private val byToken: Map<String, List<PreparedMetadata>>

    init {
        val primaryMap = HashMap<String, MutableList<PreparedMetadata>>(allPrepared.size)
        val titleMap = HashMap<String, MutableList<PreparedMetadata>>(allPrepared.size)
        val tokenMap = HashMap<String, MutableList<PreparedMetadata>>(allPrepared.size * 2)

        for (item in allPrepared) {
            if (item.primaryName.isNotEmpty()) {
                primaryMap.getOrPut(item.primaryName) { mutableListOf() }.add(item)
            }
            if (item.normTitle.isNotEmpty()) {
                titleMap.getOrPut(item.normTitle) { mutableListOf() }.add(item)
            }
            for (token in item.entryTokens) {
                if (token.length >= 2) {
                    tokenMap.getOrPut(token) { mutableListOf() }.add(item)
                }
            }
        }

        byPrimaryName = primaryMap
        byTitle = titleMap
        byToken = tokenMap
    }

    fun autoMatch(
        languageFolder: String?,
        seriesPath: String?,
        fileName: String,
    ): MatchCandidate? {
        if (allPrepared.isEmpty()) return null

        val langPrefix = TonieMatcher.languagePrefixForFolder(languageFolder)
        val cleanFile = TextNormalizer.cleanFilenameForQuery(fileName)
        val cleanFileNoParen = TextNormalizer.stripParenthetical(cleanFile)
        val normFile = TextNormalizer.normalize(cleanFile)
        val normFileNoParen = TextNormalizer.normalize(cleanFileNoParen)
        val fileTokens = TextNormalizer.tokenize(cleanFile)
        val fileTokensNoParen = TextNormalizer.tokenize(cleanFileNoParen).ifEmpty { fileTokens }
        if (normFile.isEmpty()) return null

        val folderSegments = (seriesPath ?: "")
            .split('/')
            .map { TextNormalizer.normalize(it) }
            .filter { it.isNotEmpty() }

        val expandedSeriesAliases = buildSet {
            for (seg in folderSegments) {
                add(seg)
                TonieMatcher.aliasesForFolder(seg)?.let { addAll(it) }
            }
        }
        val nonGenericAliases = expandedSeriesAliases
            .filter { it != "other" && it != "general" }
            .map { it to TextNormalizer.tokenize(it) }

        val specificSegments = folderSegments.filter { it !in TonieMatcher.UMBRELLA_FOLDERS }
        val combinedTokens = fileTokensNoParen + specificSegments.flatMap { TextNormalizer.tokenize(it) }

        // Stage 1: Individual figurine match via exact map + inverted token index
        val candidateSet = LinkedHashSet<PreparedMetadata>()
        byPrimaryName[normFile]?.let { candidateSet.addAll(it) }
        if (normFileNoParen != normFile) byPrimaryName[normFileNoParen]?.let { candidateSet.addAll(it) }
        byTitle[normFile]?.let { candidateSet.addAll(it) }
        if (normFileNoParen != normFile) byTitle[normFileNoParen]?.let { candidateSet.addAll(it) }

        for (token in fileTokens + fileTokensNoParen) {
            if (token.length >= 2) {
                byToken[token]?.let { candidateSet.addAll(it) }
            }
        }
        if (candidateSet.isEmpty()) {
            for (token in combinedTokens) {
                if (token.length >= 2) {
                    byToken[token]?.let { candidateSet.addAll(it) }
                }
            }
        }

        if (candidateSet.isNotEmpty()) {
            val scopedCandidates = if (langPrefix != null) {
                candidateSet.filter { it.langLower.startsWith(langPrefix) }.ifEmpty { candidateSet.toList() }
            } else {
                candidateSet.toList()
            }

            var best: MatchCandidate? = null
            for (entry in scopedCandidates) {
                val score = TonieMatcher.scorePreparedAutoMatch(
                    normFile = normFile,
                    normFileNoParen = normFileNoParen,
                    fileTokens = fileTokens,
                    fileTokensNoParen = fileTokensNoParen,
                    combinedTokens = combinedTokens,
                    nonGenericAliases = nonGenericAliases,
                    entry = entry,
                )
                if (best == null || score > best.score) {
                    best = MatchCandidate(entry.record, score, isPackFallback = false)
                }
            }

            if (best != null && best.score >= TonieMatcher.AUTO_MATCH_THRESHOLD) {
                return best
            }
        }

        // Stage 2: Set / Multi-Pack folder fallback (e.g., Amelia Bedelia, Clever Tonies Set, Magic Tree House)
        if (specificSegments.isEmpty()) return null

        val qFullClean = TextNormalizer.tokenize(specificSegments.joinToString(" ")) - TonieMatcher.PACK_BOILERPLATE_WORDS
        val qLeafClean = TextNormalizer.tokenize(specificSegments.last()) - TonieMatcher.PACK_BOILERPLATE_WORDS
        if (qFullClean.isEmpty() && qLeafClean.isEmpty()) return null

        val packCandidateSet = LinkedHashSet<PreparedMetadata>()
        for (token in qFullClean + qLeafClean) {
            if (token.length >= 2) {
                byToken[token]?.let { packCandidateSet.addAll(it) }
            }
        }
        if (packCandidateSet.isEmpty()) return null

        val scopedPackCandidates = if (langPrefix != null) {
            packCandidateSet.filter { it.hasPic && it.langLower.startsWith(langPrefix) }
                .ifEmpty { packCandidateSet.filter { it.hasPic } }
        } else {
            packCandidateSet.filter { it.hasPic }
        }

        val fnClean = fileTokensNoParen - TonieMatcher.PACK_BOILERPLATE_WORDS
        var bestPack: MatchCandidate? = null

        for (entry in scopedPackCandidates) {
            val entryClean = entry.cleanPackTokens
            if (entryClean.isEmpty()) continue

            val cFull = if (qFullClean.isNotEmpty()) TonieMatcher.containmentRatio(qFullClean, entryClean) else 0.0
            val cLeaf = if (qLeafClean.isNotEmpty()) TonieMatcher.containmentRatio(qLeafClean, entryClean) else 0.0
            val jFull = if (qFullClean.isNotEmpty()) TonieMatcher.jaccard(qFullClean, entryClean) else 0.0
            val jLeaf = if (qLeafClean.isNotEmpty()) TonieMatcher.jaccard(qLeafClean, entryClean) else 0.0

            var score = maxOf(jFull * 0.95, jLeaf * 0.90, cFull * 0.88, cLeaf * 0.82)
            if (entry.isPackEntry) {
                score += 0.15
            }
            if (fnClean.isNotEmpty()) {
                score += TonieMatcher.containmentRatio(fnClean, entryClean) * 0.20
            }

            if (bestPack == null || score > bestPack.score) {
                bestPack = MatchCandidate(entry.record, score, isPackFallback = true)
            }
        }

        return bestPack?.takeIf { it.score >= TonieMatcher.PACK_FALLBACK_THRESHOLD }
    }

    fun searchCandidates(
        query: String,
        languagePrefix: String?,
        limit: Int = 50,
    ): List<MatchCandidate> {
        val normPrefix = languagePrefix?.lowercase()?.takeIf { it.isNotBlank() }
        val normQuery = TextNormalizer.normalize(query)
        val queryTokens = TextNormalizer.tokenize(query)

        if (normQuery.isEmpty()) {
            return allPrepared
                .asSequence()
                .filter { normPrefix == null || it.langLower.startsWith(normPrefix) }
                .filter { it.hasPic }
                .take(limit)
                .map { MatchCandidate(it.record, 0.5) }
                .toList()
        }

        return allPrepared
            .asSequence()
            .filter { normPrefix == null || it.langLower.startsWith(normPrefix) }
            .mapNotNull { entry ->
                val trackHit = entry.normTracks.any { it.contains(normQuery) }
                val score = when {
                    entry.normEpisodes == normQuery || entry.normTitle == normQuery -> 1.0
                    entry.normEpisodes.startsWith(normQuery) || entry.normTitle.startsWith(normQuery) -> 0.9
                    entry.combinedSearch.contains(normQuery) -> 0.82
                    else -> {
                        val overlap = TonieMatcher.containmentRatio(queryTokens, entry.entryTokens)
                        val jac = TonieMatcher.jaccard(queryTokens, entry.entryTokens)
                        val base = maxOf(overlap * 0.75, jac * 0.8)
                        if (trackHit) maxOf(base, 0.6) else base
                    }
                }

                if (score < 0.25) {
                    null
                } else {
                    val picBonus = if (entry.hasPic) 0.03 else 0.0
                    MatchCandidate(entry.record, score + picBonus)
                }
            }
            .sortedByDescending { it.score }
            .take(limit)
            .toList()
    }
}

/**
 * Matches Flipper `.nfc` paths/filenames against `tonies.json` metadata entries,
 * and powers the Plex-style interactive search matcher.
 */
object TonieMatcher {

    const val AUTO_MATCH_THRESHOLD = 0.72
    const val PACK_FALLBACK_THRESHOLD = 0.85

    private val PACK_INDICATOR_WORDS = setOf(
        "pack", "multipack", "set", "pocket", "coffret", "3er", "4er", "2er", "clever", "bundle",
    )
    private val PACK_NUMBER_REGEX = Regex("\\b[2-9]\\s*pack\\b")

    internal val PACK_BOILERPLATE_WORDS = setOf(
        "pocket", "tonies", "tonie", "book", "clever", "set", "pack",
        "4", "3", "2", "1", "the", "and", "of", "original",
    )

    internal val UMBRELLA_FOLDERS = setOf(
        "other", "general", "disney", "disney and pixar", "dreamworks", "marvel", "dc",
        "paw patrol", "tonies originals", "favorite tales", "favorite childrens songs",
        "book tonies", "clever tonies", "clever tonies set",
        "my first tonies", "story time", "sleepy time", "sleepy friends",
    )

    private val LANGUAGE_FOLDER_TO_PREFIX = mapOf(
        "english" to "en-",
        "german" to "de-",
        "deutsch" to "de-",
        "french" to "fr-",
        "francais" to "fr-",
        "spanish" to "es-",
        "espanol" to "es-",
        "italian" to "it-",
        "dutch" to "nl-",
        "polish" to "pl-",
    )

    /**
     * Maps `flipper-zero-tonies` umbrella folder names to known `tonies.json` series names.
     */
    private val FOLDER_TO_SERIES_ALIASES: Map<String, Set<String>> = mapOf(
        "disney and pixar" to setOf(
            "disney and pixar", "brave", "cars", "coco", "finding dory", "finding nemo",
            "inside out", "monsters inc", "ratatouille", "the incredibles", "toy story", "soul",
        ),
        "dreamworks" to setOf(
            "dreamworks", "gabbys dollhouse", "how to train your dragon",
            "kung fu panda", "shrek", "trolls", "madagascar", "drachenzaehmen leicht gemacht",
        ),
        "tonies originals" to setOf(
            "tonies original", "favorite childrens songs",
            "nap time", "potty training", "sleepy friends",
        ),
        "sleepy time" to setOf(
            "sleepy bear", "sleepy crocodile", "sleepy duck", "sleepy friends", "sleepy jaguar",
            "sleepy octopus", "sleepy penguin", "sleepy rabbit", "sleepy sheep", "sleepy toucan",
            "sleepy whale",
        ),
        "dc" to setOf("dc", "batman", "wonder woman", "dc batwheels", "superman"),
        "marvel" to setOf("marvel", "spider man", "spidey", "avengers", "black panther"),
        "clever tonies set" to setOf("clever tonies", "clever tonies set", "pocket tonies"),
        "die sendung mit der maus and dem elfanten" to setOf(
            "maus", "die sendung mit dem elefanten", "sendung mit der maus zum hoeren",
        ),
        "die sendung mit der maus and dem elefanten" to setOf(
            "maus", "die sendung mit dem elefanten", "sendung mit der maus zum hoeren",
        ),
    )

    fun isPackMetadata(title: String?, series: String?, episodes: String?): Boolean {
        val normCombined = TextNormalizer.normalize("${series.orEmpty()} ${episodes.orEmpty()} ${title.orEmpty()}")
        val tokens = TextNormalizer.tokenize(normCombined)
        if (tokens.any { it in PACK_INDICATOR_WORDS }) return true
        return PACK_NUMBER_REGEX.containsMatchIn(normCombined)
    }

    internal fun aliasesForFolder(normalizedSegment: String): Set<String>? =
        FOLDER_TO_SERIES_ALIASES[normalizedSegment]

    fun languagePrefixForFolder(languageFolder: String?): String? {
        if (languageFolder.isNullOrBlank()) return null
        val norm = TextNormalizer.normalize(languageFolder)
        return LANGUAGE_FOLDER_TO_PREFIX[norm]
    }

    fun buildIndex(metadata: List<MetadataRecord>): MetadataIndex {
        val prepared = metadata.map { entry ->
            val normEpisodes = TextNormalizer.normalize(entry.episodes)
            val normSeries = TextNormalizer.normalize(entry.series)
            val normTitle = TextNormalizer.normalize(entry.title)
            val primaryName = normEpisodes.ifEmpty { normSeries }
            val combinedSearch = "$normSeries $normEpisodes $normTitle".trim()
            val entryTokens = TextNormalizer.tokenize(combinedSearch)
            val isPack = entryTokens.any { it in PACK_INDICATOR_WORDS } ||
                PACK_NUMBER_REGEX.containsMatchIn(normTitle)

            PreparedMetadata(
                record = entry,
                langLower = entry.language.lowercase(),
                normEpisodes = normEpisodes,
                normSeries = normSeries,
                normTitle = normTitle,
                primaryName = primaryName,
                combinedSearch = combinedSearch,
                primaryTokens = TextNormalizer.tokenize(primaryName),
                titleTokens = TextNormalizer.tokenize(normTitle),
                seriesTokens = TextNormalizer.tokenize(normSeries),
                entryTokens = entryTokens,
                cleanPackTokens = entryTokens - PACK_BOILERPLATE_WORDS,
                normTracks = entry.tracks.map { TextNormalizer.normalize(it) },
                hasPic = !entry.picUrl.isNullOrBlank(),
                isPackEntry = isPack,
            )
        }
        return MetadataIndex(prepared)
    }

    fun autoMatch(
        languageFolder: String?,
        seriesPath: String?,
        fileName: String,
        metadata: List<MetadataRecord>,
    ): MatchCandidate? = buildIndex(metadata).autoMatch(languageFolder, seriesPath, fileName)

    fun searchCandidates(
        query: String,
        languagePrefix: String?,
        metadata: List<MetadataRecord>,
        limit: Int = 50,
    ): List<MatchCandidate> = buildIndex(metadata).searchCandidates(query, languagePrefix, limit)

    internal fun scorePreparedAutoMatch(
        normFile: String,
        normFileNoParen: String,
        fileTokens: Set<String>,
        fileTokensNoParen: Set<String>,
        combinedTokens: Set<String>,
        nonGenericAliases: List<Pair<String, Set<String>>>,
        entry: PreparedMetadata,
    ): Double {
        var nameScore = when {
            entry.primaryName == normFile || (normFileNoParen.isNotEmpty() && entry.primaryName == normFileNoParen) -> 1.0
            entry.normTitle == normFile || (normFileNoParen.isNotEmpty() && entry.normTitle == normFileNoParen) -> 0.98
            entry.normEpisodes.isNotEmpty() && (
                "${entry.normSeries} ${entry.normEpisodes}" == normFile ||
                    "${entry.normSeries} ${entry.normEpisodes}" == normFileNoParen
                ) -> 0.99
            else -> {
                val jaccardPrimary = maxOf(
                    jaccard(fileTokens, entry.primaryTokens),
                    jaccard(fileTokensNoParen, entry.primaryTokens),
                )
                val jaccardTitle = maxOf(
                    jaccard(combinedTokens, entry.titleTokens),
                    jaccard(fileTokensNoParen, entry.titleTokens),
                )
                val containment = maxOf(
                    containmentRatio(fileTokens, entry.titleTokens),
                    containmentRatio(fileTokensNoParen, entry.titleTokens),
                )
                maxOf(jaccardPrimary * 0.92, jaccardTitle * 0.90, containment * 0.80)
            }
        }

        if (nonGenericAliases.isNotEmpty() && entry.normSeries.isNotEmpty()) {
            val seriesMatch = nonGenericAliases.any { (alias, aliasTokens) ->
                alias == entry.normSeries ||
                    entry.normSeries.contains(alias) ||
                    alias.contains(entry.normSeries) ||
                    jaccard(aliasTokens, entry.seriesTokens) >= 0.6
            }
            nameScore += if (seriesMatch) 0.14 else -0.22
        }

        // Prefer individual figurine artwork over multipack artwork when both score similarly
        if (entry.isPackEntry) {
            nameScore -= 0.06
        }

        if (entry.hasPic) {
            nameScore += 0.04
        }

        return nameScore.coerceIn(0.0, 1.15)
    }

    internal fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        val union = a.size + b.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union.toDouble()
    }

    internal fun containmentRatio(needle: Set<String>, haystack: Set<String>): Double {
        if (needle.isEmpty() || haystack.isEmpty()) return 0.0
        val hits = needle.count { n -> haystack.any { h -> h == n || h.startsWith(n) } }
        return hits.toDouble() / needle.size.toDouble()
    }
}
