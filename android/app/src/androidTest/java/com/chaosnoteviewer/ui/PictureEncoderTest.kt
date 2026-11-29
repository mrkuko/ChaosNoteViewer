package com.chaosnoteviewer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chaosnoteviewer.data.ImagePaste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

// The same budget as desktop src/ClipboardImage.cpp: a screenshot stays PNG, a photo becomes JPEG, everything ends
// at most MAX_IMAGE_CHARS long and at most MAX_SIDE on its longest side.
@RunWith(AndroidJUnit4::class)
class PictureEncoderTest {
    private fun decoded(url: String) = Base64.decode(url.substringAfter(','), Base64.DEFAULT).let {
        BitmapFactory.decodeByteArray(it, 0, it.size)
    }

    private fun screenshot(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        c.drawColor(Color.WHITE)
        val p = Paint().apply { color = Color.BLACK; textSize = 28f }
        for (y in 30 until h step 40) c.drawText("A line of text in a screenshot, number $y", 20f, y.toFloat(), p)
    }

    private fun photo(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
        val r = Random(1)
        val px = IntArray(w * h) { i -> Color.rgb((i % w) / 8 % 256, (i / w) / 8 % 256, r.nextInt(256)) }
        b.setPixels(px, 0, w, 0, 0, w, h)
    }

    @Test fun aScreenshotStaysPngAndIsShrunkToTheLongestSide() {
        val url = PictureEncoder.dataUrl(screenshot(2400, 1200))!!
        assertTrue(url.startsWith("data:image/png;base64,"))
        assertTrue(url.length <= ImagePaste.MAX_IMAGE_CHARS)
        val back = decoded(url)
        assertEquals(1600, back.width)
        assertEquals(800, back.height)
    }

    @Test fun aPhotoBecomesJpegUnderTheBudget() {
        val url = PictureEncoder.dataUrl(photo(3000, 2000))!!
        assertTrue(url.startsWith("data:image/jpeg;base64,"))
        assertTrue(url.length <= ImagePaste.MAX_IMAGE_CHARS)
        assertNotNull(decoded(url))
    }

    @Test fun aSmallPictureIsNeverScaledUp() {
        val back = decoded(PictureEncoder.dataUrl(screenshot(300, 200))!!)
        assertEquals(300, back.width)
    }

    @Test fun nothingWhenItCannotFit() = assertNull(PictureEncoder.dataUrl(photo(800, 600), maxChars = 200))

    @Test fun readsAPictureFromAUri() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val f = File(ctx.cacheDir, "paste-test.png")
        f.outputStream().use { screenshot(500, 300).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val b = PictureEncoder.read(ctx, Uri.fromFile(f))!!
        assertEquals(500, b.width)
        f.delete()
        File(ctx.cacheDir, "not-a-picture.txt").also { it.writeText("hello") }.let {
            assertNull(PictureEncoder.read(ctx, Uri.fromFile(it)))
            it.delete()
        }
    }
}
