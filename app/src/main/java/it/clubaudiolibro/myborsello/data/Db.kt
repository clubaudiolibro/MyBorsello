package it.clubaudiolibro.myborsello.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert

// Le date sono testo "AAAA-MM-GG", gli importi centesimi interi, quantità e
// prezzi testo decimale. Ogni modifica allo schema richiede una Migration.

@Entity(tableName = "settings")
data class SettingsRow(
    @PrimaryKey val id: Int = 0,
    val initialBalanceCents: Long,
    val initialDate: String?,
    val lockEnabled: Boolean,
)

@Entity(tableName = "categories")
data class CategoryRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val type: String,
    val name: String,
    val color: String,
    val position: Int,
)

@Entity(
    tableName = "movements",
    // una scadenza periodica non può diventare due movimenti
    indices = [Index(value = ["periodicId", "periodicDue"], unique = true), Index("categoryId"), Index("date")],
)
data class MovementRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val type: String,
    val amountCents: Long,
    val categoryId: Long,
    val date: String,
    val note: String,
    val periodicId: Long?,
    val periodicDue: String?,
)

@Entity(tableName = "periodics")
data class PeriodicRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val type: String,
    val name: String,
    val amountCents: Long,
    val categoryId: Long,
    val frequency: String,
    val firstDue: String,
    val endDate: String?,
    val paused: Boolean,
    val skipUntil: String?,
)

@Entity(
    tableName = "occurrences",
    primaryKeys = ["periodicId", "due"],
    foreignKeys = [ForeignKey(PeriodicRow::class, ["id"], ["periodicId"], onDelete = ForeignKey.CASCADE)],
)
data class OccurrenceRow(val periodicId: Long, val due: String, val movementId: Long?)

@Entity(tableName = "investments")
data class InvestmentRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val kind: String,
    val name: String,
    val paidCents: Long,
    val date: String,
    val fromAccount: Boolean,
    val symbol: String?,
    val exchange: String?,
    val currency: String?,
    val quantity: String?,
    val bondYears: Int?,
    /** Tassi anno per anno separati da ";". */
    val bondRates: String?,
    val bondMinMonths: Int?,
    val bondAccrual: String?,
    val bondIndexed: Boolean?,
    val manualValueCents: Long?,
    val manualValueDate: String?,
)

@Entity(tableName = "quotes")
data class QuoteRow(
    @PrimaryKey val symbol: String,
    val priceEur: String,
    val priceTime: Long,
    val fetchedAt: Long,
    val manual: Boolean,
)

@Entity(
    tableName = "history",
    primaryKeys = ["investmentId", "date"],
    foreignKeys = [ForeignKey(InvestmentRow::class, ["id"], ["investmentId"], onDelete = ForeignKey.CASCADE)],
)
data class SnapshotRow(val investmentId: Long, val date: String, val valueCents: Long, val investedCents: Long)

@Dao
interface LedgerDao {
    @Query("SELECT * FROM settings WHERE id = 0") suspend fun settings(): SettingsRow?
    @Query("SELECT * FROM categories ORDER BY type, position, id") suspend fun categories(): List<CategoryRow>
    @Query("SELECT * FROM movements ORDER BY date DESC, id DESC") suspend fun movements(): List<MovementRow>
    @Query("SELECT * FROM periodics ORDER BY name, id") suspend fun periodics(): List<PeriodicRow>
    @Query("SELECT * FROM occurrences ORDER BY periodicId, due") suspend fun occurrences(): List<OccurrenceRow>
    @Query("SELECT * FROM investments ORDER BY date, id") suspend fun investments(): List<InvestmentRow>
    @Query("SELECT * FROM quotes ORDER BY symbol") suspend fun quotes(): List<QuoteRow>
    @Query("SELECT * FROM history ORDER BY date, investmentId") suspend fun history(): List<SnapshotRow>

    @Upsert suspend fun saveSettings(row: SettingsRow)
    @Upsert suspend fun saveCategory(row: CategoryRow): Long
    @Upsert suspend fun saveMovement(row: MovementRow)
    @Upsert suspend fun saveQuote(row: QuoteRow)
    @Upsert suspend fun saveHistory(rows: List<SnapshotRow>)

    // @Upsert su periodici e investimenti aggiorna senza cancellare le righe collegate
    @Insert suspend fun insertPeriodic(row: PeriodicRow): Long
    @androidx.room.Update suspend fun updatePeriodic(row: PeriodicRow)
    @Insert suspend fun insertInvestment(row: InvestmentRow): Long
    @androidx.room.Update suspend fun updateInvestment(row: InvestmentRow)
    @Insert suspend fun insertMovement(row: MovementRow): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertOccurrence(row: OccurrenceRow): Long
    @Query("UPDATE occurrences SET movementId = :movementId WHERE periodicId = :periodicId AND due = :due")
    suspend fun linkOccurrence(periodicId: Long, due: String, movementId: Long)

    @Query("DELETE FROM movements WHERE id = :id") suspend fun deleteMovement(id: Long)
    @Query("DELETE FROM periodics WHERE id = :id") suspend fun deletePeriodic(id: Long)
    @Query("DELETE FROM investments WHERE id = :id") suspend fun deleteInvestment(id: Long)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: Long)
    @Query("UPDATE movements SET categoryId = :to WHERE categoryId = :from") suspend fun moveMovements(from: Long, to: Long)
    @Query("UPDATE periodics SET categoryId = :to WHERE categoryId = :from") suspend fun movePeriodics(from: Long, to: Long)

    @Query("DELETE FROM settings") suspend fun clearSettings()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM movements") suspend fun clearMovements()
    @Query("DELETE FROM periodics") suspend fun clearPeriodics()
    @Query("DELETE FROM occurrences") suspend fun clearOccurrences()
    @Query("DELETE FROM investments") suspend fun clearInvestments()
    @Query("DELETE FROM quotes") suspend fun clearQuotes()
    @Query("DELETE FROM history") suspend fun clearHistory()
}

@Database(
    version = 1,
    entities = [
        SettingsRow::class, CategoryRow::class, MovementRow::class, PeriodicRow::class,
        OccurrenceRow::class, InvestmentRow::class, QuoteRow::class, SnapshotRow::class,
    ],
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao
}
