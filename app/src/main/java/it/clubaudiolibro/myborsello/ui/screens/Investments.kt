package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Accounts
import it.clubaudiolibro.myborsello.core.Bonds
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.InvestmentKind
import it.clubaudiolibro.myborsello.core.Portfolio
import it.clubaudiolibro.myborsello.core.PriceRules
import it.clubaudiolibro.myborsello.core.Valued
import it.clubaudiolibro.myborsello.ui.Routes
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.BigAmount
import it.clubaudiolibro.myborsello.ui.components.Chip
import it.clubaudiolibro.myborsello.ui.components.Dialog
import it.clubaudiolibro.myborsello.ui.components.EmptyState
import it.clubaudiolibro.myborsello.ui.components.Notice
import it.clubaudiolibro.myborsello.ui.components.Sparkline
import it.clubaudiolibro.myborsello.ui.components.ValueChart
import it.clubaudiolibro.myborsello.ui.components.barSpace
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import it.clubaudiolibro.myborsello.ui.theme.Type.tabular
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val hour = DateTimeFormatter.ofPattern("HH:mm")

/** "alle 20:40" se è di oggi, altrimenti la data. */
fun priceMoment(millis: Long, today: LocalDate): String {
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return if (time.toLocalDate() == today) hour.format(time) else "${Format.date(time.toLocalDate())} ${hour.format(time)}"
}

/** "+197,19 (+3,0%)" */
fun gainText(cents: Long, percent: BigDecimal): String =
    "${Format.euro(cents, signed = true, symbol = false)} (${Format.percent(percent)})"

fun gainColor(cents: Long) = if (cents >= 0) Marea.positive else Marea.accent

fun subtitle(v: Valued): String {
    val inv = v.investment
    return when (inv.kind) {
        InvestmentKind.BITCOIN -> (inv.quantity?.toBigDecimalOrNull()?.let(Format::decimal) ?: "") + " BTC"
        InvestmentKind.STOCK -> inv.exchange?.takeIf { it.isNotBlank() } ?: inv.symbol.orEmpty()
        InvestmentKind.FUND -> (inv.quantity?.toBigDecimalOrNull()?.let(Format::decimal) ?: "") + " quote"
        InvestmentKind.BOND -> inv.bond?.let {
            "${it.years} anni, fino al ${Bonds.maturity(inv.date, it).year}"
        } ?: "Buono"
        InvestmentKind.OTHER -> "Valore del " + Format.date(inv.manualValueDate ?: inv.date)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestmentsScreen(model: AppViewModel, state: UiState, nav: NavController) {
    val data = state.data ?: return
    val today = state.today
    val kinds = remember(data.investments) { data.investments.map { it.kind }.toSet() }
    // un tipo che non c'è più non filtra niente
    val filter = state.kindFilter intersect kinds
    val shown = remember(data, filter) { Portfolio.only(data, filter) }
    val values = remember(shown, today) { Portfolio.values(shown, today) }
    val totals = Portfolio.totals(values)
    val history = remember(shown) { Portfolio.totalHistory(shown.history) }
    val sparks = remember(data.history) {
        data.history.groupBy { it.investmentId }.mapValues { (_, list) -> list.sortedBy { it.date }.map { it.valueCents } }
    }
    val future = shown.investments.filter { it.date > today }
    val latest = data.quotes.filter { q -> values.any { it.investment.priceKey == q.symbol } }.maxOfOrNull { it.fetchedAt }

    var choosing by remember { mutableStateOf(false) }

    PullToRefreshBox(state.refreshing, { model.refreshPrices(force = true) }, Modifier.fillMaxSize().statusBarsPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = barSpace)) {
            item {
                Row(
                    // il pulsante ha già il suo margine: così l'icona resta allineata al bordo
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .padding(start = Marea.margin, end = if (kinds.size > 1) 10.dp else Marea.margin, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Investimenti", Modifier.weight(1f), style = Type.screenTitle)
                    if (latest != null) Text("Prezzi: ${priceMoment(latest, today)}", style = Type.caption.copy(color = Marea.textDim))
                    if (kinds.size > 1) FilterButton(active = filter.isNotEmpty()) { choosing = true }
                }
            }
            item {
                Column(Modifier.padding(horizontal = Marea.margin)) {
                    if (filter.isEmpty()) {
                        Text("Patrimonio totale", style = Type.caption.copy(color = Marea.textDim))
                        BigAmount(Accounts.balance(data, today) + totals.valueCents)
                    } else {
                        // con il filtro il conto resta fuori: si vede solo quello che si è scelto
                        Text(filterText(filter), style = Type.caption.copy(color = Marea.accent))
                        BigAmount(totals.valueCents)
                    }
                    if (values.isNotEmpty()) {
                        Text(
                            buildAnnotatedString {
                                append(if (filter.isEmpty()) "Investimenti ${Format.euro(totals.valueCents)} " else "Guadagno ")
                                withStyle(SpanStyle(color = gainColor(totals.gainCents), fontWeight = FontWeight.SemiBold)) {
                                    append(gainText(totals.gainCents, totals.gainPercent))
                                }
                            },
                            style = Type.caption.copy(color = Marea.textDim),
                        )
                    }
                }
            }
            if (state.priceWarning) {
                item {
                    Notice(
                        "Prezzi non aggiornati: una fonte non risponde. Uso l'ultimo prezzo salvato.",
                        Modifier.padding(horizontal = Marea.margin, vertical = 8.dp),
                    )
                }
            }
            if (data.investments.isEmpty()) {
                item {
                    EmptyState("Aggiungi Bitcoin, azioni, ETF, fondi, buoni postali o un libretto.", "Nuovo acquisto") {
                        nav.navigate(Routes.editInvestment())
                    }
                }
            } else {
                item {
                    ValueChart(history, today, animate = !model.valueShown, onShown = { model.valueShown = true }, Modifier.padding(top = 10.dp))
                }
                items(values, key = { it.investment.id }) { v ->
                    InvestmentRow(v, sparks[v.investment.id].orEmpty(), System.currentTimeMillis()) {
                        nav.navigate(Routes.investment(v.investment.id))
                    }
                }
                items(future, key = { "futuro${it.id}" }) { inv ->
                    Column(
                        Modifier.fillMaxWidth().clickable { nav.navigate(Routes.investment(inv.id)) }
                            .heightIn(min = 56.dp).padding(horizontal = Marea.margin, vertical = 10.dp),
                    ) {
                        Text(inv.name, style = Type.strong)
                        Text("Acquisto del ${Format.date(inv.date)}: non ancora contato", style = Type.caption.copy(color = Marea.textDim))
                    }
                }
                if (values.any { it.investment.priceKey != null }) {
                    item {
                        Text(
                            "Il guadagno di Bitcoin, azioni e fondi è al lordo delle tasse.",
                            Modifier.padding(horizontal = Marea.margin, vertical = 12.dp),
                            style = Type.caption.copy(color = Marea.textDim),
                        )
                    }
                }
            }
        }
    }
    if (choosing) FilterDialog(kinds, filter, model::filterKinds) { choosing = false }
}

private val kindNames = listOf(
    InvestmentKind.BITCOIN to "Bitcoin",
    InvestmentKind.STOCK to "Azioni ed ETF",
    InvestmentKind.FUND to "Fondi",
    InvestmentKind.BOND to "Buoni postali",
    InvestmentKind.OTHER to "Libretti e altro",
)

/** "Solo Bitcoin, Buoni postali" */
private fun filterText(filter: Set<InvestmentKind>): String =
    "Solo " + kindNames.filter { it.first in filter }.joinToString { it.second }

@Composable
private fun FilterButton(active: Boolean, onClick: () -> Unit) {
    IconButton(onClick) {
        Box {
            Icon(
                AppIcons.filter,
                if (active) "Filtra per tipo, filtro attivo" else "Filtra per tipo",
                Modifier.size(20.dp),
                tint = if (active) Marea.accent else Marea.textDim,
            )
            // il filtro attivo si riconosce anche senza colore
            if (active) Box(Modifier.align(Alignment.TopEnd).size(7.dp).clip(CircleShape).background(Marea.accent))
        }
    }
}

/** Una o più voci insieme; la pagina dietro cambia subito. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterDialog(
    kinds: Set<InvestmentKind>,
    filter: Set<InvestmentKind>,
    onFilter: (Set<InvestmentKind>) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismiss, "Quali investimenti mostrare", confirm = { TextButton(onDismiss) { Text("Fatto") } }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Tutti", filter.isEmpty(), role = Role.Checkbox) { onFilter(emptySet()) }
            kindNames.filter { it.first in kinds }.forEach { (kind, name) ->
                Chip(name, kind in filter, role = Role.Checkbox) {
                    val next = if (kind in filter) filter - kind else filter + kind
                    // averli scelti tutti è come non filtrare
                    onFilter(if (next == kinds) emptySet() else next)
                }
            }
        }
    }
}

@Composable
private fun InvestmentRow(v: Valued, spark: List<Long>, now: Long, onClick: () -> Unit) {
    val large = LocalDensity.current.fontScale > 1.3f
    val fund = v.investment.kind == InvestmentKind.FUND
    val stale = v.investment.networkKey != null && PriceRules.suggestManual(v.quote, now)
    val needsValue = !v.priced && !stale && (fund || v.investment.kind == InvestmentKind.BOND)
    Column(Modifier.clickable(onClick = onClick).padding(horizontal = Marea.margin)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(v.investment.name, style = Type.strong)
                Text(subtitle(v), style = Type.caption.copy(color = Marea.textDim))
                if (stale) Text("Prezzo fermo: scrivilo a mano", style = Type.caption.copy(color = Marea.accent))
                if (needsValue) Text("Scrivi il valore a mano", style = Type.caption.copy(color = Marea.accent))
            }
            if (!large) {
                Spacer(Modifier.width(12.dp))
                Sparkline(spark, v.gainCents >= 0, steps = v.investment.kind == InvestmentKind.BOND)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.widthIn(min = 92.dp), horizontalAlignment = Alignment.End) {
                Text(Format.euro(v.valueCents, symbol = false), style = Type.body.tabular())
                Text(
                    when {
                        !v.priced -> "in attesa"
                        fund -> gainText(v.gainCents, v.gainPercent)
                        else -> Format.percent(v.gainPercent)
                    },
                    style = Type.caption.copy(
                        color = if (v.priced) gainColor(v.gainCents) else Marea.textDim,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
        HorizontalDivider(color = Marea.divider)
    }
}
