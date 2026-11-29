package com.chaosnoteviewer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// One picture of a note's description (NoteText.Part.Picture), as wide as its own pixels but never wider than the
// screen, never scaled up. A data: URL is decoded here, an https: one loaded from the web. A big picture is
// decoded at a smaller size, about the width it is shown at.
@Composable
fun NotePicture(alt: String, url: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth.coerceAtLeast(1)
        var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
        var failed by remember(url) { mutableStateOf(false) }
        LaunchedEffect(url, maxWidthPx) {
            if (url.isEmpty()) return@LaunchedEffect
            val decoded = withContext(Dispatchers.IO) { runCatching { Pictures.decode(Pictures.bytes(url), maxWidthPx) }.getOrNull() }
            if (decoded == null) failed = true else bitmap = decoded.asImageBitmap()
        }
        val b = bitmap
        when {
            b != null -> Image(
                b,
                contentDescription = alt.ifEmpty { null },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .widthIn(max = with(LocalDensity.current) { b.width.toDp() })
                    .fillMaxWidth()
                    .aspectRatio(b.width.toFloat() / b.height.coerceAtLeast(1)),
            )
            else -> Text(
                when {
                    url.isEmpty() -> "Picture is missing" + if (alt.isNotEmpty()) ": $alt" else ""
                    failed -> "Image could not be loaded" + if (alt.isNotEmpty()) ": $alt" else ""
                    else -> "Loading image…"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

object Pictures {
    private const val MAX_DOWNLOAD = 15 * 1024 * 1024

    // the bytes of a data: or https: picture (blocking, call off the main thread)
    fun bytes(url: String): ByteArray =
        if (url.startsWith("data:", ignoreCase = true)) Base64.decode(url.substringAfter(','), Base64.DEFAULT)
        else {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            try {
                if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                c.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_DOWNLOAD) error("too large")
                    }
                    out.toByteArray()
                }
            } finally {
                c.disconnect()
            }
        }

    // Decoded at a power-of-two fraction of its size, so it is at least maxWidthPx wide where possible but a 4000 px
    // photo doesn't keep 48 MB in memory. null when the bytes are not a picture.
    fun decode(bytes: ByteArray, maxWidthPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        return BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, maxWidthPx) },
        )
    }

    // the largest power of two that keeps the width at maxWidth or more
    fun sampleSize(width: Int, maxWidth: Int): Int {
        var s = 1
        while (width / (s * 2) >= maxWidth) s *= 2
        return s
    }
}
