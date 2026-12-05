package com.newsjournal.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/**
 * Aggiorna una sezione come lavoro di sistema: Android mantiene l'accesso alla rete anche se
 * l'utente esce dall'app mentre Claude sta cercando (richiede circa un minuto).
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val feed = inputData.getString(KEY_FEED) ?: return Result.failure()
        val more = inputData.getBoolean(KEY_MORE, false)
        val prefs = SettingsRepository(applicationContext).prefs.first()
        val store = NewsStore(applicationContext)
        return try {
            val current = if (more) store.loadFeed(feed) else null
            val exclude = current?.articles.orEmpty().map { it.title }
            val fetched = when (feed) {
                FEED_TOP -> service.fetchTopNews(prefs, exclude)
                else -> service.fetchForYou(prefs, exclude)
            }
            val snapshot = if (current != null) {
                val known = current.articles.map { it.id }.toSet()
                val added = fetched.filter { it.id !in known }
                if (added.isEmpty()) return Result.failure(workDataOf(KEY_ERROR to "Claude non ha trovato altre notizie nuove. Riprova più tardi."))
                current.copy(articles = current.articles + added)
            } else {
                FeedSnapshot(fetched, System.currentTimeMillis())
            }
            store.saveFeed(feed, snapshot)
            Result.success()
        } catch (e: Exception) {
            Log.e("NewsJournal", "Aggiornamento $feed fallito", e)
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Errore sconosciuto")))
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        foregroundInfo(applicationContext, "Claude sta cercando le notizie…")

    companion object {
        const val FEED_TOP = "top"
        const val FEED_FOR_YOU = "for_you"
        const val KEY_FEED = "feed"
        const val KEY_ERROR = "error"
        const val KEY_MORE = "more"
        const val TAG_MORE = "more"
        private const val CHANNEL = "refresh"
        private const val NOTIFICATION_ID = 42

        internal val service by lazy { ClaudeNewsService() }

        fun uniqueName(feed: String) = "refresh_$feed"

        fun enqueue(context: Context, feed: String, more: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setInputData(workDataOf(KEY_FEED to feed, KEY_MORE to more))
                .apply { if (more) addTag(TAG_MORE) }
                .setConstraints(networkConstraint())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(feed), ExistingWorkPolicy.KEEP, request)
        }

        internal fun networkConstraint() =
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Usato solo su Android 11 e precedenti, dove il lavoro urgente gira come servizio. */
        internal fun foregroundInfo(context: Context, title: String): ForegroundInfo {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Aggiornamento notizie", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }
    }
}

/** Approfondimento di un articolo come lavoro di sistema: continua anche fuori dall'app. */
class DeepDiveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val json = inputData.getString(KEY_ARTICLE) ?: return Result.failure()
        val article = Json { ignoreUnknownKeys = true }.decodeFromString(Article.serializer(), json)
        val prefs = SettingsRepository(applicationContext).prefs.first()
        return try {
            val text = RefreshWorker.service.deepDive(prefs, article)
            NewsStore(applicationContext).saveDeepDive(article.id, text)
            Result.success()
        } catch (e: Exception) {
            Log.e("NewsJournal", "Approfondimento fallito", e)
            Result.failure(workDataOf(RefreshWorker.KEY_ERROR to (e.message ?: "Errore sconosciuto")))
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        RefreshWorker.foregroundInfo(applicationContext, "Claude sta approfondendo la notizia…")

    companion object {
        private const val KEY_ARTICLE = "article"

        fun uniqueName(articleId: String) = "deep_$articleId"

        fun enqueue(context: Context, article: Article) {
            val request = OneTimeWorkRequestBuilder<DeepDiveWorker>()
                .setInputData(workDataOf(KEY_ARTICLE to Json.encodeToString(Article.serializer(), article)))
                .setConstraints(RefreshWorker.networkConstraint())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(article.id), ExistingWorkPolicy.KEEP, request)
        }
    }
}
