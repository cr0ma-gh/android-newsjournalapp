package com.newsjournal.app

import android.app.Application
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.Notifier
import com.newsjournal.app.data.RefreshWorker
import com.newsjournal.app.data.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifierTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val nm get() = app.getSystemService(NotificationManager::class.java)

    @Before
    fun grant() = shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun digestListsTopHeadlines() {
        val articles = (1..8).map { Article(id = "a$it", title = "Notizia numero $it") }
        Notifier.digest(app, articles)
        val n = shadowOf(nm).allNotifications.single()
        assertEquals("La rassegna di oggi", n.extras.getString(NotificationCompat.EXTRA_TITLE))
        val lines = n.extras.getCharSequenceArray(NotificationCompat.EXTRA_TEXT_LINES)!!.map { it.toString() }
        assertEquals(6, lines.size)
        assertEquals("1. Notizia numero 1", lines.first())
    }

    @Test
    fun failedRefreshPostsNotification() = runBlocking {
        SettingsRepository(app).update { it.copy(apiKey = "sk-ant-fake", topics = setOf("Scienza")) }
        val result = TestListenableWorkerBuilder<RefreshWorker>(app)
            .setInputData(workDataOf(RefreshWorker.KEY_FEED to RefreshWorker.FEED_FOR_YOU))
            .build().doWork()
        assertTrue(result is ListenableWorker.Result.Failure)
        val n = shadowOf(nm).allNotifications.single()
        assertEquals("Aggiornamento di Per te non riuscito", n.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertTrue(n.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString().contains("API key non valida"))
    }
}
