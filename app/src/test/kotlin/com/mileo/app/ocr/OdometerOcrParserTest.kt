package com.mileo.app.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OdometerOcrParserTest {

    @Test
    fun `extracts explicit ODO reading and filters time speed rpm and trip`() {
        val raw = """
            10:45 AM
            65 km/h
            6500 rpm
            TRIP A 248.6 km
            ODO 14528 km
            4
        """.trimIndent()

        val result = OdometerOcrParser.parse(raw)

        assertEquals(14528.0, result.odometerKm!!, 0.1)
        assertEquals(OcrConfidence.HIGH, result.confidence)
        assertNull(result.warning)
    }

    @Test
    fun `prefers smallest plausible candidate above previous odometer within 5000 km`() {
        val raw = """
            TRIP B 312.4
            14890
            28400
        """.trimIndent()

        val result = OdometerOcrParser.parse(raw, previousOdometerKm = 14528.0)

        assertEquals(14890.0, result.odometerKm!!, 0.1)
        assertEquals(OcrConfidence.HIGH, result.confidence)
        assertNull(result.warning)
    }

    @Test
    fun `flags warning when all candidates are below previous odometer`() {
        val raw = """
            ODO 14200 km
        """.trimIndent()

        val result = OdometerOcrParser.parse(raw, previousOdometerKm = 14528.0)

        assertEquals(14200.0, result.odometerKm!!, 0.1)
        assertEquals(OcrConfidence.LOW, result.confidence)
        assertNotNull(result.warning)
        assertTrue(result.warning!!.contains("lower than previous"))
    }

    @Test
    fun `demotes trip meter unless no total odo exists`() {
        val raw = """
            TRIP A 342.5 km
            10:12
            0 km/h
        """.trimIndent()

        val result = OdometerOcrParser.parse(raw)

        assertEquals(342.5, result.odometerKm!!, 0.1)
        assertEquals(OcrConfidence.LOW, result.confidence)
        assertNotNull(result.warning)
    }

    @Test
    fun `handles 7-segment O and I quirks and decimal tenths`() {
        val raw = """
            TOTAL 28,4I2.4
        """.trimIndent()

        val result = OdometerOcrParser.parse(raw)

        assertEquals(28412.4, result.odometerKm!!, 0.1)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }

    @Test
    fun `blank input returns LOW confidence with warning`() {
        val result = OdometerOcrParser.parse("   ")
        assertNull(result.odometerKm)
        assertEquals(OcrConfidence.LOW, result.confidence)
        assertNotNull(result.warning)
    }

    @Test
    fun `flags large jump warning when reading exceeds previous by over 5000 km`() {
        val raw = """
            ODO
            21500 km
        """.trimIndent()

        val result = OdometerOcrParser.parse(raw, previousOdometerKm = 14528.0)
        assertEquals(21500.0, result.odometerKm!!, 0.1)
        assertEquals(OcrConfidence.MEDIUM, result.confidence)
        assertNotNull(result.warning)
        assertTrue(result.warning!!.contains("Large jump"))
    }

    @Test
    fun `resolveWithTripMeter adds trip distance to previous odometer`() {
        val resolved = OdometerOcrParser.resolveWithTripMeter(
            tripKm = 245.6,
            previousOdometerKm = 14528.0
        )
        assertEquals(14773.6, resolved, 0.01)
    }
}
