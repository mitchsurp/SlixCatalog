package dev.slixcatalog.app.data.matching

import java.text.Normalizer

object TextNormalizer {

    private val TRANSLITERATIONS = mapOf(
        "ä" to "ae",
        "ö" to "oe",
        "ü" to "ue",
        "ß" to "ss",
        "’" to "'",
        "‘" to "'",
        "`" to "'",
        "“" to "\"",
        "”" to "\"",
        "–" to "-",
        "—" to "-",
        "&" to " and ",
    )

    private val COMBINING_DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val PARENTHETICAL = Regex("\\s*\\([^)]*\\)\\s*")

    fun normalize(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var text = input.lowercase()
        for ((src, dst) in TRANSLITERATIONS) {
            text = text.replace(src, dst)
        }
        // Strip apostrophes before splitting on punctuation so "Gracie's" == "Gracies", "Children's" == "Childrens"
        text = text.replace("'", "")
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFKD)
        val ascii = COMBINING_DIACRITICS.replace(decomposed, "")
        return NON_ALNUM.replace(ascii, " ").trim()
    }

    fun tokenize(input: String?): Set<String> {
        val norm = normalize(input)
        if (norm.isEmpty()) return emptySet()
        return norm.split(' ').filter { it.isNotEmpty() }.toSet()
    }

    fun stripParenthetical(input: String): String {
        return PARENTHETICAL.replace(input, " ").replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Produces a user-friendly display title / search query from a raw `.nfc` filename.
     */
    fun cleanFilenameForQuery(fileName: String): String {
        return fileName
            .removeSuffix(".nfc")
            .removeSuffix(".NFC")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
