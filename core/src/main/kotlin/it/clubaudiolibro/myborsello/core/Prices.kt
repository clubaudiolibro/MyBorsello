package it.clubaudiolibro.myborsello.core

import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

fun interface HttpFetcher {
    /** Il testo della risposta; lancia un'eccezione se la richiesta non riesce. */
    suspend fun get(url: String): String
}

class OkHttpFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build(),
) : HttpFetcher {
    override suspend fun get(url: String): String = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use {
                        if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                        continuation.resume(it.body.string())
                    }
                } catch (e: IOException) {
                    continuation.resumeWithException(e)
                }
            }
        })
    }
}

/** Un prezzo in euro e l'ora (millisecondi) a cui si riferisce. */
data class SourcePrice(val priceEur: BigDecimal, val time: Long)

/** Una fonte di prezzi: si può sostituire senza toccare il resto dell'app. */
interface PriceSource {
    /** null se la fonte non risponde o non ha un prezzo valido: mai zero. */
    suspend fun latest(symbol: String): SourcePrice?
}

data class TitleMatch(val symbol: String, val name: String, val exchange: String, val currency: String)

internal suspend fun <T> quietly(block: suspend () -> T?): T? =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

internal fun JsonElement?.field(name: String): JsonElement? = (this as? JsonObject)?.get(name)
private fun JsonElement?.first(): JsonElement? = (this as? JsonArray)?.firstOrNull()
internal fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

// il numero si legge dal testo della risposta, senza passare da Double
internal fun JsonElement?.number(): BigDecimal? = text()?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

internal fun parse(body: String): JsonElement = Json.parseToJsonElement(body)

internal fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

/** Prezzo di Bitcoin da CoinGecko, senza chiave. */
class CoinGeckoSource(private val http: HttpFetcher, private val clock: () -> Long) : PriceSource {
    override suspend fun latest(symbol: String): SourcePrice? = quietly {
        if (symbol != BITCOIN_KEY) return@quietly null
        parse(http.get(URL)).field("bitcoin").field("eur").number()?.let { SourcePrice(it, clock()) }
    }

    companion object {
        const val URL = "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=eur"
    }
}

data class ChartQuote(val price: BigDecimal, val currency: String, val time: Long)

/** Accesso non ufficiale a Yahoo Finance: ricerca, prezzi e cambi. */
class YahooSource(private val http: HttpFetcher, private val clock: () -> Long) : PriceSource {

    suspend fun chart(symbol: String): ChartQuote? = quietly {
        val meta = parse(http.get(chartUrl(symbol))).field("chart").field("result").first().field("meta")
        val price = meta.field("regularMarketPrice").number() ?: return@quietly null
        val currency = meta.field("currency").text() ?: return@quietly null
        val seconds = meta.field("regularMarketTime").text()?.toLongOrNull()
        ChartQuote(price, currency, seconds?.times(1000) ?: clock())
    }

    override suspend fun latest(symbol: String): SourcePrice? {
        val yahooSymbol = if (symbol == BITCOIN_KEY) "BTC-EUR" else symbol
        val quote = chart(yahooSymbol) ?: return null
        val euro = toEuro(quote.price, quote.currency) ?: return null
        return SourcePrice(euro, quote.time)
    }

    /** Converte in euro, con i titoli quotati in centesimi (penny di Londra, GBp) divisi per 100. */
    suspend fun toEuro(price: BigDecimal, currency: String): BigDecimal? {
        val (amount, code) = Currencies.normalize(price, currency)
        if (code == "EUR") return amount
        // EURUSD=X vuol dire: quanti dollari per un euro
        val rate = chart("EUR$code=X")?.price ?: return null
        return Currencies.convert(amount, rate)
    }

    suspend fun search(text: String): List<TitleMatch>? = quietly {
        val quotes = parse(http.get(searchUrl(text))).field("quotes") as? JsonArray ?: return@quietly null
        val found = quotes.mapNotNull { q ->
            val symbol = q.field("symbol").text() ?: return@mapNotNull null
            if (q.field("quoteType").text() !in setOf("EQUITY", "ETF", "MUTUALFUND")) return@mapNotNull null
            val name = q.field("longname").text() ?: q.field("shortname").text() ?: symbol
            val exchange = q.field("exchDisp").text() ?: q.field("exchange").text() ?: ""
            TitleMatch(symbol, name, exchange, "")
        }.take(8)
        // la ricerca non dice la valuta: la si chiede al grafico di ogni titolo
        coroutineScope {
            found.map { async { it.copy(currency = chart(it.symbol)?.currency ?: "?") } }.awaitAll()
        }
    }

    companion object {
        fun chartUrl(symbol: String) =
            "https://query1.finance.yahoo.com/v8/finance/chart/${encode(symbol)}?range=5d&interval=1d"

        fun searchUrl(text: String) = "https://query1.finance.yahoo.com/v1/finance/search?q=${encode(text)}"
    }
}

object Currencies {
    private val cents = mapOf("GBp" to "GBP", "GBX" to "GBP", "ZAc" to "ZAR", "ILA" to "ILS")

    fun normalize(price: BigDecimal, currency: String): Pair<BigDecimal, String> {
        val main = cents[currency] ?: return price to currency.uppercase()
        return price.movePointLeft(2) to main
    }

    /** [unitsPerEuro] è il cambio EURxxx. */
    fun convert(amount: BigDecimal, unitsPerEuro: BigDecimal): BigDecimal =
        amount.divide(unitsPerEuro, 8, RoundingMode.HALF_UP)
}

/** Prova le fonti in ordine e si ferma alla prima che risponde. */
class FallbackSource(private vararg val sources: PriceSource) : PriceSource {
    override suspend fun latest(symbol: String): SourcePrice? {
        for (source in sources) source.latest(symbol)?.let { return it }
        return null
    }
}

/** Quando aggiornare, quando proporre il prezzo a mano, quale prezzo vince. */
object PriceRules {
    private const val HOUR = 60L * 60 * 1000
    const val REFRESH_AFTER = 6 * HOUR
    const val SUGGEST_MANUAL_AFTER = 3 * 24 * HOUR

    fun needsRefresh(quote: PriceQuote?, now: Long): Boolean =
        quote == null || quote.manual || now - quote.fetchedAt > REFRESH_AFTER

    fun suggestManual(quote: PriceQuote?, now: Long): Boolean =
        quote == null || now - quote.fetchedAt > SUGGEST_MANUAL_AFTER

    /** Un prezzo scritto a mano resta finché la rete non ne porta uno più recente. */
    fun merge(current: PriceQuote?, incoming: PriceQuote): PriceQuote =
        if (current != null && current.manual && !incoming.manual && incoming.priceTime <= current.priceTime) current
        else incoming
}

data class RefreshResult(val quotes: List<PriceQuote>, val failed: List<String>)

class PriceRefresher(
    private val bitcoin: PriceSource,
    private val stocks: PriceSource,
    private val clock: () -> Long,
) {
    /** Verso la rete vanno solo i simboli. Chi fallisce tiene il prezzo vecchio. */
    suspend fun refresh(symbols: Collection<String>, current: List<PriceQuote>, force: Boolean): RefreshResult {
        val known = current.associateBy { it.symbol }
        val wanted = symbols.distinct().filter { force || PriceRules.needsRefresh(known[it], clock()) }
        val answers = coroutineScope {
            wanted.map { symbol ->
                async { symbol to (if (symbol == BITCOIN_KEY) bitcoin else stocks).latest(symbol) }
            }.awaitAll()
        }
        val quotes = answers.mapNotNull { (symbol, price) ->
            price ?: return@mapNotNull null
            val incoming = PriceQuote(symbol, price.priceEur.toPlainString(), price.time, clock())
            PriceRules.merge(known[symbol], incoming)
        }
        return RefreshResult(quotes, answers.filter { it.second == null }.map { it.first })
    }
}
