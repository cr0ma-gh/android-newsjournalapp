package com.newsjournal.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.newsjournal.app.MainActivity
import com.newsjournal.app.R

/**
 * Notifiche dell'app:
 * - "Rassegna del giorno": la nuova edizione di In evidenza con i titoli principali;
 * - "Aggiornamenti": fine di un lavoro di Claude (Per te, altre notizie, approfondimenti, risposte, eventi).
 */
object Notifier {
    /** Schermata da aprire toccando la notifica: "top", "foryou" oppure "article/<id>". */
    const val EXTRA_ROUTE = "route"

    private const val CHANNEL_DIGEST = "digest"
    private const val CHANNEL_UPDATES = "updates"
    private const val ID_DIGEST = 1001

    private fun channels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DIGEST, "Rassegna del giorno", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "La nuova edizione di In evidenza, una volta al giorno"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "Aggiornamenti completati", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Quando Claude finisce di aggiornare notizie, approfondimenti, risposte ed eventi"
            },
        )
    }

    private fun open(context: Context, route: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_ROUTE, route)
        return PendingIntent.getActivity(
            context, route.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun post(context: Context, id: Int, n: NotificationCompat.Builder) {
        channels(context)
        // Senza il permesso per le notifiche (Android 13+) la chiamata viene ignorata.
        runCatching { NotificationManagerCompat.from(context).notify(id, n.build()) }
    }

    /** Rassegna: i titoli principali della nuova edizione di In evidenza. */
    fun digest(context: Context, articles: List<Article>) {
        if (articles.isEmpty()) return
        val top = articles.take(6)
        val style = NotificationCompat.InboxStyle()
            .setBigContentTitle("La rassegna di oggi · ${articles.size} notizie")
        top.forEachIndexed { i, a -> style.addLine("${i + 1}. ${a.title}") }
        if (articles.size > top.size) style.setSummaryText("e altre ${articles.size - top.size} in In evidenza")
        post(
            context, ID_DIGEST,
            NotificationCompat.Builder(context, CHANNEL_DIGEST)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("La rassegna di oggi")
                .setContentText(top.first().title)
                .setStyle(style)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setContentIntent(open(context, "top"))
                .setAutoCancel(true),
        )
    }

    /** Un lavoro di Claude è finito (bene o male). */
    fun done(context: Context, key: String, title: String, text: String, route: String, failed: Boolean = false) {
        post(
            context, key.hashCode(),
            NotificationCompat.Builder(context, CHANNEL_UPDATES)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(if (failed) "$title non riuscito" else title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(if (failed) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(open(context, route))
                .setAutoCancel(true),
        )
    }
}
