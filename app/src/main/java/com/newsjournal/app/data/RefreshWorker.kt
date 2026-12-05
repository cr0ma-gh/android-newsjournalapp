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

/**
 * Aggiorna una sezione come lavoro di sistema: Android mantiene l'accesso alla rete anche se
 * l'utente esce dall'app mentre Claude sta cercando (richiede circa un minuto).
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val feed = inputData.getString(KEY_FEED) ?: return Result.failure()
        val prefs = SettingsRepository(applicationContext).prefs.first()
        return try {
            val articles = when (feed) {
                FEED_TOP -> service.fetchTopNews(prefs)
                else -> service.fetchForYou(prefs)
            }
            NewsStore(applicationContext).saveFeed(feed, FeedSnapshot(articles, System.currentTimeMillis()))
            Result.success()
        } catch (e: Exception) {
            Log.e("NewsJournal", "Aggiornamento $feed fallito", e)
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Errore sconosciuto")))
        }
    }

    /** Usato solo su Android 11 e precedenti, dove il lavoro urgente gira come servizio. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Aggiornamento notizie", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Claude sta cercando le notizie…")
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val FEED_TOP = "top"
        const val FEED_FOR_YOU = "for_you"
        const val KEY_FEED = "feed"
        const val KEY_ERROR = "error"
        private const val CHANNEL = "refresh"
        private const val NOTIFICATION_ID = 42

        private val service by lazy { ClaudeNewsService() }

        fun uniqueName(feed: String) = "refresh_$feed"

        fun enqueue(context: Context, feed: String) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setInputData(workDataOf(KEY_FEED to feed))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(feed), ExistingWorkPolicy.KEEP, request)
        }
    }
}
