package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Bonds
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.InvestmentKind
import it.clubaudiolibro.myborsello.core.Portfolio
import it.clubaudiolibro.myborsello.core.PriceRules
import it.clubaudiolibro.myborsello.ui.Routes
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.BigAmount
import it.clubaudiolibro.myborsello.ui.components.ConfirmDialog
import it.clubaudiolibro.myborsello.ui.components.Dialog
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.Notice
import it.clubaudiolibro.myborsello.ui.components.PrimaryButton
import it.clubaudiolibro.myborsello.ui.components.SecondaryButton
import it.clubaudiolibro.myborsello.ui.components.SubScreen
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type

@Composable
private fun Line(label: String, value: String, color: androidx.compose.ui.graphics.Color = Marea.text) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Type.body.copy(color = Marea.textDim))
        Text(value, Modifier.weight(1f), style = Type.strong.copy(color = color), textAlign = TextAlign.End)
    }
}

@Composable
fun InvestmentDetailScreen(model: AppViewModel, state: UiState, nav: NavController, id: Long) {
    val data = state.data ?: return
    val investment = data.investments.firstOrNull { it.id == id } ?: return
    val today = state.today
    val quote = investment.priceKey?.let { key -> data.quotes.firstOrNull { it.symbol == key } }
    val v = Portfolio.value(investment, quote, today)
    var writing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val market = investment.priceKey != null

    SubScreen(
        title = investment.name,
        onBack = { nav.popBackStack() },
        actions = {
            IconButton({ deleting = true }) { Icon(AppIcons.delete, "Elimina investimento", Modifier.size(22.dp)) }
        },
        bottom = {
            PrimaryButton("Modifica acquisto", Modifier.fillMaxWidth()) { nav.navigate(Routes.editInvestment(id)) }
        },
    ) {
        Text(subtitle(v), style = Type.caption.copy(color = Marea.textDim))
        BigAmount(v.valueCents)
        Line("Importo investito", Format.euro(investment.paidCents))
        Line(
            "Guadagno o perdita",
            if (v.priced) "${Format.euro(v.gainCents, signed = true)} (${Format.percent(v.gainPercent)})" else "in attesa del valore",
            if (v.priced) gainColor(v.gainCents) else Marea.textDim,
        )
        Line("Data di acquisto", Format.date(investment.date))
        Line("Scalato dal conto", if (investment.fromAccount) "Sì" else "No")

        if (market) {
            investment.symbol?.let { Line("Titolo", listOf(it, investment.exchange, investment.currency).filterNot { part -> part.isNullOrBlank() }.joinToString(" · ")) }
            if (investment.kind == InvestmentKind.STOCK || investment.kind == InvestmentKind.FUND) {
                investment.quantity?.toBigDecimalOrNull()?.let { Line("Quote", Format.decimal(it)) }
            }
            quote?.priceEur?.toBigDecimalOrNull()?.let {
                // il valore di una quota di un fondo ha di solito tre decimali
                val scale = if (investment.kind == InvestmentKind.FUND) 3 else 2
                Line("Prezzo di una unità", Format.decimal(it.setScale(scale, java.math.RoundingMode.HALF_UP)) + " €")
                Line(if (quote.manual) "Scritto a mano" else "Ultimo prezzo", priceMoment(quote.priceTime, today))
            }
            if (investment.networkKey == null) {
                Notice("Questo fondo non ha un prezzo automatico: scrivi il valore della quota quando vuoi aggiornarlo.")
            } else if (PriceRules.suggestManual(quote, System.currentTimeMillis())) {
                Notice("Non arrivano prezzi nuovi da più di 3 giorni. Puoi scrivere il prezzo a mano.")
            }
            SecondaryButton("Scrivi il prezzo a mano", Modifier.fillMaxWidth()) { writing = true }
            Text("Guadagno al lordo delle tasse.", style = Type.caption.copy(color = Marea.textDim))
        } else {
            val terms = investment.bond
            if (investment.kind == InvestmentKind.BOND && terms != null) {
                val maturity = Bonds.maturity(investment.date, terms)
                Line("Scadenza", Format.date(maturity))
                if (!terms.indexed && Bonds.complete(terms)) {
                    Line("Netto se riscosso oggi (calcolato)", Format.euro(Bonds.netValue(investment.paidCents, investment.date, terms, today)))
                    Line("Netto alla scadenza", Format.euro(Bonds.netValue(investment.paidCents, investment.date, terms, maturity)))
                } else {
                    Notice("Questo buono non si può calcolare: scrivi il valore letto sul sito o sull'app di Poste.")
                }
            }
            if (investment.manualValueCents != null) {
                Line("Valore scritto a mano il", investment.manualValueDate?.let(Format::date).orEmpty())
            }
            SecondaryButton("Scrivi il valore a mano", Modifier.fillMaxWidth()) { writing = true }
            if (investment.kind == InvestmentKind.BOND && investment.manualValueCents != null) {
                SecondaryButton("Togli la correzione", Modifier.fillMaxWidth()) {
                    model.saveInvestment(investment.copy(manualValueCents = null, manualValueDate = null))
                }
            }
            if (investment.kind == InvestmentKind.BOND) {
                Text("Imposta di bollo esclusa.", style = Type.caption.copy(color = Marea.textDim))
            }
        }
    }

    if (writing) {
        var text by remember { mutableStateOf("") }
        val parsed = if (investment.kind == InvestmentKind.FUND) Format.parseFundNumber(text) else Format.parseDecimal(text)
        val price = if (market) parsed?.takeIf { it.signum() > 0 } else null
        val cents = if (market) null else Format.parseCents(text)?.takeIf { it > 0 }
        val valid = price != null || cents != null
        Dialog(
            { writing = false }, if (market) "Prezzo di una unità" else "Valore di oggi",
            confirm = {
                TextButton(
                    {
                        if (market) model.setManualPrice(investment.priceKey!!, price!!)
                        else model.saveInvestment(investment.copy(manualValueCents = cents, manualValueDate = today))
                        writing = false
                    },
                    enabled = valid,
                ) { Text("Salva") }
            },
            dismiss = { TextButton({ writing = false }) { Text("Annulla") } },
        ) { Field(text, { text = it }, "In euro", number = true, error = text.isNotBlank() && !valid) }
    }
    if (deleting) {
        ConfirmDialog(
            "Eliminare ${investment.name}?",
            "Sparisce anche il suo andamento salvato." +
                if (investment.fromAccount) " L'importo torna nel saldo del conto." else "",
            "Elimina",
            onConfirm = { nav.popBackStack(); model.deleteInvestment(id) },
            onDismiss = { deleting = false },
        )
    }
}
