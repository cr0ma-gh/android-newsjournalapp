package com.newsjournal.app.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.newsjournal.app.MainActivity
import com.newsjournal.app.R

/** Pianifica le notifiche dei promemoria con AlarmManager (puntuali anche a telefono in standby). */
object ReminderScheduler {
    const val EXTRA_ARTICLE_ID = "article_id"
    private const val EXTRA_TITLE = "title"
    private const val EXTRA_TEXT = "text"
    private const val EXTRA_ID = "reminder_id"
    private const val CHANNEL = "reminders"

    /** true se Android consente sveglie esatte; altrimenti la notifica può arrivare con qualche minuto di ritardo. */
    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    fun schedule(context: Context, reminder: Reminder) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context, reminder)
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pi)
        }
    }

    fun cancel(context: Context, reminder: Reminder) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, reminder))
    }

    private fun alarmIntent(context: Context, r: Reminder): PendingIntent {
        val time = r.event.startInstant()?.let { formatEventTime(r.event) }.orEmpty()
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_ID, r.id)
            .putExtra(EXTRA_TITLE, r.event.title)
            .putExtra(EXTRA_TEXT, listOf(time, r.event.location).filter { it.isNotBlank() }.joinToString(" · ")
                .ifBlank { r.article.title })
            .putExtra(EXTRA_ARTICLE_ID, r.article.id)
        return PendingIntent.getBroadcast(
            context, r.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal fun notify(context: Context, intent: Intent) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Promemoria eventi", NotificationManager.IMPORTANCE_HIGH))
        }
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_ARTICLE_ID, intent.getStringExtra(EXTRA_ARTICLE_ID))
        val contentIntent = PendingIntent.getActivity(
            context, id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(intent.getStringExtra(EXTRA_TITLE))
            .setContentText(intent.getStringExtra(EXTRA_TEXT))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id.hashCode(), notification) }
    }

    /** Dopo un riavvio Android cancella le sveglie: le ripianifica dai promemoria salvati. */
    fun rescheduleAll(context: Context) {
        val now = System.currentTimeMillis()
        NewsStore(context).readReminders().filter { it.triggerAtMillis > now }.forEach { schedule(context, it) }
    }
}

fun formatEventTime(e: ArticleEvent): String {
    val instant = e.startInstant() ?: return ""
    val zoned = instant.atZone(java.time.ZoneId.systemDefault())
    val pattern = if (e.allDay) "EEEE d MMMM yyyy" else "EEEE d MMMM yyyy, HH:mm"
    return zoned.format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.ITALIAN))
        .replaceFirstChar { it.uppercase() }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ReminderScheduler.notify(context, intent)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ReminderScheduler.rescheduleAll(context)
    }
}
