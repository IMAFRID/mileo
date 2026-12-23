package com.mileo.app.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DispenserOcrParserTest {

    @Test
    fun `unlabeled 7-segment display verifies triple consistency and extracts density`() {
        val raw = """
            200.00
            1.82
            109.89
            742.5
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)

        assertEquals(200.00, result.totalAmountInr!!, 0.01)
        assertEquals(1.82, result.liters!!, 0.01)
        assertEquals(109.89, result.pricePerLiterInr!!, 0.01)
        assertEquals(742.5, result.densityKgM3!!, 0.01)
        assertTrue(result.consistencyVerified)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }

    @Test
    fun `handles 7-segment OCR character quirks O and I and commas`() {
        val raw = """
            SALE 2,5OO.OO
            VOL 23.I7
            RATE I07.90
            DENS 738.4 kg/m^3
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)

        assertEquals(2500.00, result.totalAmountInr!!, 0.01)
        assertEquals(23.17, result.liters!!, 0.01)
        assertEquals(107.90, result.pricePerLiterInr!!, 0.01)
        assertEquals(738.4, result.densityKgM3!!, 0.01)
        assertTrue(result.consistencyVerified)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }

    @Test
    fun `computes liters when only total amount and rate are present`() {
        val raw = """
            AMT ₹ 200
            RATE Rs. 110.00 /L
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)

        assertEquals(200.00, result.totalAmountInr!!, 0.01)
        assertEquals(110.00, result.pricePerLiterInr!!, 0.01)
        assertEquals(1.82, result.liters!!, 0.01)
        assertFalse(result.consistencyVerified)
        assertEquals(OcrConfidence.MEDIUM, result.confidence)
    }

    @Test
    fun `parses printed IndianOil receipt and ignores metadata numbers`() {
        val raw = """
            INDIAN OIL CORPORATION LTD
            XP95 PETROL
            DATE: 22/12/2026  TIME: 17:31:45
            BILL NO: 48219  NOZZLE: 03  PUMP: 02
            RATE: Rs. 104.21/L
            VOL: 19.19 LTR
            TOTAL: ₹ 2,000.00
            DENSITY: 744.2 Kg/m3
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)

        assertEquals("IndianOil", result.detectedBrand)
        assertEquals(2000.00, result.totalAmountInr!!, 0.01)
        assertEquals(19.19, result.liters!!, 0.01)
        assertEquals(104.21, result.pricePerLiterInr!!, 0.01)
        assertEquals(744.2, result.densityKgM3!!, 0.01)
        assertTrue(result.consistencyVerified)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }

    @Test
    fun `detects all supported Indian fuel brands`() {
        assertEquals("BPCL", DispenserOcrParser.parse("Bharat Petroleum BPCL").detectedBrand)
        assertEquals("HPCL", DispenserOcrParser.parse("Hindustan Petroleum HPCL").detectedBrand)
        assertEquals("Shell", DispenserOcrParser.parse("Shell V-Power").detectedBrand)
        assertEquals("Nayara", DispenserOcrParser.parse("Nayara Energy").detectedBrand)
        assertEquals("Jio-bp", DispenserOcrParser.parse("Jio-bp Mobility Station").detectedBrand)
    }

    @Test
    fun `amount equal to 750 is not mistaken for density`() {
        val raw = """
            750.00
            7.14
            105.04
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)

        assertEquals(750.00, result.totalAmountInr!!, 0.01)
        assertEquals(7.14, result.liters!!, 0.01)
        assertEquals(105.04, result.pricePerLiterInr!!, 0.01)
        assertNull(result.densityKgM3)
        assertTrue(result.consistencyVerified)
    }

    @Test
    fun `adjacent line labels associate with following values`() {
        val raw = """
            SALE
            500.00
            LITRES
            5.28
            PRICE
            94.70
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)

        assertEquals(500.00, result.totalAmountInr!!, 0.01)
        assertEquals(5.28, result.liters!!, 0.01)
        assertEquals(94.70, result.pricePerLiterInr!!, 0.01)
        assertTrue(result.consistencyVerified)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }

    @Test
    fun `blank input returns LOW confidence with warning`() {
        val result = DispenserOcrParser.parse("   \n  ")
        assertEquals(OcrConfidence.LOW, result.confidence)
        assertNull(result.totalAmountInr)
        assertTrue(result.warnings.isNotEmpty())
    }

    @Test
    fun `extracts diesel density and comma-decimal values cleanly`() {
        val raw = """
            BPCL HI-SPEED DIESEL
            1,800.00
            20,00
            90,00
            828.5 Kg/m3
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)
        assertEquals("BPCL", result.detectedBrand)
        assertEquals(1800.00, result.totalAmountInr!!, 0.01)
        assertEquals(20.00, result.liters!!, 0.01)
        assertEquals(90.00, result.pricePerLiterInr!!, 0.01)
        assertEquals(828.5, result.densityKgM3!!, 0.01)
        assertTrue(result.consistencyVerified)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }

    @Test
    fun `parses EV charging receipt with kWh and low per-kWh rate`() {
        val raw = """
            Tata Power EZ Charge
            ENERGY: 24.50 kWh
            RATE: ₹17.5/kWh
            TOTAL: ₹428.75
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)
        assertEquals("Tata Power", result.detectedBrand)
        assertEquals(428.75, result.totalAmountInr!!, 0.01)
        assertEquals(24.50, result.liters!!, 0.01)
        assertEquals(17.50, result.pricePerLiterInr!!, 0.01)
        assertTrue(result.consistencyVerified)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }

    @Test
    fun `parses CNG dispenser receipt with kg and per-kg rate`() {
        val raw = """
            IGL CNG STATION
            QTY: 8.20 kg
            PRICE: Rs/kg 82.90
            AMT: 679.78
        """.trimIndent()

        val result = DispenserOcrParser.parse(raw)
        assertEquals("IGL", result.detectedBrand)
        assertEquals(679.78, result.totalAmountInr!!, 0.01)
        assertEquals(8.20, result.liters!!, 0.01)
        assertEquals(82.90, result.pricePerLiterInr!!, 0.01)
        assertTrue(result.consistencyVerified)
        assertEquals(OcrConfidence.HIGH, result.confidence)
    }
}
