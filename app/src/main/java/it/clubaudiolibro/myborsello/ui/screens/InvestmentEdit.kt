package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Accrual
import it.clubaudiolibro.myborsello.core.BondTerms
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.Investment
import it.clubaudiolibro.myborsello.core.InvestmentKind
import it.clubaudiolibro.myborsello.core.SourcePrice
import it.clubaudiolibro.myborsello.core.TitleMatch
import it.clubaudiolibro.myborsello.ui.components.Choice
import it.clubaudiolibro.myborsello.ui.components.DateField
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.Notice
import it.clubaudiolibro.myborsello.ui.components.PrimaryButton
import it.clubaudiolibro.myborsello.ui.components.SecondaryButton
import it.clubaudiolibro.myborsello.ui.components.SubScreen
import it.clubaudiolibro.myborsello.ui.components.SwitchRow
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

private const val MAX_YEARS = 50

@Composable
fun InvestmentEditScreen(model: AppViewModel, state: UiState, nav: NavController, id: Long) {
    val data = state.data ?: return
    val existing = remember(id) { data.investments.firstOrNull { it.id == id } }
    val bond = existing?.bond

    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: InvestmentKind.BITCOIN) }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var paid by rememberSaveable { mutableStateOf(existing?.let { Format.euro(it.paidCents, symbol = false) } ?: "") }
    var date by rememberSaveable { mutableStateOf((existing?.date ?: state.today).toString()) }
    var fromAccount by rememberSaveable { mutableStateOf(existing?.fromAccount ?: true) }
    var quantity by rememberSaveable {
        mutableStateOf(existing?.quantity?.toBigDecimalOrNull()?.let(Format::decimal) ?: "")
    }
    var symbol by rememberSaveable { mutableStateOf(existing?.symbol) }
    var exchange by rememberSaveable { mutableStateOf(existing?.exchange) }
    var currency by rememberSaveable { mutableStateOf(existing?.currency) }
    var years by rememberSaveable { mutableStateOf(bond?.years?.toString() ?: "") }
    // un tasso per riga, separati da ";" (vuoto = non ancora scritto)
    var rates by rememberSaveable { mutableStateOf(bond?.rates?.joinToString(";") ?: "") }
    var minMonths by rememberSaveable { mutableStateOf((bond?.minMonths ?: 12).toString()) }
    var accrual by rememberSaveable { mutableStateOf(bond?.accrual ?: Accrual.BIMONTHLY) }
    var indexed by rememberSaveable { mutableStateOf(bond?.indexed ?: false) }
    var current by rememberSaveable {
        mutableStateOf(existing?.manualValueCents?.let { Format.euro(it, symbol = false) } ?: "")
    }

    // il valore della quota scritto a mano, solo per i fondi senza prezzo automatico
    val savedQuote = remember(id) {
        existing?.takeIf { it.kind == InvestmentKind.FUND && it.symbol == null }
            ?.priceKey?.let { key -> data.quotes.firstOrNull { it.symbol == key } }
    }
    val savedPrice = savedQuote?.priceEur?.toBigDecimalOrNull()
    var unitPrice by rememberSaveable { mutableStateOf(savedPrice?.let(Format::decimal) ?: "") }
    val unit = Format.parseFundNumber(unitPrice)?.takeIf { it.signum() > 0 }

    val cents = Format.parseCents(paid)?.takeIf { it > 0 }
    val parsed = if (kind == InvestmentKind.FUND) Format.parseFundNumber(quantity) else Format.parseDecimal(quantity)
    val number = parsed?.takeIf { it.signum() > 0 && it.scale() <= 8 }
    val duration = years.toIntOrNull()?.takeIf { it in 1..MAX_YEARS }
    val yearRates = List(duration ?: 0) { rates.split(';').getOrElse(it) { "" } }
    val months = minMonths.toIntOrNull()?.takeIf { it >= 0 }
    val currentCents = Format.parseCents(current)?.takeIf { it > 0 }

    val valid = cents != null && when (kind) {
        InvestmentKind.BITCOIN -> number != null
        InvestmentKind.STOCK -> number != null && symbol != null
        InvestmentKind.FUND -> name.isNotBlank() && number != null && (symbol != null || unitPrice.isBlank() || unit != null)
        InvestmentKind.BOND -> name.isNotBlank() && duration != null && months != null &&
            (indexed || yearRates.all { it.isNotEmpty() }) && (current.isBlank() || currentCents != null)
        InvestmentKind.OTHER -> name.isNotBlank() && (current.isBlank() || currentCents != null)
    }

    fun save() {
        if (!valid) return
        val manual = if (kind == InvestmentKind.BOND || kind == InvestmentKind.OTHER) currentCents else null
        val traded = kind == InvestmentKind.STOCK || kind == InvestmentKind.FUND
        val saved = Investment(
            id = existing?.id ?: 0,
            kind = kind,
            name = if (kind == InvestmentKind.BITCOIN) name.trim().ifBlank { "Bitcoin" } else name.trim(),
            paidCents = cents!!,
            date = LocalDate.parse(date),
            fromAccount = fromAccount,
            symbol = symbol.takeIf { traded },
            exchange = exchange.takeIf { traded },
            currency = currency.takeIf { traded },
            quantity = number?.toPlainString()?.takeIf { kind == InvestmentKind.BITCOIN || traded },
            bond = if (kind == InvestmentKind.BOND) {
                BondTerms(duration!!, yearRates.filter { it.isNotEmpty() }, months!!, accrual, indexed)
            } else null,
            manualValueCents = manual,
            manualValueDate = manual?.let {
                if (it == existing?.manualValueCents) existing.manualValueDate else state.today
            },
        )
        model.saveInvestment(saved)
        if (kind == InvestmentKind.FUND && symbol == null && unit != null) {
            val key = saved.priceKey!!
            when {
                savedQuote == null || savedPrice?.compareTo(unit) != 0 -> model.setManualPrice(key, unit)
                // stesso prezzo ma nome nuovo: resta anche la data in cui era stato scritto
                savedQuote.symbol != key -> model.saveQuote(savedQuote.copy(symbol = key))
            }
        }
        nav.popBackStack()
    }

    SubScreen(
        title = if (existing == null) "Nuovo acquisto" else "Modifica acquisto",
        onBack = { nav.popBackStack() },
        bottom = { PrimaryButton("Salva", Modifier.fillMaxWidth(), enabled = valid) { save() } },
    ) {
        if (existing == null) {
            Choice(
                listOf(
                    InvestmentKind.BITCOIN to "Bitcoin", InvestmentKind.STOCK to "Azioni o ETF",
                    InvestmentKind.FUND to "Fondo", InvestmentKind.BOND to "Buono postale", InvestmentKind.OTHER to "Altro",
                ),
                kind,
            ) { kind = it; name = ""; symbol = null }
        }
        when (kind) {
            InvestmentKind.BITCOIN -> Field(quantity, { quantity = it }, "Quantità di bitcoin (fino a 8 decimali)", number = true, error = quantity.isNotBlank() && number == null)
            InvestmentKind.STOCK -> {
                TitleSearch(model::search, symbol?.let { "$name · $it · ${exchange.orEmpty()} · ${currency.orEmpty()}" }) {
                    symbol = it.symbol
                    name = it.name
                    exchange = it.exchange
                    currency = it.currency
                }
                Field(quantity, { quantity = it }, "Numero di quote", number = true, error = quantity.isNotBlank() && number == null)
            }
            InvestmentKind.FUND -> {
                Field(name, { name = it }, "Nome del fondo")
                Field(quantity, { quantity = it }, "Numero di quote", number = true, error = quantity.isNotBlank() && number == null)
                Text(
                    "Prezzo automatico, facoltativo. L'ISIN trova la classe esatta del fondo; con il nome escono anche le altre.",
                    style = Type.caption.copy(color = Marea.textDim),
                )
                TitleSearch(
                    model::searchFunds,
                    symbol?.let { titleLine(it, exchange, currency) },
                    notFound = "Nessun fondo trovato. Puoi scrivere a mano il valore della quota.",
                ) {
                    symbol = it.symbol
                    if (name.isBlank()) name = it.name
                    exchange = it.exchange
                    currency = it.currency
                }
                val chosen = symbol
                if (chosen != null) {
                    FundPriceCheck(model, chosen, number, cents)
                    SecondaryButton("Togli il prezzo automatico", Modifier.fillMaxWidth()) {
                        symbol = null
                        exchange = null
                        currency = null
                    }
                } else {
                    Field(
                        unitPrice, { unitPrice = it }, "Valore di una quota in euro (facoltativo)",
                        number = true, error = unitPrice.isNotBlank() && unit == null,
                    )
                    if (number != null && unit != null) FundTotal(number, unit, cents)
                }
            }
            InvestmentKind.BOND -> Field(name, { name = it }, "Nome o serie, es. TF120A250624")
            InvestmentKind.OTHER -> Field(name, { name = it }, "Nome, es. Libretto postale")
        }
        Field(
            paid, { paid = it },
            when (kind) {
                InvestmentKind.BOND -> "Importo sottoscritto in euro"
                InvestmentKind.OTHER -> "Importo versato in euro"
                else -> "Pagato in euro, commissioni comprese"
            },
            number = true, error = paid.isNotBlank() && cents == null,
        )
        DateField(
            if (kind == InvestmentKind.BOND) "Data di sottoscrizione" else "Data",
            LocalDate.parse(date), { date = it.toString() },
        )
        if (kind == InvestmentKind.BOND) {
            Field(years, { years = it }, "Durata in anni", number = true, error = years.isNotBlank() && duration == null)
            SwitchRow("Buono indicizzato", "Per esempio all'inflazione: vale solo il valore scritto a mano.", indexed) { indexed = it }
            if (!indexed) {
                Text("Maturazione degli interessi", style = Type.caption.copy(color = Marea.textDim))
                Choice(
                    listOf(Accrual.BIMONTHLY to "Ogni bimestre", Accrual.YEARLY to "Ogni anno", Accrual.AT_MATURITY to "Solo alla scadenza"),
                    accrual,
                ) { accrual = it }
                Field(minMonths, { minMonths = it }, "Mesi minimi prima degli interessi", number = true, error = months == null)
                if (duration != null) RatesEditor(yearRates) { rates = it.joinToString(";") }
            }
            Field(current, { current = it }, "Valore letto da Poste (facoltativo)", number = true, error = current.isNotBlank() && currentCents == null)
        }
        if (kind == InvestmentKind.OTHER) {
            Field(current, { current = it }, "Valore di oggi in euro (facoltativo)", number = true, error = current.isNotBlank() && currentCents == null)
        }
        SwitchRow(
            "Scala dal conto",
            "Acceso: l'importo esce dal saldo. Spento: per gli investimenti che avevi già.",
            fromAccount,
        ) { fromAccount = it }
    }
}

/** Dello stesso fondo esistono più classi con prezzi diversi: si mostra il prezzo trovato, da confrontare con la banca. */
@Composable
private fun FundPriceCheck(model: AppViewModel, symbol: String, quantity: BigDecimal?, paidCents: Long?) {
    var loading by remember(symbol) { mutableStateOf(true) }
    var price by remember(symbol) { mutableStateOf<SourcePrice?>(null) }
    LaunchedEffect(symbol) {
        price = model.priceInEuro(symbol)
        loading = false
    }
    val found = price?.priceEur
    val day = price?.let { Instant.ofEpochMilli(it.time).atZone(ZoneId.systemDefault()).toLocalDate() }
    Text(
        when {
            loading -> "Leggo il prezzo…"
            found == null -> "Il prezzo non arriva: controlla la rete o scegli un altro titolo."
            else -> {
                "Una quota vale ${Format.decimal(found.setScale(3, RoundingMode.HALF_UP))} €" +
                    (day?.let { ", prezzo del ${Format.date(it)}" } ?: "") +
                    ". Se è lontano da quello della tua banca, è un'altra classe del fondo: scegline una diversa."
            }
        },
        style = Type.caption.copy(color = Marea.textDim),
    )
    if (quantity != null && found != null) FundTotal(quantity, found, paidCents)
}

/** Il conto scritto per esteso, così un numero letto male si vede prima di salvare. */
@Composable
private fun FundTotal(quantity: BigDecimal, unit: BigDecimal, paidCents: Long?) {
    val value = quantity.multiply(unit).movePointRight(2).setScale(0, RoundingMode.HALF_UP)
    Text(
        "${Format.decimal(quantity)} quote × ${Format.decimal(unit.setScale(3, RoundingMode.HALF_UP))} € = ${Format.euro(value.toLong())}",
        style = Type.strong,
    )
    // più del triplo o meno di un terzo del versato: quasi sempre è un numero scritto male
    val paid = paidCents?.let(::BigDecimal) ?: return
    val three = BigDecimal(3)
    if (value > paid.multiply(three) || value.multiply(three) < paid) {
        Notice("Il valore è molto lontano dall'importo pagato: controlla il numero di quote, l'importo e la classe del fondo.")
    }
}

private fun titleLine(vararg parts: String?): String = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")

/** La ricerca per nome, simbolo o ISIN, con borsa e valuta per scegliere quello giusto. */
@Composable
private fun TitleSearch(
    find: suspend (String) -> List<TitleMatch>?,
    chosen: String?,
    notFound: String = "Nessun titolo trovato.",
    onPick: (TitleMatch) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TitleMatch>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun search() {
        if (text.isBlank()) return
        status = "Cerco…"
        results = emptyList()
        scope.launch {
            val found = find(text.trim())
            results = found.orEmpty()
            status = when {
                found == null -> "La ricerca non risponde. Controlla la rete e riprova."
                found.isEmpty() -> notFound
                else -> null
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (chosen != null) Text(chosen, style = Type.strong)
        Field(text, { text = it }, "Cerca per nome, simbolo o ISIN", onDone = ::search)
        SecondaryButton("Cerca", Modifier.fillMaxWidth()) { search() }
        status?.let { Text(it, style = Type.caption.copy(color = Marea.textDim)) }
        results.forEach { match ->
            Column(
                Modifier.fillMaxWidth().clip(Marea.cardShape).background(Marea.surface)
                    .clickable { onPick(match); results = emptyList(); text = "" }
                    .heightIn(min = Marea.touch).padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(match.name, style = Type.strong)
                Text(titleLine(match.symbol, match.exchange, match.currency), style = Type.caption.copy(color = Marea.textDimOnSurface))
            }
        }
    }
}

/** "dall'anno X all'anno Y: tasso Z" */
@Composable
private fun RatesEditor(rates: List<String>, onChange: (List<String>) -> Unit) {
    var from by rememberSaveable { mutableStateOf("1") }
    var to by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf("") }
    val first = from.toIntOrNull()
    val last = to.ifBlank { rates.size.toString() }.toIntOrNull()
    val value = Format.parseDecimal(rate.removeSuffix("%"))?.takeIf { it.signum() >= 0 && it < java.math.BigDecimal(100) }
    val valid = first != null && last != null && value != null && first >= 1 && last <= rates.size && first <= last

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tassi lordi annui (Tabella A del foglio informativo)", style = Type.caption.copy(color = Marea.textDim))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(from, { from = it }, "Dall'anno", Modifier.weight(1f), number = true)
            Field(to, { to = it }, "All'anno", Modifier.weight(1f), number = true)
        }
        Field(rate, { rate = it }, "Tasso %", number = true, error = rate.isNotBlank() && value == null)
        SecondaryButton("Aggiungi tasso", Modifier.fillMaxWidth(), enabled = valid) {
            onChange(rates.mapIndexed { i, old -> if (i + 1 in first!!..last!!) value!!.toPlainString() else old })
            from = (last!! + 1).coerceAtMost(rates.size).toString()
            to = ""
            rate = ""
        }
        rates.forEachIndexed { i, r ->
            val shown = r.toBigDecimalOrNull()?.let { Format.decimal(it) + "%" } ?: "manca"
            Text("Anno ${i + 1}: $shown", style = Type.caption.copy(color = if (r.isEmpty()) Marea.accent else Marea.text))
        }
    }
}
