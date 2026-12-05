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
