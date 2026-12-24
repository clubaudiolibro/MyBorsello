package it.clubaudiolibro.myborsello

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.clubaudiolibro.myborsello.core.Category
import it.clubaudiolibro.myborsello.core.CoinGeckoSource
import it.clubaudiolibro.myborsello.core.Dataset
import it.clubaudiolibro.myborsello.core.Due
import it.clubaudiolibro.myborsello.core.FallbackSource
import it.clubaudiolibro.myborsello.core.Investment
import it.clubaudiolibro.myborsello.core.Movement
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.core.OkHttpFetcher
import it.clubaudiolibro.myborsello.core.Periodic
import it.clubaudiolibro.myborsello.core.Portfolio
import it.clubaudiolibro.myborsello.core.FundSearch
import it.clubaudiolibro.myborsello.core.OnvistaSource
import it.clubaudiolibro.myborsello.core.PriceQuote
import it.clubaudiolibro.myborsello.core.PriceRefresher
import it.clubaudiolibro.myborsello.core.SourcePrice
import it.clubaudiolibro.myborsello.core.TitleMatch
import it.clubaudiolibro.myborsello.core.YahooSource
import it.clubaudiolibro.myborsello.data.Ledger
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class UiState(
    /** null finché il database non è stato letto. */
    val data: Dataset? = null,
    val today: LocalDate = LocalDate.now(),
    val month: YearMonth = YearMonth.now(),
    val categoryFilter: Long? = null,
    val refreshing: Boolean = false,
    val priceWarning: Boolean = false,
)

/** Un messaggio in basso, con l'eventuale "Annulla". */
data class Message(val text: String, val undo: (suspend () -> Unit)? = null)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val ledger = Ledger.get(application)
    private val clock = System::currentTimeMillis
    private val http = OkHttpFetcher()
    private val yahoo = YahooSource(http, clock)
    private val onvista = OnvistaSource(http, clock, yahoo::toEuro)
    private val fundSearch = FundSearch(onvista, yahoo)
    // onvista risponde solo agli ISIN: tutto il resto passa a Yahoo
    private val titles = FallbackSource(onvista, yahoo)
    private val refresher = PriceRefresher(FallbackSource(CoinGeckoSource(http, clock), yahoo), titles, clock)
    private val refreshLock = Mutex()

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private val messages = Channel<Message>(Channel.BUFFERED)
    val messageFlow = messages.receiveAsFlow()

    // blocco: chiuso alla partenza e dopo più di un minuto fuori dall'app
    private val _unlocked = MutableStateFlow(false)
    val unlocked = _unlocked.asStateFlow()
    private var leftAt = 0L

    /** Le curve compaiono con l'animazione una sola volta per apertura. */
    var balanceShown = false
    var valueShown = false

    init {
        viewModelScope.launch {
            ledger.prepare()
            var first = true
            ledger.observe().collect { data ->
                _state.value = _state.value.copy(data = data)
                saveTodayValues(data)
                if (first) {
                    first = false
                    refreshPrices(force = false)
                }
            }
        }
    }

    fun unlock() {
        _unlocked.value = true
    }

    fun onBackground() {
        leftAt = SystemClock.elapsedRealtime()
    }

    fun onForeground() {
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > LOCK_AFTER) _unlocked.value = false
        leftAt = 0L
        val today = LocalDate.now()
        val old = _state.value
        if (today != old.today) {
            val month = if (old.month == YearMonth.from(old.today)) YearMonth.from(today) else old.month
            _state.value = old.copy(today = today, month = month)
        }
        _state.value.data?.let { data ->
            viewModelScope.launch { saveTodayValues(data) }
            refreshPrices(force = false)
        }
    }

    /** Un valore al giorno, solo nei giorni in cui l'app viene aperta. */
    private suspend fun saveTodayValues(data: Dataset) {
        val today = _state.value.today
        val wanted = Portfolio.snapshots(data, today)
        val saved = data.history.filter { it.date == today }.toSet()
        if (!saved.containsAll(wanted)) ledger.saveSnapshots(wanted)
    }

    fun refreshPrices(force: Boolean) {
        viewModelScope.launch {
            refreshLock.withLock {
                val data = ledger.load()
                val symbols = data.investments.mapNotNull { it.networkKey }
                if (symbols.isEmpty()) return@withLock
                _state.value = _state.value.copy(refreshing = true)
                try {
                    val result = refresher.refresh(symbols, data.quotes, force)
                    if (result.quotes.isNotEmpty()) ledger.saveQuotes(result.quotes)
                    _state.value = _state.value.copy(priceWarning = result.failed.isNotEmpty())
                } finally {
                    _state.value = _state.value.copy(refreshing = false)
                }
            }
        }
    }

    /** Verso la rete va solo il testo cercato. */
    suspend fun search(text: String): List<TitleMatch>? = yahoo.search(text)

    suspend fun searchFunds(text: String): List<TitleMatch>? = fundSearch.search(text)

    /** Il prezzo di oggi in euro, per controllarlo prima di salvare. */
    suspend fun priceInEuro(symbol: String): SourcePrice? = titles.latest(symbol)

    fun showMonth(month: YearMonth) {
        _state.value = _state.value.copy(month = month, categoryFilter = null)
    }

    fun filterCategory(id: Long?) {
        _state.value = _state.value.copy(categoryFilter = id)
    }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun message(text: String, undo: (suspend () -> Unit)? = null) {
        messages.trySend(Message(text, undo))
    }

    fun undo(message: Message) {
        message.undo?.let { run(it) }
    }

    fun setStart(cents: Long, date: LocalDate) = run {
        ledger.saveSettings(ledger.load().settings.copy(initialBalanceCents = cents, initialDate = date))
    }

    fun setLock(enabled: Boolean) = run {
        ledger.saveSettings(ledger.load().settings.copy(lockEnabled = enabled))
    }

    fun saveMovement(movement: Movement) = run { ledger.saveMovement(movement) }

    fun deleteMovement(movement: Movement) = run {
        ledger.deleteMovement(movement.id)
        message("Movimento eliminato") { ledger.saveMovement(movement) }
    }

    fun confirm(due: Due, amountCents: Long = due.periodic.amountCents, date: LocalDate = due.date) =
        run { ledger.confirm(due, amountCents, date) }

    fun skip(due: Due) = run { ledger.skip(due) }

    fun savePeriodic(periodic: Periodic) = run { ledger.savePeriodic(periodic, _state.value.today) }

    fun deletePeriodic(id: Long) = run { ledger.deletePeriodic(id) }

    fun saveCategory(category: Category) = run { ledger.saveCategory(category) }

    fun addCategory(type: MovementType, name: String, color: String) = run {
        val position = ledger.load().categories.filter { it.type == type }.maxOfOrNull { it.position + 1 } ?: 0
        ledger.saveCategory(Category(0, type, name, color, position))
    }

    fun moveCategory(category: Category, up: Boolean) = run {
        val list = ledger.load().categories.filter { it.type == category.type }.toMutableList()
        val from = list.indexOfFirst { it.id == category.id }
        val to = if (up) from - 1 else from + 1
        if (from >= 0 && to in list.indices) {
            list.add(to, list.removeAt(from))
            ledger.saveCategories(list.mapIndexed { i, c -> c.copy(position = i) })
        }
    }

    fun deleteCategory(id: Long, moveTo: Long) = run {
        if (_state.value.categoryFilter == id) filterCategory(null)
        ledger.deleteCategory(id, moveTo)
    }

    fun saveInvestment(investment: Investment) = run {
        ledger.saveInvestment(investment)
        refreshPrices(force = false)
    }

    fun deleteInvestment(id: Long) = run { ledger.deleteInvestment(id) }

    fun setManualPrice(symbol: String, price: BigDecimal) = run {
        val now = clock()
        ledger.saveQuotes(listOf(PriceQuote(symbol, price.toPlainString(), now, now, manual = true)))
    }

    /** Salva un prezzo già completo, per esempio quando un fondo cambia nome. */
    fun saveQuote(quote: PriceQuote) = run { ledger.saveQuotes(listOf(quote)) }

    private companion object {
        const val LOCK_AFTER = 60_000L
    }
}
