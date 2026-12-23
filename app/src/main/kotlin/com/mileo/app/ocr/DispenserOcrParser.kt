package com.mileo.app.ocr

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

/**
 * Pure-Kotlin parser for Indian fuel dispenser 7-segment LED/LCD displays and printed pump receipts.
 *
 * Designed with zero Android framework dependencies so it can be unit-tested directly on the JVM.
 */
object DispenserOcrParser {

    private enum class FieldHint {
        AMOUNT,
        VOLUME,
        RATE,
        DENSITY,
        IGNORE,
        NONE
    }

    private data class NumericCandidate(
        val id: Int,
        val value: Double,
        val rawToken: String,
        val decimalPlaces: Int,
        val hint: FieldHint,
        val lineIndex: Int
    )

    private val DATE_REGEX = Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b|\b\d{4}[/-]\d{1,2}[/-]\d{1,2}\b""")
    private val TIME_REGEX = Regex("""\b\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AP]M)?\b""", RegexOption.IGNORE_CASE)
    private val KG_M3_REGEX = Regex("""\bKG\s*/\s*M(?:\s*\^?\s*3|³)?\b""", RegexOption.IGNORE_CASE)
    private val FUEL_GRADE_REGEX = Regex("""\b(?:XP\s*95|XP\s*100|POWER\s*95|POWER\s*99|SPEED\s*97|E\s*20|E\s*10|BS\s*[46]|BS\s*IV|BS\s*VI)\b""", RegexOption.IGNORE_CASE)
    private val SPACE_AROUND_DOT_REGEX = Regex("""(?<=\d)\s*\.\s*(?=\d)""")

    // Matches numeric tokens including common 7-segment OCR substitutions (O/o -> 0, I/l/| -> 1).
    private val RAW_NUMBER_TOKEN_REGEX = Regex("""[0-9OoIl|]*\d[0-9OoIl|]*(?:[.,][0-9OoIl|]+)*""")

    private val IGNORE_LINE_REGEX = Regex(
        """\b(BILL\s*NO|INV(?:OICE)?|RECEIPT\s*NO|TXN|TRANS(?:ACTION)?|NOZZLE|PUMP\s*NO|BAY|GST(?:IN)?|TIN|VAT|MOBILE|MOB|TEL|PHONE|PIN\s*CODE|AUTH|CARD\s*NO|UTR|RRN|STAN|BATCH|VEHICLE|VEH\s*NO|ODO(?:METER)?|DATE|TIME|FSSAI|IFSC|TERMINAL|MERCHANT|TID|MID)\b""",
        RegexOption.IGNORE_CASE
    )

    private val DENSITY_LABEL_REGEX = Regex("""\b(DENS(?:ITY)?|SP\.?\s*GR|KG_PER_M3)\b""", RegexOption.IGNORE_CASE)
    private val RATE_LABEL_REGEX = Regex("""(?:RS\.?|INR|₹)\s*/\s*(?:L(?:TR|ITRE?S?)?|KWH|KG)\b|/\s*(?:L(?:TR|ITRE?S?)?|KWH|KG)\b|\b(RATE|PRICE|UNIT\s*PRICE|SELLING\s*PRICE|RSP)\b""", RegexOption.IGNORE_CASE)
    private val VOLUME_LABEL_REGEX = Regex("""\b(VOL(?:UME)?|LTRS?|LITRE?S?|QTY|QUANTITY|DELIVERED|KWH|UNITS?|ENERGY)\b|\bKG\b(?!\s*/\s*M)""", RegexOption.IGNORE_CASE)
    private val AMOUNT_LABEL_REGEX = Regex("""₹|\b(SALE|AMT|AMOUNT|TOTAL|NET\s*AMT|PAYABLE|RUPEES?|RS\.?|INR)\b""", RegexOption.IGNORE_CASE)

    private val EV_CONTEXT_REGEX = Regex("""\b(KWH|EV)\b""", RegexOption.IGNORE_CASE)
    private val EV_BRANDS = setOf("Ather", "Tata Power", "Statiq", "Zeon", "Jio-bp pulse")

    private val BRAND_PATTERNS: List<Pair<String, Regex>> = listOf(
        "Jio-bp pulse" to Regex("""\b(jio[-\s]*bp\s*pulse)\b""", RegexOption.IGNORE_CASE),
        "Ather" to Regex("""\b(ather(?:\s*grid)?)\b""", RegexOption.IGNORE_CASE),
        "Tata Power" to Regex("""\b(tata\s*power(?:\s*ez\s*charge)?)\b""", RegexOption.IGNORE_CASE),
        "Statiq" to Regex("""\b(statiq)\b""", RegexOption.IGNORE_CASE),
        "Zeon" to Regex("""\b(zeon(?:\s*charging)?)\b""", RegexOption.IGNORE_CASE),
        "GAIL" to Regex("""\b(gail(?:\s*gas)?)\b""", RegexOption.IGNORE_CASE),
        "IGL" to Regex("""\b(igl|indraprastha\s*gas)\b""", RegexOption.IGNORE_CASE),
        "MGL" to Regex("""\b(mgl|mahanagar\s*gas)\b""", RegexOption.IGNORE_CASE),
        "Adani Gas" to Regex("""\b(adani(?:\s*total)?\s*gas)\b""", RegexOption.IGNORE_CASE),
        "IndianOil" to Regex("""\b(indian\s*oil|iocl|xtrapremium|xtragreen|xp\s*95|xp\s*100|servox)\b""", RegexOption.IGNORE_CASE),
        "BPCL" to Regex("""\b(bpcl|bharat\s*petroleum|speed\s*97|mak\s*lube)\b""", RegexOption.IGNORE_CASE),
        "HPCL" to Regex("""\b(hpcl|hindustan\s*petroleum|po?wer\s*95|hp\s*petrol|hp\s*pay)\b""", RegexOption.IGNORE_CASE),
        "Shell" to Regex("""\b(shell|v-?power)\b""", RegexOption.IGNORE_CASE),
        "Nayara" to Regex("""\b(nayara|essar)\b""", RegexOption.IGNORE_CASE),
        "Jio-bp" to Regex("""\b(jio[-\s]*bp|jiobp|reliance\s*bp)\b""", RegexOption.IGNORE_CASE)
    )

    private const val MIN_RATE_INR = 65.0
    private const val MAX_RATE_INR = 145.0
    private const val MIN_RATE_EV_INR = 5.0
    private const val MAX_RATE_EV_INR = 150.0
    private const val MIN_DENSITY_UNLABELED = 680.0
    private const val MAX_DENSITY_UNLABELED = 880.0
    private const val MIN_DENSITY_LABELED = 650.0
    private const val MAX_DENSITY_LABELED = 920.0
    private const val CONSISTENCY_TOLERANCE = 0.03

    /**
     * Parses [rawText] from a fuel dispenser display or printed pump receipt into [DispenserOcrResult].
     */
    fun parse(rawText: String): DispenserOcrResult {
        if (rawText.isBlank()) {
            return DispenserOcrResult(
                confidence = OcrConfidence.LOW,
                rawText = rawText,
                warnings = listOf("No text detected")
            )
        }

        val detectedBrand = detectBrand(rawText)
        val isEv = detectedBrand in EV_BRANDS || EV_CONTEXT_REGEX.containsMatchIn(rawText)
        val rateRange = if (isEv) MIN_RATE_EV_INR..MAX_RATE_EV_INR else MIN_RATE_INR..MAX_RATE_INR
        val candidates = extractCandidates(rawText)
        val nonIgnored = candidates.filter { it.hint != FieldHint.IGNORE }

        if (nonIgnored.isEmpty()) {
            return DispenserOcrResult(
                detectedBrand = detectedBrand,
                confidence = OcrConfidence.LOW,
                rawText = rawText,
                warnings = listOf("No numeric fuel values detected")
            )
        }

        val warnings = mutableListOf<String>()

        // 1. Try explicit labeled density first so it isn't confused with amount/rate.
        val explicitDensity = nonIgnored
            .filter { it.hint == FieldHint.DENSITY && it.value in MIN_DENSITY_LABELED..MAX_DENSITY_LABELED }
            .maxByOrNull { if (it.decimalPlaces > 0) 1 else 0 }

        // Pool for A/L/R excludes explicitly labeled density.
        val corePool = nonIgnored.filter { it.id != explicitDensity?.id }

        // 2. Attempt full 3-way mathematical consistency verification: |A - L * R| / max(A, 1.0) <= 0.03
        val verifiedTriple = findBestConsistentTriple(corePool, rateRange)

        var totalAmount: Double? = null
        var liters: Double? = null
        var rate: Double? = null
        var consistencyVerified = false
        val usedIds = mutableSetOf<Int>()

        if (verifiedTriple != null) {
            totalAmount = verifiedTriple.amount.value
            liters = verifiedTriple.liters.value
            rate = verifiedTriple.rate.value
            consistencyVerified = true
            usedIds += verifiedTriple.amount.id
            usedIds += verifiedTriple.liters.id
            usedIds += verifiedTriple.rate.id
        } else {
            // 3. Fallback to labeled / heuristic extraction when triple consistency isn't achieved.
            val labeledAmount = corePool.firstOrNull { it.hint == FieldHint.AMOUNT && it.value >= 10.0 }
            val minLabeledRate = if (isEv) MIN_RATE_EV_INR else 40.0
            val labeledRate = corePool.firstOrNull { it.hint == FieldHint.RATE && it.value in minLabeledRate..200.0 }
            val labeledVolume = corePool.firstOrNull { it.hint == FieldHint.VOLUME && it.value in 0.05..5000.0 }

            totalAmount = labeledAmount?.value
            rate = labeledRate?.value
            liters = labeledVolume?.value
            labeledAmount?.let { usedIds += it.id }
            labeledRate?.let { usedIds += it.id }
            labeledVolume?.let { usedIds += it.id }

            // Fill missing rate/amount from unlabeled candidates if needed.
            if (rate == null) {
                val inferredRate = corePool
                    .filter { it.id !in usedIds && it.hint == FieldHint.NONE && it.value in rateRange }
                    .maxByOrNull { scoreRateCandidate(it) }
                if (inferredRate != null) {
                    rate = inferredRate.value
                    usedIds += inferredRate.id
                }
            }

            if (totalAmount == null) {
                val inferredAmount = corePool
                    .filter { it.id !in usedIds && it.hint == FieldHint.NONE && it.value >= 10.0 }
                    .filter { candidate ->
                        // Avoid stealing an unlabeled density-like value (7xx.x / 8xx.x with 1 decimal) when nothing else points to amount.
                        !(candidate.value in MIN_DENSITY_UNLABELED..MAX_DENSITY_UNLABELED &&
                            candidate.decimalPlaces == 1 &&
                            corePool.any { it.id != candidate.id && it.id !in usedIds && it.value >= 10.0 })
                    }
                    .maxByOrNull { scoreAmountCandidate(it, rate) }
                if (inferredAmount != null) {
                    totalAmount = inferredAmount.value
                    usedIds += inferredAmount.id
                }
            }

            if (liters == null) {
                val inferredVolume = corePool
                    .filter { it.id !in usedIds && it.hint == FieldHint.NONE && it.value in 0.05..500.0 }
                    .filter { it.value !in MIN_DENSITY_UNLABELED..MAX_DENSITY_UNLABELED }
                    .firstOrNull { candidate ->
                        // Prefer something that isn't obviously a rate if rate wasn't found yet.
                        rate != null || candidate.value !in rateRange
                    }
                if (inferredVolume != null && totalAmount != null && rate != null) {
                    val relErr = abs(totalAmount - inferredVolume.value * rate) / max(totalAmount, 1.0)
                    if (relErr <= 0.10) {
                        liters = inferredVolume.value
                        usedIds += inferredVolume.id
                    }
                } else if (inferredVolume != null && totalAmount == null && rate == null) {
                    liters = inferredVolume.value
                    usedIds += inferredVolume.id
                }
            }

            // 4. Compute liters when totalAmountInr & pricePerLiterInr are both present and liters is missing.
            if (totalAmount != null && rate != null && liters == null && rate > 0.0) {
                liters = roundTo2Decimals(totalAmount / rate)
                warnings += "Liters calculated from Total ÷ Rate"
            } else if (totalAmount != null && liters != null && rate != null && rate > 0.0) {
                val relErr = abs(totalAmount - liters * rate) / max(totalAmount, 1.0)
                if (relErr > CONSISTENCY_TOLERANCE) {
                    warnings += "Amount, liters, and rate failed consistency check (A ≈ L × R)"
                } else {
                    consistencyVerified = true
                }
            }
        }

        // 5. Extract density (explicit label first, else unused value in 680.0..880.0).
        val density: Double? = explicitDensity?.value ?: corePool
            .filter { it.id !in usedIds && it.value in MIN_DENSITY_UNLABELED..MAX_DENSITY_UNLABELED }
            .filter { it.hint == FieldHint.DENSITY || it.hint == FieldHint.NONE }
            .maxByOrNull { candidate ->
                var score = 0
                if (candidate.decimalPlaces == 1) score += 4
                if (candidate.value in 700.0..870.0) score += 2
                if (candidate.decimalPlaces > 0) score += 1
                score
            }?.also { usedIds += it.id }?.value

        val confidence = determineConfidence(
            consistencyVerified = consistencyVerified,
            totalAmount = totalAmount,
            liters = liters,
            rate = rate,
            warnings = warnings
        )

        if (totalAmount == null && liters == null && rate == null && density == null) {
            warnings += "Could not classify fuel dispenser numbers"
        }

        return DispenserOcrResult(
            totalAmountInr = totalAmount?.let(::roundTo2Decimals),
            pricePerLiterInr = rate?.let(::roundTo2Decimals),
            liters = liters?.let(::roundTo2Decimals),
            densityKgM3 = density?.let(::roundTo2Decimals),
            detectedBrand = detectedBrand,
            consistencyVerified = consistencyVerified,
            confidence = confidence,
            rawText = rawText,
            warnings = warnings
        )
    }

    private fun detectBrand(rawText: String): String? {
        for ((brand, regex) in BRAND_PATTERNS) {
            if (regex.containsMatchIn(rawText)) return brand
        }
        return null
    }

    private fun extractCandidates(rawText: String): List<NumericCandidate> {
        val lines = rawText.lines()
        val candidates = mutableListOf<NumericCandidate>()
        var nextId = 0
        var pendingHint: FieldHint? = null

        lines.forEachIndexed { lineIndex, originalLine ->
            if (originalLine.isBlank()) return@forEachIndexed

            val sanitized = sanitizeLine(originalLine)
            val lineIgnored = IGNORE_LINE_REGEX.containsMatchIn(sanitized)
            val lineHint = detectHintInText(sanitized)

            val matches = RAW_NUMBER_TOKEN_REGEX.findAll(sanitized).toList()
            if (matches.isEmpty()) {
                // Pure label line (e.g. "SALE" on one line, "200.00" on the next line).
                pendingHint = when {
                    lineIgnored -> FieldHint.IGNORE
                    lineHint != FieldHint.NONE -> lineHint
                    else -> null
                }
                return@forEachIndexed
            }

            // If this line has numeric matches, consume pendingHint only if this line lacks its own explicit hint.
            val fallbackHint = when {
                lineIgnored -> FieldHint.IGNORE
                lineHint != FieldHint.NONE -> lineHint
                pendingHint != null -> pendingHint
                else -> FieldHint.NONE
            }
            pendingHint = null

            for (i in matches.indices) {
                val match = matches[i]
                val prevEnd = if (i == 0) 0 else matches[i - 1].range.last + 1
                val nextStart = if (i == matches.lastIndex) sanitized.length else matches[i + 1].range.first

                val prefix = sanitized.substring(prevEnd, match.range.first)
                val suffix = sanitized.substring(match.range.last + 1, nextStart)

                val parsed = parseNormalizedNumber(match.value) ?: continue
                val tokenHint = determineTokenHint(
                    prefix = prefix,
                    suffix = suffix,
                    lineIgnored = lineIgnored,
                    fallbackHint = fallbackHint
                )

                candidates += NumericCandidate(
                    id = nextId++,
                    value = parsed.first,
                    rawToken = match.value,
                    decimalPlaces = parsed.second,
                    hint = tokenHint,
                    lineIndex = lineIndex
                )
            }
        }

        return candidates
    }

    private fun sanitizeLine(line: String): String {
        var s = line
        s = DATE_REGEX.replace(s, " ")
        s = TIME_REGEX.replace(s, " ")
        s = KG_M3_REGEX.replace(s, " KG_PER_M3 ")
        s = FUEL_GRADE_REGEX.replace(s, " ")
        s = SPACE_AROUND_DOT_REGEX.replace(s, ".")
        return s
    }

    private fun determineTokenHint(
        prefix: String,
        suffix: String,
        lineIgnored: Boolean,
        fallbackHint: FieldHint
    ): FieldHint {
        if (lineIgnored && !AMOUNT_LABEL_REGEX.containsMatchIn(prefix)) return FieldHint.IGNORE

        // Check immediate prefix first, then immediate suffix (e.g. "109.89 /L", "1.82 L", "742.5 KG_PER_M3").
        val prefixHint = detectHintInText(prefix)
        if (prefixHint != FieldHint.NONE) return prefixHint

        val suffixHint = detectHintInText(suffix)
        if (suffixHint != FieldHint.NONE) return suffixHint

        // Unit suffix "1.82 L" or "1.82L" without "/L"
        if (Regex("""^\s*L\b""", RegexOption.IGNORE_CASE).containsMatchIn(suffix)) {
            return FieldHint.VOLUME
        }

        return fallbackHint
    }

    private fun detectHintInText(text: String): FieldHint {
        if (text.isBlank()) return FieldHint.NONE
        return when {
            DENSITY_LABEL_REGEX.containsMatchIn(text) -> FieldHint.DENSITY
            RATE_LABEL_REGEX.containsMatchIn(text) -> FieldHint.RATE
            VOLUME_LABEL_REGEX.containsMatchIn(text) -> FieldHint.VOLUME
            AMOUNT_LABEL_REGEX.containsMatchIn(text) -> FieldHint.AMOUNT
            else -> FieldHint.NONE
        }
    }

    /**
     * Normalizes 7-segment OCR substitutions (`O`/`o` -> `0`, `I`/`l`/`|` -> `1`) and commas,
     * returning `(value, decimalPlaces)` or `null` if the token is not a valid number.
     */
    internal fun parseNormalizedNumber(rawToken: String): Pair<Double, Int>? {
        // Require at least one real digit so letter-only acronyms like "I.O." aren't misread as numbers.
        if (!rawToken.any { it.isDigit() }) return null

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
        if (!value.isFinite() || value <= 0.0) return null

        val dotIdx = normalized.indexOf('.')
        val decimalPlaces = if (dotIdx >= 0) normalized.length - dotIdx - 1 else 0
        return value to decimalPlaces
    }

    private fun normalizeCommas(token: String): String {
        if (!token.contains(',')) return token
        if (token.contains('.')) {
            // Standard thousands separator alongside decimal point: "2,450.00" -> "2450.00"
            return token.replace(",", "")
        }
        val commaCount = token.count { it == ',' }
        if (commaCount == 1) {
            val idx = token.indexOf(',')
            val afterComma = token.length - idx - 1
            // Treat "109,89" or "1,82" (1-2 trailing digits) as decimal separator; "2,500" (3 digits) as thousands.
            return if (afterComma in 1..2) {
                token.replace(',', '.')
            } else {
                token.replace(",", "")
            }
        }
        return token.replace(",", "")
    }

    private data class VerifiedTriple(
        val amount: NumericCandidate,
        val liters: NumericCandidate,
        val rate: NumericCandidate,
        val score: Double
    )

    private fun findBestConsistentTriple(
        pool: List<NumericCandidate>,
        rateRange: ClosedFloatingPointRange<Double>
    ): VerifiedTriple? {
        if (pool.size < 3) return null
        var best: VerifiedTriple? = null

        for (i in pool.indices) {
            val a = pool[i]
            if (a.value < 10.0) continue

            for (j in pool.indices) {
                if (j == i) continue
                val l = pool[j]
                if (l.value < 0.05 || l.value > 5000.0) continue

                for (k in pool.indices) {
                    if (k == i || k == j) continue
                    val r = pool[k]
                    if (r.value !in rateRange) continue

                    val relErr = abs(a.value - l.value * r.value) / max(a.value, 1.0)
                    if (relErr > CONSISTENCY_TOLERANCE) continue

                    val score = scoreTriple(a, l, r, relErr)
                    if (best == null || score > best.score) {
                        best = VerifiedTriple(a, l, r, score)
                    }
                }
            }
        }

        return best
    }

    private fun scoreTriple(
        a: NumericCandidate,
        l: NumericCandidate,
        r: NumericCandidate,
        relErr: Double
    ): Double {
        var score = 0.0

        // Label agreement bonuses & conflict penalties
        score += when (a.hint) {
            FieldHint.AMOUNT -> 12.0
            FieldHint.VOLUME, FieldHint.RATE, FieldHint.DENSITY -> -12.0
            else -> 0.0
        }
        score += when (l.hint) {
            FieldHint.VOLUME -> 12.0
            FieldHint.AMOUNT, FieldHint.RATE, FieldHint.DENSITY -> -12.0
            else -> 0.0
        }
        score += when (r.hint) {
            FieldHint.RATE -> 12.0
            FieldHint.AMOUNT, FieldHint.VOLUME, FieldHint.DENSITY -> -12.0
            else -> 0.0
        }

        // Indian fuel retail rates typically have 2 decimal places and lie in 80..120 INR/L.
        if (r.decimalPlaces == 2) score += 3.0
        if (r.value in 80.0..120.0) score += 2.0
        if (a.decimalPlaces == 2) score += 1.5
        if (l.decimalPlaces in 2..3) score += 1.5
        if (a.value >= r.value) score += 1.0

        // Tighter arithmetic match wins ties.
        score += 2.0 / (1.0 + relErr * 100.0)
        return score
    }

    private fun scoreRateCandidate(candidate: NumericCandidate): Double {
        var score = 0.0
        if (candidate.value in 80.0..120.0) score += 4.0
        if (candidate.decimalPlaces == 2) score += 3.0
        if (candidate.decimalPlaces == 1) score += 1.0
        return score
    }

    private fun scoreAmountCandidate(candidate: NumericCandidate, rate: Double?): Double {
        var score = 0.0
        if (candidate.decimalPlaces == 2) score += 3.0
        if (rate != null && candidate.value >= rate) score += 2.0
        if (candidate.value % 10.0 == 0.0) score += 1.0
        return score
    }

    private fun determineConfidence(
        consistencyVerified: Boolean,
        totalAmount: Double?,
        liters: Double?,
        rate: Double?,
        warnings: List<String>
    ): OcrConfidence {
        if (consistencyVerified && totalAmount != null && liters != null && rate != null) {
            return OcrConfidence.HIGH
        }
        val populatedCore = listOfNotNull(totalAmount, liters, rate).size
        return when {
            populatedCore >= 2 -> OcrConfidence.MEDIUM
            populatedCore == 1 && warnings.isEmpty() -> OcrConfidence.LOW
            else -> OcrConfidence.LOW
        }
    }

    private fun roundTo2Decimals(value: Double): Double = round(value * 100.0) / 100.0
}
