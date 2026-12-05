package com.newsjournal.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.AskWorker
import com.newsjournal.app.data.ChatMessage
import com.newsjournal.app.data.DeepDiveWorker
import com.newsjournal.app.data.EventsWorker
import com.newsjournal.app.data.NewsStore
import com.newsjournal.app.data.RefreshWorker
import kotlinx.serialization.json.Json
import com.newsjournal.app.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Il worker chiama davvero Claude: con una chiave finta deve tornare l'errore "API key non valida". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RefreshWorkerTest {
    @Test
    fun workerReachesClaudeAndReportsError() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        SettingsRepository(ctx).update { it.copy(apiKey = "sk-ant-fake") }
        val worker = TestListenableWorkerBuilder<RefreshWorker>(ctx)
            .setInputData(workDataOf(RefreshWorker.KEY_FEED to RefreshWorker.FEED_TOP))
            .build()
        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Failure)
        val error = result.outputData.getString(RefreshWorker.KEY_ERROR).orEmpty()
        assertTrue(error, error.contains("API key non valida"))
    }

    @Test
    fun deepDiveWorkerReachesClaudeAndReportsError() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        SettingsRepository(ctx).update { it.copy(apiKey = "sk-ant-fake") }
        val article = Article(id = "x1", title = "Test", url = "https://example.com/a")
        val worker = TestListenableWorkerBuilder<DeepDiveWorker>(ctx)
            .setInputData(workDataOf("article" to Json.encodeToString(Article.serializer(), article)))
            .build()
        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Failure)
        val error = result.outputData.getString(RefreshWorker.KEY_ERROR).orEmpty()
        assertTrue(error, error.contains("API key non valida"))
    }

    @Test
    fun askAndEventsWorkersReachClaudeAndReportError() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        SettingsRepository(ctx).update { it.copy(apiKey = "sk-ant-fake") }
        val article = Article(id = "x2", title = "Test", url = "https://example.com/b")
        NewsStore(ctx).saveChat(article.id, listOf(ChatMessage(fromUser = true, text = "Cosa succede dopo?")))
        val input = workDataOf("article" to Json.encodeToString(Article.serializer(), article))
        for (result in listOf(
            TestListenableWorkerBuilder<AskWorker>(ctx).setInputData(input).build().doWork(),
            TestListenableWorkerBuilder<EventsWorker>(ctx).setInputData(input).build().doWork(),
        )) {
            assertTrue(result is ListenableWorker.Result.Failure)
            val error = result.outputData.getString(RefreshWorker.KEY_ERROR).orEmpty()
            assertTrue(error, error.contains("API key non valida"))
        }
    }

    @Test
    fun articlesPerRefreshIsSavedAndClamped() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(ctx)
        org.junit.Assert.assertEquals(20, repo.prefs.first().articlesPerRefresh)
        repo.update { it.copy(articlesPerRefresh = 40) }
        org.junit.Assert.assertEquals(40, repo.prefs.first().articlesPerRefresh)
        repo.update { it.copy(articlesPerRefresh = 500) }
        org.junit.Assert.assertEquals(50, repo.prefs.first().articlesPerRefresh)
    }
}
