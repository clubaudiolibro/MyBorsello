package it.clubaudiolibro.myborsello.core

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class OnvistaTest {
    // un ISIN inventato
    private val isin = "LU0000000017"
    private val clock = { 1_798_000_000_000L }

    private fun snapshot(date: String, currency: String = "EUR") =
        """{"quote":{"last":22.3,"isoCurrency":"EUR"},"quoteList":{"list":[
        {"market":{"name":"Tradegate BSX"},"isoCurrency":"EUR","last":22.3,"datetimeLast":"$date"},
        {"market":{"name":"KVG"},"isoCurrency":"$currency","last":22.1031,"datetimeLast":"$date"}]}}"""

    private val results = """{"facets":[{"type":"FUND","results":[{"isin":"$isin","name":"Fondo Prova B EUR"}]},{"type":"STOCK","results":null}]}"""
    private val empty = """{"facets":[{"type":"FUND","totalAmount":0,"results":null}]}"""

    private fun source(http: HttpFetcher) = OnvistaSource(http, clock, YahooSource(http, clock)::toEuro)
    private fun search(vararg answers: Pair<String, String>): FundSearch {
        val http = FakeHttp(mapOf(*answers))
        return FundSearch(source(http), YahooSource(http, clock))
    }

    @Test
    fun valoreDellaSocietaDelFondoNonDellaBorsa() = runTest {
        val price = source(FakeHttp(mapOf(OnvistaSource.fundUrl(isin) to snapshot("2026-12-22T07:00:00.000+00:00")))).latest(isin)!!
        assertEquals(0, BigDecimal("22.1031").compareTo(price.priceEur))
        assertEquals(java.time.Instant.parse("2026-12-22T07:00:00Z").toEpochMilli(), price.time)
    }

    @Test
    fun valutaEstera() = runTest {
        val http = FakeHttp(
            mapOf(
                OnvistaSource.fundUrl(isin) to snapshot("2026-12-22T07:00:00.000+00:00", "USD"),
                YahooSource.chartUrl("EURUSD=X") to chart("2", "USD"),
            ),
        )
        assertEquals(0, BigDecimal("11.05155").compareTo(source(http).latest(isin)?.priceEur))
    }

    @Test
    fun prezzoDiAnniFaScartato() = runTest {
        assertNull(source(FakeHttp(mapOf(OnvistaSource.fundUrl(isin) to snapshot("2021-11-30T07:00:00.000+00:00")))).latest(isin))
    }

    @Test
    fun iSimboliDiYahooNonVannoAOnvista() = runTest {
        val http = FakeHttp(emptyMap())
        assertNull(source(http).latest("ABC.MI"))
        assertEquals(emptyList(), http.asked)
    }

    @Test
    fun ricercaPerIsinAncheInMinuscolo() = runTest {
        val expected = listOf(TitleMatch(isin, "Fondo Prova B EUR", "onvista", ""))
        assertEquals(expected, search(OnvistaSource.searchUrl(isin) to results).search(" lu0000000017 "))
    }

    @Test
    fun seOnvistaNonLoHaSiProvaYahoo() = runTest {
        val yahoo = YahooSource.searchUrl("prova") to """{"quotes":[{"symbol":"P1","shortname":"Prova","quoteType":"MUTUALFUND"}]}"""
        assertEquals("P1", search(OnvistaSource.searchUrl("prova") to empty, yahoo).search("prova")?.single()?.symbol)
    }

    @Test
    fun nessunRisultatoENessunaRispostaSonoDiversi() = runTest {
        val none = YahooSource.searchUrl("prova") to """{"quotes":[]}"""
        assertEquals(emptyList(), search(OnvistaSource.searchUrl("prova") to empty, none).search("prova"))
        assertNull(search(none).search("prova"))
    }
}
