package dev.slixcatalog.app.data.sync

import kotlinx.serialization.Serializable

@Serializable
data class TonieJsonEntry(
    val no: String? = null,
    val model: String? = null,
    val title: String? = null,
    val series: String? = null,
    val episodes: String? = null,
    val tracks: List<String> = emptyList(),
    val language: String? = null,
    val category: String? = null,
    val pic: String? = null,
)
