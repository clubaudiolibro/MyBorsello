package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

/** Importi, quantità e date scritti all'italiana. */
object Format {
    private const val MINUS = "−"

    private val months = listOf(
        "Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno",
        "Luglio", "Agosto", "Settembre", "Ottobre", "Novembre", "Dicembre",
    )

    private fun grouped(digits: String): String = digits.reversed().chunked(3).joinToString(".").reversed()

    /** "1.234" senza segno né decimali. */
    fun euroWhole(cents: Long): String = (if (cents < 0) MINUS else "") + grouped((Math.abs(cents) / 100).toString())

    /** ",56 €" */
    fun euroFraction(cents: Long): String = "," + (Math.abs(cents) % 100).toString().padStart(2, '0') + " €"

    /** "1.234,56 €"; con [signed] mette sempre + o −. */
    fun euro(cents: Long, signed: Boolean = false, symbol: Boolean = true): String {
        val sign = when {
            cents < 0 -> MINUS
            signed && cents > 0 -> "+"
            else -> ""
        }
        val abs = Math.abs(cents)
        return sign + grouped((abs / 100).toString()) + "," + (abs % 100).toString().padStart(2, '0') +
            if (symbol) " €" else ""
    }

    /** Numero decimale all'italiana, senza zeri inutili: "0,00150000" diventa "0,0015". */
    fun decimal(value: BigDecimal): String {
        val plain = value.stripTrailingZeros().toPlainString()
        val negative = plain.startsWith("-")
        val parts = plain.removePrefix("-").split(".")
        return (if (negative) MINUS else "") + grouped(parts[0]) +
            (parts.getOrNull(1)?.let { ",$it" } ?: "")
    }

    /** "+3,0%" */
    fun percent(value: BigDecimal, signed: Boolean = true): String {
        val rounded = value.setScale(1, RoundingMode.HALF_UP)
        val sign = when {
            rounded.signum() < 0 -> MINUS
            signed && rounded.signum() > 0 -> "+"
            else -> ""
        }
        return sign + rounded.abs().toPlainString().replace('.', ',') + "%"
    }

    /** "22•12•2026" */
    fun date(date: LocalDate): String =
        "%02d•%02d•%04d".format(date.dayOfMonth, date.monthValue, date.year)

    fun month(month: YearMonth, today: LocalDate): String =
        months[month.monthValue - 1] + if (month.year == today.year) "" else " ${month.year}"

    fun shortMonth(date: LocalDate): String = months[date.monthValue - 1].take(3).lowercase()

    /** Testo scritto in italiano ("1.234,56", "12.5", "7") in numero; null se non è un numero. */
    fun parseDecimal(text: String): BigDecimal? {
        var t = text.trim().replace("€", "").replace(" ", "").replace(" ", "").replace(MINUS, "-")
        if (t.isEmpty()) return null
        t = if (t.contains(',')) {
            t.replace(".", "").replace(',', '.')
        } else {
            // un solo punto seguito da 1 o 2 cifre è la virgola di chi usa il punto
            val dots = t.count { it == '.' }
            val decimals = t.length - t.lastIndexOf('.') - 1
            if (dots > 1 || (dots == 1 && decimals == 3 && !t.startsWith("0.") && !t.startsWith("-0."))) {
                t.replace(".", "")
            } else t
        }
        if (!t.matches(Regex("-?(\\d+(\\.\\d*)?|\\.\\d+)"))) return null
        return BigDecimal(t)
    }

    /**
     * Quote e valori delle quote dei fondi hanno di solito tre decimali: qui "296.771" scritto con
     * il punto della tastiera vuol dire 296,771 e non duecentonovantaseimila.
     */
    fun parseFundNumber(text: String): BigDecimal? =
        parseDecimal(if (',' !in text && text.count { it == '.' } == 1) text.replace('.', ',') else text)

    /** Importo in centesimi, al massimo due decimali; null se non valido o troppo grande. */
    fun parseCents(text: String): Long? {
        val value = parseDecimal(text) ?: return null
        if (value.stripTrailingZeros().scale() > 2 || value.abs() > BigDecimal("999999999999")) return null
        return value.movePointRight(2).toLong()
    }
}
