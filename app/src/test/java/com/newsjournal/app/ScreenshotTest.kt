package com.newsjournal.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.newsjournal.app.ui.theme.NewsJournalTheme
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.ArticleEvent
import com.newsjournal.app.data.ChatMessage
import com.newsjournal.app.data.EventsSnapshot
import com.newsjournal.app.data.FeedSnapshot
import kotlinx.serialization.builtins.ListSerializer
import androidx.compose.ui.test.onFirst
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Renderizza le schermate reali con dati di esempio (nessuna chiamata a Claude). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule val compose = createComposeRule()

    companion object {
        private fun ago(h: Long) = Instant.now().minus(h, ChronoUnit.HOURS).toString()

        val top = listOf(
            Article("a1", "Vertice UE: accordo sul nuovo patto per la difesa comune",
                "I leader europei hanno raggiunto un'intesa su un fondo comune da 150 miliardi per la difesa. L'accordo arriva dopo due giorni di negoziati.",
                listOf("Fondo da 150 miliardi", "Acquisti congiunti di armamenti", "Voto finale a gennaio"),
                "Segna il passo più deciso verso una difesa europea integrata.",
                "Reuters", "https://www.reuters.com/world/europe/eu-defence", ago(3), "Mondo", 5,
                tags = listOf("Unione Europea", "Difesa", "Bruxelles")),
            Article("a2", "La BCE taglia i tassi di un quarto di punto",
                "Francoforte riduce il tasso sui depositi al 1,75%, citando l'inflazione sotto controllo e la crescita debole nell'eurozona.",
                listOf("Tasso depositi all'1,75%"), "Mutui e prestiti diventano più economici.",
                "Il Sole 24 Ore", "https://www.ilsole24ore.com/art/bce", ago(6), "Economia", 4,
                tags = listOf("BCE", "Tassi di interesse", "Mutui")),
            Article("a3", "Nuovo record per la fusione nucleare in Cina",
                "Il reattore sperimentale EAST ha mantenuto il plasma per oltre 20 minuti, un nuovo primato mondiale.",
                emptyList(), "", "ANSA", "https://www.ansa.it/scienza", ago(26), "Scienza", 3,
                tags = listOf("Fusione nucleare", "Cina", "Energia")),
        )
    }

    @Before
    fun seed() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        kotlinx.coroutines.runBlocking {
            com.newsjournal.app.data.SettingsRepository(ctx).update {
                it.copy(topics = setOf("Scienza", "Tecnologia"), followedTags = listOf("Unione Europea", "Fusione nucleare"))
            }
        }
        val dir = File(ctx.filesDir, "news").apply { mkdirs() }
        val now = System.currentTimeMillis()
        File(dir, "top.json").writeText(Json.encodeToString(FeedSnapshot.serializer(), FeedSnapshot(top, now)))
        File(dir, "for_you.json").writeText(Json.encodeToString(FeedSnapshot.serializer(), FeedSnapshot(
            top.reversed().map { it.copy(matchedInterests = listOf("Scienza", "Tecnologia")) }, now)))
        val day = java.time.LocalDate.now().plusDays(12)
        val events = listOf(
            ArticleEvent("e1", "a1", "Voto finale del Parlamento europeo", "${day}T12:00:00+01:00", false, "Strasburgo", "Plenaria sul fondo comune per la difesa."),
            ArticleEvent("e2", "a1", "Primo bando per acquisti congiunti", "${day.plusDays(40)}", true, "", "La Commissione apre le domande."),
        )
        File(dir, "events_a1.json").writeText(Json.encodeToString(EventsSnapshot.serializer(), EventsSnapshot(events, now)))
        File(dir, "chat_a1.json").writeText(Json.encodeToString(ListSerializer(ChatMessage.serializer()), listOf(
            ChatMessage(true, "L'Italia quanto contribuisce al fondo?"),
            ChatMessage(false, "Secondo l'accordo il fondo è finanziato con debito comune, non con quote nazionali dirette: l'Italia potrà però accedere a prestiti per circa 15 miliardi."),
        )))
    }

    @Test
    fun screens() {
        compose.setContent { NewsJournalTheme { NewsJournalApp() } }
        compose.waitUntil(5000) { compose.onAllNodes(androidx.compose.ui.test.hasText("La BCE taglia i tassi di un quarto di punto")).fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage("../screenshots/1_in_evidenza.png")
        compose.onNodeWithContentDescription("Aggiorna").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/9_forza_aggiornamento.png")
        compose.onNodeWithContentDescription("Chiudi").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Vertice UE: accordo sul nuovo patto per la difesa comune").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/2_articolo.png")
        val scroll = androidx.compose.ui.test.hasScrollAction()
        compose.onNode(scroll).performScrollToNode(androidx.compose.ui.test.hasText("Calendario"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/6_eventi.png")
        compose.onNode(scroll).performScrollToNode(androidx.compose.ui.test.hasText("Scrivi una domanda…"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/7_domande.png")
        compose.onAllNodes(androidx.compose.ui.test.hasText("Promemoria")).onFirst().performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/8_promemoria.png")
        compose.onNodeWithText("Annulla").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Indietro").performClick()
        compose.onNodeWithText("Per te", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/3_per_te.png")
        compose.onNodeWithText("Preferenze", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/4_preferenze.png")
        compose.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("Vale per In evidenza", substring = true))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/10_numero_notizie.png")
        compose.onNodeWithText("In evidenza", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNode(androidx.compose.ui.test.hasScrollToNodeAction() and
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(androidx.compose.ui.test.hasText("Carica altre notizie"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../screenshots/5_carica_altre.png")
    }
}
