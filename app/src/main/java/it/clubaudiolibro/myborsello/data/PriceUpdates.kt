package it.clubaudiolibro.myborsello.data

import it.clubaudiolibro.myborsello.core.CoinGeckoSource
import it.clubaudiolibro.myborsello.core.FallbackSource
import it.clubaudiolibro.myborsello.core.OkHttpFetcher
import it.clubaudiolibro.myborsello.core.OnvistaSource
import it.clubaudiolibro.myborsello.core.PriceRefresher
import it.clubaudiolibro.myborsello.core.YahooSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Le fonti dei prezzi, condivise tra l'app e il widget: un solo aggiornamento alla volta. */
object PriceUpdates {
    private val clock = System::currentTimeMillis
    private val http = OkHttpFetcher()
    val yahoo = YahooSource(http, clock)
    val onvista = OnvistaSource(http, clock, yahoo::toEuro)

    // onvista risponde solo agli ISIN: tutto il resto passa a Yahoo
    val titles = FallbackSource(onvista, yahoo)
    private val refresher = PriceRefresher(FallbackSource(CoinGeckoSource(http, clock), yahoo), titles, clock)
    private val lock = Mutex()

    /** Salva i prezzi nuovi e dice se qualche fonte non ha risposto; null se non c'è niente da cercare. */
    suspend fun refresh(ledger: Ledger, force: Boolean, onStart: () -> Unit = {}): Boolean? = lock.withLock {
        val data = ledger.load()
        val symbols = data.investments.mapNotNull { it.networkKey }
        if (symbols.isEmpty()) return@withLock null
        onStart()
        val result = refresher.refresh(symbols, data.quotes, force)
        if (result.quotes.isNotEmpty()) ledger.saveQuotes(result.quotes)
        result.failed.isNotEmpty()
    }
}
