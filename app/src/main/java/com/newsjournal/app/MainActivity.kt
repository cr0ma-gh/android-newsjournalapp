package com.newsjournal.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.newsjournal.app.data.ReminderScheduler
import com.newsjournal.app.ui.AppViewModel
import com.newsjournal.app.ui.Feed
import com.newsjournal.app.ui.screens.ArticleScreen
import com.newsjournal.app.ui.screens.FeedScreen
import com.newsjournal.app.ui.screens.PreferencesScreen
import com.newsjournal.app.ui.screens.SavedScreen
import com.newsjournal.app.ui.theme.NewsJournalTheme

class MainActivity : ComponentActivity() {
    /** Articolo da aprire quando si tocca la notifica di un promemoria. */
    private val openArticle = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openArticle.value = intent?.getStringExtra(ReminderScheduler.EXTRA_ARTICLE_ID)
        setContent {
            NewsJournalTheme {
                NewsJournalApp(openArticleId = openArticle.value, onArticleOpened = { openArticle.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(ReminderScheduler.EXTRA_ARTICLE_ID)?.let { openArticle.value = it }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val TABS = listOf(
    Tab("top", "In evidenza", Icons.Outlined.Bolt, Icons.Filled.Bolt),
    Tab("foryou", "Per te", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    Tab("saved", "Salvati", Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks),
    Tab("prefs", "Preferenze", Icons.Outlined.Tune, Icons.Filled.Tune),
)

@Composable
fun NewsJournalApp(openArticleId: String? = null, onArticleOpened: () -> Unit = {}) {
    val vm: AppViewModel = viewModel()
    val nav = rememberNavController()
    // Al ritorno nell'app: nuova edizione di "In evidenza" se è cambiato il giorno
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) { vm.autoRefresh() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = TABS.any { it.route == route }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    TABS.forEach { tab ->
                        val selected = route == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val openArticle = { id: String -> nav.navigate("article/$id") }
        NavHost(
            navController = nav,
            startDestination = "top",
            modifier = if (showBar) Modifier.padding(padding) else Modifier,
        ) {
            composable("top") {
                FeedScreen(vm, Feed.TOP, onOpenArticle = { openArticle(it.id) }, onOpenPreferences = { nav.switchTab("prefs") })
            }
            composable("foryou") {
                FeedScreen(vm, Feed.FOR_YOU, onOpenArticle = { openArticle(it.id) }, onOpenPreferences = { nav.switchTab("prefs") })
            }
            composable("saved") {
                SavedScreen(vm, onOpenArticle = { openArticle(it.id) })
            }
            composable("prefs") {
                PreferencesScreen(vm, onDone = { nav.switchTab("foryou") })
            }
            composable(
                "article/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                ArticleScreen(vm, entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
            }
        }
        // Dopo NavHost, così il grafo di navigazione è già impostato.
        LaunchedEffect(openArticleId) {
            if (openArticleId != null) {
                nav.navigate("article/$openArticleId") { launchSingleTop = true }
                onArticleOpened()
            }
        }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
