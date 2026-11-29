package com.chaosnoteviewer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import com.chaosnoteviewer.data.ImagePaste
import java.io.ByteArrayOutputStream

// A pasted picture as a data URL that fits the note, the same steps as desktop src/ClipboardImage.cpp: the longest
// side at most maxSide; PNG (screenshots of text stay sharp); when that is over the budget, on white as JPEG 85,
// then 70 (photos); still too big, the side shrinks by a quarter and it starts again, up to 64 px.
object PictureEncoder {
    // the picture behind a content URI (clipboard, keyboard), decoded at most about twice maxSide wide; null when
    // it is not a picture this phone can read. Blocking, call off the main thread.
    fun read(context: Context, uri: Uri, maxSide: Int = ImagePaste.MAX_SIDE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // a bounds-only decode always returns null, the size lands in bounds
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    // "data:image/png;base64,..." or "data:image/jpeg;base64,...", at most maxChars long; null when it can't be made
    // small enough
    fun dataUrl(
        picture: Bitmap,
        maxSide: Int = ImagePaste.MAX_SIDE,
        maxChars: Int = ImagePaste.MAX_IMAGE_CHARS,
    ): String? {
        // base64 makes 4 characters of every 3 bytes, the prefix is short
        val budget = (maxChars - 32) / 4 * 3
        var side = minOf(maxSide, maxOf(picture.width, picture.height))
        while (side >= 64) {
            val scaled = scaled(picture, side)
            var bytes = encode(scaled, Bitmap.CompressFormat.PNG, 100)
            var mime = "image/png"
            if (bytes.size > budget) {
                val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }
                for (quality in intArrayOf(85, 70)) {
                    bytes = encode(flat, Bitmap.CompressFormat.JPEG, quality)
                    mime = "image/jpeg"
                    if (bytes.size <= budget) break
                }
                flat.recycle()
            }
            if (scaled !== picture) scaled.recycle()
            if (bytes.size <= budget) return "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            side = side * 3 / 4
        }
        return null
    }

    private fun scaled(picture: Bitmap, side: Int): Bitmap {
        val longest = maxOf(picture.width, picture.height)
        if (longest <= side) return picture
        val w = (picture.width.toLong() * side / longest).toInt().coerceAtLeast(1)
        val h = (picture.height.toLong() * side / longest).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(picture, w, h, true)
    }

    private fun encode(b: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray =
        ByteArrayOutputStream().also { b.compress(format, quality, it) }.toByteArray()
}
