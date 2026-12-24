package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FormatTest {
    @Test
    fun importi() {
        assertEquals("1.234,56 €", Format.euro(123_456))
        assertEquals("−0,05 €", Format.euro(-5))
        assertEquals("+2.150,00", Format.euro(215_000, signed = true, symbol = false))
        assertEquals("0,0015", Format.decimal(BigDecimal("0.00150000")))
        assertEquals("−5,7%", Format.percent(BigDecimal("-5.66")))
        assertEquals("22•12•2026", Format.date(day("2026-12-22")))
    }

    @Test
    fun letturaImporti() {
        assertEquals(123_456, Format.parseCents("1.234,56"))
        assertEquals(1_250, Format.parseCents("12.5"))
        assertEquals(100_000, Format.parseCents("1.000"))
        assertEquals(700, Format.parseCents("7"))
        assertNull(Format.parseCents("1,234"))
        assertNull(Format.parseCents("abc"))
        assertEquals(BigDecimal("0.00123456"), Format.parseDecimal("0,00123456"))
        assertEquals(BigDecimal("0.001"), Format.parseDecimal("0.001"))
    }

    @Test
    fun curvaNonInventaValori() {
        val xs = floatArrayOf(0f, 1f, 2f, 3f, 4f)
        val ys = floatArrayOf(10f, 10f, 2f, 50f, 49f)
        Curve.monotone(xs, ys).forEachIndexed { i, s ->
            val range = minOf(ys[i], ys[i + 1]) - 0.001f..maxOf(ys[i], ys[i + 1]) + 0.001f
            assertTrue(s.c1y in range && s.c2y in range, "tratto $i")
        }
    }

    @Test
    fun quoteDeiFondiConIlPunto() {
        fun check(expected: String?, text: String) =
            assertEquals(expected, Format.parseFundNumber(text)?.stripTrailingZeros()?.toPlainString())
        check("123.456", "123.456")
        check("123.456", "123,456")
        check("1234.567", "1.234,567")
        check("1234567", "1.234.567")
        check("12.5", "12.5")
        check(null, "ciao")
        // negli importi resta il punto delle migliaia
        assertEquals(500_000L, Format.parseCents("5.000"))
    }
}
