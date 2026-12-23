package com.mileo.app.ocr

import kotlin.math.abs
import kotlin.math.round

/**
 * Pure-Kotlin parser for digital and analog-drum vehicle odometer displays.
 *
 * Designed with zero Android framework dependencies so it can be unit-tested directly on the JVM.
 */
object OdometerOcrParser {

    private enum class ReadingKind {
        EXPLICIT_ODO,
        KM_LABELED,
        UNLABELED,
        TRIP_OR_RANGE
    }

    private data class OdoCandidate(
        val value: Double,
        val isInteger: Boolean,
        val digitCountBeforeDecimal: Int,
        val kind: ReadingKind,
        val score: Double
    )

    private val TIME_REGEX = Regex("""\b\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AP]M)?\b""", RegexOption.IGNORE_CASE)
    private val DATE_REGEX = Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b""")
    private val SPEED_REGEX = Regex("""\b[0-9OoIl|]+\s*(?:km\s*/\s*h(?:r)?|kmph|kmh|mph)\b""", RegexOption.IGNORE_CASE)
    private val RPM_TOKEN_REGEX = Regex("""\bx\s*1000\b|\b[0-9OoIl|]+\s*rpm\b""", RegexOption.IGNORE_CASE)
    private val RPM_LINE_REGEX = Regex("""\b(?:rpm|x\s*1000|tacho)\b""", RegexOption.IGNORE_CASE)
    private val ECONOMY_REGEX = Regex("""\b[0-9OoIl.,]+\s*(?:km\s*/\s*l|kmpl|l\s*/\s*100\s*km|mpg)\b""", RegexOption.IGNORE_CASE)
    private val TEMP_VOLTAGE_REGEX = Regex("""\b[0-9OoIl.,]+\s*(?:°\s*[CF]|deg\s*[CF]|v(?:olts?)?)\b""", RegexOption.IGNORE_CASE)
    private val SPACE_AROUND_DOT_REGEX = Regex("""(?<=\d)\s*\.\s*(?=\d)""")

    private val ODO_LABEL_REGEX = Regex("""\b(ODO(?:METER)?|TOTAL)\b""", RegexOption.IGNORE_CASE)
    private val TRIP_OR_RANGE_REGEX = Regex("""\b(TRIP(?:\s*[AB12])?|TRP(?:\s*[AB12])?|DTE|RANGE|AVG|FE|MILEAGE)\b""", RegexOption.IGNORE_CASE)
    private val KM_SUFFIX_REGEX = Regex("""^\s*km\b(?!\s*/\s*[hl])""", RegexOption.IGNORE_CASE)
    private val KM_LINE_REGEX = Regex("""\bkm\b(?!\s*/\s*[hl])""", RegexOption.IGNORE_CASE)

    private val RAW_NUMBER_TOKEN_REGEX = Regex("""[0-9OoIl|]*\d[0-9OoIl|]*(?:[.,][0-9OoIl|]+)*""")

    private const val MIN_PLAUSIBLE_ODO_KM = 10.0
    private const val MAX_PLAUSIBLE_ODO_KM = 999_999.9
    private const val MAX_REASONABLE_JUMP_KM = 5_000.0

    /**
     * Parses [rawText] from an instrument cluster / odometer into [OdometerOcrResult].
     *
     * When [previousOdometerKm] is provided, prefers the smallest plausible candidate
     * `>= previousOdometerKm` within `+5000 km`, and surfaces a warning if all candidates
     * fall below [previousOdometerKm].
     */
    fun parse(rawText: String, previousOdometerKm: Double? = null): OdometerOcrResult {
        if (rawText.isBlank()) {
            return OdometerOcrResult(
                confidence = OcrConfidence.LOW,
                rawText = rawText,
                warning = "No text detected"
            )
        }

        val allCandidates = extractCandidates(rawText)
        val primaryCandidates = allCandidates.filter { it.kind != ReadingKind.TRIP_OR_RANGE }
        val tripCandidates = allCandidates.filter { it.kind == ReadingKind.TRIP_OR_RANGE }

        val usingTripFallback = primaryCandidates.isEmpty() && tripCandidates.isNotEmpty()
        val activePool = if (primaryCandidates.isNotEmpty()) primaryCandidates else tripCandidates

        if (activePool.isEmpty()) {
            return OdometerOcrResult(
                confidence = OcrConfidence.LOW,
                rawText = rawText,
                warning = "No plausible odometer reading found"
            )
        }

        val orderedCandidates = activePool
            .sortedByDescending { it.score }
            .map { it.value }
            .distinct()

        var warning: String? = if (usingTripFallback) {
            "Only trip/range reading detected; verify total odometer"
        } else {
            null
        }

        val chosen: OdoCandidate
        val confidence: OcrConfidence

        if (previousOdometerKm != null && previousOdometerKm >= 0.0) {
            val inWindow = activePool.filter {
                it.value >= previousOdometerKm && it.value <= previousOdometerKm + MAX_REASONABLE_JUMP_KM
            }
            val abovePrev = activePool.filter { it.value >= previousOdometerKm }

            when {
                inWindow.isNotEmpty() -> {
                    // Prefer explicit ODO/TOTAL inside window, else smallest plausible >= previousOdometerKm.
                    chosen = inWindow.minWith(
                        compareBy<OdoCandidate>(
                            { if (it.kind == ReadingKind.EXPLICIT_ODO) 0 else 1 },
                            { it.value }
                        )
                    )
                    confidence = when {
                        usingTripFallback -> OcrConfidence.LOW
                        chosen.kind == ReadingKind.EXPLICIT_ODO ||
                            chosen.kind == ReadingKind.KM_LABELED ||
                            chosen.digitCountBeforeDecimal in 4..6 -> OcrConfidence.HIGH
                        else -> OcrConfidence.MEDIUM
                    }
                }

                abovePrev.isNotEmpty() -> {
                    chosen = abovePrev.minWith(
                        compareBy<OdoCandidate>(
                            { if (it.kind == ReadingKind.EXPLICIT_ODO) 0 else 1 },
                            { it.value }
                        )
                    )
                    warning = "Large jump from previous odometer (${formatKm(previousOdometerKm)} km -> ${formatKm(chosen.value)} km)"
                    confidence = if (usingTripFallback) OcrConfidence.LOW else OcrConfidence.MEDIUM
                }

                else -> {
                    chosen = activePool.maxBy { it.score }
                    warning = "Reading (${formatKm(chosen.value)} km) is lower than previous odometer (${formatKm(previousOdometerKm)} km)"
                    confidence = OcrConfidence.LOW
                }
            }
        } else {
            chosen = activePool.maxBy { it.score }
            confidence = when {
                usingTripFallback -> OcrConfidence.LOW
                chosen.kind == ReadingKind.EXPLICIT_ODO -> OcrConfidence.HIGH
                chosen.kind == ReadingKind.KM_LABELED && chosen.digitCountBeforeDecimal in 3..6 -> OcrConfidence.HIGH
                chosen.isInteger && chosen.digitCountBeforeDecimal in 4..6 && activePool.size == 1 -> OcrConfidence.HIGH
                chosen.digitCountBeforeDecimal in 3..6 -> OcrConfidence.MEDIUM
                else -> OcrConfidence.LOW
            }
        }

        return OdometerOcrResult(
            odometerKm = chosen.value,
            candidateReadings = orderedCandidates,
            confidence = confidence,
            rawText = rawText,
            warning = warning
        )
    }

    private fun extractCandidates(rawText: String): List<OdoCandidate> {
        val candidates = mutableListOf<OdoCandidate>()
        var pendingKind: ReadingKind? = null

        for (rawLine in rawText.lines()) {
            if (rawLine.isBlank()) continue

            val sanitized = sanitizeLine(rawLine)
            val isRpmLine = RPM_LINE_REGEX.containsMatchIn(sanitized)
            val lineKind = classifyLineKind(sanitized)

            val matches = RAW_NUMBER_TOKEN_REGEX.findAll(sanitized).toList()
            if (matches.isEmpty()) {
                pendingKind = if (lineKind != ReadingKind.UNLABELED) lineKind else null
                continue
            }

            val fallbackKind = if (lineKind != ReadingKind.UNLABELED) lineKind else (pendingKind ?: ReadingKind.UNLABELED)
            pendingKind = null

            for (i in matches.indices) {
                val match = matches[i]

                val prevEnd = if (i == 0) 0 else matches[i - 1].range.last + 1
                val nextStart = if (i == matches.lastIndex) sanitized.length else matches[i + 1].range.first

                val prefix = sanitized.substring(prevEnd, match.range.first)
                val suffix = sanitized.substring(match.range.last + 1, nextStart)

                // Skip numbers attached to RPM / tacho labels unless explicitly labeled ODO/KM.
                val tokenKind = determineTokenKind(prefix, suffix, fallbackKind)
                if (tokenKind != ReadingKind.EXPLICIT_ODO && tokenKind != ReadingKind.KM_LABELED) {
                    if (isRpmLine && match.value.length <= 4) continue
                    if (RPM_LINE_REGEX.containsMatchIn(prefix) || RPM_LINE_REGEX.containsMatchIn(suffix)) continue
                }

                val parsed = parseNormalizedOdoNumber(match.value) ?: continue
                val value = parsed.value
                if (value < MIN_PLAUSIBLE_ODO_KM || value > MAX_PLAUSIBLE_ODO_KM) continue
                val score = scoreCandidate(
                    value = value,
                    isInteger = parsed.isInteger,
                    digitCountBeforeDecimal = parsed.intDigits,
                    kind = tokenKind
                )

                candidates += OdoCandidate(
                    value = value,
                    isInteger = parsed.isInteger,
                    digitCountBeforeDecimal = parsed.intDigits,
                    kind = tokenKind,
                    score = score
                )
            }
        }

        return candidates
    }

    private fun sanitizeLine(line: String): String {
        var s = line
        s = TIME_REGEX.replace(s, " ")
        s = DATE_REGEX.replace(s, " ")
        s = SPEED_REGEX.replace(s, " ")
        s = RPM_TOKEN_REGEX.replace(s, " ")
        s = ECONOMY_REGEX.replace(s, " ")
        s = TEMP_VOLTAGE_REGEX.replace(s, " ")
        s = SPACE_AROUND_DOT_REGEX.replace(s, ".")
        return s
    }

    private fun classifyLineKind(line: String): ReadingKind = when {
        ODO_LABEL_REGEX.containsMatchIn(line) -> ReadingKind.EXPLICIT_ODO
        TRIP_OR_RANGE_REGEX.containsMatchIn(line) -> ReadingKind.TRIP_OR_RANGE
        KM_LINE_REGEX.containsMatchIn(line) -> ReadingKind.KM_LABELED
        else -> ReadingKind.UNLABELED
    }

    private fun determineTokenKind(
        prefix: String,
        suffix: String,
        fallbackKind: ReadingKind
    ): ReadingKind {
        return when {
            ODO_LABEL_REGEX.containsMatchIn(prefix) || ODO_LABEL_REGEX.containsMatchIn(suffix) ->
                ReadingKind.EXPLICIT_ODO
            TRIP_OR_RANGE_REGEX.containsMatchIn(prefix) || TRIP_OR_RANGE_REGEX.containsMatchIn(suffix) ->
                ReadingKind.TRIP_OR_RANGE
            KM_SUFFIX_REGEX.containsMatchIn(suffix) && fallbackKind != ReadingKind.TRIP_OR_RANGE ->
                ReadingKind.KM_LABELED
            else -> fallbackKind
        }
    }

    private data class ParsedOdoNumber(
        val value: Double,
        val isInteger: Boolean,
        val intDigits: Int
    )

    private fun parseNormalizedOdoNumber(rawToken: String): ParsedOdoNumber? {
        val hasDigit = rawToken.any { it.isDigit() }
        if (!hasDigit) return null

        val mapped = buildString(rawToken.length) {
            for (ch in rawToken) {
                when (ch) {
                    'O', 'o' -> append('0')
                    'I', 'l', '|' -> append('1')
                    else -> append(ch)
                }
            }
        }

        val normalized = normalizeCommas(mapped)
        val value = normalized.toDoubleOrNull() ?: return null
        if (!value.isFinite()) return null

        val dotIdx = normalized.indexOf('.')
        val isInteger = dotIdx < 0 || normalized.substring(dotIdx + 1).all { it == '0' }
        val intPart = if (dotIdx >= 0) normalized.substring(0, dotIdx) else normalized
        val intDigits = intPart.trimStart('0').length.coerceAtLeast(1)

        val rounded = round(value * 10.0) / 10.0
        return ParsedOdoNumber(
            value = rounded,
            isInteger = isInteger,
            intDigits = intDigits
        )
    }

    private fun normalizeCommas(token: String): String {
        if (!token.contains(',')) return token
        if (token.contains('.')) return token.replace(",", "")
        val commaCount = token.count { it == ',' }
        if (commaCount == 1) {
            val afterComma = token.length - token.indexOf(',') - 1
            // e.g. "14528,4" -> "14528.4", whereas "14,528" -> "14528"
            return if (afterComma == 1) token.replace(',', '.') else token.replace(",", "")
        }
        return token.replace(",", "")
    }

    private fun scoreCandidate(
        value: Double,
        isInteger: Boolean,
        digitCountBeforeDecimal: Int,
        kind: ReadingKind
    ): Double {
        var score = 0.0
        score += when (kind) {
            ReadingKind.EXPLICIT_ODO -> 30.0
            ReadingKind.KM_LABELED -> 16.0
            ReadingKind.UNLABELED -> 0.0
            ReadingKind.TRIP_OR_RANGE -> -20.0
        }

        score += when (digitCountBeforeDecimal) {
            in 4..6 -> 12.0
            3 -> 6.0
            2 -> 1.0
            else -> 0.0
        }

        if (isInteger) score += 3.0
        if (value in 100.0..500_000.0) score += 2.0
        // Slight tie-breaker favoring larger realistic totals over tiny sub-100 numbers when unlabeled.
        score += (value / 1_000_000.0).coerceAtMost(0.99)
        return score
    }

    /**
     * Computes the total odometer reading by adding [tripKm] to [previousOdometerKm]
     * for vehicles that only display Trip A/B.
     */
    fun resolveWithTripMeter(tripKm: Double, previousOdometerKm: Double): Double {
        return previousOdometerKm + tripKm
    }

    private fun formatKm(value: Double): String {
        return if (abs(value - round(value)) < 0.05) {
            round(value).toLong().toString()
        } else {
            val tenths = round(value * 10.0) / 10.0
            tenths.toString()
        }
    }
}
