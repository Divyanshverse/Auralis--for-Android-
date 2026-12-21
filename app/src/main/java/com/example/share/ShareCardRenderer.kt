package com.example.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.R
import com.example.model.ShareCardTheme
import com.example.model.SongTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ShareCardRenderer {
    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350

    suspend fun renderTrackCardBitmap(
        context: Context,
        track: SongTrack,
        theme: ShareCardTheme,
        lyricQuote: String
    ): Bitmap = withContext(Dispatchers.IO) {
        val artworkBitmap = loadArtworkBitmap(context, track.artworkUrl)
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val baseTypeface = try {
            ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
        val boldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)
        val mediumTypeface = Typeface.create(baseTypeface, Typeface.NORMAL)

        // 1. 3-stop vertical gradient backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f,
                CARD_WIDTH.toFloat() * 0.35f, CARD_HEIGHT.toFloat(),
                intArrayOf(theme.topColorHex, theme.midColorHex, theme.bottomColorHex),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // 2. Dark frosted inner frame
        val frameRect = RectF(76f, 84f, CARD_WIDTH - 76f, CARD_HEIGHT - 84f)
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 16, 16, 16)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(frameRect, 56f, 56f, framePaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(frameRect, 56f, 56f, borderPaint)

        // 3. Rounded Album Art (640x640 centered near top of frame)
        val artSize = 620f
        val artLeft = (CARD_WIDTH - artSize) / 2f
        val artTop = 152f
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)

        if (artworkBitmap != null) {
            val shaderMatrix = Matrix()
            val scale = maxOf(artSize / artworkBitmap.width, artSize / artworkBitmap.height)
            shaderMatrix.setScale(scale, scale)
            shaderMatrix.postTranslate(
                artLeft + (artSize - artworkBitmap.width * scale) / 2f,
                artTop + (artSize - artworkBitmap.height * scale) / 2f
            )
            val bitmapShader = BitmapShader(artworkBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(shaderMatrix)
            }
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = bitmapShader
            }
            canvas.drawRoundRect(artRect, 44f, 44f, artPaint)
        } else {
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    artLeft, artTop, artLeft + artSize, artTop + artSize,
                    Color.parseColor("#282828"),
                    Color.parseColor("#141414"),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(artRect, 44f, 44f, fallbackPaint)
            // Stylized vinyl rings
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.accentHex
                style = Paint.Style.STROKE
                strokeWidth = 8f
                alpha = 180
            }
            canvas.drawCircle(artRect.centerX(), artRect.centerY(), 140f, ringPaint)
            ringPaint.strokeWidth = 18f
            canvas.drawCircle(artRect.centerX(), artRect.centerY(), 46f, ringPaint)
        }

        // 4. Song Title, Artist, Album
        var currentY = artTop + artSize + 64f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 50f
            typeface = boldTypeface
        }
        val cleanTitle = ellipsizeText(track.title, titlePaint, 800f)
        canvas.drawText(cleanTitle, 138f, currentY, titlePaint)

        currentY += 54f
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D4D4D4")
            textSize = 34f
            typeface = mediumTypeface
        }
        val cleanArtist = ellipsizeText(track.artist, artistPaint, 800f)
        canvas.drawText(cleanArtist, 138f, currentY, artistPaint)

        if (track.album.isNotBlank()) {
            currentY += 42f
            val albumPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#A3A3A3")
                textSize = 26f
                typeface = mediumTypeface
            }
            val cleanAlbum = ellipsizeText(track.album, albumPaint, 800f)
            canvas.drawText(cleanAlbum, 138f, currentY, albumPaint)
        }

        // 5. Optional Lyric Quote Pill
        val trimmedQuote = lyricQuote.trim()
        if (trimmedQuote.isNotEmpty()) {
            currentY += 42f
            val quoteTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 31f
                typeface = boldTypeface
            }
            val formattedQuote = "“$trimmedQuote”"
            val maxTextWidth = 736
            val staticLayout = StaticLayout.Builder
                .obtain(formattedQuote, 0, formattedQuote.length, quoteTextPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(6f, 1.05f)
                .setMaxLines(3)
                .build()

            val pillTop = currentY
            val pillHeight = staticLayout.height + 56f
            val pillRect = RectF(138f, pillTop, CARD_WIDTH - 138f, pillTop + pillHeight)

            val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(45, Color.red(theme.accentHex), Color.green(theme.accentHex), Color.blue(theme.accentHex))
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, 28f, 28f, pillBgPaint)

            val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.accentHex
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(
                RectF(pillRect.left + 20f, pillRect.top + 20f, pillRect.left + 28f, pillRect.bottom - 20f),
                4f,
                4f,
                accentBarPaint
            )

            canvas.save()
            canvas.translate(pillRect.left + 44f, pillRect.top + 26f)
            staticLayout.draw(canvas)
            canvas.restore()
        }

        // 6. Footer Lockup: AURALIS · AD-FREE MUSIC
        val footerY = CARD_HEIGHT - 134f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1DB954")
            style = Paint.Style.FILL
        }
        canvas.drawCircle(156f, footerY - 11f, 16f, dotPaint)

        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D4D4D4")
            textSize = 24f
            typeface = boldTypeface
            letterSpacing = 0.14f
        }
        canvas.drawText("AURALIS · AD-FREE MUSIC", 188f, footerY, footerPaint)

        bitmap
    }

    private fun ellipsizeText(text: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var truncated = text
        while (truncated.length > 4 && paint.measureText("$truncated…") > maxWidth) {
            truncated = truncated.dropLast(1)
        }
        return "$truncated…"
    }

    private suspend fun loadArtworkBitmap(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        return try {
            val loader = coil.Coil.imageLoader(context)
            val req = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(640, 640)
                .build()
            val result = loader.execute(req)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun shareTrackCardViaIntent(
        context: Context,
        bitmap: Bitmap,
        track: SongTrack,
        lyricQuote: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "shared_cards")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "auralis_card_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val caption = buildShareCaption(track, lyricQuote)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Song Card").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveCardToGallery(
        context: Context,
        bitmap: Bitmap,
        track: SongTrack
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val filename = "Auralis_${track.title.replace(Regex("[^a-zA-Z0-9]"), "_").take(24)}_${System.currentTimeMillis()}.png"
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Auralis")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry"))

            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            Result.success(filename)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun copyCaptionToClipboard(context: Context, track: SongTrack, lyricQuote: String): String {
        val caption = buildShareCaption(track, lyricQuote)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Auralis Track Caption", caption))
        return caption
    }

    fun buildShareCaption(track: SongTrack, lyricQuote: String): String {
        val quotePart = if (lyricQuote.isNotBlank()) "“${lyricQuote.trim()}”\n\n" else ""
        val albumPart = if (track.album.isNotBlank()) " · ${track.album}" else ""
        return "${quotePart}🎵 ${track.title} — ${track.artist}$albumPart\nListening on Auralis · Privacy-First Ad-Free Music"
    }
}
