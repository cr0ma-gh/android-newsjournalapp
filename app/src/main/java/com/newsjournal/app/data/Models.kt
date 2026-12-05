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
    val tags: List<String> = emptyList(),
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
    val followedTags: List<String> = emptyList(),
    /** Quante notizie chiedere a Claude a ogni aggiornamento (e con "Carica altre notizie"). */
    val articlesPerRefresh: Int = DEFAULT_ARTICLES,
) {
    companion object {
        const val DEFAULT_ARTICLES = 20
        val ARTICLE_OPTIONS = listOf(10, 15, 20, 30, 40)
    }

    val hasInterests: Boolean get() = topics.isNotEmpty() || keywords.isNotEmpty() || followedTags.isNotEmpty()

    fun follows(tag: String): Boolean = followedTags.any { it.equals(tag, ignoreCase = true) }
}

/** Pulisce i tag restituiti da Claude: niente "#", niente doppioni, al massimo 5. */
fun cleanTags(tags: List<String>): List<String> =
    tags.map { it.trim().removePrefix("#").trim() }
        .filter { it.isNotEmpty() && it.length <= 40 }
        .distinctBy { it.lowercase() }
        .take(5)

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

/** Un messaggio della conversazione su un articolo. */
@Serializable
data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val atMillis: Long = System.currentTimeMillis(),
)

/** Un evento futuro citato in un articolo. */
@Serializable
data class ArticleEvent(
    val id: String = "",
    val articleId: String = "",
    val title: String = "",
    val start: String = "",
    @SerialName("all_day") val allDay: Boolean = false,
    val location: String = "",
    val description: String = "",
) {
    /** Inizio dell'evento; per gli eventi di tutto il giorno, le 9:00 locali. */
    fun startInstant(): java.time.Instant? {
        val zone = java.time.ZoneId.systemDefault()
        return runCatching { java.time.OffsetDateTime.parse(start).toInstant() }.getOrNull()
            ?: runCatching { java.time.ZonedDateTime.parse(start).toInstant() }.getOrNull()
            ?: runCatching { java.time.LocalDateTime.parse(start).atZone(zone).toInstant() }.getOrNull()
            ?: runCatching { java.time.LocalDate.parse(start.take(10)).atTime(9, 0).atZone(zone).toInstant() }.getOrNull()
    }
}

@Serializable
data class EventBatch(val events: List<ArticleEvent> = emptyList())

@Serializable
data class EventsSnapshot(val events: List<ArticleEvent> = emptyList(), val fetchedAtMillis: Long = 0L)

/** Un promemoria impostato dall'utente per un evento. */
@Serializable
data class Reminder(
    val event: ArticleEvent,
    val article: Article,
    val triggerAtMillis: Long,
    val label: String,
) {
    val id: String get() = event.id
}
