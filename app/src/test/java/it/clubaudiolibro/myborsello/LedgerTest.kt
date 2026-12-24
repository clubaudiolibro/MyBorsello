package it.clubaudiolibro.myborsello

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import it.clubaudiolibro.myborsello.core.Backup
import it.clubaudiolibro.myborsello.core.BondTerms
import it.clubaudiolibro.myborsello.core.Dataset
import it.clubaudiolibro.myborsello.core.Due
import it.clubaudiolibro.myborsello.core.Frequency
import it.clubaudiolibro.myborsello.core.Investment
import it.clubaudiolibro.myborsello.core.InvestmentKind
import it.clubaudiolibro.myborsello.core.Movement
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.core.Periodic
import it.clubaudiolibro.myborsello.core.PriceQuote
import it.clubaudiolibro.myborsello.core.ValueSnapshot
import it.clubaudiolibro.myborsello.data.Ledger
import it.clubaudiolibro.myborsello.data.LedgerDatabase
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Il database vero (SQLite), con dati inventati. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LedgerTest {
    private lateinit var db: LedgerDatabase
    private lateinit var ledger: Ledger
    private val day = LocalDate.of(2026, 3, 1)

    @Before
    fun open() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LedgerDatabase::class.java)
            .allowMainThreadQueries().build()
        ledger = Ledger(db)
        ledger.prepare()
    }

    @After
    fun close() = db.close()

    private suspend fun fill(): Dataset {
        ledger.saveSettings(ledger.load().settings.copy(initialBalanceCents = 1_000_00, initialDate = day))
        ledger.savePeriodic(Periodic(0, MovementType.OUT, "Prova", 500, 1, Frequency.MONTHLY, day), day)
        val periodic = ledger.load().periodics.single()
        ledger.confirm(Due(periodic, day), 500, day)
        ledger.skip(Due(periodic, day.plusMonths(1)))
        ledger.saveMovement(Movement(0, MovementType.IN, 700, 9, day, "nota"))
        ledger.saveInvestment(
            Investment(0, InvestmentKind.BOND, "Buono", 1_000, day, true, bond = BondTerms(2, listOf("0.75", "1"))),
        )
        val id = ledger.load().investments.single().id
        ledger.saveQuotes(listOf(PriceQuote("BTC", "50000.5", 1, 2)))
        ledger.saveSnapshots(listOf(ValueSnapshot(id, day, 1_000, 1_000)))
        return ledger.load()
    }

    @Test
    fun unaScadenzaNonSiRegistraDueVolte() = runBlocking {
        fill()
        val periodic = ledger.load().periodics.single()
        ledger.confirm(Due(periodic, day), 500, day)
        ledger.confirm(Due(periodic, day.plusMonths(1)), 500, day)
        assertEquals(1, ledger.load().movements.count { it.periodicId == periodic.id })
    }

    @Test
    fun backupERipristinoSenzaPerdite() = runBlocking {
        val before = fill()
        val text = Backup.encode(before, 1)
        ledger.replaceAll(Dataset())
        ledger.replaceAll(Backup.decode(text))
        assertEquals(before, ledger.load())
    }

    @Test
    fun ripristinoFallitoLasciaIDatiDiPrima() = runBlocking {
        val before = fill()
        // due scadenze con la stessa chiave movimento: l'inserimento fallisce a metà
        val broken = before.copy(movements = before.movements + before.movements.map { it.copy(id = it.id + 100) })
        runCatching { ledger.replaceAll(broken) }
        assertEquals(before, ledger.load())
    }

    @Test
    fun unaCategoriaNuovaRestituisceIlSuoId() = runBlocking {
        fill()
        val id = ledger.addCategory(MovementType.OUT, "Animali", "#FFB38A")
        val data = ledger.load()
        assertEquals("Animali", data.categories.single { it.id == id }.name)
        assertEquals(listOf("Altro", "Animali", "Bollette"), data.categoriesOf(MovementType.OUT).take(3).map { it.name })
        assertEquals(1L, data.defaultCategory(MovementType.OUT)?.id)
    }

    @Test
    fun eliminareUnaCategoriaSpostaIMovimenti() = runBlocking {
        fill()
        ledger.deleteCategory(1, 2)
        val data = ledger.load()
        assertEquals(true, data.movements.none { it.categoryId == 1L })
        assertEquals(2L, data.periodics.single().categoryId)
    }
}
