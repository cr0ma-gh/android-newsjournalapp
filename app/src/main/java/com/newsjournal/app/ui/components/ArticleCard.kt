package com.newsjournal.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.SavedArticle
import com.newsjournal.app.ui.theme.Bolt

/**
 * Riga di articolo in stile lista Reeder: icona fonte, nome fonte + tempo, sottotitolo,
 * titolo in grassetto e anteprima del riassunto.
 */
@Composable
fun ArticleCard(
    article: Article,
    onClick: () -> Unit,
    rank: Int? = null,
    highlighted: Boolean = false,
    saved: SavedArticle? = null,
    followedTags: List<String> = emptyList(),
) {
    val content: @Composable () -> Unit = {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            SourceIcon(article)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        article.source.ifBlank { article.domain },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val ago = timeAgo(article.publishedAt)
                    if (ago.isNotEmpty()) {
                        Text(ago, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val subtitle = buildList {
                    if (rank != null) add("#$rank")
                    if (article.category.isNotBlank()) add(article.category)
                    addAll(article.matchedInterests.filterNot { it.equals(article.category, ignoreCase = true) }.take(2))
                }.joinToString(" · ")
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    article.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 23.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (article.importance >= 4 && rank != null) {
                    Spacer(Modifier.height(6.dp))
                    ImportanceMeter(article.importance)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    article.summary,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (article.tags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    TagLine(article.tags, followedTags)
                }
                if (saved != null && !saved.isEmpty) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (saved.later) IconLabel(Icons.Outlined.Layers, "Dopo")
                        if (saved.bookmark) IconLabel(Icons.Outlined.Bookmark, "Segnalibro")
                        if (saved.favorite) IconLabel(Icons.Outlined.Favorite, "Preferito")
                    }
                }
            }
        }
    }

    if (highlighted) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clickable(onClick = onClick),
        ) { content() }
    } else {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp)) {
            content()
            HorizontalDivider(Modifier.padding(start = 62.dp, end = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** Tag in forma compatta "#tag", con quelli seguiti evidenziati. */
@Composable
fun TagLine(tags: List<String>, followed: List<String>) {
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val text = androidx.compose.ui.text.buildAnnotatedString {
        tags.forEachIndexed { i, tag ->
            if (i > 0) append("  ")
            val isFollowed = followed.any { it.equals(tag, ignoreCase = true) }
            pushStyle(
                androidx.compose.ui.text.SpanStyle(
                    color = if (isFollowed) primary else muted,
                    fontWeight = if (isFollowed) FontWeight.Bold else FontWeight.Medium,
                ),
            )
            append("#" + tag.replace(" ", "\u00A0"))
            pop()
        }
    }
    Text(text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
fun ImportanceMeter(importance: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(5) { i ->
            Surface(
                shape = CircleShape,
                color = if (i < importance) Bolt else MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(width = 14.dp, height = 4.dp),
            ) {}
        }
        Spacer(Modifier.width(6.dp))
        Text(
            if (importance >= 5) "Notizia chiave" else "Molto importante",
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Bolt,
        )
    }
}
