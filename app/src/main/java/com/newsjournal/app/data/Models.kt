package com.newsjournal.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Una notizia trovata e riassunta da Claude. */
@Serializable
data class Article(
    val id: String = "",
    val title: String = "",
    val summary: String = "",
    @SerialName("key_points") val keyPoints: List<String> = emptyList(),
    @SerialName("why_it_matters") val whyItMatters: String = "",
    val source: String = "",
    val url: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val category: String = "",
    val importance: Int = 3,
    @SerialName("matched_interests") val matchedInterests: List<String> = emptyList(),
) {
    val domain: String
        get() = runCatching { java.net.URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault("")
}

@Serializable
data class ArticleBatch(
    val articles: List<Article> = emptyList(),
)

/** Una sezione di notizie salvata in cache. */
@Serializable
data class FeedSnapshot(
    val articles: List<Article> = emptyList(),
    val fetchedAtMillis: Long = 0L,
)

@Serializable
data class SavedArticle(
    val article: Article,
    val later: Boolean = false,
    val bookmark: Boolean = false,
    val favorite: Boolean = false,
    val savedAtMillis: Long = System.currentTimeMillis(),
) {
    val isEmpty: Boolean get() = !later && !bookmark && !favorite
}

enum class SavedKind { LATER, BOOKMARK, FAVORITE }

/** Preferenze dell'utente, usate per la sezione "Per te". */
data class UserPrefs(
    val apiKey: String = "",
    val model: String = ClaudeModels.DEFAULT,
    val topics: Set<String> = emptySet(),
    val keywords: List<String> = emptyList(),
    val matchAllKeywords: Boolean = false,
    val excluded: List<String> = emptyList(),
    val region: String = "Italia",
    val language: String = "italiano",
) {
    val hasInterests: Boolean get() = topics.isNotEmpty() || keywords.isNotEmpty()
}

object ClaudeModels {
    const val DEFAULT = "claude-opus-5-5"
    val ALL = listOf(
        "claude-opus-5-5" to "Claude Opus 5.5 — massima qualità",
        "claude-sonnet-5-5" to "Claude Sonnet 5.5 — più veloce ed economico",
    )
}

val DEFAULT_TOPICS = listOf(
    "Mondo", "Politica", "Economia", "Tecnologia", "Scienza",
    "Salute", "Ambiente", "Cultura", "Sport", "Spettacolo", "Motori", "Videogiochi",
)
