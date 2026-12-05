package com.newsjournal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.IconButton
import com.newsjournal.app.data.formatEventTime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.SavedKind
import com.newsjournal.app.ui.AppViewModel
import com.newsjournal.app.ui.components.ArticleCard
import com.newsjournal.app.ui.components.EmptyState
import com.newsjournal.app.ui.components.ScreenHeader

private data class SavedSection(val kind: SavedKind, val label: String, val icon: ImageVector)

private val SECTIONS = listOf(
    SavedSection(SavedKind.LATER, "Dopo", Icons.Outlined.Layers),
    SavedSection(SavedKind.BOOKMARK, "Segnalibri", Icons.Outlined.BookmarkBorder),
    SavedSection(SavedKind.FAVORITE, "Preferiti", Icons.Outlined.FavoriteBorder),
)

@Composable
fun SavedScreen(vm: AppViewModel, onOpenArticle: (Article) -> Unit) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(SavedKind.LATER) }

    val items = saved.filter {
        when (selected) {
            SavedKind.LATER -> it.later
            SavedKind.BOOKMARK -> it.bookmark
            SavedKind.FAVORITE -> it.favorite
        }
    }

    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val upcoming = reminders.filter { it.triggerAtMillis > System.currentTimeMillis() - 3600_000L }.sortedBy { it.triggerAtMillis }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        item { ScreenHeader("Salvati", "Le notizie che hai messo da parte") }
        if (upcoming.isNotEmpty()) {
            item {
                Text(
                    "Promemoria",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp),
                )
            }
            items(upcoming, key = { "r_" + it.id }) { r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .clickable { onOpenArticle(r.article) }
                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.event.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2)
                        Text(
                            formatEventTime(r.event).replaceFirstChar { it.uppercase() },
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.primary,
                        )
                        Text("Avviso ${r.label.lowercase()} · ${formatMillis(r.triggerAtMillis)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.cancelReminder(r) }) { Icon(Icons.Outlined.Close, "Annulla promemoria") }
                }
            }
        }
        item {
            // Elenco in stile sidebar "Saved" degli screenshot
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                SECTIONS.forEach { s ->
                    val count = saved.count {
                        when (s.kind) {
                            SavedKind.LATER -> it.later
                            SavedKind.BOOKMARK -> it.bookmark
                            SavedKind.FAVORITE -> it.favorite
                        }
                    }
                    val isSel = s.kind == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.background)
                            .clickable { selected = s.kind }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(s.icon, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(14.dp))
                        Text(s.label, fontSize = 17.sp, fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("$count", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            }
        }
        if (items.isEmpty()) {
            item {
                EmptyState(
                    icon = SECTIONS.first { it.kind == selected }.icon,
                    title = "Ancora niente qui",
                    message = "Apri una notizia e usa le icone in alto per salvarla.",
                )
            }
        } else {
            items(items, key = { it.article.id }) { s ->
                ArticleCard(article = s.article, onClick = { onOpenArticle(s.article) }, saved = s)
            }
        }
    }
}
