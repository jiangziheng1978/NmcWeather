package com.jzi5nj.nmcweather.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Tiny in-memory bitmap cache: 7 maps, reused across dialog opens. */
object MapBitmapCache {
    private val cache = HashMap<String, Bitmap>()

    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(cache) { cache[url] }?.let { return@withContext it }
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
            conn.disconnect()
            if (bmp != null) synchronized(cache) { cache[url] = bmp }
            bmp
        } catch (e: Exception) {
            null
        }
    }
}

/** Loads a forecast map off the main thread; shows spinner / failure in place. */
@Composable
fun MapImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        bmp = MapBitmapCache.load(url)
        failed = bmp == null
    }
    val b = bmp
    when {
        b != null -> Image(b.asImageBitmap(), contentDescription = null, modifier = modifier, contentScale = contentScale)
        failed -> Box(modifier, contentAlignment = Alignment.Center) {
            Text("加载失败", style = MaterialTheme.typography.bodySmall)
        }
        else -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

/**
 * National precipitation forecast maps, days 1-7. Thumbnails in a 2-column
 * grid; tapping one opens it full-screen. Re-fetched on every open so newly
 * issued maps appear (the "refreshable" requirement).
 */
@Composable
fun MapsDialog(state: MapsState, onClose: () -> Unit, onRetry: () -> Unit) {
    var enlarged by remember { mutableStateOf<String?>(null) }
    var day by remember { mutableStateOf(0) }
    if (!state.visible) return

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    Text(
                        "全国降水量预报图",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
                HorizontalDivider()
                when {
                    state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }

                    state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("预报图加载失败：${state.error}")
                            TextButton(onClick = onRetry) { Text("重试") }
                        }
                    }

                    else -> Column(Modifier.fillMaxSize()) {
                        // Prev/next controls only; no date chips (user preference).
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            TextButton(
                                onClick = { if (day > 0) day-- },
                                enabled = day > 0,
                            ) { Text("‹ 上一张") }
                            Text(
                                "${day + 1} / ${state.maps.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { if (day < state.maps.lastIndex) day++ },
                                enabled = day < state.maps.lastIndex,
                            ) { Text("下一张 ›") }
                        }
                        val sel = state.maps.getOrNull(day)
                        if (sel != null) {
                            MapImage(
                                sel.url,
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .aspectRatio(849f / 718f)
                                    .clip(RoundedCornerShape(10.dp))
                                    // Horizontal swipe = previous / next day.
                                    .pointerInput(state.maps) {
                                        var acc = 0f
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { change, amount ->
                                                acc += amount
                                                change.consume()
                                            },
                                            onDragEnd = {
                                                if (acc < -60 && day < state.maps.lastIndex) day++
                                                else if (acc > 60 && day > 0) day--
                                                acc = 0f
                                            },
                                            onDragCancel = { acc = 0f },
                                        )
                                    }
                                    .clickable { enlarged = sel.url },
                                ContentScale.Fit,
                            )
                        }
                    }
                }
            }
        }
    }

    val big = enlarged
    if (big != null) {
        Dialog(
            onDismissRequest = { enlarged = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.9f))
                    .clickable { enlarged = null },
                contentAlignment = Alignment.Center,
            ) {
                MapImage(big, Modifier.fillMaxWidth().padding(8.dp), ContentScale.Fit)
            }
        }
    }
}