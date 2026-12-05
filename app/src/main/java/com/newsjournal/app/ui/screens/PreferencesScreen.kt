package com.newsjournal.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newsjournal.app.data.ClaudeModels
import com.newsjournal.app.data.UserPrefs
import com.newsjournal.app.data.DEFAULT_TOPICS
import com.newsjournal.app.ui.AppViewModel
import com.newsjournal.app.ui.Feed
import com.newsjournal.app.ui.components.GroupCard
import com.newsjournal.app.ui.components.ScreenHeader
import com.newsjournal.app.ui.components.SectionTitle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreferencesScreen(vm: AppViewModel, onDone: () -> Unit) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 32.dp),
    ) {
        ScreenHeader("Preferenze", "Personalizza la sezione Per te")

        // --- Argomenti
        SectionTitle("Argomenti")
        FlowRow(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (DEFAULT_TOPICS + prefs.topics.filter { it !in DEFAULT_TOPICS }).forEach { topic ->
                val selected = topic in prefs.topics
                FilterChip(
                    selected = selected,
                    onClick = {
                        vm.updatePrefs { p -> p.copy(topics = if (selected) p.topics - topic else p.topics + topic) }
                    },
                    label = { Text(topic) },
                    leadingIcon = if (selected) { { Icon(Icons.Outlined.Check, null, Modifier.size(16.dp)) } } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                )
            }
        }

        // --- Parole chiave (stile "Includes" dello screenshot)
        Spacer(Modifier.height(12.dp))
        SectionTitle("Includi")
        GroupCard {
            prefs.keywords.forEach { kw ->
                KeywordRow(Icons.Outlined.Search, kw, onRemove = {
                    vm.updatePrefs { p -> p.copy(keywords = p.keywords - kw) }
                })
                HorizontalDivider(Modifier.padding(start = 48.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            AddKeywordField("Aggiungi parola chiave (es. Ferrari, IA)") { kw ->
                vm.updatePrefs { p -> if (kw in p.keywords) p else p.copy(keywords = p.keywords + kw) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("CORRISPONDENZA", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                val segColors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !prefs.matchAllKeywords,
                        onClick = { vm.updatePrefs { it.copy(matchAllKeywords = false) } },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        colors = segColors,
                    ) { Text("Qualsiasi parola") }
                    SegmentedButton(
                        selected = prefs.matchAllKeywords,
                        onClick = { vm.updatePrefs { it.copy(matchAllKeywords = true) } },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        colors = segColors,
                    ) { Text("Tutte le parole") }
                }
            }
        }

        // --- Tag seguiti
        Spacer(Modifier.height(12.dp))
        SectionTitle("Tag seguiti")
        GroupCard {
            prefs.followedTags.forEach { tag ->
                KeywordRow(Icons.Outlined.Tag, tag, onRemove = { vm.unfollowTag(tag) })
                HorizontalDivider(Modifier.padding(start = 48.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            AddKeywordField("Segui un tag (es. Unione Europea)") { tag -> vm.followTag(tag) }
        }
        Text(
            "Puoi seguire un tag anche toccandolo nella pagina di una notizia.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )

        // --- Esclusioni
        Spacer(Modifier.height(12.dp))
        SectionTitle("Escludi")
        GroupCard {
            prefs.excluded.forEach { kw ->
                KeywordRow(Icons.Outlined.Block, kw, onRemove = {
                    vm.updatePrefs { p -> p.copy(excluded = p.excluded - kw) }
                })
                HorizontalDivider(Modifier.padding(start = 48.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            AddKeywordField("Argomento da evitare (es. gossip)") { kw ->
                vm.updatePrefs { p -> if (kw in p.excluded) p else p.copy(excluded = p.excluded + kw) }
            }
        }

        // --- Regione
        Spacer(Modifier.height(12.dp))
        SectionTitle("Regione")
        GroupCard {
            InlineTextSetting(
                label = "PAESE DI RIFERIMENTO",
                value = prefs.region,
                onSave = { v -> vm.updatePrefs { it.copy(region = v.ifBlank { "Italia" }) } },
            )
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { vm.refresh(Feed.FOR_YOU); onDone() },
            enabled = prefs.hasInterests && prefs.apiKey.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) { Text("Aggiorna le notizie Per te") }

        // --- Quantità di notizie
        Spacer(Modifier.height(24.dp))
        SectionTitle("Notizie per aggiornamento")
        GroupCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    "NUMERO MASSIMO A OGNI AGGIORNAMENTO",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserPrefs.ARTICLE_OPTIONS.forEach { n ->
                        val selected = prefs.articlesPerRefresh == n
                        FilterChip(
                            selected = selected,
                            onClick = { vm.updatePrefs { it.copy(articlesPerRefresh = n) } },
                            label = { Text("$n") },
                            leadingIcon = if (selected) { { Icon(Icons.Outlined.Check, null, Modifier.size(16.dp)) } } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Vale per In evidenza, Per te e \"Carica altre notizie\". Più notizie richiedono più ricerche: " +
                        "l'aggiornamento è più lento e consuma più credito API.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // --- Claude
        Spacer(Modifier.height(24.dp))
        SectionTitle("Claude")
        GroupCard {
            ApiKeySetting(prefs.apiKey) { key -> vm.updatePrefs { it.copy(apiKey = key) } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(
                    "MODELLO",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                ClaudeModels.ALL.forEach { (id, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.updatePrefs { it.copy(model = id) } }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = prefs.model == id, onClick = { vm.updatePrefs { it.copy(model = id) } })
                        Text(label, fontSize = 15.sp)
                    }
                }
            }
        }
        TextButton(
            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/settings/keys"))) },
            modifier = Modifier.padding(horizontal = 12.dp),
        ) { Text("Ottieni una API key su console.anthropic.com") }
        Text(
            "La chiave resta salvata solo su questo dispositivo. Le notizie vengono cercate sul web da Claude: " +
                "ogni aggiornamento consuma crediti API.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

@Composable
private fun KeywordRow(icon: ImageVector, text: String, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        IconButton(onClick = onRemove) {
            Icon(Icons.Outlined.RemoveCircleOutline, "Rimuovi", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun AddKeywordField(placeholder: String, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val submit = {
        text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach(onAdd)
        text = ""
    }
    TextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text(placeholder) },
        singleLine = true,
        trailingIcon = {
            IconButton(onClick = submit, enabled = text.isNotBlank()) {
                Icon(Icons.Outlined.AddCircleOutline, "Aggiungi", tint = MaterialTheme.colorScheme.primary)
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        colors = transparentFieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun InlineTextSetting(label: String, value: String, onSave: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                colors = transparentFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave(text.trim()) }),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onSave(text.trim()) }, enabled = text.trim() != value) { Text("Salva") }
        }
    }
}

@Composable
private fun ApiKeySetting(current: String, onSave: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    var visible by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(current) { saved = false }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("API KEY DI CLAUDE", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; saved = false },
            placeholder = { Text("sk-ant-…") },
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Mostra")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    saved -> "Salvata ✓"
                    current.isNotBlank() -> "Claude è collegato"
                    else -> "Non collegato"
                },
                fontSize = 13.sp,
                color = if (current.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onSave(text.trim()); saved = true }, enabled = text.trim() != current) { Text("Salva") }
        }
    }
}

@Composable
private fun transparentFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)
