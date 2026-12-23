package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

data class BalancePoint(val date: LocalDate, val cents: Long)

/** [actual] è la linea piena, [forecast] quella tratteggiata (solo una stima). */
data class BalanceCurve(val actual: List<BalancePoint>, val forecast: List<BalancePoint>)

data class CategoryTotal(val categoryId: Long, val cents: Long, val percent: Int)

data class MonthSummary(val inCents: Long, val outCents: Long, val expenses: List<CategoryTotal>) {
    val differenceCents: Long get() = inCents - outCents
}

object Accounts {
    /**
     * Saldo a fine giornata: saldo iniziale, più entrate, meno uscite e meno gli
     * acquisti scalati dal conto, dalla data del saldo iniziale fino a [day].
     */
    fun balance(data: Dataset, day: LocalDate): Long {
        val from = data.settings.initialDate ?: LocalDate.MIN
        val movements = data.movements.filter { it.date >= from && it.date <= day }.sumOf { it.signedCents }
        val purchases = data.investments
            .filter { it.fromAccount && it.date >= from && it.date <= day }
            .sumOf { it.paidCents }
        return data.settings.initialBalanceCents + movements - purchases
    }

    fun curve(data: Dataset, month: YearMonth, today: LocalDate): BalanceCurve {
        val start = data.settings.initialDate
        val first = month.atDay(1).let { if (start != null && start > it) start else it }
        val last = month.atEndOfMonth()
        fun days(a: LocalDate, b: LocalDate) =
            generateSequence(a) { it.plusDays(1) }.takeWhile { it <= b }.toList()

        val actualEnd = if (today < last) today else last
        val actual = days(first, actualEnd).map { BalancePoint(it, balance(data, it)) }
        if (last <= today) return BalanceCurve(actual, emptyList())

        val pending = Periodics.unregistered(data.periodics, data.occurrences, last)
        fun estimate(day: LocalDate): Long = balance(data, day) + pending
            .filter { it.date <= day }
            .sumOf { if (it.periodic.type == MovementType.IN) it.periodic.amountCents else -it.periodic.amountCents }

        val futureStart = today.plusDays(1).let { if (it > first) it else first }
        val estimated = days(futureStart, last).map { BalancePoint(it, estimate(it)) }
        // la stima parte dal saldo vero di oggi, così le due linee si toccano
        val join = actual.lastOrNull()?.takeIf { it.date == today }
        return BalanceCurve(actual, listOfNotNull(join) + estimated)
    }

    fun summary(data: Dataset, month: YearMonth): MonthSummary {
        val inMonth = data.movements.filter { YearMonth.from(it.date) == month }
        val incomes = inMonth.filter { it.type == MovementType.IN }.sumOf { it.amountCents }
        val expenses = inMonth.filter { it.type == MovementType.OUT }
        val total = expenses.sumOf { it.amountCents }
        val byCategory = expenses.groupBy { it.categoryId }
            .map { (id, list) ->
                val cents = list.sumOf { it.amountCents }
                val percent = if (total == 0L) 0 else
                    BigDecimal(cents).multiply(BigDecimal(100))
                        .divide(BigDecimal(total), 0, RoundingMode.HALF_UP).toInt()
                CategoryTotal(id, cents, percent)
            }
            .sortedByDescending { it.cents }
        return MonthSummary(incomes, total, byCategory)
    }
}
