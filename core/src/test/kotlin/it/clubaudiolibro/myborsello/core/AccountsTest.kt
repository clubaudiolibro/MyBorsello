package it.clubaudiolibro.myborsello.core

import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccountsTest {
    private val data = Dataset(
        settings = settings(100_000, "2026-03-01"),
        movements = listOf(
            movement(1, MovementType.OUT, 5_000, "2026-02-28"), // prima del saldo iniziale: non conta
            movement(2, MovementType.IN, 20_000, "2026-03-01"),
            movement(3, MovementType.OUT, 3_000, "2026-03-10", category = 2),
            movement(4, MovementType.OUT, 9_000, "2026-03-25"), // futuro
        ),
        investments = listOf(
            Investment(1, InvestmentKind.OTHER, "Scalato", 10_000, day("2026-03-05"), fromAccount = true),
            Investment(2, InvestmentKind.OTHER, "Già mio", 50_000, day("2026-03-05"), fromAccount = false),
        ),
    )
    private val march = YearMonth.of(2026, 3)

    @Test
    fun saldo() {
        assertEquals(107_000, Accounts.balance(data, day("2026-03-15")))
        assertEquals(98_000, Accounts.balance(data, day("2026-03-25")))
    }

    @Test
    fun saldoPrevistoAFineMese() {
        val withPeriodics = data.copy(
            periodics = listOf(
                periodic(1, "2026-03-12", cents = 1_000), // arretrato, non ancora confermato
                periodic(2, "2026-03-27", cents = 50_000, type = MovementType.IN),
                periodic(3, "2026-03-20", cents = 700, paused = true),
            ),
        )
        val curve = Accounts.curve(withPeriodics, march, day("2026-03-15"))
        assertEquals(day("2026-03-15"), curve.actual.last().date)
        assertEquals(107_000, curve.actual.last().cents)
        assertEquals(curve.actual.last(), curve.forecast.first())
        assertEquals(day("2026-03-31"), curve.forecast.last().date)
        // 107000 - 1000 (arretrato) - 9000 (futuro) + 50000 (stipendio)
        assertEquals(147_000, curve.forecast.last().cents)
    }

    @Test
    fun mesePassatoTuttoPieno() {
        val curve = Accounts.curve(data, march, day("2026-04-10"))
        assertEquals(31, curve.actual.size)
        assertTrue(curve.forecast.isEmpty())
    }

    @Test
    fun totaliDelMese() {
        val summary = Accounts.summary(data, march)
        assertEquals(20_000, summary.inCents)
        assertEquals(12_000, summary.outCents)
        assertEquals(8_000, summary.differenceCents)
        assertEquals(listOf(CategoryTotal(1, 9_000, 75), CategoryTotal(2, 3_000, 25)), summary.expenses)
    }

    @Test
    fun patrimonio() {
        assertEquals(167_000, Portfolio.netWorth(data, day("2026-03-15")))
    }
}
