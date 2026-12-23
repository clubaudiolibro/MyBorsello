package it.clubaudiolibro.myborsello.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PeriodicsTest {
    private fun dates(vararg d: String) = d.map(::day)

    @Test
    fun fineMeseTornaAlGiornoOriginale() {
        assertEquals(
            dates("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"),
            Periodics.dueDates(periodic(first = "2027-01-31"), day("2027-04-30")),
        )
    }

    @Test
    fun annoBisestile() {
        assertEquals(
            dates("2028-01-30", "2028-02-29", "2028-03-30"),
            Periodics.dueDates(periodic(first = "2028-01-30"), day("2028-03-30")),
        )
        assertEquals(
            dates("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
            Periodics.dueDates(periodic(first = "2028-02-29", frequency = Frequency.ANNUAL), day("2032-12-31")),
        )
    }

    @Test
    fun frequenze() {
        fun second(f: Frequency) = Periodics.dueDates(periodic(first = "2026-01-15", frequency = f), day("2027-12-31"))[1]
        assertEquals(day("2026-01-22"), second(Frequency.WEEKLY))
        assertEquals(day("2026-03-15"), second(Frequency.BIMONTHLY))
        assertEquals(day("2026-04-15"), second(Frequency.QUARTERLY))
        assertEquals(day("2026-07-15"), second(Frequency.SEMIANNUAL))
    }

    @Test
    fun arretratiSenzaDoppioni() {
        val p = periodic(first = "2026-01-10")
        val done = listOf(Occurrence(1, day("2026-01-10"), 5), Occurrence(1, day("2026-02-10")))
        assertEquals(
            dates("2026-03-10", "2026-04-10"),
            Periodics.unregistered(listOf(p), done, day("2026-04-30")).map { it.date },
        )
        assertEquals(day("2026-03-10"), Periodics.nextDue(p, done))
    }

    @Test
    fun fineEPausa() {
        val ended = periodic(first = "2026-01-10", end = "2026-02-15")
        assertEquals(dates("2026-01-10", "2026-02-10"), Periodics.dueDates(ended, day("2026-12-31")))
        val paused = periodic(first = "2026-01-10", paused = true)
        assertEquals(0, Periodics.unregistered(listOf(paused), emptyList(), day("2026-12-31")).size)
        assertNull(Periodics.nextDue(ended, dates("2026-01-10", "2026-02-10").map { Occurrence(1, it) }))
    }

    @Test
    fun dopoLaPausaNienteArretrati() {
        val old = periodic(first = "2026-01-10", paused = true)
        val resumed = Periodics.prepareEdit(old, old.copy(paused = false), emptyList(), day("2026-04-10"))
        assertEquals(dates("2026-04-10"), Periodics.unregistered(listOf(resumed), emptyList(), day("2026-04-30")).map { it.date })
    }

    @Test
    fun cambiareGiornoNonRiproponeIlMeseGiaPagato() {
        val old = periodic(first = "2026-01-05")
        val done = listOf("2026-01-05", "2026-02-05", "2026-03-05").map { Occurrence(1, day(it)) }
        val new = Periodics.prepareEdit(old, old.copy(firstDue = day("2026-01-10")), done, day("2026-03-20"))
        assertEquals(dates("2026-04-10"), Periodics.unregistered(listOf(new), done, day("2026-04-30")).map { it.date })
    }

    @Test
    fun mediaMensile() {
        val list = listOf(
            periodic(1, "2026-01-01", Frequency.MONTHLY, 1_000),
            periodic(2, "2026-01-01", Frequency.ANNUAL, 12_000),
            periodic(3, "2026-01-01", Frequency.WEEKLY, 300),
            periodic(4, "2026-01-01", Frequency.MONTHLY, 9_999, paused = true),
        )
        assertEquals(3_300, Periodics.monthlyAverage(list, MovementType.OUT, day("2026-06-01")))
    }
}
