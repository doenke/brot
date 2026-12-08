package de.kanonenwiese.brot

import android.os.Bundle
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark bar on top (like the header card), light content below.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            BrotTheme {
                val nav = rememberNavController()
                NavHost(nav, startDestination = HomeRoute) {
                    composable<HomeRoute> {
                        RecipeListScreen(
                            onSettings = { nav.navigate(SettingsRoute) },
                            onRecipe = { nav.navigate(RecipeRoute(it)) },
                        )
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
                        PlanningScreen(it.toRoute<PlanningRoute>().slug, onBack = { nav.popBackStack() })
                    }
                    composable<PlanEditorRoute> {
                        PlanEditorScreen(it.toRoute<PlanEditorRoute>().slug, onDone = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}
