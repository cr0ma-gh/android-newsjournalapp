package com.newsjournal.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Cache locale (file JSON) delle sezioni e degli articoli salvati. */
class NewsStore(context: Context) {

    private val dir = File(context.filesDir, "news").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()

    private val _saved = MutableStateFlow<List<SavedArticle>>(emptyList())
    val saved: StateFlow<List<SavedArticle>> = _saved.asStateFlow()

    suspend fun init() = withContext(Dispatchers.IO) {
        _saved.value = readSaved()
        _reminders.value = readReminders()
    }

    suspend fun loadFeed(name: String): FeedSnapshot? = withContext(Dispatchers.IO) {
        val f = File(dir, "$name.json")
        if (!f.exists()) return@withContext null
        runCatching { json.decodeFromString(FeedSnapshot.serializer(), f.readText()) }.getOrNull()
    }

    suspend fun saveFeed(name: String, snapshot: FeedSnapshot) = withContext(Dispatchers.IO) {
        File(dir, "$name.json").writeText(json.encodeToString(FeedSnapshot.serializer(), snapshot))
    }

    suspend fun loadDeepDive(articleId: String): String? = withContext(Dispatchers.IO) {
        File(dir, "deep_$articleId.txt").takeIf { it.exists() }?.readText()
    }

    suspend fun saveDeepDive(articleId: String, text: String) = withContext(Dispatchers.IO) {
        File(dir, "deep_$articleId.txt").writeText(text)
    }

    // --- Conversazioni sugli articoli
    suspend fun loadChat(articleId: String): List<ChatMessage> = withContext(Dispatchers.IO) {
        val f = File(dir, "chat_$articleId.json")
        if (!f.exists()) emptyList()
        else runCatching { json.decodeFromString(ListSerializer(ChatMessage.serializer()), f.readText()) }.getOrDefault(emptyList())
    }

    suspend fun saveChat(articleId: String, messages: List<ChatMessage>) = withContext(Dispatchers.IO) {
        File(dir, "chat_$articleId.json").writeText(json.encodeToString(ListSerializer(ChatMessage.serializer()), messages))
    }

    // --- Eventi citati
    suspend fun loadEvents(articleId: String): EventsSnapshot? = withContext(Dispatchers.IO) {
        val f = File(dir, "events_$articleId.json")
        if (!f.exists()) null
        else runCatching { json.decodeFromString(EventsSnapshot.serializer(), f.readText()) }.getOrNull()
    }

    suspend fun saveEvents(articleId: String, snapshot: EventsSnapshot) = withContext(Dispatchers.IO) {
        File(dir, "events_$articleId.json").writeText(json.encodeToString(EventsSnapshot.serializer(), snapshot))
    }

    // --- Promemoria
    private val _reminders = MutableStateFlow<List<Reminder>>(emptyList())
    val reminders: StateFlow<List<Reminder>> = _reminders.asStateFlow()

    private fun remindersFile() = File(dir, "reminders.json")

    fun readReminders(): List<Reminder> {
        val f = remindersFile()
        if (!f.exists()) return emptyList()
        return runCatching { json.decodeFromString(ListSerializer(Reminder.serializer()), f.readText()) }.getOrDefault(emptyList())
    }

    suspend fun putReminder(reminder: Reminder) = mutex.withLock {
        val list = (_reminders.value.filterNot { it.id == reminder.id } + reminder).sortedBy { it.triggerAtMillis }
        _reminders.value = list
        withContext(Dispatchers.IO) { remindersFile().writeText(json.encodeToString(ListSerializer(Reminder.serializer()), list)) }
    }

    suspend fun removeReminder(id: String) = mutex.withLock {
        val list = _reminders.value.filterNot { it.id == id }
        _reminders.value = list
        withContext(Dispatchers.IO) { remindersFile().writeText(json.encodeToString(ListSerializer(Reminder.serializer()), list)) }
    }

    suspend fun toggle(article: Article, kind: SavedKind) = mutex.withLock {
        val current = _saved.value.toMutableList()
        val idx = current.indexOfFirst { it.article.id == article.id }
        val existing = if (idx >= 0) current[idx] else SavedArticle(article)
        val updated = when (kind) {
            SavedKind.LATER -> existing.copy(later = !existing.later)
            SavedKind.BOOKMARK -> existing.copy(bookmark = !existing.bookmark)
            SavedKind.FAVORITE -> existing.copy(favorite = !existing.favorite)
        }
        if (idx >= 0) current.removeAt(idx)
        if (!updated.isEmpty) current.add(0, updated)
        _saved.value = current
        withContext(Dispatchers.IO) { writeSaved(current) }
    }

    private fun savedFile() = File(dir, "saved.json")

    private fun readSaved(): List<SavedArticle> {
        val f = savedFile()
        if (!f.exists()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(SavedArticle.serializer()), f.readText())
        }.getOrDefault(emptyList())
    }

    private fun writeSaved(list: List<SavedArticle>) {
        savedFile().writeText(json.encodeToString(ListSerializer(SavedArticle.serializer()), list))
    }
}
