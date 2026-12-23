package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Valore dei buoni fruttiferi postali calcolato dai tassi del foglio
 * informativo: capitalizzazione semplice ogni bimestre, composta ogni anno.
 */
object Bonds {
    private const val SCALE = 8

    /** Imposta del 12,5%: resta l'87,5% degli interessi. */
    private val AFTER_TAX = BigDecimal("0.875")

    fun maturity(start: LocalDate, terms: BondTerms): LocalDate = start.plusYears(terms.years.toLong())

    fun complete(terms: BondTerms): Boolean =
        terms.years > 0 && terms.rates.size == terms.years && terms.rates.all { it.toBigDecimalOrNull() != null }

    /** Coefficiente netto a partire da quello lordo (troncato all'ottavo decimale, come nel foglio). */
    fun netCoefficient(gross: BigDecimal): BigDecimal =
        BigDecimal.ONE.add(gross.subtract(BigDecimal.ONE).multiply(AFTER_TAX)).setScale(SCALE, RoundingMode.DOWN)

    fun grossCoefficient(start: LocalDate, terms: BondTerms, at: LocalDate): BigDecimal {
        val one = BigDecimal.ONE.setScale(SCALE)
        if (!complete(terms)) return one
        val end = maturity(start, terms)
        val day = if (at > end) end else at
        var months = 0
        while (start.plusMonths(months + 1L) <= day) months++
        val matured = day == end
        if (!matured && months < terms.minMonths) return one
        if (!matured && terms.accrual == Accrual.AT_MATURITY) return one

        val rates = terms.rates.map { BigDecimal(it).movePointLeft(2) }
        val years = if (matured) terms.years else months / 12
        var coefficient = BigDecimal.ONE
        for (y in 0 until years) coefficient = coefficient.multiply(BigDecimal.ONE.add(rates[y]))
        if (!matured && terms.accrual == Accrual.BIMONTHLY) {
            val bimesters = (months % 12) / 2
            val partial = rates[years].multiply(BigDecimal(bimesters))
                .divide(BigDecimal(6), 20, RoundingMode.HALF_UP)
            coefficient = coefficient.multiply(BigDecimal.ONE.add(partial))
        }
        return coefficient.setScale(SCALE, RoundingMode.HALF_UP)
    }

    /** Valore netto in centesimi se riscosso il giorno [at] (imposta di bollo esclusa). */
    fun netValue(paidCents: Long, start: LocalDate, terms: BondTerms, at: LocalDate): Long =
        BigDecimal(paidCents).multiply(netCoefficient(grossCoefficient(start, terms, at)))
            .setScale(0, RoundingMode.HALF_UP).toLong()
}
