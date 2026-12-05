package com.newsjournal.app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.ClaudeNewsService
import com.newsjournal.app.data.NewsStore
import com.newsjournal.app.data.SavedArticle
import com.newsjournal.app.data.SavedKind
import com.newsjournal.app.data.SettingsRepository
import com.newsjournal.app.data.UserPrefs
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.newsjournal.app.data.RefreshWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Feed(val cacheName: String) { TOP("top"), FOR_YOU("for_you") }

data class FeedState(
    val articles: List<Article> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val fetchedAtMillis: Long = 0L,
)

data class DeepDiveState(val loading: Boolean = false, val text: String? = null, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = SettingsRepository(app)
    private val store = NewsStore(app)
    private val service = ClaudeNewsService()

    val prefs: StateFlow<UserPrefs> =
        settings.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, UserPrefs())

    private val feeds = mapOf(
        Feed.TOP to MutableStateFlow(FeedState()),
        Feed.FOR_YOU to MutableStateFlow(FeedState()),
    )

    fun feed(feed: Feed): StateFlow<FeedState> = feeds.getValue(feed).asStateFlow()

    val saved: StateFlow<List<SavedArticle>> = store.saved

    private val _deepDives = MutableStateFlow<Map<String, DeepDiveState>>(emptyMap())
    val deepDives: StateFlow<Map<String, DeepDiveState>> = _deepDives.asStateFlow()

    init {
        viewModelScope.launch {
            store.init()
            Feed.entries.forEach { observeWork(it) }
            Feed.entries.forEach { f ->
                store.loadFeed(f.cacheName)?.let { snap ->
                    feeds.getValue(f).value = FeedState(snap.articles, fetchedAtMillis = snap.fetchedAtMillis)
                }
            }
            val p = settings.prefs.first()
            if (p.apiKey.isNotBlank()) {
                Feed.entries.forEach { f ->
                    val state = feeds.getValue(f).value
                    val stale = System.currentTimeMillis() - state.fetchedAtMillis > STALE_AFTER_MS
                    val canRun = f == Feed.TOP || p.hasInterests
                    if (stale && canRun) refresh(f)
                }
            }
        }
    }

    fun refresh(feed: Feed) {
        if (feeds.getValue(feed).value.loading) return
        feeds.getValue(feed).update { it.copy(loading = true, error = null) }
        RefreshWorker.enqueue(getApplication(), feed.cacheName)
    }

    /** Segue lo stato dei lavori di aggiornamento e ricarica la cache quando finiscono. */
    private fun observeWork(feed: Feed) {
        val flow = feeds.getValue(feed)
        viewModelScope.launch {
            WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(RefreshWorker.uniqueName(feed.cacheName))
                .collect { infos ->
                    val info = infos.lastOrNull() ?: return@collect
                    when (info.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED ->
                            flow.update { it.copy(loading = true, error = null) }
                        WorkInfo.State.SUCCEEDED -> {
                            val snap = store.loadFeed(feed.cacheName)
                            flow.value = FeedState(snap?.articles.orEmpty(), fetchedAtMillis = snap?.fetchedAtMillis ?: 0L)
                        }
                        WorkInfo.State.FAILED -> flow.update {
                            it.copy(loading = false, error = info.outputData.getString(RefreshWorker.KEY_ERROR) ?: "Aggiornamento non riuscito")
                        }
                        WorkInfo.State.CANCELLED -> flow.update { it.copy(loading = false) }
                    }
                }
        }
    }

    fun deepDive(article: Article) {
        val current = _deepDives.value[article.id]
        if (current?.loading == true || current?.text != null) return
        _deepDives.update { it + (article.id to DeepDiveState(loading = true)) }
        viewModelScope.launch {
            val result = runCatching { service.deepDive(prefs.value, article) }
                .onFailure { Log.e("NewsJournal", "Approfondimento fallito", it) }
            _deepDives.update {
                it + (article.id to result.fold(
                    onSuccess = { text -> DeepDiveState(text = text) },
                    onFailure = { e -> DeepDiveState(error = e.message ?: "Errore sconosciuto") },
                ))
            }
        }
    }

    fun toggle(article: Article, kind: SavedKind) {
        viewModelScope.launch { store.toggle(article, kind) }
    }

    fun updatePrefs(transform: (UserPrefs) -> UserPrefs) {
        viewModelScope.launch { settings.update(transform) }
    }

    fun findArticle(id: String): Article? =
        feeds.values.asSequence().flatMap { it.value.articles }.firstOrNull { it.id == id }
            ?: saved.value.firstOrNull { it.article.id == id }?.article

    private companion object {
        const val STALE_AFTER_MS = 3 * 60 * 60 * 1000L // 3 ore
    }
}
