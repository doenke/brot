package de.kanonenwiese.brot.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.kanonenwiese.brot.BrotApp
import de.kanonenwiese.brot.ui.theme.BrotColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps content readable on the tablet: at most [maxWidth] wide, centred. */
@Composable
fun ContentColumn(modifier: Modifier = Modifier, maxWidth: Int = 720, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = maxWidth.dp).fillMaxWidth()) { content() }
    }
}

/** "07:00" from minutes after midnight. */
fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

@Composable
fun app(): BrotApp = LocalContext.current.applicationContext as BrotApp

/** Dark top bar like the header card of the design. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrotTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = BrotColors.Dark,
            titleContentColor = BrotColors.Ground,
            navigationIconContentColor = BrotColors.Ground,
            actionIconContentColor = BrotColors.Ground,
        ),
    )
}

/** White card with a thin border and optional title. */
@Composable
fun BrotCard(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

/** Recipe picture from Mealie (cached); a warm placeholder while loading or without picture. */
@Composable
fun RecipeImage(recipeId: String, hasImage: Boolean, modifier: Modifier = Modifier) {
    val repo = app().mealie
    val bitmap by produceState<android.graphics.Bitmap?>(null, recipeId, hasImage) {
        if (!hasImage) return@produceState
        value = runCatching {
            repo.image(recipeId)?.let { withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size) } }
        }.getOrNull()
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(bmp.asImageBitmap(), contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    }
}
