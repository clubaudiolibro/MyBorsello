package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** [priced] è falso quando manca ancora un prezzo e si mostra l'importo pagato. */
data class Valued(val investment: Investment, val valueCents: Long, val priced: Boolean, val quote: PriceQuote?) {
    val gainCents: Long get() = valueCents - investment.paidCents
    val gainPercent: BigDecimal get() = percentOf(gainCents, investment.paidCents)
}

data class Totals(val valueCents: Long, val investedCents: Long) {
    val gainCents: Long get() = valueCents - investedCents
    val gainPercent: BigDecimal get() = percentOf(gainCents, investedCents)
}

fun percentOf(part: Long, whole: Long): BigDecimal =
    if (whole == 0L) BigDecimal.ZERO
    else BigDecimal(part).multiply(BigDecimal(100)).divide(BigDecimal(whole), 4, RoundingMode.HALF_UP)

object Portfolio {
    fun value(investment: Investment, quote: PriceQuote?, today: LocalDate): Valued {
        val paid = investment.paidCents
        val manual = investment.manualValueCents
        return when (investment.kind) {
            InvestmentKind.BITCOIN, InvestmentKind.STOCK, InvestmentKind.FUND -> {
                val quantity = investment.quantity?.toBigDecimalOrNull()
                val price = quote?.priceEur?.toBigDecimalOrNull()
                if (quantity == null || price == null || price.signum() <= 0) {
                    Valued(investment, paid, false, quote)
                } else {
                    val cents = quantity.multiply(price).movePointRight(2).setScale(0, RoundingMode.HALF_UP)
                    Valued(investment, cents.toLong(), true, quote)
                }
            }
            InvestmentKind.BOND -> {
                val terms = investment.bond
                when {
                    manual != null -> Valued(investment, manual, true, null)
                    terms == null || terms.indexed || !Bonds.complete(terms) -> Valued(investment, paid, false, null)
                    else -> Valued(investment, Bonds.netValue(paid, investment.date, terms, today), true, null)
                }
            }
            InvestmentKind.OTHER -> Valued(investment, manual ?: paid, true, null)
        }
    }

    /** Gli acquisti con data futura non contano ancora: i soldi sono sempre sul conto. */
    fun values(data: Dataset, today: LocalDate): List<Valued> {
        val quotes = data.quotes.associateBy { it.symbol }
        return data.investments.filter { it.date <= today }
            .map { value(it, it.priceKey?.let(quotes::get), today) }
    }

    /** I dati con i soli investimenti dei tipi scelti e la loro storia. Nessun tipo scelto vuol dire tutti. */
    fun only(data: Dataset, kinds: Set<InvestmentKind>): Dataset {
        if (kinds.isEmpty()) return data
        val investments = data.investments.filter { it.kind in kinds }
        val ids = investments.map { it.id }.toSet()
        return data.copy(investments = investments, history = data.history.filter { it.investmentId in ids })
    }

    fun totals(values: List<Valued>): Totals =
        Totals(values.sumOf { it.valueCents }, values.sumOf { it.investment.paidCents })

    /** Patrimonio: saldo del conto più valore degli investimenti. */
    fun netWorth(data: Dataset, today: LocalDate): Long =
        Accounts.balance(data, today) + totals(values(data, today)).valueCents

    fun snapshots(data: Dataset, today: LocalDate): List<ValueSnapshot> =
        values(data, today).map { ValueSnapshot(it.investment.id, today, it.valueCents, it.investment.paidCents) }

    /** Un punto al giorno: valore totale e capitale investito. */
    fun totalHistory(history: List<ValueSnapshot>): List<Pair<LocalDate, Totals>> =
        history.groupBy { it.date }.toSortedMap()
            .map { (day, list) -> day to Totals(list.sumOf { it.valueCents }, list.sumOf { it.investedCents }) }
}
