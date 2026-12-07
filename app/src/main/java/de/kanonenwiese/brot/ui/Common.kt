package de.kanonenwiese.brot.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Keeps content readable on the tablet: at most 720 dp wide, centred. */
@Composable
fun ContentColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 720.dp).fillMaxWidth()) { content() }
    }
}

/** "07:00" from minutes after midnight. */
fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
