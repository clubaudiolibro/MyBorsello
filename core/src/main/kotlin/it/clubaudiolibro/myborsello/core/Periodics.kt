package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

data class Due(val periodic: Periodic, val date: LocalDate)

object Periodics {
    /** Le scadenze di un periodico, dalla prima fino a [upTo] compreso. */
    fun dueDates(p: Periodic, upTo: LocalDate): List<LocalDate> {
        val limit = if (p.endDate != null && p.endDate < upTo) p.endDate else upTo
        return generateSequence(0) { it + 1 }
            .map { p.frequency.dateAt(p.firstDue, it) }
            .takeWhile { it <= limit }
            .toList()
    }

    private fun handled(occurrences: List<Occurrence>): Set<Pair<Long, LocalDate>> =
        occurrences.mapTo(HashSet()) { it.periodicId to it.due }

    /** Scadenze fino a [upTo] non ancora confermate né saltate, in ordine di data. */
    fun unregistered(periodics: List<Periodic>, occurrences: List<Occurrence>, upTo: LocalDate): List<Due> {
        val done = handled(occurrences)
        return periodics.filter { !it.paused }
            .flatMap { p ->
                dueDates(p, upTo)
                    .filter { (p.id to it) !in done && (p.skipUntil == null || it > p.skipUntil) }
                    .map { Due(p, it) }
            }
            .sortedWith(compareBy({ it.date }, { it.periodic.name }))
    }

    /** La prossima scadenza da gestire (anche arretrata); null se il periodico è finito. */
    fun nextDue(p: Periodic, occurrences: List<Occurrence>): LocalDate? {
        val done = handled(occurrences)
        return generateSequence(0) { it + 1 }
            .map { p.frequency.dateAt(p.firstDue, it) }
            .takeWhile { p.endDate == null || it <= p.endDate }
            .firstOrNull { (p.id to it) !in done && (p.skipUntil == null || it > p.skipUntil) }
    }

    /** Media al mese, in centesimi, dei periodici attivi di un tipo. */
    fun monthlyAverage(periodics: List<Periodic>, type: MovementType, today: LocalDate): Long {
        val total = periodics
            .filter { it.type == type && !it.paused && (it.endDate == null || it.endDate >= today) }
            .fold(BigDecimal.ZERO) { sum, p ->
                val amount = BigDecimal.valueOf(p.amountCents)
                val perMonth =
                    if (p.frequency == Frequency.WEEKLY) {
                        amount.multiply(BigDecimal(52)).divide(BigDecimal(12), 10, RoundingMode.HALF_UP)
                    } else {
                        amount.divide(BigDecimal(p.frequency.months), 10, RoundingMode.HALF_UP)
                    }
                sum + perMonth
            }
        return total.setScale(0, RoundingMode.HALF_UP).toLong()
    }

    private fun later(a: LocalDate?, b: LocalDate): LocalDate = if (a != null && a > b) a else b

    /**
     * Prepara una modifica da salvare. Se cambiano prima scadenza o frequenza, il
     * periodo già pagato non viene riproposto; se si riprende dopo una pausa, le
     * scadenze cadute durante la pausa non compaiono.
     */
    fun prepareEdit(old: Periodic, new: Periodic, occurrences: List<Occurrence>, today: LocalDate): Periodic {
        var skip = old.skipUntil
        if (old.firstDue != new.firstDue || old.frequency != new.frequency) {
            val last = occurrences.filter { it.periodicId == old.id }.maxOfOrNull { it.due }
            if (last != null) skip = later(skip, new.frequency.dateAt(last, 1).minusDays(1))
        }
        if (old.paused && !new.paused) skip = later(skip, today.minusDays(1))
        return new.copy(skipUntil = skip)
    }
}
