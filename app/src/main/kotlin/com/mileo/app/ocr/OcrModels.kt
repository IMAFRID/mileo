package com.mileo.app.ocr

/**
 * Confidence level assigned to an on-device OCR parse result.
 */
enum class OcrConfidence(val label: String) {
    HIGH("High Confidence"),
    MEDIUM("Verify Values"),
    LOW("Low / Manual Check")
}

/**
 * Parsed telemetry from an Indian fuel dispenser 7-segment display or printed pump receipt.
 */
data class DispenserOcrResult(
    val totalAmountInr: Double? = null,
    val pricePerLiterInr: Double? = null,
    val liters: Double? = null,
    val densityKgM3: Double? = null,
    val detectedBrand: String? = null,
    val consistencyVerified: Boolean = false,
    val confidence: OcrConfidence = OcrConfidence.LOW,
    val rawText: String = "",
    val warnings: List<String> = emptyList()
)

/**
 * Parsed odometer reading from a digital or analog-drum vehicle instrument cluster.
 */
data class OdometerOcrResult(
    val odometerKm: Double? = null,
    val candidateReadings: List<Double> = emptyList(),
    val confidence: OcrConfidence = OcrConfidence.LOW,
    val rawText: String = "",
    val warning: String? = null
)
