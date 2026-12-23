package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Accounts
import it.clubaudiolibro.myborsello.core.Category
import it.clubaudiolibro.myborsello.core.Due
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.MonthSummary
import it.clubaudiolibro.myborsello.core.Movement
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.core.Periodics
import it.clubaudiolibro.myborsello.ui.Routes
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.BalanceChart
import it.clubaudiolibro.myborsello.ui.components.BigAmount
import it.clubaudiolibro.myborsello.ui.components.DateField
import it.clubaudiolibro.myborsello.ui.components.Dialog
import it.clubaudiolibro.myborsello.ui.components.EmptyState
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.FitText
import it.clubaudiolibro.myborsello.ui.components.Notice
import it.clubaudiolibro.myborsello.ui.components.PrimaryButton
import it.clubaudiolibro.myborsello.ui.components.SecondaryButton
import it.clubaudiolibro.myborsello.ui.components.barSpace
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import it.clubaudiolibro.myborsello.ui.theme.Type.tabular
import it.clubaudiolibro.myborsello.ui.theme.categoryColor
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun MovementsScreen(model: AppViewModel, state: UiState, backup: BackupActions, nav: NavController) {
    val data = state.data ?: return
    val month = state.month
    val today = state.today
    val categories = remember(data.categories) { data.categories.associateBy { it.id } }
    val curve = remember(data, month, today) { Accounts.curve(data, month, today) }
    val summary = remember(data, month) { Accounts.summary(data, month) }
    val pending = remember(data, today) { Periodics.unregistered(data.periodics, data.occurrences, today) }
    val movements = remember(data, month, state.categoryFilter) {
        data.movements.filter {
            YearMonth.from(it.date) == month && (state.categoryFilter == null || it.categoryId == state.categoryFilter)
        }
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = barSpace)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = Marea.margin, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Format.month(month, today), Modifier.weight(1f), style = Type.screenTitle)
                IconButton({ model.showMonth(month.minusMonths(1)) }) {
                    Icon(AppIcons.previous, "Mese precedente", Modifier.size(20.dp))
                }
                IconButton({ model.showMonth(month.plusMonths(1)) }) {
                    Icon(AppIcons.next, "Mese successivo", Modifier.size(20.dp))
                }
            }
        }
        backup.overdueNotice?.let { notice ->
            item { Notice(notice, Modifier.padding(horizontal = Marea.margin, vertical = 4.dp)) }
        }
        item {
            Column(Modifier.padding(horizontal = Marea.margin, vertical = 8.dp)) {
                Text("Saldo in banca", style = Type.caption.copy(color = Marea.textDim))
                BigAmount(Accounts.balance(data, today))
            }
        }
        item {
            if (curve.actual.isNotEmpty() || curve.forecast.isNotEmpty()) {
                BalanceChart(curve, month, today, animate = !model.balanceShown, onShown = { model.balanceShown = true })
            } else {
                Text(
                    "Questo mese è prima del saldo iniziale.",
                    Modifier.padding(horizontal = Marea.margin, vertical = 24.dp),
                    style = Type.caption.copy(color = Marea.textDim),
                )
            }
        }
        item { MonthTotals(summary) }
        if (summary.expenses.isNotEmpty()) {
            item { CategoryBreakdown(summary, categories, state.categoryFilter, model::filterCategory) }
        }
        pending.firstOrNull()?.let { due ->
            item { PendingCard(model, due, pending.size - 1, today) }
        }
        if (movements.isEmpty()) {
            item {
                EmptyState("Nessun movimento in questo mese. Aggiungi la prima entrata o uscita.", "Nuovo movimento") {
                    nav.navigate(Routes.movement())
                }
            }
        } else {
            item { Spacer(Modifier.height(12.dp)) }
            items(movements, key = { it.id }) { movement ->
                MovementRow(movement, categories[movement.categoryId], today) { nav.navigate(Routes.movement(movement.id)) }
            }
        }
    }
}

@Composable
private fun MonthTotals(summary: MonthSummary) {
    val large = LocalDensity.current.fontScale > 1.3f

    @Composable
    fun Total(label: String, cents: Long, color: androidx.compose.ui.graphics.Color, align: Alignment.Horizontal, modifier: Modifier) {
        Column(modifier, horizontalAlignment = align) {
            Text(label, style = Type.caption.copy(color = Marea.textDim))
            FitText(Format.euro(cents, signed = true, symbol = false), Type.total.copy(color = color))
        }
    }

    val outCents = -summary.outCents
    if (large) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Marea.margin, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Total("Entrate", summary.inCents, Marea.positive, Alignment.Start, Modifier)
            Total("Uscite", outCents, Marea.accent, Alignment.Start, Modifier)
            Total("Differenza", summary.differenceCents, Marea.text, Alignment.Start, Modifier)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = Marea.margin, vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
            Total("Entrate", summary.inCents, Marea.positive, Alignment.Start, Modifier.weight(1f))
            Total("Differenza", summary.differenceCents, Marea.text, Alignment.CenterHorizontally, Modifier.weight(1f))
            Total("Uscite", outCents, Marea.accent, Alignment.End, Modifier.weight(1f))
        }
    }
}

/** La barra divisa per categoria e la legenda: toccando si filtra l'elenco. */
@Composable
private fun CategoryBreakdown(
    summary: MonthSummary,
    categories: Map<Long, Category>,
    filter: Long?,
    onFilter: (Long?) -> Unit,
) {
    fun toggle(id: Long) = onFilter(if (filter == id) null else id)
    val description = "Uscite per categoria: " + summary.expenses.joinToString {
        "${categories[it.categoryId]?.name} ${it.percent}%"
    }
    val fontScale = LocalDensity.current.fontScale
    val columns = if (fontScale > 1.6f) 1 else if (fontScale > 1.15f) 2 else 3
    Column(Modifier.padding(horizontal = Marea.margin)) {
        Row(
            Modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            summary.expenses.forEach { total ->
                val color = categoryColor(categories[total.categoryId]?.color ?: "")
                Box(
                    Modifier.weight(total.cents.toFloat().coerceAtLeast(summary.outCents * 0.01f)).height(14.dp)
                        .alpha(if (filter == null || filter == total.categoryId) 1f else 0.35f)
                        .clip(RoundedCornerShape(4.dp)).background(color)
                        .clickable { toggle(total.categoryId) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        summary.expenses.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { total ->
                    val category = categories[total.categoryId]
                    val selected = filter == total.categoryId
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Marea.surface else Marea.background)
                            .clickable { toggle(total.categoryId) }
                            .heightIn(min = Marea.touch).padding(vertical = 4.dp, horizontal = 2.dp),
                    ) {
                        Box(
                            Modifier.padding(top = 3.dp).size(9.dp).clip(RoundedCornerShape(3.dp))
                                .background(categoryColor(category?.color ?: "")),
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(category?.name ?: "", style = Type.caption)
                            Text(
                                Format.euro(total.cents, symbol = false) + if (selected) "  ${total.percent}%" else "",
                                style = Type.caption.copy(color = if (selected) Marea.textDimOnSurface else Marea.textDim),
                            )
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Il riquadro "Da confermare": mostra la prima scadenza e quante altre ce ne sono. */
@Composable
private fun PendingCard(model: AppViewModel, due: Due, others: Int, today: LocalDate) {
    var choosing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Due?>(null) }
    val p = due.periodic
    val amount = Format.euro(if (p.type == MovementType.IN) p.amountCents else -p.amountCents, signed = true)
    Row(
        Modifier.padding(start = Marea.margin, end = Marea.margin, top = 16.dp).fillMaxWidth()
            .clip(Marea.cardShape).background(Marea.surface)
            .clickable(onClickLabel = "Modifica o salta") { choosing = true }
            .padding(start = 18.dp, top = 10.dp, bottom = 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text("${p.name}, $amount", style = Type.strong)
            val whenText = if (due.date == today) "Da confermare oggi" else "Da confermare, del ${Format.date(due.date)}"
            val more = when (others) {
                0 -> ""
                1 -> " · e un'altra"
                else -> " · e altre $others"
            }
            Text(whenText + more, style = Type.caption.copy(color = Marea.textDimOnSurface))
        }
        PrimaryButton("Conferma") { model.confirm(due) }
    }

    if (choosing) {
        Dialog({ choosing = false }, p.name, confirm = { TextButton({ choosing = false }) { Text("Chiudi") } }) {
            Text("$amount, scadenza del ${Format.date(due.date)}")
            SecondaryButton("Modifica e conferma", Modifier.fillMaxWidth()) { editing = due; choosing = false }
            SecondaryButton("Salta questa volta", Modifier.fillMaxWidth()) { model.skip(due); choosing = false }
        }
    }
    editing?.let { target ->
        var text by remember(target) {
            mutableStateOf(Format.euro(target.periodic.amountCents, symbol = false))
        }
        var date by remember(target) { mutableStateOf(target.date) }
        val cents = Format.parseCents(text)?.takeIf { it > 0 }
        Dialog(
            { editing = null }, "Solo per questa volta",
            confirm = {
                TextButton({ model.confirm(target, cents!!, date); editing = null }, enabled = cents != null) {
                    Text("Conferma")
                }
            },
            dismiss = { TextButton({ editing = null }) { Text("Annulla") } },
        ) {
            Field(text, { text = it }, "Importo in euro", number = true, error = cents == null)
            DateField("Data", date, { date = it })
        }
    }
}

@Composable
private fun MovementRow(movement: Movement, category: Category?, today: LocalDate, onClick: () -> Unit) {
    val title = movement.note.ifBlank { category?.name ?: "" }
    val income = movement.type == MovementType.IN
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp)
            .padding(horizontal = Marea.margin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = Type.body)
            Text(
                Format.date(movement.date) + if (movement.date > today) " · non ancora nel saldo" else "",
                style = Type.caption.copy(color = Marea.textDim),
            )
        }
        Text(
            Format.euro(movement.signedCents, signed = true, symbol = false),
            style = Type.strong.copy(color = if (income) Marea.positive else Marea.text).tabular(),
            textAlign = TextAlign.End,
        )
    }
}
