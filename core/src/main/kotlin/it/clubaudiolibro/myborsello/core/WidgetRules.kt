package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Cosa mostra il widget della Home: la percentuale di guadagno dei soli tipi accesi. */
object WidgetRules {
    /** I tre interruttori, nell'ordine in cui compaiono. */
    val kinds = listOf(InvestmentKind.FUND, InvestmentKind.BITCOIN, InvestmentKind.BOND)

    /** Accende o spegne un tipo. Spegnere l'ultimo rimasto li riaccende tutti: una percentuale di niente non serve. */
    fun toggle(on: Set<InvestmentKind>, kind: InvestmentKind): Set<InvestmentKind> {
        val next = if (kind in on) on - kind else on + kind
        return next.ifEmpty { kinds.toSet() }
    }

    /** Arrotondata come si legge, così il colore corrisponde sempre al numero; null se non c'è ancora un valore. */
    fun percent(data: Dataset, on: Set<InvestmentKind>, today: LocalDate): BigDecimal? {
        val values = Portfolio.values(Portfolio.only(data, on), today)
        if (values.none { it.priced }) return null
        return Portfolio.totals(values).gainPercent.setScale(1, RoundingMode.HALF_UP)
    }
}
