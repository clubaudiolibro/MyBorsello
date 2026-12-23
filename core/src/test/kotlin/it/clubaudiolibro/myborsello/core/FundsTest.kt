package it.clubaudiolibro.myborsello.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FundsTest {
    private val today = day("2026-06-01")
    private fun fund(id: Long, name: String, symbol: String? = null) =
        Investment(id, InvestmentKind.FUND, name, 100_000, day("2026-01-01"), false, symbol = symbol, quantity = "10.5")

    @Test
    fun valoreDalPrezzoDellaQuota() {
        val v = Portfolio.value(fund(1, "Prova"), PriceQuote("x", "101.234", 1, 1, manual = true), today)
        assertEquals(106_296, v.valueCents)
        assertEquals(6_296, v.gainCents)
        assertEquals(true, v.priced)
    }

    @Test
    fun senzaPrezzoRestaIlVersato() {
        val v = Portfolio.value(fund(1, "Prova"), null, today)
        assertEquals(100_000, v.valueCents)
        assertEquals(false, v.priced)
    }

    @Test
    fun piuAcquistiDelloStessoFondoCondividonoIlPrezzo() {
        val data = Dataset(
            investments = listOf(fund(1, "Prova"), fund(2, " prova "), fund(3, "Altro fondo")),
            quotes = listOf(PriceQuote(fundKey("Prova"), "100", 1, 1, manual = true)),
        )
        assertEquals(listOf(105_000L, 105_000L, 100_000L), Portfolio.values(data, today).map { it.valueCents })
    }

    @Test
    fun allaReteSoloITitoliScelti() {
        assertNull(fund(1, "Prova").networkKey)
        assertEquals("ABC.F", fund(1, "Prova", "ABC.F").networkKey)
        assertEquals("ABC.F", fund(1, "Prova", "ABC.F").priceKey)
    }
}
