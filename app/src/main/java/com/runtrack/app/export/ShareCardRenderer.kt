package com.runtrack.app.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.runtrack.app.BuildConfig
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackAccent
import com.runtrack.app.core.theme.RunTrackOnAccent
import com.runtrack.app.core.theme.RunTrackPureBlack
import com.runtrack.app.core.util.DateFormatter
import com.runtrack.app.core.util.DurationFormatter
import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.core.util.RouteInputPoint
import com.runtrack.app.core.util.RouteProjector
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.TrackPoint
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ShareCardAspect(val widthPx: Int, val heightPx: Int) {
    PORTRAIT_9_16(widthPx = 1080, heightPx = 1920),
    SQUARE_1_1(widthPx = 1080, heightPx = 1080)
}

enum class ShareCardBackground {
    TRANSPARENT,
    SOLID_BLACK,
    PHOTO
}

enum class ShareCardColorOption {
    WHITE,
    BLACK,
    ACCENT
}

data class ShareCardConfig(
    val showDistance: Boolean = true,
    val showPace: Boolean = true,
    val showDuration: Boolean = true,
    val showRoute: Boolean = true,
    val showDate: Boolean = false,
    val showName: Boolean = false,
    val showSpeed: Boolean = false,
    val showCalories: Boolean = false,
    val background: ShareCardBackground = ShareCardBackground.TRANSPARENT,
    val textColor: ShareCardColorOption = ShareCardColorOption.WHITE,
    val routeColor: ShareCardColorOption = ShareCardColorOption.ACCENT,
    val aspect: ShareCardAspect = ShareCardAspect.PORTRAIT_9_16
)

data class ShareCardData(
    val runId: Long,
    val startTimeMillis: Long,
    val name: String,
    val distanceMeters: Double,
    val averagePaceSecondsPerKm: Double,
    val durationSeconds: Long,
    val averageSpeedKmh: Double,
    val calories: Int?,
    val routePoints: List<RouteInputPoint>
) {
    val hasDrawableRoute: Boolean
        get() = RouteProjector.hasDrawableRoute(routePoints)

    val hasCalories: Boolean
        get() = calories != null

    companion object {
        fun from(run: RunSession, points: List<TrackPoint>): ShareCardData = ShareCardData(
            runId = run.id,
            startTimeMillis = run.startTime,
            name = run.name,
            distanceMeters = run.distanceMeters,
            averagePaceSecondsPerKm = run.averagePace,
            durationSeconds = run.durationSeconds,
            averageSpeedKmh = run.averageSpeed,
            calories = run.calories,
            routePoints = points.map { pt ->
                RouteInputPoint(
                    latitude = pt.latitude,
                    longitude = pt.longitude,
                    segmentIndex = pt.segmentIndex
                )
            }
        )
    }
}

private data class MetricBlock(
    val label: String,
    val value: String
)

/**
 * Renderer & exporter Share Card 100% offline (ATURAN.md Bagian 18):
 * - Ukuran piksel tetap (1080x1920 atau 1080x1080), PNG ARGB_8888 mendukung alpha.
 * - Tanpa watermark, logo, nama aplikasi, peta, koordinat, maupun metadata EXIF.
 * - Preview dan ekspor memakai fungsi gambar yang identik (WYSIWYG).
 */
class ShareCardRenderer {

    fun suggestedFileName(
        runId: Long,
        startTimeMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val dateStamp = FILE_DATE_FORMATTER.format(Instant.ofEpochMilli(startTimeMillis).atZone(zoneId))
        return "runtrack_${dateStamp}_${runId}.png"
    }

    suspend fun renderBitmap(
        context: Context,
        data: ShareCardData,
        config: ShareCardConfig,
        backgroundPhoto: Bitmap? = null,
        scaleFactor: Float = 1f
    ): Result<Bitmap> = withContext(Dispatchers.Default) {
        val clampedScale = scaleFactor.coerceIn(MIN_RENDER_SCALE, 1f)
        val width = (config.aspect.widthPx * clampedScale).roundToInt().coerceAtLeast(1)
        val height = (config.aspect.heightPx * clampedScale).roundToInt().coerceAtLeast(1)

        var bitmap: Bitmap? = null
        try {
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawCard(
                context = context,
                canvas = canvas,
                width = width.toFloat(),
                height = height.toFloat(),
                data = data,
                config = config,
                backgroundPhoto = backgroundPhoto
            )
            Result.success(bitmap)
        } catch (oom: OutOfMemoryError) {
            bitmap?.recycle()
            Result.failure(IOException("Memori perangkat tidak cukup untuk merender gambar.", oom))
        } catch (error: Throwable) {
            bitmap?.recycle()
            Result.failure(error)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun saveToGalleryApi29Plus(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, MIME_PNG)
                put(MediaStore.Images.Media.RELATIVE_PATH, GALLERY_RELATIVE_PATH)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("Tidak dapat membuat file gambar di galeri.")

            try {
                val stream = resolver.openOutputStream(itemUri)
                    ?: throw IOException("Tidak dapat menulis data PNG ke galeri.")
                stream.use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)) {
                        throw IOException("Gagal mengompresi gambar PNG.")
                    }
                    output.flush()
                }
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, finalizeValues, null, null)
                itemUri
            } catch (writeError: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw writeError
            }
        }
    }

    suspend fun saveToSafUri(
        context: Context,
        outputUri: Uri,
        bitmap: Bitmap
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(outputUri, "wt")
                ?: throw IOException("Tidak dapat membuka tujuan penyimpanan PNG.")
            stream.use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)) {
                    throw IOException("Gagal menulis gambar PNG.")
                }
                output.flush()
            }
        }
    }

    suspend fun writeShareCacheAndGetUri(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(context.cacheDir, SHARE_CACHE_SUBDIR)
            cacheDir.mkdirs()
            cleanupShareCache(context)
            val outFile = File.createTempFile(fileName.removeSuffix(".png") + "-", ".png", cacheDir)
            FileOutputStream(outFile).use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)) {
                    throw IOException("Gagal membuat file sementara untuk dibagikan.")
                }
                output.flush()
            }
            FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}$FILE_PROVIDER_SUFFIX",
                outFile
            )
        }
    }

    fun cleanupShareCache(context: Context) {
        val cacheDir = File(context.cacheDir, SHARE_CACHE_SUBDIR)
        if (cacheDir.exists()) {
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            cacheDir.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }
                ?.forEach { runCatching { it.delete() } }
        }
    }

    suspend fun loadDownsampledPhoto(
        context: Context,
        photoUri: Uri,
        maxDimensionPx: Int = MAX_PHOTO_DIMENSION_PX
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        var decoded: Bitmap? = null
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(photoUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext Result.failure(IOException("Tidak dapat membaca foto terpilih."))

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext Result.failure(IOException("Format foto tidak valid."))
            }

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDimensionPx * 2 ||
                (bounds.outHeight / sampleSize) > maxDimensionPx * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            decoded = resolver.openInputStream(photoUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(IOException("Gagal memuat foto terpilih."))

            val rotationDegrees = readExifRotationDegrees(context, photoUri)
            if (rotationDegrees == 0f) {
                Result.success(decoded)
            } else {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                val rotated = Bitmap.createBitmap(
                    decoded,
                    0,
                    0,
                    decoded.width,
                    decoded.height,
                    matrix,
                    true
                )
                if (rotated !== decoded) {
                    decoded.recycle()
                }
                Result.success(rotated)
            }
        } catch (oom: OutOfMemoryError) {
            decoded?.recycle()
            Result.failure(IOException("Foto terlalu besar untuk memori perangkat.", oom))
        } catch (error: Throwable) {
            decoded?.recycle()
            Result.failure(error)
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)

    private fun drawCard(
        context: Context,
        canvas: Canvas,
        width: Float,
        height: Float,
        data: ShareCardData,
        config: ShareCardConfig,
        backgroundPhoto: Bitmap?
    ) {
        drawBackground(canvas, width, height, config.background, backgroundPhoto)

        val boldTypeface = ResourcesCompat.getFont(context, R.font.share_card_extrabold)
            ?: Typeface.DEFAULT_BOLD
        val labelTypeface = ResourcesCompat.getFont(context, R.font.share_card_semibold)
            ?: Typeface.DEFAULT

        val textColorArgb = resolveColorArgb(config.textColor)
        val labelColorArgb = applyAlpha(textColorArgb, LABEL_ALPHA)
        val routeColorArgb = resolveColorArgb(config.routeColor)

        val isSquare = config.aspect == ShareCardAspect.SQUARE_1_1
        val metrics = buildMetricBlocks(context, data, config)
        val showRoute = config.showRoute && data.hasDrawableRoute

        val headerName = data.name.takeIf { config.showName && it.isNotBlank() }
        val headerDate = DateFormatter.formatShortDate(data.startTimeMillis).takeIf { config.showDate }
        val hasHeader = headerName != null || headerDate != null

        val horizontalPadding = width * HORIZONTAL_PADDING_RATIO
        val maxTextWidth = width - (horizontalPadding * 2f)

        val metricScale = when {
            isSquare && metrics.size >= 5 -> 0.66f
            isSquare && metrics.size == 4 -> 0.74f
            isSquare -> 0.86f
            metrics.size >= 5 -> 0.78f
            metrics.size == 4 -> 0.86f
            else -> 1.0f
        }

        val valueTextSize = width * BASE_VALUE_SIZE_RATIO * metricScale
        val labelTextSize = width * BASE_LABEL_SIZE_RATIO * metricScale
        val nameTextSize = width * NAME_SIZE_RATIO * (if (isSquare) 0.90f else 1.0f)
        val dateTextSize = width * DATE_SIZE_RATIO * (if (isSquare) 0.90f else 1.0f)

        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = textColorArgb
            typeface = boldTypeface
            textSize = valueTextSize
            textAlign = Paint.Align.CENTER
            fontFeatureSettings = TABULAR_NUMS_FEATURE
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = labelColorArgb
            typeface = labelTypeface
            textSize = labelTextSize
            textAlign = Paint.Align.CENTER
            letterSpacing = LABEL_LETTER_SPACING
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = textColorArgb
            typeface = boldTypeface
            textSize = nameTextSize
            textAlign = Paint.Align.CENTER
        }
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = labelColorArgb
            typeface = labelTypeface
            textSize = dateTextSize
            textAlign = Paint.Align.CENTER
            letterSpacing = DATE_LETTER_SPACING
        }

        val labelMetrics = labelPaint.fontMetrics
        val valueMetrics = valuePaint.fontMetrics
        val labelHeight = labelMetrics.descent - labelMetrics.ascent
        val valueHeight = valueMetrics.descent - valueMetrics.ascent
        val labelToValueGap = valueTextSize * 0.12f
        val blockHeight = labelHeight + labelToValueGap + valueHeight
        val blockSpacing = valueTextSize * (if (isSquare) 0.44f else 0.56f)

        val headerHeight = buildHeaderHeight(
            hasName = headerName != null,
            hasDate = headerDate != null,
            namePaint = namePaint,
            datePaint = datePaint
        )
        val headerToStatsGap = if (hasHeader && metrics.isNotEmpty()) valueTextSize * 0.50f else 0f

        val statsBlockTotalHeight = if (metrics.isEmpty()) {
            0f
        } else {
            metrics.size * blockHeight + (metrics.size - 1) * blockSpacing
        }

        val routeBoxHeight = when {
            !showRoute -> 0f
            metrics.isEmpty() && !hasHeader -> height * 0.55f
            isSquare -> height * (if (metrics.size >= 4) 0.24f else 0.30f)
            else -> height * (if (metrics.size >= 4) 0.22f else 0.27f)
        }
        val statsToRouteGap = if (showRoute && (metrics.isNotEmpty() || hasHeader)) {
            height * (if (isSquare) 0.045f else 0.055f)
        } else {
            0f
        }

        val totalContentHeight = headerHeight + headerToStatsGap + statsBlockTotalHeight + statsToRouteGap + routeBoxHeight
        var cursorY = ((height - totalContentHeight) * 0.5f).coerceAtLeast(height * MIN_TOP_MARGIN_RATIO)
        val centerX = width * 0.5f

        if (headerName != null) {
            val ellipsized = TextUtils.ellipsize(
                headerName,
                namePaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val fm = namePaint.fontMetrics
            canvas.drawText(ellipsized, centerX, cursorY - fm.ascent, namePaint)
            cursorY += (fm.descent - fm.ascent) + (if (headerDate != null) nameTextSize * 0.24f else 0f)
        }

        if (headerDate != null) {
            val fm = datePaint.fontMetrics
            canvas.drawText(headerDate, centerX, cursorY - fm.ascent, datePaint)
            cursorY += (fm.descent - fm.ascent)
        }

        cursorY += headerToStatsGap

        metrics.forEachIndexed { index, block ->
            canvas.drawText(block.label, centerX, cursorY - labelMetrics.ascent, labelPaint)
            val valueTop = cursorY + labelHeight + labelToValueGap
            drawFittedCenteredText(
                canvas = canvas,
                text = block.value,
                centerX = centerX,
                baselineY = valueTop - valueMetrics.ascent,
                maxWidth = maxTextWidth,
                paint = valuePaint
            )
            cursorY += blockHeight
            if (index < metrics.lastIndex) {
                cursorY += blockSpacing
            }
        }

        if (showRoute && routeBoxHeight > 0f) {
            cursorY += statsToRouteGap
            val routeBoxWidth = width * ROUTE_BOX_WIDTH_RATIO
            val routeLeft = (width - routeBoxWidth) * 0.5f
            val routePadding = routeBoxWidth * ROUTE_INNER_PADDING_RATIO
            val projected = RouteProjector.project(
                points = data.routePoints,
                boxWidth = routeBoxWidth,
                boxHeight = routeBoxHeight,
                padding = routePadding
            )
            if (projected.hasDrawableRoute) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = routeColorArgb
                    style = Paint.Style.STROKE
                    strokeWidth = (width * ROUTE_STROKE_RATIO).coerceAtLeast(3f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                projected.segments.forEach { segment ->
                    if (segment.size >= 2) {
                        val path = Path().apply {
                            moveTo(routeLeft + segment[0].x, cursorY + segment[0].y)
                            for (i in 1 until segment.size) {
                                lineTo(routeLeft + segment[i].x, cursorY + segment[i].y)
                            }
                        }
                        canvas.drawPath(path, strokePaint)
                    }
                }
            }
        }
    }

    private fun drawBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        background: ShareCardBackground,
        backgroundPhoto: Bitmap?
    ) {
        when (background) {
            ShareCardBackground.TRANSPARENT -> canvas.drawColor(Color.TRANSPARENT)
            ShareCardBackground.SOLID_BLACK -> canvas.drawColor(RunTrackPureBlack.toArgb())
            ShareCardBackground.PHOTO -> {
                if (backgroundPhoto != null && !backgroundPhoto.isRecycled) {
                    drawCenterCroppedBitmap(canvas, backgroundPhoto, width, height)
                    val scrimPaint = Paint().apply {
                        color = RunTrackPureBlack.copy(alpha = PHOTO_SCRIM_ALPHA).toArgb()
                    }
                    canvas.drawRect(0f, 0f, width, height, scrimPaint)
                } else {
                    canvas.drawColor(RunTrackPureBlack.toArgb())
                }
            }
        }
    }

    private fun drawCenterCroppedBitmap(
        canvas: Canvas,
        photo: Bitmap,
        destWidth: Float,
        destHeight: Float
    ) {
        val srcW = photo.width.toFloat()
        val srcH = photo.height.toFloat()
        if (srcW <= 0f || srcH <= 0f) return

        val scale = max(destWidth / srcW, destHeight / srcH)
        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val dx = (destWidth - scaledW) * 0.5f
        val dy = (destHeight - scaledH) * 0.5f

        val dstRect = Rect(
            dx.roundToInt(),
            dy.roundToInt(),
            (dx + scaledW).roundToInt(),
            (dy + scaledH).roundToInt()
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(photo, null, dstRect, paint)
    }

    private fun buildMetricBlocks(
        context: Context,
        data: ShareCardData,
        config: ShareCardConfig
    ): List<MetricBlock> = buildList {
        if (config.showDistance) {
            add(
                MetricBlock(
                    label = context.getString(R.string.share_label_distance),
                    value = PaceFormatter.formatDistanceKmIndonesian(data.distanceMeters)
                )
            )
        }
        if (config.showPace) {
            add(
                MetricBlock(
                    label = context.getString(R.string.share_label_pace),
                    value = PaceFormatter.formatPace(data.averagePaceSecondsPerKm)
                )
            )
        }
        if (config.showDuration) {
            add(
                MetricBlock(
                    label = context.getString(R.string.share_label_duration),
                    value = DurationFormatter.formatCompact(data.durationSeconds)
                )
            )
        }
        if (config.showSpeed) {
            add(
                MetricBlock(
                    label = context.getString(R.string.share_label_speed),
                    value = PaceFormatter.formatSpeedKmhIndonesian(data.averageSpeedKmh)
                )
            )
        }
        val kcal = data.calories
        if (config.showCalories && kcal != null) {
            add(
                MetricBlock(
                    label = context.getString(R.string.share_label_calories),
                    value = "${PaceFormatter.formatCalories(kcal)} ${context.getString(R.string.unit_kcal)}"
                )
            )
        }
    }

    private fun buildHeaderHeight(
        hasName: Boolean,
        hasDate: Boolean,
        namePaint: TextPaint,
        datePaint: TextPaint
    ): Float {
        var total = 0f
        if (hasName) {
            val fm = namePaint.fontMetrics
            total += (fm.descent - fm.ascent)
        }
        if (hasName && hasDate) {
            total += namePaint.textSize * 0.24f
        }
        if (hasDate) {
            val fm = datePaint.fontMetrics
            total += (fm.descent - fm.ascent)
        }
        return total
    }

    private fun drawFittedCenteredText(
        canvas: Canvas,
        text: String,
        centerX: Float,
        baselineY: Float,
        maxWidth: Float,
        paint: TextPaint
    ) {
        val originalSize = paint.textSize
        val measured = paint.measureText(text)
        if (measured > maxWidth && measured > 0f) {
            paint.textSize = originalSize * (maxWidth / measured)
        }
        canvas.drawText(text, centerX, baselineY, paint)
        paint.textSize = originalSize
    }

    private fun resolveColorArgb(option: ShareCardColorOption): Int = when (option) {
        ShareCardColorOption.WHITE -> RunTrackOnAccent.toArgb()
        ShareCardColorOption.BLACK -> RunTrackPureBlack.toArgb()
        ShareCardColorOption.ACCENT -> RunTrackAccent.toArgb()
    }

    private fun applyAlpha(colorArgb: Int, alphaFraction: Float): Int {
        val alpha = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt()
        return (colorArgb and 0x00FFFFFF) or (alpha shl 24)
    }

    companion object {
        private const val MIN_RENDER_SCALE = 0.25f
        private const val PNG_QUALITY = 100
        private const val MIME_PNG = "image/png"
        private const val SHARE_CACHE_SUBDIR = "share_cards"
        private const val FILE_PROVIDER_SUFFIX = ".fileprovider"
        private const val MAX_PHOTO_DIMENSION_PX = 1920
        private const val TABULAR_NUMS_FEATURE = "tnum"
        private const val LABEL_ALPHA = 0.78f
        private const val PHOTO_SCRIM_ALPHA = 0.24f
        private const val HORIZONTAL_PADDING_RATIO = 0.09f
        private const val MIN_TOP_MARGIN_RATIO = 0.06f
        private const val BASE_VALUE_SIZE_RATIO = 0.112f
        private const val BASE_LABEL_SIZE_RATIO = 0.032f
        private const val NAME_SIZE_RATIO = 0.044f
        private const val DATE_SIZE_RATIO = 0.030f
        private const val LABEL_LETTER_SPACING = 0.08f
        private const val DATE_LETTER_SPACING = 0.04f
        private const val ROUTE_BOX_WIDTH_RATIO = 0.68f
        private const val ROUTE_INNER_PADDING_RATIO = 0.08f
        private const val ROUTE_STROKE_RATIO = 0.0115f

        private val GALLERY_RELATIVE_PATH = "${Environment.DIRECTORY_PICTURES}/RUNTRACK"
        private val FILE_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)
    }
}
