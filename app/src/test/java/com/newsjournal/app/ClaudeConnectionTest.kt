package com.newsjournal.app

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.MessageCreateParams
import com.newsjournal.app.data.ClaudeException
import com.newsjournal.app.data.ClaudeNewsService
import com.newsjournal.app.data.FallbackDnsHttpClient
import com.newsjournal.app.data.UserPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/** Con una chiave finta il server deve rispondere 401: vuol dire che la richiesta è arrivata. */
class ClaudeConnectionTest {

    @Test
    fun appServiceReachesServer() {
        val e = runCatching { runBlocking { ClaudeNewsService().fetchTopNews(UserPrefs(apiKey = "sk-ant-fake")) } }.exceptionOrNull()
        assertTrue("$e", e is ClaudeException && e.message!!.contains("API key non valida"))
    }

    @Test
    fun dnsOverHttpsFallbackReachesServer() {
        val client = AnthropicOkHttpClient.builder().apiKey("sk-ant-fake").build()
            .withOptions { it.httpClient(FallbackDnsHttpClient(forceDoh = true)).maxRetries(0) }
        val e = runCatching {
            client.messages().create(MessageCreateParams.builder().model("claude-opus-5-5").maxTokens(16L).addUserMessage("hi").build())
        }.exceptionOrNull()
        assertTrue("$e", e is UnauthorizedException)
    }
}
