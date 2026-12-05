package com.newsjournal.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.NewsStore
import com.newsjournal.app.data.SavedArticle
import com.newsjournal.app.data.SavedKind
import com.newsjournal.app.data.SettingsRepository
import com.newsjournal.app.data.UserPrefs
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.newsjournal.app.data.ArticleEvent
import com.newsjournal.app.data.AskWorker
import com.newsjournal.app.data.ChatMessage
import com.newsjournal.app.data.DeepDiveWorker
import com.newsjournal.app.data.EventsWorker
import com.newsjournal.app.data.Reminder
import com.newsjournal.app.data.ReminderScheduler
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
    val loadingMore: Boolean = false,
    val error: String? = null,
    val fetchedAtMillis: Long = 0L,
    /** Messaggio informativo (non un errore), es. "In evidenza si aggiorna una volta al giorno". */
    val notice: String? = null,
) {
    val updatedToday: Boolean get() = fetchedAtMillis > 0 && isToday(fetchedAtMillis)
}

fun isToday(millis: Long): Boolean {
    val zone = java.time.ZoneId.systemDefault()
    return java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate() == java.time.LocalDate.now(zone)
}

data class DeepDiveState(val loading: Boolean = false, val text: String? = null, val error: String? = null)

data class ChatState(val messages: List<ChatMessage> = emptyList(), val loading: Boolean = false, val error: String? = null) {
    /** L'ultima domanda non ha ancora una risposta (in corso o fallita). */
    val pendingQuestion: Boolean get() = messages.lastOrNull()?.fromUser == true
}

data class EventsState(val events: List<ArticleEvent>? = null, val loading: Boolean = false, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = SettingsRepository(app)
    private val store = NewsStore(app)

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
            cacheLoaded = true
            com.newsjournal.app.data.DailyEditionWorker.schedule(getApplication())
            autoRefresh()
        }
    }

    private var cacheLoaded = false

    /**
     * Aggiornamenti automatici: "In evidenza" una sola volta al giorno (la prima apertura del giorno),
     * "Per te" quando le notizie hanno più di qualche ora.
     */
    fun autoRefresh() {
        if (!cacheLoaded) return
        viewModelScope.launch {
            val p = settings.prefs.first()
            if (p.apiKey.isBlank()) return@launch
            val top = feeds.getValue(Feed.TOP).value
            if (!top.updatedToday && top.error == null) refresh(Feed.TOP)
            val forYou = feeds.getValue(Feed.FOR_YOU).value
            val stale = System.currentTimeMillis() - forYou.fetchedAtMillis > STALE_AFTER_MS
            if (stale && p.hasInterests && forYou.error == null) refresh(Feed.FOR_YOU)
        }
    }

    fun followTag(tag: String) = updatePrefs { p ->
        if (p.follows(tag)) p else p.copy(followedTags = p.followedTags + tag.trim())
    }

    fun unfollowTag(tag: String) = updatePrefs { p ->
        p.copy(followedTags = p.followedTags.filterNot { it.equals(tag, ignoreCase = true) })
    }

    fun dismissNotice(feed: Feed) = feeds.getValue(feed).update { it.copy(notice = null) }

    fun loadMore(feed: Feed) {
        val state = feeds.getValue(feed).value
        if (state.loading || state.loadingMore || state.articles.isEmpty()) return
        feeds.getValue(feed).update { it.copy(loadingMore = true, error = null) }
        RefreshWorker.enqueue(getApplication(), feed.cacheName, more = true)
    }

    /** [force] = true scavalca il limite di un'edizione al giorno di In evidenza. */
    fun refresh(feed: Feed, force: Boolean = false) {
        val state = feeds.getValue(feed).value
        if (state.loading || state.loadingMore) return
        if (feed == Feed.TOP && !force && state.updatedToday && state.articles.isNotEmpty()) {
            feeds.getValue(feed).update {
                it.copy(notice = "In evidenza si aggiorna una volta al giorno: la prossima edizione arriva domani. " +
                    "Se vuoi puoi forzare subito una nuova edizione (consuma credito API).")
            }
            return
        }
        feeds.getValue(feed).update { it.copy(loading = true, error = null, notice = null) }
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
                    val more = RefreshWorker.TAG_MORE in info.tags
                    when (info.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED ->
                            flow.update { if (more) it.copy(loadingMore = true, error = null) else it.copy(loading = true, error = null) }
                        WorkInfo.State.SUCCEEDED -> {
                            val snap = store.loadFeed(feed.cacheName)
                            flow.value = FeedState(snap?.articles.orEmpty(), fetchedAtMillis = snap?.fetchedAtMillis ?: 0L)
                        }
                        WorkInfo.State.FAILED -> flow.update {
                            it.copy(
                                loading = false, loadingMore = false,
                                error = info.outputData.getString(RefreshWorker.KEY_ERROR) ?: "Aggiornamento non riuscito",
                            )
                        }
                        WorkInfo.State.CANCELLED -> flow.update { it.copy(loading = false, loadingMore = false) }
                    }
                }
        }
    }

    private val _chats = MutableStateFlow<Map<String, ChatState>>(emptyMap())
    val chats: StateFlow<Map<String, ChatState>> = _chats.asStateFlow()

    private val _events = MutableStateFlow<Map<String, EventsState>>(emptyMap())
    val events: StateFlow<Map<String, EventsState>> = _events.asStateFlow()

    val reminders: StateFlow<List<Reminder>> = store.reminders

    private val watchedArticles = mutableSetOf<String>()

    /** Da chiamare quando si apre un articolo: carica approfondimento, domande ed eventi, e segue i lavori in corso. */
    fun watchArticle(articleId: String) {
        if (!watchedArticles.add(articleId)) return
        val wm = WorkManager.getInstance(getApplication())
        viewModelScope.launch {
            store.loadDeepDive(articleId)?.let { text -> _deepDives.update { it + (articleId to DeepDiveState(text = text)) } }
            wm.getWorkInfosForUniqueWorkFlow(DeepDiveWorker.uniqueName(articleId)).collect { infos ->
                val info = infos.lastOrNull() ?: return@collect
                val state = when (info.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> DeepDiveState(loading = true)
                    WorkInfo.State.SUCCEEDED -> DeepDiveState(text = store.loadDeepDive(articleId))
                    WorkInfo.State.FAILED -> DeepDiveState(error = info.errorText("Approfondimento non riuscito"))
                    WorkInfo.State.CANCELLED -> DeepDiveState()
                }
                _deepDives.update { it + (articleId to state) }
            }
        }
        viewModelScope.launch {
            _chats.update { it + (articleId to ChatState(store.loadChat(articleId))) }
            wm.getWorkInfosForUniqueWorkFlow(AskWorker.uniqueName(articleId)).collect { infos ->
                val info = infos.lastOrNull() ?: return@collect
                val messages = store.loadChat(articleId)
                val state = when (info.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> ChatState(messages, loading = true)
                    WorkInfo.State.FAILED -> ChatState(messages, error = info.errorText("Risposta non riuscita"))
                    else -> ChatState(messages)
                }
                _chats.update { it + (articleId to state) }
            }
        }
        viewModelScope.launch {
            store.loadEvents(articleId)?.let { snap -> _events.update { it + (articleId to EventsState(snap.events)) } }
            wm.getWorkInfosForUniqueWorkFlow(EventsWorker.uniqueName(articleId)).collect { infos ->
                val info = infos.lastOrNull() ?: return@collect
                val current = _events.value[articleId]?.events
                val state = when (info.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> EventsState(current, loading = true)
                    WorkInfo.State.SUCCEEDED -> EventsState(store.loadEvents(articleId)?.events.orEmpty())
                    WorkInfo.State.FAILED -> EventsState(current, error = info.errorText("Ricerca eventi non riuscita"))
                    WorkInfo.State.CANCELLED -> EventsState(current)
                }
                _events.update { it + (articleId to state) }
            }
        }
    }

    private fun WorkInfo.errorText(default: String) = outputData.getString(RefreshWorker.KEY_ERROR) ?: default

    fun ask(article: Article, question: String) {
        val text = question.trim()
        if (text.isEmpty() || _chats.value[article.id]?.loading == true) return
        viewModelScope.launch {
            val messages = store.loadChat(article.id) + ChatMessage(fromUser = true, text = text)
            store.saveChat(article.id, messages)
            _chats.update { it + (article.id to ChatState(messages, loading = true)) }
            watchArticle(article.id)
            AskWorker.enqueue(getApplication(), article)
        }
    }

    /** Riprova a rispondere all'ultima domanda dopo un errore. */
    fun retryAsk(article: Article) {
        val state = _chats.value[article.id] ?: return
        if (state.loading || !state.pendingQuestion) return
        _chats.update { it + (article.id to state.copy(loading = true, error = null)) }
        AskWorker.enqueue(getApplication(), article)
    }

    fun clearChat(article: Article) {
        viewModelScope.launch {
            store.saveChat(article.id, emptyList())
            _chats.update { it + (article.id to ChatState()) }
        }
    }

    fun findEvents(article: Article) {
        if (_events.value[article.id]?.loading == true) return
        _events.update { it + (article.id to EventsState(_events.value[article.id]?.events, loading = true)) }
        watchArticle(article.id)
        EventsWorker.enqueue(getApplication(), article)
    }

    fun setReminder(article: Article, event: ArticleEvent, triggerAtMillis: Long, label: String) {
        val reminder = Reminder(event, article, triggerAtMillis, label)
        viewModelScope.launch {
            store.putReminder(reminder)
            ReminderScheduler.schedule(getApplication(), reminder)
        }
    }

    fun cancelReminder(reminder: Reminder) {
        viewModelScope.launch {
            ReminderScheduler.cancel(getApplication(), reminder)
            store.removeReminder(reminder.id)
        }
    }

    fun deepDive(article: Article) {
        val current = _deepDives.value[article.id]
        if (current?.loading == true || current?.text != null) return
        _deepDives.update { it + (article.id to DeepDiveState(loading = true)) }
        watchArticle(article.id)
        // KEEP non duplica un lavoro in corso; dopo un errore il lavoro finito viene sostituito.
        DeepDiveWorker.enqueue(getApplication(), article)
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
            ?: reminders.value.firstOrNull { it.article.id == id }?.article

    private companion object {
        const val STALE_AFTER_MS = 3 * 60 * 60 * 1000L // 3 ore
    }
}
