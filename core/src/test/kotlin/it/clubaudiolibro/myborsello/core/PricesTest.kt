package it.clubaudiolibro.myborsello.core

import java.io.IOException
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

internal fun chart(price: String, currency: String, time: Long = 1_700_000_000) =
    """{"chart":{"result":[{"meta":{"currency":"$currency","regularMarketPrice":$price,"regularMarketTime":$time}}],"error":null}}"""

internal class FakeHttp(private val answers: Map<String, String>) : HttpFetcher {
    val asked = mutableListOf<String>()
    override suspend fun get(url: String): String {
        asked += url
        return answers[url] ?: throw IOException("non risponde")
    }
}

class PricesTest {
    private val clock = { 2_000_000_000_000L }
    private fun number(expected: String, actual: BigDecimal?) = assertEquals(0, BigDecimal(expected).compareTo(actual))

    @Test
    fun coinGecko() = runTest {
        val source = CoinGeckoSource(FakeHttp(mapOf(CoinGeckoSource.URL to """{"bitcoin":{"eur":54321.12}}""")), clock)
        number("54321.12", source.latest("BTC")?.priceEur)
        assertNull(CoinGeckoSource(FakeHttp(mapOf(CoinGeckoSource.URL to "<html>")), clock).latest("BTC"))
        assertNull(CoinGeckoSource(FakeHttp(mapOf(CoinGeckoSource.URL to """{"bitcoin":{"eur":0}}""")), clock).latest("BTC"))
    }

    @Test
    fun yahooInEuroEInDollari() = runTest {
        val http = FakeHttp(
            mapOf(
                YahooSource.chartUrl("ABC.MI") to chart("12.34", "EUR"),
                YahooSource.chartUrl("XYZ") to chart("110", "USD"),
                YahooSource.chartUrl("EURUSD=X") to chart("1.10", "USD"),
            ),
        )
        val yahoo = YahooSource(http, clock)
        number("12.34", yahoo.latest("ABC.MI")?.priceEur)
        number("100", yahoo.latest("XYZ")?.priceEur)
        assertEquals(1_700_000_000_000L, yahoo.latest("ABC.MI")?.time)
    }

    @Test
    fun pennyDiLondra() = runTest {
        val http = FakeHttp(
            mapOf(
                YahooSource.chartUrl("ABC.L") to chart("850", "GBp"),
                YahooSource.chartUrl("EURGBP=X") to chart("0.85", "GBP"),
            ),
        )
        number("10", YahooSource(http, clock).latest("ABC.L")?.priceEur)
    }

    @Test
    fun senzaCambioNienteprezzo() = runTest {
        val http = FakeHttp(mapOf(YahooSource.chartUrl("XYZ") to chart("110", "USD")))
        assertNull(YahooSource(http, clock).latest("XYZ"))
    }

    @Test
    fun ricerca() = runTest {
        val http = FakeHttp(
            mapOf(
                YahooSource.searchUrl("prova spa") to
                    """{"quotes":[{"symbol":"PRV.MI","longname":"Prova SpA","exchDisp":"Milan","quoteType":"EQUITY"},
                    {"symbol":"PRV=F","quoteType":"FUTURE"}]}""",
                YahooSource.chartUrl("PRV.MI") to chart("3.2", "EUR"),
            ),
        )
        assertEquals(
            listOf(TitleMatch("PRV.MI", "Prova SpA", "Milan", "EUR")),
            YahooSource(http, clock).search("prova spa"),
        )
        assertNull(YahooSource(FakeHttp(emptyMap()), clock).search("niente"))
    }

    @Test
    fun riservaBitcoinSuYahoo() = runTest {
        val http = FakeHttp(mapOf(YahooSource.chartUrl("BTC-EUR") to chart("50000", "EUR")))
        val source = FallbackSource(CoinGeckoSource(http, clock), YahooSource(http, clock))
        number("50000", source.latest("BTC")?.priceEur)
    }

    @Test
    fun fonteCheNonRispondeTieneIlPrezzoVecchio() = runTest {
        val silent = object : PriceSource {
            override suspend fun latest(symbol: String): SourcePrice? = null
        }
        val old = PriceQuote("ABC.MI", "10", 1, 1)
        val result = PriceRefresher(silent, silent, clock).refresh(listOf("ABC.MI"), listOf(old), force = false)
        assertEquals(emptyList(), result.quotes)
        assertEquals(listOf("ABC.MI"), result.failed)
    }

    @Test
    fun prezzoManuale() {
        val manual = PriceQuote("A", "10", 1_000, 1_000, manual = true)
        assertEquals(manual, PriceRules.merge(manual, PriceQuote("A", "9", 900, 2_000)))
        assertEquals("11", PriceRules.merge(manual, PriceQuote("A", "11", 1_100, 2_000)).priceEur)
    }

    @Test
    fun quandoAggiornare() {
        val hour = 3_600_000L
        val q = PriceQuote("A", "1", 0, 0)
        assertEquals(false, PriceRules.needsRefresh(q, 6 * hour))
        assertEquals(true, PriceRules.needsRefresh(q, 6 * hour + 1))
        assertEquals(false, PriceRules.suggestManual(q, 72 * hour))
        assertEquals(true, PriceRules.suggestManual(q, 72 * hour + 1))
    }
}
