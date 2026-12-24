package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.Frequency
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.core.Periodic
import it.clubaudiolibro.myborsello.core.Periodics
import it.clubaudiolibro.myborsello.ui.Routes
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.Choice
import it.clubaudiolibro.myborsello.ui.components.ConfirmDialog
import it.clubaudiolibro.myborsello.ui.components.DateField
import it.clubaudiolibro.myborsello.ui.components.EmptyState
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.PrimaryButton
import it.clubaudiolibro.myborsello.ui.components.SecondaryButton
import it.clubaudiolibro.myborsello.ui.components.SubScreen
import it.clubaudiolibro.myborsello.ui.components.SwitchRow
import it.clubaudiolibro.myborsello.ui.components.barSpace
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import it.clubaudiolibro.myborsello.ui.theme.Type.tabular
import java.time.LocalDate

private val frequencyNames = mapOf(
    Frequency.WEEKLY to "Settimanale",
    Frequency.MONTHLY to "Mensile",
    Frequency.BIMONTHLY to "Bimestrale",
    Frequency.QUARTERLY to "Trimestrale",
    Frequency.SEMIANNUAL to "Semestrale",
    Frequency.ANNUAL to "Annuale",
)

@Composable
fun PeriodicsScreen(state: UiState, nav: NavController) {
    val data = state.data ?: return
    val today = state.today
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = barSpace)) {
        item {
            Text("Periodici", Modifier.padding(horizontal = Marea.margin, vertical = 20.dp), style = Type.screenTitle)
        }
        if (data.periodics.isEmpty()) {
            item {
                EmptyState("Aggiungi le entrate e le uscite che si ripetono, come affitto o stipendio.", "Nuovo periodico") {
                    nav.navigate(Routes.periodic())
                }
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Marea.margin), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Entrate al mese", style = Type.caption.copy(color = Marea.textDim))
                        Text(
                            Format.euro(Periodics.monthlyAverage(data.periodics, MovementType.IN, today), signed = true, symbol = false),
                            style = Type.total.copy(color = Marea.positive),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Uscite al mese", style = Type.caption.copy(color = Marea.textDim))
                        Text(
                            Format.euro(-Periodics.monthlyAverage(data.periodics, MovementType.OUT, today), signed = true, symbol = false),
                            style = Type.total.copy(color = Marea.accent),
                        )
                    }
                }
                Text(
                    "Media mensile delle voci attive.",
                    Modifier.padding(horizontal = Marea.margin, vertical = 8.dp),
                    style = Type.caption.copy(color = Marea.textDim),
                )
            }
            items(data.periodics, key = { it.id }) { periodic ->
                val next = Periodics.nextDue(periodic, data.occurrences)
                val detail = frequencyNames.getValue(periodic.frequency) + " · " + when {
                    periodic.paused -> "in pausa"
                    next == null -> "terminato"
                    next <= today -> "da confermare dal ${Format.date(next)}"
                    else -> "prossima ${Format.date(next)}"
                }
                Row(
                    Modifier.fillMaxWidth().clickable { nav.navigate(Routes.periodic(periodic.id)) }
                        .heightIn(min = 64.dp).padding(horizontal = Marea.margin, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(periodic.name, style = Type.strong)
                        Text(detail, style = Type.caption.copy(color = Marea.textDim))
                    }
                    val income = periodic.type == MovementType.IN
                    Text(
                        Format.euro(if (income) periodic.amountCents else -periodic.amountCents, signed = true, symbol = false),
                        style = Type.strong.copy(color = if (income) Marea.positive else Marea.text).tabular(),
                    )
                }
                HorizontalDivider(Modifier.padding(horizontal = Marea.margin), color = Marea.divider)
            }
        }
    }
}

@Composable
fun PeriodicEditScreen(model: AppViewModel, state: UiState, nav: NavController, id: Long) {
    val data = state.data ?: return
    val existing = remember(id) { data.periodics.firstOrNull { it.id == id } }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: MovementType.OUT) }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var amount by rememberSaveable { mutableStateOf(existing?.let { Format.euro(it.amountCents, symbol = false) } ?: "") }
    var category by rememberSaveable { mutableLongStateOf(existing?.categoryId ?: 0L) }
    var frequency by rememberSaveable { mutableStateOf(existing?.frequency ?: Frequency.MONTHLY) }
    var first by rememberSaveable { mutableStateOf((existing?.firstDue ?: state.today).toString()) }
    var end by rememberSaveable { mutableStateOf(existing?.endDate?.toString()) }
    var paused by rememberSaveable { mutableStateOf(existing?.paused ?: false) }
    var deleting by remember { mutableStateOf(false) }

    val available = data.categories.filter { it.type == type }
    val chosen = available.firstOrNull { it.id == category }?.id ?: data.defaultCategory(type)?.id
    val cents = Format.parseCents(amount)?.takeIf { it > 0 }
    val endBeforeStart = end?.let { LocalDate.parse(it) < LocalDate.parse(first) } ?: false
    val valid = cents != null && chosen != null && name.isNotBlank() && !endBeforeStart

    fun save() {
        if (!valid) return
        model.savePeriodic(
            Periodic(
                id = existing?.id ?: 0, type = type, name = name.trim(), amountCents = cents!!, categoryId = chosen!!,
                frequency = frequency, firstDue = LocalDate.parse(first), endDate = end?.let(LocalDate::parse),
                paused = paused, skipUntil = existing?.skipUntil,
            ),
        )
        nav.popBackStack()
    }

    SubScreen(
        title = if (existing == null) "Nuovo periodico" else "Modifica periodico",
        onBack = { nav.popBackStack() },
        actions = {
            if (existing != null) {
                IconButton({ deleting = true }) { Icon(AppIcons.delete, "Elimina periodico", Modifier.size(22.dp)) }
            }
        },
        bottom = { PrimaryButton("Salva", Modifier.fillMaxWidth(), enabled = valid) { save() } },
    ) {
        AmountInput(amount, { amount = it }, autofocus = false, onDone = ::save)
        Choice(listOf(MovementType.OUT to "Uscita", MovementType.IN to "Entrata"), type) { type = it }
        Field(name, { name = it }, "Nome")
        CategoryChips(model, data, type, chosen ?: 0) { category = it }
        Text("Frequenza", style = Type.caption.copy(color = Marea.textDim))
        Choice(Frequency.entries.map { it to frequencyNames.getValue(it) }, frequency) { frequency = it }
        DateField("Prima scadenza", LocalDate.parse(first), { first = it.toString() })
        DateField("Fine (facoltativa)", end?.let(LocalDate::parse), { end = it.toString() })
        if (end != null) SecondaryButton("Togli la fine") { end = null }
        if (endBeforeStart) Text("La fine viene prima della prima scadenza.", style = Type.caption.copy(color = Marea.accent))
        SwitchRow("In pausa", "Finché è in pausa non compare tra le voci da confermare.", paused) { paused = it }
    }

    if (deleting && existing != null) {
        ConfirmDialog(
            "Eliminare ${existing.name}?",
            "I movimenti già registrati restano.",
            "Elimina",
            onConfirm = { model.deletePeriodic(existing.id); nav.popBackStack() },
            onDismiss = { deleting = false },
        )
    }
}
