package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

/** Valori di controllo dal foglio informativo della serie TF120A250624. */
class BondsTest {
    private val start = day("2025-06-24")
    private val terms = BondTerms(years = 2, rates = listOf("0.75", "0.75"))

    private fun gross(at: String, t: BondTerms = terms) = Bonds.grossCoefficient(start, t, day(at)).toPlainString()
    private fun net(at: String) = Bonds.netCoefficient(BigDecimal(gross(at))).toPlainString()

    @Test
    fun unAnno() {
        assertEquals("1.00750000", gross("2026-06-24"))
        assertEquals("1.00656250", net("2026-06-24"))
    }

    @Test
    fun unAnnoEDueMesi() {
        assertEquals("1.00875938", gross("2026-08-24"))
        assertEquals("1.00766445", net("2026-08-24"))
    }

    @Test
    fun formulaDelNetto() {
        assertEquals("1.55879154", Bonds.netCoefficient(BigDecimal("1.63861891")).toPlainString())
    }

    @Test
    fun primaDeiMesiMinimiNienteInteressi() {
        assertEquals("1.00000000", gross("2026-06-23"))
        assertEquals("1.00125000", gross("2025-09-24", terms.copy(minMonths = 2)))
    }

    @Test
    fun dopoLaScadenzaResteFermo() {
        assertEquals("1.01505625", gross("2027-06-24"))
        assertEquals(gross("2027-06-24"), gross("2040-01-01"))
    }

    @Test
    fun maturazioneAnnualeEAScadenza() {
        assertEquals("1.00750000", gross("2026-08-24", terms.copy(accrual = Accrual.YEARLY)))
        assertEquals("1.00000000", gross("2026-08-24", terms.copy(accrual = Accrual.AT_MATURITY)))
        assertEquals("1.01505625", gross("2027-06-24", terms.copy(accrual = Accrual.AT_MATURITY)))
    }

    @Test
    fun valoreInCentesimiEManuale() {
        assertEquals(100_656, Bonds.netValue(100_000, start, terms, day("2026-06-24")))
        val bond = Investment(1, InvestmentKind.BOND, "Buono", 100_000, start, false, bond = terms)
        assertEquals(100_656, Portfolio.value(bond, null, day("2026-06-24")).valueCents)
        assertEquals(123_000, Portfolio.value(bond.copy(manualValueCents = 123_000), null, day("2026-06-24")).valueCents)
        val indexed = bond.copy(bond = terms.copy(indexed = true))
        assertEquals(false, Portfolio.value(indexed, null, day("2026-06-24")).priced)
    }
}
