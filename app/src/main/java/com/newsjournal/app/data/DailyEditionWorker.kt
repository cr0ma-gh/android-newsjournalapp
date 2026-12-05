package com.newsjournal.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Ogni mattina (verso le 7) prepara l'edizione del giorno di In evidenza, anche senza aprire l'app.
 * Se oggi è già stata aggiornata non fa nulla; la rassegna viene notificata da [RefreshWorker].
 */
class DailyEditionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = SettingsRepository(applicationContext).prefs.first()
        if (prefs.apiKey.isBlank()) return Result.success()
        val fetchedAt = NewsStore(applicationContext).loadFeed(RefreshWorker.FEED_TOP)?.fetchedAtMillis ?: 0L
        val zone = ZoneId.systemDefault()
        val updatedToday = java.time.Instant.ofEpochMilli(fetchedAt).atZone(zone).toLocalDate() == LocalDate.now(zone)
        if (!updatedToday) RefreshWorker.enqueue(applicationContext, RefreshWorker.FEED_TOP)
        return Result.success()
    }

    companion object {
        private const val NAME = "daily_edition"
        private val AT = LocalTime.of(7, 0)

        /** Pianifica il lavoro giornaliero (idempotente: non sposta un orario già pianificato). */
        fun schedule(context: Context) {
            val now = ZonedDateTime.now()
            var next = now.with(AT)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val request = PeriodicWorkRequestBuilder<DailyEditionWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
                .setConstraints(RefreshWorker.networkConstraint())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
