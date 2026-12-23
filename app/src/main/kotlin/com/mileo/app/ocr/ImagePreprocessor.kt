package com.mileo.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Bitmap decoding, EXIF orientation correction, LED/LCD contrast enhancement,
 * and internal scan storage helpers for on-device OCR.
 */
object ImagePreprocessor {

    private const val SCANS_DIR = "scans"

    /**
     * Loads a [Bitmap] from [uri], subsampling down to [maxDimension] and applying EXIF orientation.
     * Returns `null` if the URI cannot be opened or decoded.
     */
    fun loadOrientedBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1600
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openInputStream(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val sampleSize = calculateInSampleSize(
                width = bounds.outWidth,
                height = bounds.outHeight,
                maxDimension = maxDimension
            )

            val exifOrientation = openInputStream(context, uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = openInputStream(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val oriented = applyExifOrientation(decoded, exifOrientation)
            if (oriented !== decoded) {
                decoded.recycle()
            }

            val scaled = scaleDownIfNeeded(oriented, maxDimension)
            if (scaled !== oriented) {
                oriented.recycle()
            }
            scaled
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Produces a high-contrast grayscale + percentile-stretched copy of [source]
     * optimized for 7-segment LED/LCD fuel dispenser displays and backlit odometers under glare.
     */
    fun enhanceForLedLcdOcr(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val grayscale = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        Canvas(grayscale).drawBitmap(source, 0f, 0f, paint)

        val totalPixels = width * height
        if (totalPixels == 0) return grayscale

        val pixels = IntArray(totalPixels)
        grayscale.getPixels(pixels, 0, width, 0, 0, width, height)

        // Build luminance histogram to find 2nd and 98th percentile bounds (ignores specular glare outliers).
        val histogram = IntArray(256)
        for (px in pixels) {
            val lum = px and 0xFF
            histogram[lum]++
        }

        val lowThresholdCount = (totalPixels * 0.02f).roundToInt()
        val highThresholdCount = (totalPixels * 0.98f).roundToInt()

        var cumulative = 0
        var low = 0
        var high = 255
        var foundLow = false
        for (bin in 0..255) {
            cumulative += histogram[bin]
            if (!foundLow && cumulative >= lowThresholdCount) {
                low = bin
                foundLow = true
            }
            if (cumulative >= highThresholdCount) {
                high = bin
                break
            }
        }

        val span = max(high - low, 16)
        val lut = IntArray(256)
        for (v in 0..255) {
            // Linear stretch followed by subtle S-curve contrast boost around midtones.
            val norm = ((v - low).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            val boosted = (norm * norm * (3f - 2f * norm))
            val out = (boosted * 255f).roundToInt().coerceIn(0, 255)
            lut[v] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
        }

        for (i in pixels.indices) {
            pixels[i] = lut[pixels[i] and 0xFF]
        }
        grayscale.setPixels(pixels, 0, width, 0, 0, width, height)
        return grayscale
    }

    /**
     * Saves [bitmap] as a JPEG inside `context.filesDir/scans/` and returns a `FileProvider` URI
     * (falling back to a `file://` URI if the FileProvider authority is unavailable).
     */
    fun saveBitmapToInternalScans(
        context: Context,
        bitmap: Bitmap,
        prefix: String
    ): Uri {
        val scansDir = File(context.filesDir, SCANS_DIR).apply { mkdirs() }
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "scan" }
        val outFile = File(scansDir, "${safePrefix}_${System.currentTimeMillis()}.jpg")

        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            fos.flush()
        }

        return try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
        } catch (_: IllegalArgumentException) {
            Uri.fromFile(outFile)
        }
    }

    private fun openInputStream(context: Context, uri: Uri): InputStream? {
        return context.contentResolver.openInputStream(uri)
            ?: uri.path?.takeIf { uri.scheme == "file" }?.let { File(it).inputStream() }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        while (largest / inSampleSize > maxDimension * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
