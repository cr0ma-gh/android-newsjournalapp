# News Journal — notizie scelte da Claude

App Android (Kotlin + Jetpack Compose) che usa **Claude** per cercare le notizie sul web,
sceglierle e riassumerle. Lo stile si ispira a Reeder: carta calda, tipografia in grassetto,
icone delle fonti, accento ruggine.

## Sezioni

| Scheda | Cosa fa |
|---|---|
| **In evidenza** | Le ~12 notizie più importanti delle ultime 24-36 ore (mondo + il tuo paese), ordinate per importanza da Claude, con indicatore "Notizia chiave". |
| **Per te** | Notizie scelte in base alle tue preferenze: argomenti, parole chiave (corrispondenza *qualsiasi* / *tutte*), argomenti da escludere, paese. |
| **Salvati** | *Dopo*, *Segnalibri*, *Preferiti* — come la sezione "Saved" di Reeder. |
| **Preferenze** | Interessi, API key di Claude e scelta del modello. |

Aprendo una notizia trovi: riassunto, punti chiave, "Perché è importante", link all'articolo
originale, condivisione, e **Approfondisci**: Claude legge l'articolo completo (web fetch) e
altre fonti e ti scrive contesto, punti di vista e cosa aspettarsi.

## Come funziona il collegamento a Claude

`app/src/main/java/com/newsjournal/app/data/ClaudeNewsService.kt` usa l'SDK Java ufficiale
di Anthropic (`com.anthropic:anthropic-java`) con:

- modello `claude-opus-5-5` (o `claude-sonnet-5-5`, selezionabile nelle Preferenze);
- tool server-side **web search** (`web_search_20260318`) per trovare notizie reali e attuali,
  più **web fetch** per l'approfondimento;
- `effort: medium`, gestione di `pause_turn` (ricerche lunghe) e dello stop `refusal`;
- fallback server-side (`fallbacks: "default"`, beta `server-side-fallback-2026-07-01`):
  se un classificatore rifiuta la richiesta, il server riprova su un altro modello;
- output in JSON (titolo, riassunto, punti chiave, fonte, URL, data, categoria, importanza 1-5).

Le notizie vengono salvate in cache sul dispositivo: all'apertura vedi subito l'ultimo
aggiornamento, e l'app ricarica da sola se sono passate più di 3 ore. Trascina in basso per
aggiornare.

## Requisiti

- Una **API key di Claude** (da [console.anthropic.com](https://console.anthropic.com/settings/keys)).
  L'abbonamento a claude.ai non include l'accesso API: serve un account Console con credito.
  La chiave si inserisce nell'app (Preferenze → Claude) e resta solo sul telefono.
- La ricerca web deve essere abilitata per la tua organizzazione nella Console.
- Ogni aggiornamento fa fino a 8 ricerche web e legge molti risultati: può costare alcune
  decine di centesimi con Opus 5.5 (Sonnet 5.5 costa circa la metà per token). Controlla i
  consumi nella Console.

## Compilare e installare

Serve Android Studio (o JDK 17+ e Android SDK 35).

```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Oppure apri la cartella in Android Studio e premi *Run*.

Screenshot di verifica (Robolectric + Roborazzi, nessuna chiamata a Claude):

```bash
./gradlew :app:recordRoborazziDebug   # immagini in screenshots/
```

## Struttura

```
app/src/main/java/com/newsjournal/app/
├── MainActivity.kt              navigazione a schede
├── data/
│   ├── ClaudeNewsService.kt     chiamate a Claude (web search, prompt, parsing)
│   ├── Models.kt                Article, UserPrefs, modelli disponibili
│   ├── SettingsRepository.kt    preferenze (DataStore)
│   └── NewsStore.kt             cache delle sezioni + articoli salvati
└── ui/
    ├── AppViewModel.kt
    ├── theme/Theme.kt           palette e tipografia
    ├── components/              card articolo, icone fonte, gruppi
    └── screens/                 In evidenza / Per te, Articolo, Salvati, Preferenze
```
