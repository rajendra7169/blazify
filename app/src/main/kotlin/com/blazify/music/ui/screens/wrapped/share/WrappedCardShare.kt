/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.blazify.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shares one Wrapped card as a Stories-sized picture (1080×1920): the page as it is on screen,
 * on its own background, with a small Blaze stamp at the top and nothing in the bottom strip
 * where Instagram puts its reply box.
 */
internal object WrappedCardShare {
    suspend fun share(
        context: Context,
        page: Bitmap,
        dark: Boolean,
        stamp: String,
    ) {
        val file =
            withContext(Dispatchers.Default) {
                val src = if (page.config == Bitmap.Config.HARDWARE) page.copy(Bitmap.Config.ARGB_8888, false) else page
                val out = createBitmap(1080, 1920)
                val c = Canvas(out)
                val bg = if (dark) 0xff000000.toInt() else 0xfffafafa.toInt()
                val text = if (dark) 0xffffffff.toInt() else 0xff121212.toInt()
                c.drawColor(bg)
                // The page, as large as fits between the stamp (top 220) and the reply strip (bottom 260).
                val boxTop = 220f
                val boxH = 1920f - 220f - 260f
                val s = minOf(1080f / src.width, boxH / src.height)
                val w = src.width * s
                val h = src.height * s
                val x = (1080f - w) / 2f
                val y = boxTop + (boxH - h) / 2f
                c.drawBitmap(src, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                // The stamp: flame and BLAZIFY WRAPPED 2026.
                val logo = BitmapFactory.decodeResource(context.resources, R.drawable.blaze_logo)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = text
                    textSize = 34f
                    isFakeBoldText = true
                    letterSpacing = .14f
                }
                val tw = p.measureText(stamp)
                val total = 52f + 16f + tw
                val sx = (1080f - total) / 2f
                logo?.let { c.drawBitmap(it, null, RectF(sx, 110f, sx + 52f, 162f), Paint(Paint.FILTER_BITMAP_FLAG)) }
                c.drawText(stamp, sx + 68f, 148f, p)
                val dir = File(context.cacheDir, "yearvideo/cards").apply { mkdirs() }
                File(dir, "blazify-wrapped-card.png").also { f -> f.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
