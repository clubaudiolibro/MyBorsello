package it.clubaudiolibro.myborsello.core

import kotlin.test.Test
import kotlin.test.assertEquals

class PortfolioFilterTest {
    private val today = day("2026-03-15")

    private fun investment(id: Long, kind: InvestmentKind, paid: Long, value: Long) =
        Investment(id, kind, "Prova $id", paid, day("2026-01-10"), true, manualValueCents = value)

    private val data = Dataset(
        settings = settings(),
        investments = listOf(
            investment(1, InvestmentKind.BOND, 10_000, 11_000),
            investment(2, InvestmentKind.OTHER, 20_000, 20_500),
            Investment(3, InvestmentKind.BITCOIN, "Bitcoin", 30_000, day("2026-01-10"), true, quantity = "0.01"),
        ),
        quotes = listOf(PriceQuote(BITCOIN_KEY, "40000", 1, 1)),
        history = listOf(
            ValueSnapshot(1, day("2026-03-01"), 10_500, 10_000),
            ValueSnapshot(2, day("2026-03-01"), 20_000, 20_000),
            ValueSnapshot(3, day("2026-03-02"), 35_000, 30_000),
        ),
    )

    private fun totals(vararg kinds: InvestmentKind) =
        Portfolio.totals(Portfolio.values(Portfolio.only(data, kinds.toSet()), today))

    @Test
    fun senzaSceltaSiVedeTutto() {
        assertEquals(data, Portfolio.only(data, emptySet()))
        assertEquals(Totals(71_500, 60_000), totals())
    }

    @Test
    fun unTipoSolo() {
        assertEquals(Totals(11_000, 10_000), totals(InvestmentKind.BOND))
        assertEquals(Totals(40_000, 30_000), totals(InvestmentKind.BITCOIN))
    }

    @Test
    fun piuTipiInsiemeAncheNelGrafico() {
        val post = setOf(InvestmentKind.BOND, InvestmentKind.OTHER)
        assertEquals(Totals(31_500, 30_000), totals(*post.toTypedArray()))
        assertEquals(
            listOf(day("2026-03-01") to Totals(30_500, 30_000)),
            Portfolio.totalHistory(Portfolio.only(data, post).history),
        )
    }
}
