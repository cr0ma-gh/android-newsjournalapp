package com.newsjournal.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newsjournal.app.data.Article
import com.newsjournal.app.ui.AppViewModel
import com.newsjournal.app.ui.Feed
import com.newsjournal.app.ui.components.ArticleCard
import com.newsjournal.app.ui.components.EmptyState
import com.newsjournal.app.ui.components.timeAgoMillis
import com.newsjournal.app.ui.theme.Bolt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    vm: AppViewModel,
    feed: Feed,
    onOpenArticle: (Article) -> Unit,
    onOpenPreferences: () -> Unit,
) {
    val state by vm.feed(feed).collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var tagFilter by rememberSaveable(feed) { mutableStateOf<String?>(null) }

    val (title, subtitle, icon) = when (feed) {
        Feed.TOP -> Triple("In evidenza", "Le notizie più importanti", Icons.Filled.Bolt)
        Feed.FOR_YOU -> Triple(
            "Per te",
            if (prefs.hasInterests) (prefs.topics + prefs.keywords + prefs.followedTags.map { "#$it" }).take(5).joinToString(" · ")
            else "Selezionate in base ai tuoi interessi",
            Icons.Outlined.AutoAwesome,
        )
    }

    // Tag seguiti presenti in questa lista: diventano filtri rapidi
    val tagChips = remember(state.articles, prefs.followedTags) {
        prefs.followedTags.filter { t -> state.articles.any { a -> a.tags.any { it.equals(t, ignoreCase = true) } } }
    }
    val activeTag = tagFilter?.takeIf { t -> tagChips.any { it.equals(t, ignoreCase = true) } }
    val articles = remember(state.articles, query, activeTag) {
        state.articles.filter { a ->
            (query.isBlank() || (listOf(a.title, a.summary, a.source, a.category) + a.tags).any { it.contains(query, ignoreCase = true) }) &&
                (activeTag == null || a.tags.any { it.equals(activeTag, ignoreCase = true) })
        }
    }
    val filtering = query.isNotBlank() || activeTag != null

    PullToRefreshBox(
        isRefreshing = state.loading && state.articles.isNotEmpty(),
        onRefresh = { vm.refresh(feed) },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                // Barra azioni (come refresh + search dello screenshot)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (feed == Feed.FOR_YOU) {
                        IconButton(onClick = onOpenPreferences) { Icon(Icons.Outlined.Tune, "Preferenze") }
                    }
                    IconButton(onClick = { vm.refresh(feed) }, enabled = !state.loading) {
                        Icon(Icons.Outlined.Refresh, "Aggiorna")
                    }
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search, "Cerca")
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = Bolt, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.displaySmall)
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
                )
                val updated = timeAgoMillis(state.fetchedAtMillis)
                Text(
                    when {
                        state.loading -> "Claude sta cercando le notizie sul web…"
                        feed == Feed.TOP && state.updatedToday ->
                            "Edizione di oggi · aggiornata alle ${clock(state.fetchedAtMillis)} · la prossima domani"
                        updated == "ora" -> "Aggiornato ora · scelte da Claude"
                        updated.isNotEmpty() -> "Aggiornato $updated fa · scelte da Claude"
                        else -> "Scelte e riassunte da Claude"
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 8.dp),
                )
                if (state.loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
                }
            }
            item {
                AnimatedVisibility(searching) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Filtra le notizie") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (tagChips.isNotEmpty()) {
                item(key = "tag_filters") {
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        items(tagChips.size) { i ->
                            val tag = tagChips[i]
                            val selected = activeTag.equals(tag, ignoreCase = true)
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = { tagFilter = if (selected) null else tag },
                                label = { Text("#$tag") },
                            )
                        }
                    }
                }
            }
            state.notice?.let { msg ->
                item {
                    NoticeBanner(
                        msg,
                        onDismiss = { vm.dismissNotice(feed) },
                        action = if (feed == Feed.TOP) ("Aggiorna comunque" to { vm.refresh(feed, force = true) }) else null,
                    )
                }
            }
            state.error?.let { err ->
                item { ErrorBanner(err) }
            }

            when {
                prefs.apiKey.isBlank() && state.articles.isEmpty() -> item {
                    EmptyState(
                        icon = Icons.Outlined.Key,
                        title = "Collega Claude",
                        message = "Inserisci la tua API key di Claude nelle Preferenze per iniziare a ricevere le notizie.",
                        action = { Button(onClick = onOpenPreferences) { Text("Apri Preferenze") } },
                    )
                }
                feed == Feed.FOR_YOU && !prefs.hasInterests && state.articles.isEmpty() -> item {
                    EmptyState(
                        icon = Icons.Outlined.Tune,
                        title = "Dimmi cosa ti interessa",
                        message = "Scegli argomenti e parole chiave: Claude selezionerà le notizie per te.",
                        action = { Button(onClick = onOpenPreferences) { Text("Scegli interessi") } },
                    )
                }
                state.loading && state.articles.isEmpty() -> item {
                    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Claude sta cercando ${prefs.articlesPerRefresh} notizie e leggendo le fonti.\n" +
                                "Può richiedere qualche minuto: puoi anche uscire dall'app.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                articles.isEmpty() && !state.loading -> item {
                    EmptyState(
                        icon = Icons.Outlined.Refresh,
                        title = if (!filtering) "Nessuna notizia" else "Nessun risultato",
                        message = if (!filtering) "Trascina verso il basso o tocca Aggiorna." else "Prova un altro filtro.",
                    )
                }
                else -> itemsIndexed(articles, key = { _, a -> a.id }) { index, article ->
                    ArticleCard(
                        article = article,
                        onClick = { onOpenArticle(article) },
                        rank = if (feed == Feed.TOP && !filtering) index + 1 else null,
                        highlighted = index == 0 && !filtering,
                        saved = saved.firstOrNull { it.article.id == article.id },
                        followedTags = prefs.followedTags,
                    )
                }
            }
            if (articles.isNotEmpty() && !filtering && !(state.loading && !state.loadingMore)) {
                item(key = "load_more") {
                    LoadMoreFooter(loading = state.loadingMore, error = state.error, onClick = { vm.loadMore(feed) })
                }
            }
        }
    }
}

@Composable
private fun LoadMoreFooter(loading: Boolean, error: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                "Claude sta cercando altre notizie…\nPuoi anche uscire dall'app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
            }
            OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.ExpandMore, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Carica altre notizie")
            }
        }
    }
}

private fun clock(millis: Long): String =
    java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        .format(java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()))

@Composable
private fun NoticeBanner(message: String, onDismiss: () -> Unit, action: Pair<String, () -> Unit>? = null) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Schedule, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(message, color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 14.sp)
                action?.let { (label, onClick) ->
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.FilledTonalButton(onClick = onClick) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label)
                    }
                }
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Chiudi", tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Medium, fontSize = 14.sp)
        }
    }
}
