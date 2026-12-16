/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.artist

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.blazify.music.R
import com.blazify.music.utils.loadedBitmap
import com.blazify.music.viewmodels.YouAndArtist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

/**
 * The picture Share makes for an artist: their photo, their name and, when there is history,
 * your plays, time listened and their place in your year, with the Blazify mark at the foot.
 * Drawn off the main thread at a fixed 1080 × 1350, the shape the Wrapped cards use.
 */
object ArtistShareCard {
    private const val W = 1080
    private const val H = 1350

    suspend fun share(
        context: Context,
        artistName: String,
        photoUrl: String?,
        link: String?,
        you: YouAndArtist?,
    ) {
        val uri =
            withContext(Dispatchers.Default) {
                val bitmap = render(context, artistName, photoUrl, you)
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "images").apply { mkdirs() }
                    val file = File(dir, "artist_card.png")
                    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                    FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
                }
            }
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (link != null) putExtra(Intent.EXTRA_TEXT, link)
                clipData = ClipData.newRawUri(artistName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(
            Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private suspend fun loadPhoto(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        val request =
            ImageRequest.Builder(context)
                .data(url)
                .size(W)
                .allowHardware(false)
                .build()
        val bitmap = runCatching { context.imageLoader.execute(request).loadedBitmap() }.getOrNull() ?: return null
        return if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    }

    private suspend fun render(
        context: Context,
        artistName: String,
        photoUrl: String?,
        you: YouAndArtist?,
    ): Bitmap {
        val res = context.resources
        val locale = res.configuration.locales[0] ?: Locale.getDefault()
        val photo = loadPhoto(context, photoUrl)
        // The accent comes from the photo, as the app's colours come from the artwork; Blaze
        // amber only when the photo gives nothing.
        val accent =
            photo?.let { p ->
                val palette = Palette.from(p).maximumColorCount(16).generate()
                palette.getLightVibrantColor(palette.getVibrantColor(palette.getLightMutedColor(BLAZE)))
            } ?: BLAZE

        val bitmap = createBitmap(W, H)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)

        // The photo, square across the top, fading into the dark below it.
        if (photo != null) {
            val side = minOf(photo.width, photo.height)
            val src = Rect((photo.width - side) / 2, (photo.height - side) / 2, (photo.width + side) / 2, (photo.height + side) / 2)
            canvas.drawBitmap(photo, src, RectF(0f, 0f, W.toFloat(), W.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRect(0f, 0f, W.toFloat(), W.toFloat(), Paint().apply { color = accent; alpha = 90 })
        }
        canvas.drawRect(
            0f, 0f, W.toFloat(), H.toFloat(),
            Paint().apply {
                shader = LinearGradient(
                    0f, W * 0.45f, 0f, W.toFloat() + 10f,
                    intArrayOf(0x00000000, 0xCC000000.toInt(), BACKGROUND),
                    floatArrayOf(0f, 0.6f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        val margin = 72f
        val width = (W - margin * 2).toInt()
        var bottom = H - 72f

        // The Blazify mark at the foot.
        val logo = BitmapFactory.decodeResource(res, R.drawable.blaze_logo)
        val logoSize = 72f
        if (logo != null) {
            canvas.drawBitmap(logo, null, RectF(margin, bottom - logoSize, margin + logoSize, bottom), Paint(Paint.FILTER_BITMAP_FLAG))
            logo.recycle()
        }
        val brand = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Blazify", margin + logoSize + 20f, bottom - logoSize / 2f + 16f, brand)
        bottom -= logoSize + 56f

        // Your numbers, when there are any.
        if (you != null) {
            val numbers = NumberFormat.getIntegerInstance(locale)
            val stats =
                buildList {
                    add(numbers.format(you.plays) to res.getQuantityString(R.plurals.artist_stat_plays, you.plays))
                    add(formatListened(you.playTimeMs, locale) to res.getString(R.string.artist_stat_listened))
                    you.yearRank?.let { add("#" + numbers.format(it) to res.getString(R.string.artist_stat_this_year)) }
                }
            val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = 76f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xBFFFFFFF.toInt()
                textSize = 32f
            }
            val column = width / stats.size.toFloat()
            stats.forEachIndexed { index, (value, label) ->
                val x = margin + column * index
                val v = TextUtils.ellipsize(value, valuePaint, column - 24f, TextUtils.TruncateAt.END).toString()
                val l = TextUtils.ellipsize(label, labelPaint, column - 24f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(l, x, bottom, labelPaint)
                canvas.drawText(v, x, bottom - 48f, valuePaint)
            }
            bottom -= 48f + 76f + 28f
            val heading = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = 34f
                letterSpacing = 0.12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val title = TextUtils.ellipsize(res.getString(R.string.artist_you_and, artistName).uppercase(locale), heading, width.toFloat(), TextUtils.TruncateAt.END).toString()
            canvas.drawText(title, margin, bottom, heading)
            bottom -= 56f
        } else {
            // A thin accent line above the name instead.
            canvas.drawRoundRect(RectF(margin, bottom - 10f, margin + 120f, bottom), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
            bottom -= 40f
        }

        // The name, as large as fits on two lines.
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        var size = 120f
        var layout: StaticLayout
        while (true) {
            namePaint.textSize = size
            layout = StaticLayout.Builder.obtain(artistName, 0, artistName.length, namePaint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build()
            val fits = layout.lineCount <= 2 && (0 until layout.lineCount).none { layout.getEllipsisCount(it) > 0 }
            if (fits || size <= 56f) break
            size -= 8f
        }
        canvas.save()
        canvas.translate(margin, bottom - layout.height)
        layout.draw(canvas)
        canvas.restore()

        return bitmap
    }

    private const val BLAZE = 0xFFFFA726.toInt()
    private const val BACKGROUND = 0xFF0B0B0B.toInt()
}
