package de.kanonenwiese.brot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.kanonenwiese.brot.data.Settings
import de.kanonenwiese.brot.data.SettingsRepository
import de.kanonenwiese.brot.ui.theme.BrotColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onSettings: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { SettingsRepository(context.applicationContext) }
    val settings by repo.settings.collectAsState(initial = null)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Brot-Timer") },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Einstellungen") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrotColors.Dark,
                    titleContentColor = BrotColors.Ground,
                    actionIconContentColor = BrotColors.Ground,
                ),
            )
        },
    ) { padding ->
        ContentColumn(Modifier.padding(padding)) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Was backen wir?", style = MaterialTheme.typography.headlineLarge)
                val s: Settings? = settings
                if (s != null && !s.mealieConfigured) {
                    Text(
                        "Verbinde zuerst dein Mealie, dann erscheinen hier deine Brotrezepte.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onSettings) { Text("Mealie verbinden") }
                } else {
                    Text(
                        "Hier erscheinen bald deine Brotrezepte aus Mealie und die laufenden Backvorgänge.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
