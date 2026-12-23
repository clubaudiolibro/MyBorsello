package it.clubaudiolibro.myborsello.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BackupTest {
    private val full = Dataset(
        settings = AppSettings(123_456, day("2026-01-01"), lockEnabled = false),
        categories = Defaults.categories,
        movements = listOf(Movement(1, MovementType.OUT, 1_234, 1, day("2026-02-02"), "=nota; \"strana\"", 1, day("2026-02-01"))),
        periodics = listOf(periodic(1, "2026-01-01", end = "2027-01-01")),
        occurrences = listOf(Occurrence(1, day("2026-02-01"), 1), Occurrence(1, day("2026-01-01"))),
        investments = listOf(
            Investment(1, InvestmentKind.BITCOIN, "Bitcoin", 50_000, day("2026-01-03"), true, quantity = "0.00123456"),
            Investment(
                2, InvestmentKind.BOND, "Buono", 100_000, day("2026-01-04"), false,
                bond = BondTerms(2, listOf("0.75", "1.25"), 12, Accrual.YEARLY),
                manualValueCents = 101_000, manualValueDate = day("2026-03-01"),
            ),
            Investment(3, InvestmentKind.FUND, "Fondo Prova", 100_000, day("2026-01-05"), false, quantity = "12.345"),
        ),
        quotes = listOf(PriceQuote("BTC", "55555.55", 1, 2, manual = true)),
        history = listOf(ValueSnapshot(1, day("2026-01-05"), 51_000, 50_000)),
    )

    @Test
    fun andataERitornoSenzaPerdite() {
        assertEquals(full, Backup.decode(Backup.encode(full, 42)))
    }

    @Test
    fun fileRovinati() {
        assertFailsWith<BackupException> { Backup.decode("ciao") }
        assertFailsWith<BackupException> { Backup.decode("{}") }
        assertFailsWith<BackupException> { Backup.decode(Backup.encode(full, 1).replace("\"formatVersion\": ${Backup.FORMAT_VERSION}", "\"formatVersion\": 99")) }
        assertFailsWith<BackupException> { Backup.decode(Backup.encode(full.copy(categories = emptyList()), 1)) }
    }

    @Test
    fun leggeIlFormatoPrecedente() {
        val old = full.copy(investments = full.investments.filter { it.kind != InvestmentKind.FUND })
        val text = Backup.encode(old, 1).replace("\"formatVersion\": ${Backup.FORMAT_VERSION}", "\"formatVersion\": 1")
        assertEquals(old, Backup.decode(text))
    }

    @Test
    fun csvPerExcel() {
        val csv = Backup.csv(full)
        assertTrue(csv.startsWith("\uFEFFData;Tipo;Importo;Categoria;Descrizione\r\n"))
        assertTrue("02/02/2026;Uscita;-12,34;Spesa;\"'=nota; \"\"strana\"\"\"" in csv)
    }
}
