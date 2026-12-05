package com.newsjournal.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.SavedKind
import com.newsjournal.app.ui.AppViewModel
import com.newsjournal.app.ui.components.EmptyState
import com.newsjournal.app.ui.components.ImportanceMeter
import com.newsjournal.app.ui.components.Pill
import com.newsjournal.app.ui.components.SourceIcon
import com.newsjournal.app.ui.components.longDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleScreen(vm: AppViewModel, articleId: String, onBack: () -> Unit) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    val deepDives by vm.deepDives.collectAsStateWithLifecycle()
    val chats by vm.chats.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val article = vm.findArticle(articleId)
    val context = LocalContext.current
    val savedState = saved.firstOrNull { it.article.id == articleId }
    LaunchedEffect(articleId) { vm.watchArticle(articleId) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Indietro") }
                },
                actions = {
                    if (article != null) {
                        ToggleAction(savedState?.later == true, Icons.Filled.Layers, Icons.Outlined.Layers, "Leggi dopo") {
                            vm.toggle(article, SavedKind.LATER)
                        }
                        ToggleAction(savedState?.bookmark == true, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "Segnalibro") {
                            vm.toggle(article, SavedKind.BOOKMARK)
                        }
                        ToggleAction(savedState?.favorite == true, Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder, "Preferito") {
                            vm.toggle(article, SavedKind.FAVORITE)
                        }
                        IconButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, article.title)
                                putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.url}")
                            }
                            context.startActivity(Intent.createChooser(send, "Condividi"))
                        }) { Icon(Icons.Outlined.Share, "Condividi") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            )
        },
    ) { padding ->
        if (article == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Outlined.AutoAwesome, "Articolo non disponibile", "Aggiorna la lista e riprova.")
            }
            return@Scaffold
        }
        ArticleBody(
            article = article,
            deepDive = deepDives[article.id],
            onDeepDive = { vm.deepDive(article) },
            onOpen = {
                if (article.url.isNotBlank()) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.url)))
                }
            },
            // Le barre di sistema sono già nel padding dello Scaffold: imePadding aggiunge solo la parte di tastiera in più.
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            tags = {
                if (article.tags.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    TagsSection(
                        tags = article.tags,
                        followed = prefs.followedTags,
                        onToggle = { tag -> if (prefs.follows(tag)) vm.unfollowTag(tag) else vm.followTag(tag) },
                    )
                }
            },
        ) {
            Spacer(Modifier.height(28.dp))
            EventsSection(
                article = article,
                state = events[article.id],
                reminders = reminders,
                onFind = { vm.findEvents(article) },
                onSetReminder = { e, at, label -> vm.setReminder(article, e, at, label) },
                onCancelReminder = { vm.cancelReminder(it) },
            )
            Spacer(Modifier.height(28.dp))
            ChatSection(
                state = chats[article.id],
                onAsk = { vm.ask(article, it) },
                onRetry = { vm.retryAsk(article) },
                onClear = { vm.clearChat(article) },
            )
        }
    }
}

@Composable
private fun ToggleAction(active: Boolean, on: ImageVector, off: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            if (active) on else off,
            contentDescription = label,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ArticleBody(
    article: Article,
    deepDive: com.newsjournal.app.ui.DeepDiveState?,
    onDeepDive: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    tags: @Composable () -> Unit = {},
    extras: @Composable () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(bottom = 40.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SourceIcon(article, size = 28.dp)
            Spacer(Modifier.width(10.dp))
            Text(article.source.ifBlank { article.domain }, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text(article.title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        val date = longDate(article.publishedAt)
        if (date.isNotEmpty()) {
            Text(date, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (article.domain.isNotEmpty()) {
            Text(article.domain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (article.category.isNotBlank()) Pill(article.category)
            article.matchedInterests.filterNot { it.equals(article.category, ignoreCase = true) }.take(3).forEach { Pill(it, color = MaterialTheme.colorScheme.secondary) }
        }
        if (article.importance >= 4) {
            Spacer(Modifier.height(10.dp))
            ImportanceMeter(article.importance)
        }

        Spacer(Modifier.height(20.dp))
        Text(article.summary, style = MaterialTheme.typography.bodyLarge)

        if (article.keyPoints.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("Punti chiave", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            article.keyPoints.forEach { point ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text("•", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(point, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        if (article.whyItMatters.isNotBlank()) {
            Spacer(Modifier.height(20.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Perché è importante", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.height(4.dp))
                    Text(article.whyItMatters, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }

        tags()

        Spacer(Modifier.height(24.dp))
        Button(onClick = onOpen, enabled = article.url.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Leggi l'articolo originale")
        }

        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Approfondimento di Claude", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        when {
            deepDive?.loading == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Claude sta leggendo l'articolo e le altre fonti… Puoi anche uscire dall'app.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            deepDive?.text != null -> Text(deepDive.text, style = MaterialTheme.typography.bodyLarge)
            else -> {
                deepDive?.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    "Claude legge l'articolo completo e altre fonti, poi ti spiega contesto, punti di vista e cosa aspettarsi.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(onClick = onDeepDive) { Text("Approfondisci") }
            }
        }
        extras()
    }
}
