package com.newsjournal.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.newsjournal.app.data.Article
import com.newsjournal.app.data.ArticleEvent
import com.newsjournal.app.data.Reminder
import com.newsjournal.app.data.ReminderScheduler
import com.newsjournal.app.data.formatEventTime
import com.newsjournal.app.ui.ChatState
import com.newsjournal.app.ui.EventsState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SectionTitle(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

/** Tag dell'articolo: toccandone uno lo segui (o smetti di seguirlo) per i prossimi aggiornamenti di "Per te". */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TagsSection(tags: List<String>, followed: List<String>, onToggle: (String) -> Unit) {
    SectionTitle(Icons.Outlined.Tag, "Tag")
    Spacer(Modifier.height(4.dp))
    Text(
        "Tocca un tag per seguirlo: nei prossimi aggiornamenti di Per te Claude cercherà altre notizie su quel tema.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(8.dp))
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { tag ->
            val isFollowed = followed.any { it.equals(tag, ignoreCase = true) }
            androidx.compose.material3.FilterChip(
                selected = isFollowed,
                onClick = { onToggle(tag) },
                label = { Text("#$tag") },
                leadingIcon = {
                    Icon(
                        if (isFollowed) Icons.Outlined.Check else Icons.Outlined.Add,
                        contentDescription = if (isFollowed) "Smetti di seguire" else "Segui",
                        modifier = Modifier.size(16.dp),
                    )
                },
                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        }
    }
}

private val SUGGESTIONS = listOf(
    "Spiegamelo in parole semplici",
    "Quali sono le conseguenze?",
    "Cosa è successo prima?",
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ChatSection(
    state: ChatState?,
    onAsk: (String) -> Unit,
    onRetry: () -> Unit,
    onClear: () -> Unit,
) {
    val chat = state ?: ChatState()
    var input by rememberSaveable { mutableStateOf("") }
    val send = {
        if (input.isNotBlank() && !chat.loading) {
            onAsk(input)
            input = ""
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) { SectionTitle(Icons.Outlined.QuestionAnswer, "Chiedi a Claude") }
        if (chat.messages.isNotEmpty() && !chat.loading) {
            TextButton(onClick = onClear) { Text("Cancella") }
        }
    }
    Spacer(Modifier.height(8.dp))
    if (chat.messages.isEmpty()) {
        Text(
            "Fai una domanda su questa notizia: Claude risponde partendo dall'articolo e, se serve, cerca altre fonti.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SUGGESTIONS.forEach { s ->
                OutlinedButton(onClick = { onAsk(s) }, enabled = !chat.loading) { Text(s, fontSize = 14.sp) }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chat.messages.forEach { m -> Bubble(m.text, fromUser = m.fromUser) }
    }
    when {
        chat.loading -> {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Claude sta rispondendo…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        chat.error != null -> {
            Spacer(Modifier.height(8.dp))
            Text(chat.error, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
            if (chat.pendingQuestion) TextButton(onClick = onRetry) { Text("Riprova") }
        }
    }
    Spacer(Modifier.height(10.dp))
    // Quando si apre la tastiera, porta il campo (e l'ultima risposta sopra) nella parte visibile.
    val bringIntoView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(focused, imeVisible, chat.messages.size, chat.loading) {
        if (focused && imeVisible) {
            delay(150) // attende che il ridimensionamento per la tastiera sia completato
            bringIntoView.bringIntoView()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.bringIntoViewRequester(bringIntoView).padding(bottom = 8.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text("Scrivi una domanda…") },
            modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
            shape = RoundedCornerShape(24.dp),
            maxLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(onClick = send, enabled = input.isNotBlank() && !chat.loading) {
            Icon(Icons.AutoMirrored.Filled.Send, "Invia")
        }
    }
}

@Composable
private fun Bubble(text: String, fromUser: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp, topEnd = 16.dp,
                bottomStart = if (fromUser) 16.dp else 4.dp,
                bottomEnd = if (fromUser) 4.dp else 16.dp,
            ),
            color = if (fromUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Text(
                text,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                color = if (fromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
fun EventsSection(
    article: Article,
    state: EventsState?,
    reminders: List<Reminder>,
    onFind: () -> Unit,
    onSetReminder: (ArticleEvent, Long, String) -> Unit,
    onCancelReminder: (Reminder) -> Unit,
) {
    val context = LocalContext.current
    var dialogFor by remember { mutableStateOf<ArticleEvent?>(null) }

    SectionTitle(Icons.Outlined.Event, "Eventi e date")
    Spacer(Modifier.height(8.dp))
    val events = state?.events
    when {
        state?.loading == true -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text("Claude sta cercando eventi e scadenze citati…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        events == null -> {
            state?.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
            }
            Text(
                "Claude individua eventi futuri citati nella notizia (udienze, votazioni, uscite, scadenze…) così puoi impostare un promemoria.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = onFind) { Text("Trova eventi") }
        }
        events.isEmpty() -> {
            Text("Nessun evento futuro con una data precisa in questa notizia.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            TextButton(onClick = onFind) { Text("Cerca di nuovo") }
        }
        else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp) }
            events.forEach { e ->
                EventCard(
                    event = e,
                    reminder = reminders.firstOrNull { it.id == e.id },
                    onReminder = { dialogFor = e },
                    onCalendar = { addToCalendar(context, article, e) },
                    onCancel = onCancelReminder,
                )
            }
        }
    }

    dialogFor?.let { e ->
        ReminderDialog(
            event = e,
            onDismiss = { dialogFor = null },
            onPick = { at, label ->
                dialogFor = null
                onSetReminder(e, at, label)
                val hint = if (ReminderScheduler.canScheduleExact(context)) "" else " (orario approssimativo)"
                Toast.makeText(context, "Promemoria impostato: $label$hint", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun EventCard(
    event: ArticleEvent,
    reminder: Reminder?,
    onReminder: () -> Unit,
    onCalendar: () -> Unit,
    onCancel: (Reminder) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(event.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                formatEventTime(event).replaceFirstChar { it.uppercase() },
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (event.location.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(Icons.Outlined.Place, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text(event.location, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
            }
            if (event.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(event.description, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            if (reminder != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Promemoria: ${formatMillis(reminder.triggerAtMillis)}",
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onCancel(reminder) }) { Text("Annulla") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onReminder) {
                    Icon(Icons.Outlined.NotificationsNone, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (reminder == null) "Promemoria" else "Cambia")
                }
                OutlinedButton(onClick = onCalendar) {
                    Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Calendario")
                }
            }
        }
    }
}

private data class ReminderOption(val label: String, val offsetMillis: Long)

private val OPTIONS = listOf(
    ReminderOption("1 giorno prima", 24 * 3600_000L),
    ReminderOption("3 ore prima", 3 * 3600_000L),
    ReminderOption("1 ora prima", 3600_000L),
    ReminderOption("All'inizio", 0L),
)

@Composable
private fun ReminderDialog(event: ArticleEvent, onDismiss: () -> Unit, onPick: (Long, String) -> Unit) {
    val context = LocalContext.current
    val start = event.startInstant()?.toEpochMilli()
    var pending by remember { mutableStateOf<ReminderOption?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val opt = pending ?: return@rememberLauncherForActivityResult
        if (!granted) Toast.makeText(context, "Senza il permesso per le notifiche il promemoria non sarà visibile", Toast.LENGTH_LONG).show()
        if (start != null) onPick(start - opt.offsetMillis, opt.label)
    }
    val needsPermission = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    val exact = remember { ReminderScheduler.canScheduleExact(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quando vuoi il promemoria?") },
        text = {
            Column {
                Text(event.title, fontWeight = FontWeight.SemiBold)
                Text(formatEventTime(event), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                val now = System.currentTimeMillis()
                OPTIONS.forEach { opt ->
                    val at = start?.minus(opt.offsetMillis)
                    val enabled = at != null && at > now
                    TextButton(
                        onClick = {
                            if (needsPermission) {
                                pending = opt
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onPick(at!!, opt.label)
                            }
                        },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(opt.label, modifier = Modifier.weight(1f))
                        if (at != null) Text(formatMillis(at), fontSize = 13.sp)
                    }
                }
                if (!exact && Build.VERSION.SDK_INT >= 31) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Gli allarmi esatti non sono consentiti: il promemoria potrebbe arrivare con qualche minuto di ritardo.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${context.packageName}")),
                            )
                        }
                    }) { Text("Consenti orari esatti") }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

private val MILLIS_FMT = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.ITALIAN)

fun formatMillis(millis: Long): String =
    MILLIS_FMT.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private fun addToCalendar(context: android.content.Context, article: Article, e: ArticleEvent) {
    val start = e.startInstant()?.toEpochMilli() ?: return
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, e.title)
        putExtra(CalendarContract.Events.EVENT_LOCATION, e.location)
        putExtra(CalendarContract.Events.DESCRIPTION, listOf(e.description, article.title, article.url).filter { it.isNotBlank() }.joinToString("\n"))
        if (e.allDay) {
            val day = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).toLocalDate()
            val utcStart = day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, utcStart)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, utcStart + 24 * 3600_000L)
        } else {
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 3600_000L)
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Nessuna app calendario disponibile", Toast.LENGTH_SHORT).show()
    }
}
