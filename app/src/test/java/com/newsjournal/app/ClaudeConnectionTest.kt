package com.newsjournal.app

import com.newsjournal.app.data.ClaudeNewsService
import com.newsjournal.app.data.UserPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Test

class ClaudeConnectionTest {
    @Test
    fun fakeKeyReachesServer() {
        val r = runCatching { runBlocking { ClaudeNewsService().fetchTopNews(UserPrefs(apiKey = "sk-ant-fake")) } }
        val e = r.exceptionOrNull()
        println("RESULT: ${e?.message}")
        var c = e?.cause
        while (c != null) { println("CAUSE: ${c::class.java.name}: ${c.message}"); c = c.cause }
    }
}
