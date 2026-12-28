package de.kanonenwiese.brot.alarm

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import de.kanonenwiese.brot.ui.theme.Bricolage
import de.kanonenwiese.brot.ui.theme.BrotColors
import de.kanonenwiese.brot.ui.theme.BrotTheme
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

/** What the full-screen alarm shows: the notification's text and buttons. */
data class AlarmContent(
    val title: String,
    val text: String,
    /** Extra lines, e.g. the ingredients of the step. */
    val lines: List<String> = emptyList(),
    val actions: List<Pair<String, PendingIntent>> = emptyList(),
)

/**
 * Full-screen alarm over the lock screen (like an alarm clock app), opened through the notification's
 * full-screen intent when the phone is locked or the screen is off. Large buttons for floury fingers.
 */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        show(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
    }

    private fun show(intent: Intent) {
        val content = read(intent)
        if (content == null) {
            finish()
            return
        }
        setContent {
            BrotTheme {
                // Close when the ringing ends elsewhere (button in the notification, timeout).
                LaunchedEffect(Unit) {
                    RingService.ringing.drop(1).first { !it }
                    finish()
                }
                AlarmScreen(content, onAction = { pi ->
                    RingService.stop(this)
                    runCatching { pi?.send() }
                    finish()
                })
            }
        }
    }

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_LINES = "lines"
        private const val EXTRA_LABELS = "labels"
        private const val EXTRA_INTENTS = "intents"

        /** Lets the notification open this screen when the phone is locked. */
        fun attach(context: Context, b: NotificationCompat.Builder, requestCode: Int, content: AlarmContent) {
            val intent = Intent(context, AlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_TITLE, content.title)
                .putExtra(EXTRA_TEXT, content.text)
                .putStringArrayListExtra(EXTRA_LINES, ArrayList(content.lines))
                .putStringArrayListExtra(EXTRA_LABELS, ArrayList(content.actions.map { it.first }))
                .putParcelableArrayListExtra(EXTRA_INTENTS, ArrayList(content.actions.map { it.second }))
            val pi = PendingIntent.getActivity(
                context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.setFullScreenIntent(pi, true)
        }

        private fun read(intent: Intent): AlarmContent? {
            val title = intent.getStringExtra(EXTRA_TITLE) ?: return null
            val labels = intent.getStringArrayListExtra(EXTRA_LABELS).orEmpty()
            @Suppress("DEPRECATION")
            val intents = intent.getParcelableArrayListExtra<PendingIntent>(EXTRA_INTENTS).orEmpty()
            return AlarmContent(
                title,
                intent.getStringExtra(EXTRA_TEXT).orEmpty(),
                intent.getStringArrayListExtra(EXTRA_LINES).orEmpty(),
                labels.zip(intents),
            )
        }

        /** True when the phone is locked (then the full-screen alarm appears instead of a heads-up). */
        fun locked(context: Context) = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    }
}

@Composable
internal fun AlarmScreen(content: AlarmContent, onAction: (PendingIntent?) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(BrotColors.Dark).safeDrawingPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            Modifier.weight(1f).widthIn(max = 560.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            Spacer(Modifier.height(24.dp))
            Text(content.title, color = Color(0xFFF2B583), fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 38.sp,
                lineHeight = 44.sp, textAlign = TextAlign.Center)
            if (content.text.isNotBlank()) {
                Text(content.text, color = Color(0xFFE9DCCB), fontSize = 18.sp, lineHeight = 26.sp, textAlign = TextAlign.Center)
            }
            if (content.lines.isNotEmpty()) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    content.lines.forEach { Text("· $it", color = Color.White, fontSize = 17.sp) }
                }
            }
        }
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content.actions.forEachIndexed { i, (label, pi) ->
                if (i == 0) {
                    Button(
                        onClick = { onAction(pi) },
                        modifier = Modifier.fillMaxWidth().height(76.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrotColors.Crust),
                    ) { Text(label, fontSize = 24.sp, fontWeight = FontWeight.SemiBold) }
                } else {
                    OutlinedButton(onClick = { onAction(pi) }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                        Text(label, fontSize = 20.sp, color = Color.White)
                    }
                }
            }
            OutlinedButton(onClick = { onAction(null) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (content.actions.isEmpty()) "Aus" else "Nur Ton aus", fontSize = 18.sp, color = Color(0xFFCDBBA8))
            }
        }
    }
}
