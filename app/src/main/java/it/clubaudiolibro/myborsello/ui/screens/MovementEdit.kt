package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Dataset
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.Movement
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.Chip
import it.clubaudiolibro.myborsello.ui.components.Choice
import it.clubaudiolibro.myborsello.ui.components.DateField
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.NewChip
import it.clubaudiolibro.myborsello.ui.components.PrimaryButton
import it.clubaudiolibro.myborsello.ui.components.SubScreen
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import it.clubaudiolibro.myborsello.ui.theme.categoryColor
import java.time.LocalDate

/** L'importo grande in alto, con il tastierino numerico. */
@Composable
fun AmountInput(value: String, onChange: (String) -> Unit, autofocus: Boolean, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    BasicTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Importo in euro" },
        textStyle = Type.amountHuge.copy(textAlign = TextAlign.Center),
        singleLine = true,
        cursorBrush = SolidColor(Marea.accent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { field ->
            androidx.compose.foundation.layout.Box {
                if (value.isEmpty()) {
                    Text("0,00 €", Modifier.fillMaxWidth(), style = Type.amountHuge.copy(color = Marea.textDim, textAlign = TextAlign.Center))
                }
                field()
            }
        },
    )
    if (autofocus) LaunchedEffect(Unit) { focus.requestFocus() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryChips(model: AppViewModel, data: Dataset, type: MovementType, selected: Long, onSelect: (Long) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        data.categoriesOf(type).forEach {
            Chip(it.name, it.id == selected, categoryColor(it.color), dot = true) { onSelect(it.id) }
        }
        NewChip("Nuova categoria") { adding = true }
    }
    if (adding) {
        NewCategoryDialog(data, type, onDismiss = { adding = false }) { name, color ->
            // la categoria appena creata resta scelta
            model.addCategory(type, name, color, onAdded = onSelect)
        }
    }
}

@Composable
fun MovementEditScreen(model: AppViewModel, state: UiState, nav: NavController, id: Long) {
    val data = state.data ?: return
    val existing = remember(id) { data.movements.firstOrNull { it.id == id } }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: MovementType.OUT) }
    var amount by rememberSaveable {
        mutableStateOf(existing?.let { Format.euro(it.amountCents, symbol = false) } ?: "")
    }
    var category by rememberSaveable { mutableLongStateOf(existing?.categoryId ?: 0L) }
    var date by rememberSaveable { mutableStateOf((existing?.date ?: state.today).toString()) }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }

    val available = data.categories.filter { it.type == type }
    val chosen = available.firstOrNull { it.id == category }?.id ?: data.defaultCategory(type)?.id
    val cents = Format.parseCents(amount)?.takeIf { it > 0 }

    fun save() {
        if (cents == null || chosen == null) return
        model.saveMovement(
            Movement(
                id = existing?.id ?: 0, type = type, amountCents = cents, categoryId = chosen,
                date = LocalDate.parse(date), note = note.trim(),
                periodicId = existing?.periodicId, periodicDue = existing?.periodicDue,
            ),
        )
        nav.popBackStack()
    }

    SubScreen(
        title = if (existing == null) "Nuovo movimento" else "Modifica movimento",
        onBack = { nav.popBackStack() },
        actions = {
            if (existing != null) {
                IconButton({ model.deleteMovement(existing); nav.popBackStack() }) {
                    Icon(AppIcons.delete, "Elimina movimento", Modifier.size(22.dp))
                }
            }
        },
        bottom = { PrimaryButton("Salva", Modifier.fillMaxWidth(), enabled = cents != null) { save() } },
    ) {
        AmountInput(amount, { amount = it }, autofocus = existing == null, onDone = ::save)
        Choice(listOf(MovementType.OUT to "Uscita", MovementType.IN to "Entrata"), type) { type = it }
        CategoryChips(model, data, type, chosen ?: 0) { category = it }
        DateField("Data", LocalDate.parse(date), { date = it.toString() })
        Field(note, { note = it }, "Nota (facoltativa)", onDone = ::save)
    }
}
