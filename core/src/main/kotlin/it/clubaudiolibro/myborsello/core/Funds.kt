package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import java.time.OffsetDateTime
import kotlinx.serialization.json.JsonArray

private val ISIN = Regex("[A-Z]{2}[A-Z0-9]{9}[0-9]")

/** Un fondo trovato per ISIN ha l'ISIN come simbolo: i simboli di Yahoo sono diversi. */
fun isIsin(text: String): Boolean = ISIN.matches(text)

/**
 * Accesso non ufficiale a onvista, che a differenza di Yahoo conosce gli ISIN dei fondi.
 * Il prezzo è il valore della quota pubblicato dalla società del fondo, non quello di una borsa.
 */
class OnvistaSource(
    private val http: HttpFetcher,
    private val clock: () -> Long,
    private val toEuro: suspend (BigDecimal, String) -> BigDecimal?,
) : PriceSource {

    suspend fun search(text: String): List<TitleMatch>? = quietly {
        val facets = parse(http.get(searchUrl(text))).field("facets") as? JsonArray ?: return@quietly null
        val funds = facets.firstOrNull { it.field("type").text() == "FUND" }.field("results") as? JsonArray
        funds.orEmpty().mapNotNull { fund ->
            val isin = fund.field("isin").text()?.takeIf(::isIsin) ?: return@mapNotNull null
            TitleMatch(isin, fund.field("name").text() ?: isin, "onvista", "")
        }
    }

    override suspend fun latest(symbol: String): SourcePrice? = quietly {
        if (!isIsin(symbol)) return@quietly null
        val quotes = parse(http.get(fundUrl(symbol))).field("quoteList").field("list") as? JsonArray
        val quote = quotes?.firstOrNull { it.field("market").field("name").text() == FUND_COMPANY } ?: return@quietly null
        val price = quote.field("last").number() ?: return@quietly null
        val currency = quote.field("isoCurrency").text() ?: return@quietly null
        val time = OffsetDateTime.parse(quote.field("datetimeLast").text()).toInstant().toEpochMilli()
        // le classi chiuse restano in archivio con un prezzo di anni fa
        if (clock() - time > TOO_OLD) return@quietly null
        toEuro(price, currency)?.let { SourcePrice(it, time) }
    }

    companion object {
        private const val API = "https://api.onvista.de/api/v1/instruments"
        /** Kapitalverwaltungsgesellschaft: la società che gestisce il fondo. */
        private const val FUND_COMPANY = "KVG"
        private const val TOO_OLD = 45L * 24 * 60 * 60 * 1000

        fun searchUrl(text: String) = "$API/search/facet?perType=8&searchValue=${encode(text)}"
        fun fundUrl(isin: String) = "$API/FUND/ISIN:$isin/snapshot"
    }
}

/** I fondi si cercano prima su onvista, poi su Yahoo. null se nessuna risposta è certa. */
class FundSearch(private val onvista: OnvistaSource, private val yahoo: YahooSource) {
    suspend fun search(text: String): List<TitleMatch>? {
        val query = text.trim().let { t -> t.uppercase().takeIf(::isIsin) ?: t }
        val found = onvista.search(query)
        if (!found.isNullOrEmpty()) return found
        val others = yahoo.search(query)
        return if (found == null && others.isNullOrEmpty()) null else others ?: found
    }
}
