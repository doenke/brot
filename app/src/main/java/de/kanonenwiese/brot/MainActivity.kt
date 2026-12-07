package de.kanonenwiese.brot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import de.kanonenwiese.brot.ui.HomeScreen
import de.kanonenwiese.brot.ui.SettingsScreen
import de.kanonenwiese.brot.ui.theme.BrotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark bar on top (like the header card), light content below.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            BrotTheme {
                var screen by rememberSaveable { mutableStateOf("home") }
                BackHandler(enabled = screen != "home") { screen = "home" }
                when (screen) {
                    "settings" -> SettingsScreen(onBack = { screen = "home" })
                    else -> HomeScreen(onSettings = { screen = "settings" })
                }
            }
        }
    }
}
