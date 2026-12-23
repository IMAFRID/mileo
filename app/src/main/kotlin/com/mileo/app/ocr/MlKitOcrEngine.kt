package com.mileo.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Dual-pass ML Kit on-device text recognition engine for Indian fuel dispensers and odometers.
 *
 * Runs recognition on both the EXIF-oriented original bitmap and a contrast-enhanced LED/LCD pass,
 * reconstructs spatially aligned lines from ML Kit text blocks, and selects the strongest parse.
 */
class MlKitOcrEngine(private val context: Context) {

    /**
     * Recognizes and parses fuel dispenser telemetry (amount, liters, rate, density, brand) from [imageUri].
     */
    suspend fun recognizeDispenser(imageUri: Uri): DispenserOcrResult = withContext(Dispatchers.Default) {
        val orientedBitmap = ImagePreprocessor.loadOrientedBitmap(context, imageUri)
            ?: return@withContext DispenserOcrResult(
                confidence = OcrConfidence.LOW,
                warnings = listOf("Unable to decode captured image")
            )

        var enhancedBitmap: Bitmap? = null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        try {
            val originalText = runRecognizer(recognizer, orientedBitmap)
            enhancedBitmap = ImagePreprocessor.enhanceForLedLcdOcr(orientedBitmap)
            val enhancedText = runRecognizer(recognizer, enhancedBitmap)

            val candidateTexts = buildList {
                add(extractSpatialText(originalText))
                add(originalText.text)
                add(extractSpatialText(enhancedText))
                add(enhancedText.text)
                // Combined pass helps when one pass reads labels/brand and the other reads 7-segment digits.
                val origSpatial = extractSpatialText(originalText)
                val enhSpatial = extractSpatialText(enhancedText)
                if (origSpatial.isNotBlank() && enhSpatial.isNotBlank()) {
                    add("$origSpatial\n$enhSpatial")
                }
            }.filter { it.isNotBlank() }.distinct()

            if (candidateTexts.isEmpty()) {
                return@withContext DispenserOcrResult(
                    confidence = OcrConfidence.LOW,
                    warnings = listOf("No text recognized in image")
                )
            }

            candidateTexts
                .map { DispenserOcrParser.parse(it) }
                .maxByOrNull { scoreDispenserResult(it) }
                ?: DispenserOcrResult(
                    confidence = OcrConfidence.LOW,
                    warnings = listOf("No text recognized in image")
                )
        } catch (e: Exception) {
            DispenserOcrResult(
                confidence = OcrConfidence.LOW,
                warnings = listOf(e.localizedMessage ?: "On-device OCR failed")
            )
        } finally {
            recognizer.close()
            enhancedBitmap?.recycle()
            orientedBitmap.recycle()
        }
    }

    /**
     * Recognizes and parses an odometer reading from [imageUri], validating against [previousOdometerKm] if supplied.
     */
    suspend fun recognizeOdometer(
        imageUri: Uri,
        previousOdometerKm: Double? = null
    ): OdometerOcrResult = withContext(Dispatchers.Default) {
        val orientedBitmap = ImagePreprocessor.loadOrientedBitmap(context, imageUri)
            ?: return@withContext OdometerOcrResult(
                confidence = OcrConfidence.LOW,
                warning = "Unable to decode captured image"
            )

        var enhancedBitmap: Bitmap? = null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        try {
            val originalText = runRecognizer(recognizer, orientedBitmap)
            enhancedBitmap = ImagePreprocessor.enhanceForLedLcdOcr(orientedBitmap)
            val enhancedText = runRecognizer(recognizer, enhancedBitmap)

            val candidateTexts = buildList {
                add(extractSpatialText(originalText))
                add(originalText.text)
                add(extractSpatialText(enhancedText))
                add(enhancedText.text)
            }.filter { it.isNotBlank() }.distinct()

            if (candidateTexts.isEmpty()) {
                return@withContext OdometerOcrResult(
                    confidence = OcrConfidence.LOW,
                    warning = "No text recognized in image"
                )
            }

            candidateTexts
                .map { OdometerOcrParser.parse(it, previousOdometerKm) }
                .maxByOrNull { scoreOdometerResult(it) }
                ?: OdometerOcrResult(
                    confidence = OcrConfidence.LOW,
                    warning = "No text recognized in image"
                )
        } catch (e: Exception) {
            OdometerOcrResult(
                confidence = OcrConfidence.LOW,
                warning = e.localizedMessage ?: "On-device OCR failed"
            )
        } finally {
            recognizer.close()
            enhancedBitmap?.recycle()
            orientedBitmap.recycle()
        }
    }

    private suspend fun runRecognizer(recognizer: TextRecognizer, bitmap: Bitmap): Text {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (continuation.isActive) {
                        continuation.resume(visionText)
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(error)
                    }
                }
        }
    }

    /**
     * Reconstructs reading-order rows from ML Kit [Text.Line] bounding boxes so side-by-side
     * labels and 7-segment values stay on the same line.
     */
    private fun extractSpatialText(visionText: Text): String {
        val allLines = visionText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return visionText.text

        val sortedByTop = allLines.sortedBy { it.boundingBox?.centerY() ?: Int.MAX_VALUE }
        val rows = mutableListOf<MutableList<Text.Line>>()

        for (line in sortedByTop) {
            val box = line.boundingBox
            if (box == null) {
                rows += mutableListOf(line)
                continue
            }
            val centerY = box.centerY()
            val matchingRow = rows.lastOrNull { row ->
                val anchorBox = row.firstOrNull()?.boundingBox ?: return@lastOrNull false
                val tolerance = (anchorBox.height().coerceAtLeast(16) * 0.6f).toInt()
                kotlin.math.abs(centerY - anchorBox.centerY()) <= tolerance
            }
            if (matchingRow != null) {
                matchingRow += line
            } else {
                rows += mutableListOf(line)
            }
        }

        return rows.joinToString(separator = "\n") { row ->
            row.sortedBy { it.boundingBox?.left ?: Int.MAX_VALUE }
                .joinToString(separator = " ") { it.text.trim() }
        }
    }

    private fun scoreDispenserResult(result: DispenserOcrResult): Int {
        var score = 0
        if (result.consistencyVerified) score += 100
        score += when (result.confidence) {
            OcrConfidence.HIGH -> 50
            OcrConfidence.MEDIUM -> 25
            OcrConfidence.LOW -> 0
        }
        if (result.totalAmountInr != null) score += 12
        if (result.liters != null) score += 12
        if (result.pricePerLiterInr != null) score += 12
        if (result.densityKgM3 != null) score += 6
        if (result.detectedBrand != null) score += 4
        if (result.warnings.isEmpty()) score += 3
        return score
    }

    private fun scoreOdometerResult(result: OdometerOcrResult): Int {
        var score = 0
        if (result.odometerKm != null) score += 20
        score += when (result.confidence) {
            OcrConfidence.HIGH -> 50
            OcrConfidence.MEDIUM -> 25
            OcrConfidence.LOW -> 0
        }
        if (result.warning == null) score += 10
        score += result.candidateReadings.size.coerceAtMost(5)
        return score
    }
}
