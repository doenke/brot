package de.kanonenwiese.brot

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.kanonenwiese.brot.alarm.Alarms
import de.kanonenwiese.brot.ui.BakeScreen
import de.kanonenwiese.brot.ui.ImportScreen
import de.kanonenwiese.brot.ui.StarterScreen
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import de.kanonenwiese.brot.ui.PlanEditorScreen
import de.kanonenwiese.brot.ui.PlanningScreen
import de.kanonenwiese.brot.ui.RecipeListScreen
import de.kanonenwiese.brot.ui.RecipeScreen
import de.kanonenwiese.brot.ui.SettingsScreen
import de.kanonenwiese.brot.ui.theme.BrotTheme
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object SettingsRoute
@Serializable data class RecipeRoute(val slug: String)
@Serializable data class PlanEditorRoute(val slug: String)
@Serializable data class PlanningRoute(val slug: String)
@Serializable data class BakeRoute(val id: String)
@Serializable data class ImportRoute(val link: String)
@Serializable data class StarterRoute(val id: String? = null)

class MainActivity : ComponentActivity() {
    private var openBake by mutableStateOf<String?>(null)
    private var openLink by mutableStateOf<String?>(null)
    private var openStarter by mutableStateOf<String?>(null)

    override fun onResume() {
        super.onResume()
        // Opening the app silences a ringing alarm; the notification and its buttons stay.
        de.kanonenwiese.brot.alarm.RingService.stop(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    /** From a notification (extra "bake") or a share link (https://…/brot/teilen/#… or brot://teilen#…). */
    private fun read(intent: Intent) {
        openBake = intent.getStringExtra(Alarms.EXTRA_BAKE)
        openStarter = intent.getStringExtra(de.kanonenwiese.brot.alarm.StarterAlarms.EXTRA_STARTER)
        openLink = intent.dataString?.takeIf { intent.action == Intent.ACTION_VIEW }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) read(intent)
        // Dark bar on top (like the header card), light content below.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            BrotTheme {
                val nav = rememberNavController()
                // Opened from a notification: show that bake.
                val open = openBake
                LaunchedEffect(open) {
                    if (open != null) {
                        nav.navigate(BakeRoute(open)) { popUpTo<HomeRoute>() }
                        openBake = null
                    }
                }
                val starter = openStarter
                LaunchedEffect(starter) {
                    if (starter != null) {
                        nav.navigate(StarterRoute(starter)) { popUpTo<HomeRoute>() }
                        openStarter = null
                    }
                }
                val link = openLink
                LaunchedEffect(link) {
                    if (link != null) {
                        nav.navigate(ImportRoute(link))
                        openLink = null
                    }
                }
                NavHost(nav, startDestination = HomeRoute) {
                    composable<HomeRoute> {
                        RecipeListScreen(
                            onSettings = { nav.navigate(SettingsRoute) },
                            onRecipe = { nav.navigate(RecipeRoute(it)) },
                            onBake = { nav.navigate(BakeRoute(it)) },
                            onStarter = { nav.navigate(StarterRoute(it)) },
                        )
                    }
                    composable<StarterRoute> {
                        StarterScreen(it.toRoute<StarterRoute>().id, onBack = { if (!nav.popBackStack()) finish() })
                    }
                    composable<SettingsRoute> { SettingsScreen(onBack = { nav.popBackStack() }) }
                    composable<RecipeRoute> {
                        val slug = it.toRoute<RecipeRoute>().slug
                        RecipeScreen(
                            slug,
                            onBack = { nav.popBackStack() },
                            onEditPlan = { nav.navigate(PlanEditorRoute(slug)) },
                            onPlan = { nav.navigate(PlanningRoute(slug)) },
                        )
                    }
                    composable<PlanningRoute> {
                        PlanningScreen(
                            it.toRoute<PlanningRoute>().slug,
                            onBack = { nav.popBackStack() },
                            onStarted = { id -> nav.navigate(BakeRoute(id)) { popUpTo<HomeRoute>() } },
                        )
                    }
                    composable<ImportRoute> {
                        ImportScreen(
                            it.toRoute<ImportRoute>().link,
                            onBack = { if (!nav.popBackStack()) finish() },
                            onImported = { id -> nav.navigate(BakeRoute(id)) { popUpTo<HomeRoute>() } },
                        )
                    }
                    composable<BakeRoute> {
                        BakeScreen(it.toRoute<BakeRoute>().id, onBack = { if (!nav.popBackStack()) finish() })
                    }
                    composable<PlanEditorRoute> {
                        PlanEditorScreen(it.toRoute<PlanEditorRoute>().slug, onDone = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}
