package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Category
import it.clubaudiolibro.myborsello.core.Defaults
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.Choice
import it.clubaudiolibro.myborsello.ui.components.Dialog
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.SecondaryButton
import it.clubaudiolibro.myborsello.ui.components.SubScreen
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import it.clubaudiolibro.myborsello.ui.theme.categoryColor

@Composable
fun CategoriesScreen(model: AppViewModel, state: UiState, nav: NavController) {
    val data = state.data ?: return
    var editing by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf<MovementType?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }

    SubScreen("Categorie", onBack = { nav.popBackStack() }) {
        listOf(MovementType.OUT to "Uscite", MovementType.IN to "Entrate").forEach { (type, title) ->
            val list = data.categories.filter { it.type == type }
            Text(title, style = Type.strong)
            Column {
                list.forEachIndexed { index, category ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).clickable(onClickLabel = "Modifica") { editing = category }
                                .heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(categoryColor(category.color)))
                            Text(category.name, Modifier.padding(start = 12.dp), style = Type.body)
                        }
                        IconButton({ model.moveCategory(category, up = true) }, enabled = index > 0) {
                            Icon(AppIcons.up, "Sposta su ${category.name}", Modifier.size(18.dp))
                        }
                        IconButton({ model.moveCategory(category, up = false) }, enabled = index < list.lastIndex) {
                            Icon(AppIcons.down, "Sposta giù ${category.name}", Modifier.size(18.dp))
                        }
                        IconButton({ deleting = category }, enabled = list.size > 1) {
                            Icon(AppIcons.delete, "Elimina ${category.name}", Modifier.size(20.dp))
                        }
                    }
                }
            }
            SecondaryButton("Aggiungi categoria", Modifier.fillMaxWidth()) { adding = type }
        }
    }

    editing?.let { category ->
        CategoryDialog("Modifica categoria", category.name, category.color, onDismiss = { editing = null }) { name, color ->
            model.saveCategory(category.copy(name = name, color = color))
        }
    }
    adding?.let { type ->
        val used = data.categories.filter { it.type == type }.map { it.color }
        val free = Defaults.palette.firstOrNull { it !in used } ?: Defaults.palette.first()
        CategoryDialog("Nuova categoria", "", free, onDismiss = { adding = null }) { name, color ->
            model.addCategory(type, name, color)
        }
    }
    deleting?.let { category ->
        val others = data.categories.filter { it.type == category.type && it.id != category.id }
        val used = data.movements.count { it.categoryId == category.id } +
            data.periodics.count { it.categoryId == category.id }
        var target by remember(category) { mutableStateOf(others.first().id) }
        Dialog(
            { deleting = null }, "Eliminare ${category.name}?",
            confirm = { TextButton({ model.deleteCategory(category.id, target); deleting = null }) { Text("Elimina") } },
            dismiss = { TextButton({ deleting = null }) { Text("Annulla") } },
        ) {
            if (used > 0) {
                Text("La usano $used voci. In quale categoria le sposto?")
                Choice(others.map { it.id to it.name }, target) { target = it }
            } else {
                Text("Nessun movimento la usa.")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryDialog(title: String, initialName: String, initialColor: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }
    Dialog(
        onDismiss, title,
        confirm = {
            TextButton({ onSave(name.trim(), color); onDismiss() }, enabled = name.isNotBlank()) { Text("Salva") }
        },
        dismiss = { TextButton(onDismiss) { Text("Annulla") } },
    ) {
        Field(name, { name = it }, "Nome")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Defaults.palette.forEachIndexed { index, hex ->
                Box(
                    Modifier.size(Marea.touch).clip(CircleShape)
                        .background(if (hex == color) Marea.text else Marea.divider)
                        .clickable(role = Role.RadioButton) { color = hex }
                        .semantics { contentDescription = "Colore ${index + 1}"; selected = hex == color }
                        .padding(if (hex == color) 4.dp else 8.dp),
                ) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).background(categoryColor(hex)))
                }
            }
        }
    }
}
