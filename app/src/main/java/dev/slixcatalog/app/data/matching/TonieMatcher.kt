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
)

/**
 * Matches Flipper `.nfc` paths/filenames against `tonies.json` metadata entries,
 * and powers the Plex-style interactive search matcher.
 */
object TonieMatcher {

    const val AUTO_MATCH_THRESHOLD = 0.72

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
     * Maps `flipper-zero-tonies` umbrella folder names to known `tonies.json` series names
     * (mirrors groupings used by the repo's naming tool).
     */
    private val FOLDER_TO_SERIES_ALIASES: Map<String, Set<String>> = mapOf(
        "disney and pixar" to setOf(
            "disney and pixar", "brave", "cars", "coco", "finding dory", "finding nemo",
            "inside out", "monsters inc", "ratatouille", "the incredibles", "toy story", "soul",
        ),
        "dreamworks" to setOf(
            "dreamworks", "gabby s dollhouse", "gabbys dollhouse", "how to train your dragon",
            "kung fu panda", "shrek", "trolls", "madagascar", "drachenzaehmen leicht gemacht",
        ),
        "tonies originals" to setOf(
            "tonies original", "favorite children s songs", "favorite childrens songs",
            "nap time", "potty training", "sleepy friends",
        ),
        "sleepy time" to setOf(
            "sleepy bear", "sleepy crocodile", "sleepy duck", "sleepy friends", "sleepy jaguar",
            "sleepy octopus", "sleepy penguin", "sleepy rabbit", "sleepy sheep", "sleepy toucan",
            "sleepy whale",
        ),
        "dc" to setOf("dc", "batman", "wonder woman", "dc batwheels", "superman"),
        "marvel" to setOf("marvel", "spider man", "spidey", "avengers", "black panther"),
        "die sendung mit der maus and dem elfanten" to setOf(
            "maus", "die sendung mit dem elefanten", "sendung mit der maus zum hoeren",
        ),
        "die sendung mit der maus and dem elefanten" to setOf(
            "maus", "die sendung mit dem elefanten", "sendung mit der maus zum hoeren",
        ),
    )

    fun languagePrefixForFolder(languageFolder: String?): String? {
        if (languageFolder.isNullOrBlank()) return null
        val norm = TextNormalizer.normalize(languageFolder)
        return LANGUAGE_FOLDER_TO_PREFIX[norm]
    }

    fun autoMatch(
        languageFolder: String?,
        seriesPath: String?,
        fileName: String,
        metadata: List<MetadataRecord>,
    ): MatchCandidate? {
        if (metadata.isEmpty()) return null

        val langPrefix = languagePrefixForFolder(languageFolder)
        val scoped = if (langPrefix != null) {
            metadata.filter { it.language.lowercase().startsWith(langPrefix) }
        } else {
            metadata
        }
        val pool = scoped.ifEmpty { metadata }

        val cleanFile = TextNormalizer.cleanFilenameForQuery(fileName)
        val normFile = TextNormalizer.normalize(cleanFile)
        val fileTokens = TextNormalizer.tokenize(cleanFile)
        if (normFile.isEmpty()) return null

        val folderSegments = (seriesPath ?: "")
            .split('/')
            .map { TextNormalizer.normalize(it) }
            .filter { it.isNotEmpty() }

        val expandedSeriesAliases = buildSet {
            for (seg in folderSegments) {
                add(seg)
                FOLDER_TO_SERIES_ALIASES[seg]?.let { addAll(it) }
            }
        }
        val combinedTokens = fileTokens + folderSegments.flatMap { TextNormalizer.tokenize(it) }

        var best: MatchCandidate? = null

        for (entry in pool) {
            val score = scoreAutoMatch(
                normFile = normFile,
                fileTokens = fileTokens,
                combinedTokens = combinedTokens,
                expandedSeriesAliases = expandedSeriesAliases,
                entry = entry,
            )
            if (best == null || score > best.score) {
                best = MatchCandidate(entry, score)
            }
        }

        return best?.takeIf { it.score >= AUTO_MATCH_THRESHOLD }
    }

    private fun scoreAutoMatch(
        normFile: String,
        fileTokens: Set<String>,
        combinedTokens: Set<String>,
        expandedSeriesAliases: Set<String>,
        entry: MetadataRecord,
    ): Double {
        val normEpisodes = TextNormalizer.normalize(entry.episodes)
        val normSeries = TextNormalizer.normalize(entry.series)
        val normTitle = TextNormalizer.normalize(entry.title)

        // Primary figure name in tonies.json is usually episodes (or series for standalone figures)
        val primaryName = normEpisodes.ifEmpty { normSeries }
        val primaryTokens = TextNormalizer.tokenize(primaryName)
        val titleTokens = TextNormalizer.tokenize(normTitle)

        var nameScore = when {
            primaryName == normFile -> 1.0
            normTitle == normFile -> 0.98
            normEpisodes.isNotEmpty() && "$normSeries $normEpisodes" == normFile -> 0.99
            else -> {
                val jaccardPrimary = jaccard(fileTokens, primaryTokens)
                val jaccardTitle = jaccard(combinedTokens, titleTokens)
                val containment = containmentRatio(fileTokens, titleTokens)
                maxOf(jaccardPrimary * 0.92, jaccardTitle * 0.90, containment * 0.80)
            }
        }

        // Series agreement boost or penalty
        if (expandedSeriesAliases.isNotEmpty() && normSeries.isNotEmpty()) {
            val seriesMatch = expandedSeriesAliases.any { alias ->
                alias == normSeries ||
                    normSeries.contains(alias) ||
                    alias.contains(normSeries) ||
                    jaccard(TextNormalizer.tokenize(alias), TextNormalizer.tokenize(normSeries)) >= 0.6
            }
            nameScore += if (seriesMatch) 0.14 else -0.10
        }

        // Small preference for entries that actually have artwork
        if (!entry.picUrl.isNullOrBlank()) {
            nameScore += 0.03
        }

        return nameScore.coerceIn(0.0, 1.15)
    }

    /**
     * Ranked interactive search for the Plex-style "Match" screen.
     */
    fun searchCandidates(
        query: String,
        languagePrefix: String?,
        metadata: List<MetadataRecord>,
        limit: Int = 50,
    ): List<MatchCandidate> {
        val scoped = if (!languagePrefix.isNullOrBlank()) {
            metadata.filter { it.language.lowercase().startsWith(languagePrefix.lowercase()) }
        } else {
            metadata
        }

        val normQuery = TextNormalizer.normalize(query)
        val queryTokens = TextNormalizer.tokenize(query)
        if (normQuery.isEmpty()) {
            return scoped
                .asSequence()
                .filter { !it.picUrl.isNullOrBlank() }
                .take(limit)
                .map { MatchCandidate(it, 0.5) }
                .toList()
        }

        return scoped
            .asSequence()
            .mapNotNull { entry ->
                val normTitle = TextNormalizer.normalize(entry.title)
                val normSeries = TextNormalizer.normalize(entry.series)
                val normEpisodes = TextNormalizer.normalize(entry.episodes)
                val combined = "$normSeries $normEpisodes $normTitle"
                val entryTokens = TextNormalizer.tokenize(combined)

                val trackHit = entry.tracks.any { TextNormalizer.normalize(it).contains(normQuery) }
                val score = when {
                    normEpisodes == normQuery || normTitle == normQuery -> 1.0
                    normEpisodes.startsWith(normQuery) || normTitle.startsWith(normQuery) -> 0.9
                    combined.contains(normQuery) -> 0.82
                    else -> {
                        val overlap = containmentRatio(queryTokens, entryTokens)
                        val jac = jaccard(queryTokens, entryTokens)
                        val base = maxOf(overlap * 0.75, jac * 0.8)
                        if (trackHit) maxOf(base, 0.6) else base
                    }
                }

                if (score < 0.25) {
                    null
                } else {
                    val picBonus = if (!entry.picUrl.isNullOrBlank()) 0.03 else 0.0
                    MatchCandidate(entry, score + picBonus)
                }
            }
            .sortedByDescending { it.score }
            .take(limit)
            .toList()
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        val union = a.size + b.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union.toDouble()
    }

    private fun containmentRatio(needle: Set<String>, haystack: Set<String>): Double {
        if (needle.isEmpty() || haystack.isEmpty()) return 0.0
        val hits = needle.count { n -> haystack.any { h -> h == n || h.startsWith(n) } }
        return hits.toDouble() / needle.size.toDouble()
    }
}
