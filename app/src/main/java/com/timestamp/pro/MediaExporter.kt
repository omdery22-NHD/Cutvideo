package com.timestamp.pro

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@UnstableApi
class MediaExporter(private val context: Context) {

    fun exportPhoto(uri: Uri, crop: RectF, stamp: TimestampConfig): Uri? {
        val raw = context.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream) ?: return null
        val x = (crop.left * raw.width).toInt().coerceIn(0, raw.width - 1)
        val y = (crop.top * raw.height).toInt().coerceIn(0, raw.height - 1)
        val w = (crop.width * raw.width).toInt().coerceIn(16, raw.width - x)
        val h = (crop.height * raw.height).toInt().coerceIn(16, raw.height - y)
        val out = Bitmap.createBitmap(raw, x, y, w, h).copy(Bitmap.Config.ARGB_8888, true)

        if (stamp.enabled) {
            drawStampOnCanvas(Canvas(out), w, h, stamp)
        }

        val outUri = createGalleryUri("TS_${System.currentTimeMillis()}.png", "image/png") ?: return null
        context.contentResolver.openOutputStream(outUri)?.use { out.compress(Bitmap.CompressFormat.PNG, 95, it) }
        return outUri
    }

    fun exportVideo(
        uri: Uri,
        crop: RectF,
        startSec: Double,
        endSec: Double,
        stamp: TimestampConfig,
        onDone: (Result<Uri>) -> Unit
    ) {
        val tempOut = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
        val startMs = (startSec * 1000).toLong().coerceAtLeast(0L)
        val endMs = (endSec * 1000).toLong().coerceAtLeast(startMs + 500L)

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs)
            .setEndPositionMs(endMs)
            .build()
        val mediaItem = MediaItem.Builder().setUri(uri).setClippingConfiguration(clipping).build()

        val leftNdc = (crop.left * 2f - 1f).coerceIn(-1f, 1f)
        val rightNdc = (crop.right * 2f - 1f).coerceIn(-1f, 1f)
        val bottomNdc = (1f - crop.bottom * 2f).coerceIn(-1f, 1f)
        val topNdc = (1f - crop.top * 2f).coerceIn(-1f, 1f)
        val cropEffect: Effect = Crop(leftNdc, rightNdc, bottomNdc, topNdc)

        val videoEffects = mutableListOf<Effect>(cropEffect)
        if (stamp.enabled) {
            val lines = buildLines(stamp)
            val overlay: TextureOverlay = object : CanvasOverlay() {
                private var bitmap: Bitmap? = null

                override fun configure(videoSize: Size) {
                    val w = videoSize.width.coerceAtLeast(64)
                    val h = videoSize.height.coerceAtLeast(64)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    drawStampOnCanvas(Canvas(bmp), w, h, stamp, lines)
                    bitmap = bmp
                }

                override fun getBitmap(presentationTimeUs: Long): Bitmap {
                    return bitmap ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                }

                override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                    return OverlaySettings.Builder().build()
                }
            }
            videoEffects.add(OverlayEffect(ImmutableList.of(overlay)))
        }

        val edited = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList<Effect>(), videoEffects))
            .build()

        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    val saved = copyTempToGallery(tempOut, "TS_${System.currentTimeMillis()}.mp4", "video/mp4")
                    tempOut.delete()
                    if (saved != null) onDone(Result.success(saved))
                    else onDone(Result.failure(IllegalStateException("Gagal simpan ke galeri")))
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exception: ExportException) {
                    tempOut.delete()
                    onDone(Result.failure(exception))
                }
            })
            .build()

        transformer.start(edited, tempOut.absolutePath)
    }

    private fun drawStampOnCanvas(
        canvas: Canvas,
        w: Int,
        h: Int,
        stamp: TimestampConfig,
        precomputedLines: List<String>? = null
    ) {
        val lines = precomputedLines ?: buildLines(stamp)
        if (lines.isEmpty()) return

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (w * 0.032f).coerceIn(22f, 64f)
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        val isLeft = stamp.corner == StampCorner.BOTTOM_LEFT || stamp.corner == StampCorner.TOP_LEFT
        val isTop = stamp.corner == StampCorner.TOP_LEFT || stamp.corner == StampCorner.TOP_RIGHT
        paint.textAlign = if (isLeft) Paint.Align.LEFT else Paint.Align.RIGHT

        val pad = (w * 0.03f).coerceAtLeast(20f)
        val px = if (isLeft) pad else w - pad
        val lineH = paint.textSize * 1.28f

        lines.forEachIndexed { idx, text ->
            val py = if (isTop) {
                pad + paint.textSize + idx * lineH
            } else {
                h - pad - (lines.size - 1 - idx) * lineH
            }
            canvas.drawText(text, px, py, paint)
        }
    }

    private fun buildLines(stamp: TimestampConfig): List<String> {
        val dt = stamp.dateTimeText.ifBlank {
            SimpleDateFormat("EEEE, d MMMM yyyy HH:mm:ss", Locale("id", "ID")).format(Date())
        }
        val latStr = String.format(Locale.US, "%.4f", stamp.lat)
        val lonStr = String.format(Locale.US, "%.4f", stamp.lon)
        val spdStr = String.format(Locale.US, "%.1f", stamp.speedKmh)
        val gps = "$latStr, $lonStr • $spdStr km/j"
        return listOf(dt, gps, stamp.addressText).filter { it.isNotBlank() }
    }

    private fun createGalleryUri(displayName: String, mime: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/TimestampPro")
            }
        }
        val collection = if (mime.startsWith("video")) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return context.contentResolver.insert(collection, values)
    }

    private fun copyTempToGallery(src: File, displayName: String, mime: String): Uri? {
        val outUri = createGalleryUri(displayName, mime) ?: return null
        context.contentResolver.openOutputStream(outUri)?.use { out ->
            src.inputStream().use { it.copyTo(out) }
        }
        return outUri
    }
}
