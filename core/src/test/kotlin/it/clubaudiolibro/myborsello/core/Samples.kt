package it.clubaudiolibro.myborsello.core

import java.time.LocalDate

/** Dati di prova inventati. */
fun day(text: String): LocalDate = LocalDate.parse(text)

fun movement(id: Long, type: MovementType, cents: Long, date: String, category: Long = if (type == MovementType.OUT) 1 else 9) =
    Movement(id, type, cents, category, day(date))

fun periodic(
    id: Long = 1, first: String, frequency: Frequency = Frequency.MONTHLY, cents: Long = 1000,
    type: MovementType = MovementType.OUT, end: String? = null, paused: Boolean = false,
) = Periodic(id, type, "Prova $id", cents, if (type == MovementType.OUT) 1 else 9, frequency, day(first), end?.let(::day), paused)

fun settings(cents: Long = 100_000, date: String = "2026-01-01") = AppSettings(cents, day(date))
