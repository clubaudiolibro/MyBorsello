package it.clubaudiolibro.myborsello.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import it.clubaudiolibro.myborsello.core.Category
import it.clubaudiolibro.myborsello.core.Dataset
import it.clubaudiolibro.myborsello.core.Defaults
import it.clubaudiolibro.myborsello.core.Due
import it.clubaudiolibro.myborsello.core.Investment
import it.clubaudiolibro.myborsello.core.Movement
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.core.Periodic
import it.clubaudiolibro.myborsello.core.Periodics
import it.clubaudiolibro.myborsello.core.PriceQuote
import it.clubaudiolibro.myborsello.core.AppSettings
import it.clubaudiolibro.myborsello.core.ValueSnapshot
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** L'unica porta verso il database. */
class Ledger(private val db: LedgerDatabase) {
    private val dao = db.dao()

    /** Tutti i dati, riletti in un colpo solo a ogni modifica. */
    fun observe(): Flow<Dataset> = db.invalidationTracker
        .createFlow(
            "settings", "categories", "movements", "periodics",
            "occurrences", "investments", "quotes", "history",
        )
        .map { load() }

    suspend fun load(): Dataset = db.withTransaction {
        Dataset(
            settings = dao.settings()?.toModel() ?: AppSettings(),
            categories = dao.categories().map { it.toModel() },
            movements = dao.movements().map { it.toModel() },
            periodics = dao.periodics().map { it.toModel() },
            occurrences = dao.occurrences().map { it.toModel() },
            investments = dao.investments().map { it.toModel() },
            quotes = dao.quotes().map { it.toModel() },
            history = dao.history().map { it.toModel() },
        )
    }

    /** Al primo avvio mette le categorie di partenza. */
    suspend fun prepare() = db.withTransaction {
        if (dao.categories().isEmpty()) Defaults.categories.forEach { dao.saveCategory(it.toRow()) }
        if (dao.settings() == null) dao.saveSettings(AppSettings().toRow())
    }

    suspend fun saveSettings(settings: AppSettings) = dao.saveSettings(settings.toRow())

    suspend fun saveMovement(movement: Movement) {
        dao.saveMovement(movement.toRow())
    }

    suspend fun deleteMovement(id: Long) = dao.deleteMovement(id)

    suspend fun saveCategory(category: Category) {
        dao.saveCategory(category.toRow())
    }

    /** Crea una categoria in fondo alle altre e restituisce il suo id. */
    suspend fun addCategory(type: MovementType, name: String, color: String): Long = db.withTransaction {
        val position = dao.categories().filter { it.type == type.name }.maxOfOrNull { it.position + 1 } ?: 0
        dao.saveCategory(Category(0, type, name, color, position).toRow())
    }

    /** Elimina una categoria spostando prima i suoi movimenti e periodici in [moveTo]. */
    suspend fun deleteCategory(id: Long, moveTo: Long) = db.withTransaction {
        dao.moveMovements(id, moveTo)
        dao.movePeriodics(id, moveTo)
        dao.deleteCategory(id)
    }

    suspend fun savePeriodic(periodic: Periodic, today: LocalDate) = db.withTransaction {
        if (periodic.id == 0L) {
            dao.insertPeriodic(periodic.toRow())
        } else {
            val old = dao.periodics().firstOrNull { it.id == periodic.id }?.toModel()
            val occurrences = dao.occurrences().map { it.toModel() }
            val prepared = if (old == null) periodic else Periodics.prepareEdit(old, periodic, occurrences, today)
            dao.updatePeriodic(prepared.toRow())
        }
        Unit
    }

    suspend fun deletePeriodic(id: Long) = dao.deletePeriodic(id)

    /** Registra la scadenza; se era già stata gestita non fa nulla. */
    suspend fun confirm(due: Due, amountCents: Long, date: LocalDate) = db.withTransaction {
        val p = due.periodic
        val key = due.date.toString()
        if (dao.insertOccurrence(OccurrenceRow(p.id, key, null)) != -1L) {
            val id = dao.insertMovement(
                Movement(0, p.type, amountCents, p.categoryId, date, p.name, p.id, due.date).toRow(),
            )
            dao.linkOccurrence(p.id, key, id)
        }
    }

    suspend fun skip(due: Due) {
        dao.insertOccurrence(OccurrenceRow(due.periodic.id, due.date.toString(), null))
    }

    suspend fun saveInvestment(investment: Investment) = db.withTransaction {
        if (investment.id == 0L) dao.insertInvestment(investment.toRow())
        else dao.updateInvestment(investment.toRow())
        Unit
    }

    suspend fun deleteInvestment(id: Long) = dao.deleteInvestment(id)

    suspend fun saveQuotes(quotes: List<PriceQuote>) = db.withTransaction {
        quotes.forEach { dao.saveQuote(it.toRow()) }
    }

    suspend fun saveSnapshots(snapshots: List<ValueSnapshot>) = dao.saveHistory(snapshots.map { it.toRow() })

    /** Sostituisce tutto in un'unica transazione: se qualcosa va storto restano i dati di prima. */
    suspend fun replaceAll(data: Dataset) = db.withTransaction {
        dao.clearHistory()
        dao.clearOccurrences()
        dao.clearMovements()
        dao.clearPeriodics()
        dao.clearInvestments()
        dao.clearQuotes()
        dao.clearCategories()
        dao.clearSettings()
        dao.saveSettings(data.settings.toRow())
        data.categories.forEach { dao.saveCategory(it.toRow()) }
        data.periodics.forEach { dao.insertPeriodic(it.toRow()) }
        data.occurrences.forEach { dao.insertOccurrence(it.toRow()) }
        data.movements.forEach { dao.insertMovement(it.toRow()) }
        data.investments.forEach { dao.insertInvestment(it.toRow()) }
        data.quotes.forEach { dao.saveQuote(it.toRow()) }
        dao.saveHistory(data.history.map { it.toRow() })
    }

    companion object {
        @Volatile private var instance: Ledger? = null

        fun get(context: Context): Ledger = instance ?: synchronized(this) {
            instance ?: Ledger(
                // niente fallbackToDestructiveMigration: un aggiornamento non cancella mai i dati
                Room.databaseBuilder(context.applicationContext, LedgerDatabase::class.java, "myborsello.db").build(),
            ).also { instance = it }
        }
    }
}
