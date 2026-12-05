package com.newsjournal.app.data

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

private const val KEY_ARTICLE = "article"
private val workJson = Json { ignoreUnknownKeys = true }

private fun enqueueArticleWork(context: Context, name: String, request: androidx.work.OneTimeWorkRequest) =
    WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request)

private inline fun <reified W : CoroutineWorker> articleRequest(article: Article) =
    OneTimeWorkRequestBuilder<W>()
        .setInputData(workDataOf(KEY_ARTICLE to workJson.encodeToString(Article.serializer(), article)))
        .setConstraints(RefreshWorker.networkConstraint())
        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        .build()

private fun failure(context: Context, article: Article, key: String, e: Exception, what: String): androidx.work.ListenableWorker.Result {
    Log.e("NewsJournal", "$what fallito", e)
    Notifier.done(context, key, what, e.message ?: article.title, "article/${article.id}", failed = true)
    return androidx.work.ListenableWorker.Result.failure(workDataOf(RefreshWorker.KEY_ERROR to (e.message ?: "Errore sconosciuto")))
}

/** Risponde all'ultima domanda della conversazione su un articolo. */
class AskWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val article = workJson.decodeFromString(Article.serializer(), inputData.getString(KEY_ARTICLE) ?: return Result.failure())
        val store = NewsStore(applicationContext)
        val chat = store.loadChat(article.id)
        if (chat.lastOrNull()?.fromUser != true) return Result.success()
        return try {
            val prefs = SettingsRepository(applicationContext).prefs.first()
            val answer = RefreshWorker.service.ask(prefs, article, chat, store.loadDeepDive(article.id))
            // Rilegge la chat: l'utente potrebbe aver aggiunto messaggi nel frattempo.
            store.saveChat(article.id, store.loadChat(article.id) + ChatMessage(fromUser = false, text = answer))
            Notifier.done(applicationContext, uniqueName(article.id), "Claude ha risposto · ${article.title}", answer, "article/${article.id}")
            Result.success()
        } catch (e: Exception) {
            failure(applicationContext, article, uniqueName(article.id), e, "Risposta")
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        RefreshWorker.foregroundInfo(applicationContext, "Claude sta rispondendo…")

    companion object {
        fun uniqueName(articleId: String) = "ask_$articleId"
        fun enqueue(context: Context, article: Article) =
            enqueueArticleWork(context, uniqueName(article.id), articleRequest<AskWorker>(article))
    }
}

/** Cerca gli eventi futuri citati nell'articolo. */
class EventsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val article = workJson.decodeFromString(Article.serializer(), inputData.getString(KEY_ARTICLE) ?: return Result.failure())
        return try {
            val prefs = SettingsRepository(applicationContext).prefs.first()
            val events = RefreshWorker.service.findEvents(prefs, article)
            NewsStore(applicationContext).saveEvents(article.id, EventsSnapshot(events, System.currentTimeMillis()))
            val text = if (events.isEmpty()) "Nessun evento futuro con una data in: ${article.title}"
            else events.joinToString("\n") { "• ${it.title} — ${formatEventTime(it)}" }
            Notifier.done(
                applicationContext, uniqueName(article.id),
                if (events.isEmpty()) "Ricerca eventi completata" else "${events.size} eventi trovati · imposta un promemoria",
                text, "article/${article.id}",
            )
            Result.success()
        } catch (e: Exception) {
            failure(applicationContext, article, uniqueName(article.id), e, "Ricerca eventi")
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        RefreshWorker.foregroundInfo(applicationContext, "Claude sta cercando gli eventi…")

    companion object {
        fun uniqueName(articleId: String) = "events_$articleId"
        fun enqueue(context: Context, article: Article) =
            enqueueArticleWork(context, uniqueName(article.id), articleRequest<EventsWorker>(article))
    }
}
