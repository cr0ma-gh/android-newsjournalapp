package com.newsjournal.app.data

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaWebFetchTool20260318
import com.anthropic.models.beta.messages.BetaWebSearchTool20260318
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class ClaudeException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Collega l'app a Claude: usa il tool server-side di web search per trovare
 * le notizie reali su internet, poi le fa riassumere e classificare.
 */
class ClaudeNewsService {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Volatile private var cachedKey: String? = null
    @Volatile private var cachedClient: AnthropicClient? = null

    private fun client(apiKey: String): AnthropicClient {
        if (apiKey.isBlank()) throw ClaudeException("Inserisci la tua API key di Claude nelle Impostazioni.")
        cachedClient?.let { if (cachedKey == apiKey) return it }
        return AnthropicOkHttpClient.builder()
            .apiKey(apiKey)
            .timeout(Duration.ofMinutes(10))
            .build()
            // DNS del telefono con ripiego su DNS-over-HTTPS se il nome non si risolve.
            .withOptions { it.httpClient(FallbackDnsHttpClient()) }
            .also { cachedClient = it; cachedKey = apiKey }
    }

    // ---------------------------------------------------------------------------------------------
    // Sezioni

    suspend fun fetchTopNews(prefs: UserPrefs, exclude: List<String> = emptyList()): List<Article> {
        val prompt = """
            Today is ${today()}. Search the web for the MOST IMPORTANT news stories of the last 24-36 hours.
            Cover both international news and news relevant to a reader in ${prefs.region}.
            Pick the ${prefs.articlesPerRefresh} stories with the greatest impact (geopolitics, economy, science, technology,
            society, major events). Avoid gossip. Merge duplicates of the same event.
            Search several times with different queries (world, ${prefs.region}, economy, science...) so you find enough distinct stories.
            Rank them from most to least important and set "importance" from 5 (historic/major) to 1.
        """.trimIndent()
        return searchArticles(prefs, prompt + tagVocabulary(prefs) + moreRule(exclude, prefs.articlesPerRefresh))
    }

    suspend fun fetchForYou(prefs: UserPrefs, exclude: List<String> = emptyList()): List<Article> {
        if (!prefs.hasInterests) {
            throw ClaudeException("Aggiungi almeno un argomento, una parola chiave o un tag da seguire nelle Preferenze.")
        }
        val keywordRule = when {
            prefs.keywords.isEmpty() -> ""
            prefs.matchAllKeywords -> "Every story must match ALL of these keywords: ${prefs.keywords.joinToString(", ")}."
            else -> "Stories should match ANY of these keywords: ${prefs.keywords.joinToString(", ")}."
        }
        val topicsRule = if (prefs.topics.isEmpty()) "" else
            "The reader is interested in these topics: ${prefs.topics.joinToString(", ")}."
        val tagsRule = if (prefs.followedTags.isEmpty()) "" else
            "The reader FOLLOWS these tags and wants new stories about them: ${prefs.followedTags.joinToString(", ")}. " +
                "Give them priority and include at least one story for each followed tag when recent news exists."
        val excludeRule = if (prefs.excluded.isEmpty()) "" else
            "Exclude any story about: ${prefs.excluded.joinToString(", ")}."
        val prompt = """
            Today is ${today()}. Build a personalised news selection for a reader based in ${prefs.region}.
            $topicsRule
            $keywordRule
            $tagsRule
            $excludeRule
            Search the web for recent stories (preferably from the last 3 days) that fit these interests.
            Return the ${prefs.articlesPerRefresh} most relevant and interesting stories, varied across the interests.
            Search several times with different queries so you find enough distinct stories.
            In "matched_interests" list which of the reader's topics/keywords/followed tags each story matches.
        """.trimIndent()
        return searchArticles(prefs, prompt + tagVocabulary(prefs) + moreRule(exclude, prefs.articlesPerRefresh))
    }

    /** Fa riusare a Claude la grafia esatta dei tag seguiti, così restano confrontabili tra un aggiornamento e l'altro. */
    private fun tagVocabulary(prefs: UserPrefs): String {
        if (prefs.followedTags.isEmpty()) return ""
        return "\n\nWhen a story is about one of these tags, use the tag with exactly this spelling: " +
            prefs.followedTags.joinToString(", ") + "."
    }

    /** Per "Carica altre notizie": chiede storie diverse da quelle già mostrate. */
    private fun moreRule(exclude: List<String>, count: Int): String {
        if (exclude.isEmpty()) return ""
        return "\n\nThe reader has ALREADY SEEN the stories below. Find up to $count OTHER stories that fit the same " +
            "criteria (they may be slightly less important or a bit older). Do not repeat any of these events, " +
            "even from a different source:\n" + exclude.joinToString("\n") { "- $it" }
    }

    /** Approfondimento di un singolo articolo: Claude legge la pagina e ne fa un'analisi. */
    suspend fun deepDive(prefs: UserPrefs, article: Article): String = withContext(Dispatchers.IO) {
        val prompt = """
            Read this article and give the reader an in-depth briefing in ${prefs.language}.
            URL: ${article.url}
            Title: ${article.title}

            Structure (plain text, no markdown tables, short paragraphs; use "•" for bullet points):
            1. What happened (detailed summary)
            2. Context and background
            3. Different points of view, if relevant
            4. What to watch next
            If the page cannot be read, search the web for other coverage of the same story.
        """.trimIndent()
        val text = run(prefs, DEEP_DIVE_SYSTEM.replace("{lang}", prefs.language), prompt, withFetch = true)
        text.trim()
    }

    /**
     * Risponde a una domanda del lettore su un articolo. [history] è la conversazione finora:
     * l'ultimo messaggio è la domanda a cui rispondere.
     */
    suspend fun ask(prefs: UserPrefs, article: Article, history: List<ChatMessage>, deepDive: String?): String =
        withContext(Dispatchers.IO) {
            val context = buildString {
                appendLine("Article the reader is asking about:")
                appendLine("Title: ${article.title}")
                appendLine("Source: ${article.source}  URL: ${article.url}")
                if (article.publishedAt.isNotBlank()) appendLine("Published: ${article.publishedAt}")
                appendLine("Summary: ${article.summary}")
                if (article.keyPoints.isNotEmpty()) appendLine("Key points: ${article.keyPoints.joinToString("; ")}")
                if (!deepDive.isNullOrBlank()) appendLine("\nEarlier in-depth briefing you wrote:\n$deepDive")
                appendLine("\nToday is ${today()}.")
                appendLine("\nReader's question:")
            }
            // Turni alternati utente/assistente; domande consecutive (es. dopo un errore) vengono unite.
            val turns = mutableListOf<Turn>()
            history.forEach { m ->
                val last = turns.lastOrNull()
                if (last != null && last.fromUser == m.fromUser) {
                    turns[turns.lastIndex] = last.copy(text = last.text + "\n\n" + m.text)
                } else {
                    turns += Turn(m.fromUser, m.text)
                }
            }
            if (turns.isEmpty() || !turns.last().fromUser) throw ClaudeException("Nessuna domanda da inviare.")
            turns[0] = turns[0].copy(text = context + turns[0].text)
            run(prefs, ASK_SYSTEM.replace("{lang}", prefs.language), turns, withFetch = true,
                effort = BetaOutputConfig.Effort.LOW, maxSearches = 4L).trim()
        }

    /** Estrae dall'articolo gli eventi futuri con una data (per i promemoria). */
    suspend fun findEvents(prefs: UserPrefs, article: Article): List<ArticleEvent> = withContext(Dispatchers.IO) {
        val now = java.time.ZonedDateTime.now()
        val prompt = """
            Read this article and list the FUTURE events it mentions that have a date (or a date and time):
            launches, votes, elections, matches, releases, deadlines, meetings, hearings, strikes, concerts, etc.
            URL: ${article.url}
            Title: ${article.title}
            Summary: ${article.summary}

            Now is ${now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)} (${now.zone}).
            Only include events after now. If the article gives only a month or a vague period, skip it.
            If the time is not stated, use only the date and set "all_day": true.
            Convert times to the reader's time zone (${now.zone}) with the UTC offset.

            Reply with ONLY this JSON, no other text:
            {"events": [{"title": "short title in ${prefs.language}",
                         "start": "2026-12-10T18:00:00+01:00 or 2026-12-10 for all-day",
                         "all_day": false,
                         "location": "place or empty",
                         "description": "one sentence in ${prefs.language} on what happens"}]}
            If there are no such events reply {"events": []}.
        """.trimIndent()
        val raw = run(prefs, EVENTS_SYSTEM, listOf(Turn(true, prompt)), withFetch = true,
            effort = BetaOutputConfig.Effort.LOW, maxSearches = 2L)
        val cleaned = raw.replace("```json", "").replace("```", "")
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) throw ClaudeException("Claude non ha restituito eventi leggibili. Riprova.")
        val parsed = runCatching { json.decodeFromString(EventBatch.serializer(), cleaned.substring(start, end + 1)) }
            .getOrElse { throw ClaudeException("Impossibile leggere gli eventi. Riprova.", it) }
        parsed.events
            .filter { it.title.isNotBlank() && it.startInstant() != null }
            .filter { it.startInstant()!!.isAfter(java.time.Instant.now()) }
            .map { e -> e.copy(id = hash("${article.id}|${e.title}|${e.start}"), articleId = article.id) }
            .distinctBy { it.id }
            .sortedBy { it.startInstant() }
    }

    // ---------------------------------------------------------------------------------------------
    // Implementazione

    private suspend fun searchArticles(prefs: UserPrefs, task: String): List<Article> =
        withContext(Dispatchers.IO) {
            val system = NEWS_SYSTEM.replace("{lang}", prefs.language)
            // Più notizie richieste => più ricerche consentite (tra 8 e 20).
            val searches = (prefs.articlesPerRefresh / 2).coerceIn(8, 20).toLong()
            val raw = run(prefs, system, listOf(Turn(true, task)), withFetch = false, BetaOutputConfig.Effort.MEDIUM, searches)
            val batch = parseBatch(raw)
            batch.articles
                .filter { it.title.isNotBlank() }
                .map { a -> a.copy(id = idFor(a), importance = a.importance.coerceIn(1, 5), tags = cleanTags(a.tags)) }
                .distinctBy { it.id }
                .take(prefs.articlesPerRefresh)
        }

    private fun run(prefs: UserPrefs, system: String, userPrompt: String, withFetch: Boolean): String =
        run(prefs, system, listOf(Turn(true, userPrompt)), withFetch, BetaOutputConfig.Effort.MEDIUM)

    /** Un turno di conversazione: domanda dell'utente o risposta di Claude (solo testo). */
    private data class Turn(val fromUser: Boolean, val text: String)

    private fun run(
        prefs: UserPrefs,
        system: String,
        turns: List<Turn>,
        withFetch: Boolean,
        effort: BetaOutputConfig.Effort,
        maxSearches: Long = 8L,
    ): String {
        val client = client(prefs.apiKey)
        val builder = MessageCreateParams.builder()
            .model(prefs.model)
            .maxTokens(32000L)
            .system(system)
            .addTool(BetaWebSearchTool20260318.builder().maxUses(maxSearches).build())
            .outputConfig(BetaOutputConfig.builder().effort(effort).build())
            // Se un classificatore di sicurezza rifiuta la richiesta, il server ripiega su un altro modello.
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
        if (withFetch) builder.addTool(BetaWebFetchTool20260318.builder().maxUses(3L).build())
        turns.forEach { t -> if (t.fromUser) builder.addUserMessage(t.text) else builder.addAssistantMessage(t.text) }

        try {
            var response: BetaMessage = send(client, builder.build())
            // Le ricerche server-side possono mettere in pausa il turno: lo riprendiamo.
            var continuations = 0
            while (response.stopReason().orElse(null) == BetaStopReason.PAUSE_TURN && continuations < 4) {
                builder.addMessage(response.toParam())
                response = send(client, builder.build())
                continuations++
            }
            when (response.stopReason().orElse(null)) {
                BetaStopReason.REFUSAL -> throw ClaudeException("Claude ha rifiutato questa richiesta.")
                BetaStopReason.MAX_TOKENS -> throw ClaudeException("Risposta troppo lunga, riprova.")
                else -> Unit
            }
            return finalText(response)
        } catch (e: UnauthorizedException) {
            throw ClaudeException("API key non valida. Controllala nelle Impostazioni.", e)
        } catch (e: PermissionDeniedException) {
            throw ClaudeException("La tua API key non ha accesso a questo modello o alla ricerca web.", e)
        } catch (e: RateLimitException) {
            throw ClaudeException("Troppe richieste: attendi qualche istante e riprova.", e)
        } catch (e: AnthropicServiceException) {
            throw ClaudeException("Errore da Claude (${e.statusCode()}): ${e.message}", e)
        } catch (e: AnthropicIoException) {
            if (generateSequence<Throwable>(e) { it.cause }.any { it is java.net.UnknownHostException }) {
                throw ClaudeException(
                    "Il telefono non riesce a raggiungere i server di Claude, nemmeno con il DNS di riserva. " +
                        "Controlla che l'app abbia accesso a Internet e che VPN o filtri non la blocchino.", e,
                )
            }
            throw ClaudeException("Connessione non riuscita (${describe(e)}). Riprova.", e)
        }
    }

    /**
     * Invia la richiesta in streaming: il server manda eventi continui mentre Claude cerca sul web,
     * così le reti mobili non chiudono la connessione per inattività. Un nuovo tentativo se cade.
     */
    private fun send(client: AnthropicClient, params: MessageCreateParams): BetaMessage {
        var attempt = 0
        while (true) {
            try {
                val accumulator = BetaMessageAccumulator.create()
                client.beta().messages().createStreaming(params).use { stream ->
                    stream.stream().forEach { accumulator.accumulate(it) }
                }
                return accumulator.message()
            } catch (e: AnthropicIoException) {
                if (++attempt > 1) throw e
            }
        }
    }

    private fun describe(e: Throwable): String {
        var root: Throwable = e
        while (root.cause != null && root.cause !== root) root = root.cause!!
        return "${root::class.java.simpleName}: ${root.message ?: "-"}".take(160)
    }

    /** Testo finale: i blocchi di testo che seguono l'ultimo risultato di ricerca/fetch. */
    private fun finalText(message: BetaMessage): String {
        val blocks = message.content()
        val lastTool = blocks.indexOfLast {
            it.webSearchToolResult().isPresent || it.webFetchToolResult().isPresent ||
                it.serverToolUse().isPresent
        }
        val tail = blocks.drop(lastTool + 1).mapNotNull { it.text().orElse(null)?.text() }
        val text = tail.ifEmpty { blocks.mapNotNull { it.text().orElse(null)?.text() } }
        return text.joinToString("")
    }

    private fun parseBatch(raw: String): ArticleBatch {
        val cleaned = raw.replace("```json", "").replace("```", "")
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) throw ClaudeException("Claude non ha restituito notizie leggibili. Riprova.")
        return runCatching { json.decodeFromString(ArticleBatch.serializer(), cleaned.substring(start, end + 1)) }
            .getOrElse { throw ClaudeException("Impossibile leggere la risposta di Claude. Riprova.", it) }
    }

    private fun idFor(a: Article): String = hash(a.url.ifBlank { a.title }.lowercase(Locale.ROOT))

    private fun hash(basis: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(basis.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun today(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    private companion object {
        val NEWS_SYSTEM = """
            You are the editor of a personal news app. You use web search to find real, current news
            and present it clearly and neutrally. Only report stories you actually found in search
            results, with the real URL of a reputable source article (not a homepage or search page).
            Never invent stories, quotes, dates or URLs.

            Write every text field in {lang}. Keep source names as they are.

            When you are done searching, reply with ONLY a JSON object, no prose before or after it:
            {
              "articles": [
                {
                  "title": "clear headline",
                  "summary": "2-3 sentence summary of the facts",
                  "key_points": ["3-4 short bullet points"],
                  "why_it_matters": "one sentence on why this matters",
                  "source": "publication name, e.g. Reuters",
                  "url": "https://... link to the article",
                  "published_at": "ISO 8601 date-time if known, else empty string",
                  "category": "one word topic, e.g. Economia",
                  "importance": 1-5,
                  "matched_interests": ["only for personalised selections, else empty"],
                  "tags": ["3-5 short, specific tags: key people, organisations, places, products or
                           themes of the story, e.g. Unione Europea, Intelligenza artificiale, Ferrari.
                           Capitalised, no # sign. Use the common name so the same tag recurs across stories."]
                }
              ]
            }
        """.trimIndent()

        val ASK_SYSTEM = """
            You answer a reader's questions about a news article inside a personal news app.
            Use the article context provided; read the article with web fetch or search the web when
            the context is not enough or the question needs newer facts. Be accurate and neutral,
            separate facts from opinions, and say plainly when something is unknown or uncertain.
            Never invent facts. Answer in {lang}, in plain text without markdown headings:
            usually 2-6 sentences, longer only if the reader asks for detail. Use "•" for lists.
        """.trimIndent()

        val EVENTS_SYSTEM = """
            You extract dated future events from news articles for a reminder feature. Use web fetch to
            read the article. Be precise: only events with an explicit date in the article or its
            reliable coverage; never guess dates. Reply with JSON only.
        """.trimIndent()

        val DEEP_DIVE_SYSTEM = """
            You are a careful news analyst inside a personal news app. Use the web tools to read the
            article and related coverage. Be factual and neutral, distinguish facts from opinions,
            and never invent details. Write in {lang}. Reply with the briefing text only.
        """.trimIndent()
    }
}
