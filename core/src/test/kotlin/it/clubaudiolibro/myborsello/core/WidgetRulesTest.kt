package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WidgetRulesTest {
    private val day = LocalDate.of(2026, 3, 1)
    private val all = WidgetRules.kinds.toSet()

    private fun investment(id: Long, kind: InvestmentKind, paid: Long, value: Long? = null) =
        Investment(id, kind, "Prova", paid, day, false, quantity = "1", symbol = "X", manualValueCents = value)

    private val data = Dataset(
        investments = listOf(
            investment(1, InvestmentKind.BITCOIN, 1_000_00),
            investment(2, InvestmentKind.BOND, 1_000_00, 1_040_00),
            investment(3, InvestmentKind.OTHER, 1_000_00, 5_000_00),
        ),
        quotes = listOf(PriceQuote(BITCOIN_KEY, "900", 1, 1)),
    )

    @Test
    fun contaSoloITipiAccesi() {
        assertEquals(BigDecimal("-10.0"), WidgetRules.percent(data, setOf(InvestmentKind.BITCOIN), day))
        assertEquals(BigDecimal("4.0"), WidgetRules.percent(data, setOf(InvestmentKind.BOND), day))
        // i libretti non hanno un interruttore: non entrano mai nel conto
        assertEquals(BigDecimal("-3.0"), WidgetRules.percent(data, all, day))
    }

    @Test
    fun senzaUnValoreNonInventaUnaPercentuale() {
        assertNull(WidgetRules.percent(data, setOf(InvestmentKind.FUND), day))
        assertNull(WidgetRules.percent(data.copy(quotes = emptyList()), setOf(InvestmentKind.BITCOIN), day))
    }

    @Test
    fun spegnereLUltimoLiRiaccendeTutti() {
        val two = WidgetRules.toggle(all, InvestmentKind.FUND)
        assertEquals(setOf(InvestmentKind.BITCOIN, InvestmentKind.BOND), two)
        val one = WidgetRules.toggle(two, InvestmentKind.BOND)
        assertEquals(setOf(InvestmentKind.BITCOIN), one)
        assertEquals(all, WidgetRules.toggle(one, InvestmentKind.BITCOIN))
    }
}
