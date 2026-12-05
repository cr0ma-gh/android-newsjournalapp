package com.newsjournal.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val API_KEY = stringPreferencesKey("api_key")
        val MODEL = stringPreferencesKey("model")
        val TOPICS = stringPreferencesKey("topics")
        val KEYWORDS = stringPreferencesKey("keywords")
        val MATCH_ALL = booleanPreferencesKey("match_all")
        val EXCLUDED = stringPreferencesKey("excluded")
        val REGION = stringPreferencesKey("region")
        val LANGUAGE = stringPreferencesKey("language")
        val FOLLOWED_TAGS = stringPreferencesKey("followed_tags")
        val ARTICLES = androidx.datastore.preferences.core.intPreferencesKey("articles_per_refresh")
    }

    val prefs: Flow<UserPrefs> = context.dataStore.data.map { p -> p.toUserPrefs() }

    private fun Preferences.toUserPrefs() = UserPrefs(
        apiKey = this[Keys.API_KEY].orEmpty(),
        model = this[Keys.MODEL] ?: ClaudeModels.DEFAULT,
        topics = this[Keys.TOPICS].splitList().toSet(),
        keywords = this[Keys.KEYWORDS].splitList(),
        matchAllKeywords = this[Keys.MATCH_ALL] ?: false,
        excluded = this[Keys.EXCLUDED].splitList(),
        region = this[Keys.REGION] ?: "Italia",
        language = this[Keys.LANGUAGE] ?: "italiano",
        followedTags = this[Keys.FOLLOWED_TAGS].splitList(),
        articlesPerRefresh = (this[Keys.ARTICLES] ?: UserPrefs.DEFAULT_ARTICLES).coerceIn(5, 50),
    )

    suspend fun update(transform: (UserPrefs) -> UserPrefs) {
        context.dataStore.edit { p ->
            val next = transform(p.toUserPrefs())
            p[Keys.API_KEY] = next.apiKey.trim()
            p[Keys.MODEL] = next.model
            p[Keys.TOPICS] = next.topics.joinToString(SEP)
            p[Keys.KEYWORDS] = next.keywords.joinToString(SEP)
            p[Keys.MATCH_ALL] = next.matchAllKeywords
            p[Keys.EXCLUDED] = next.excluded.joinToString(SEP)
            p[Keys.REGION] = next.region
            p[Keys.LANGUAGE] = next.language
            p[Keys.FOLLOWED_TAGS] = next.followedTags.joinToString(SEP)
            p[Keys.ARTICLES] = next.articlesPerRefresh.coerceIn(5, 50)
        }
    }

    private fun String?.splitList(): List<String> =
        this.orEmpty().split(SEP).map { it.trim() }.filter { it.isNotEmpty() }

    private companion object {
        const val SEP = "\n"
    }
}
