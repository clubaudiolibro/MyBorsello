package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.BuildConfig
import it.clubaudiolibro.myborsello.UiState
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.ui.Routes
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.DateField
import it.clubaudiolibro.myborsello.ui.components.Dialog
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.SwitchRow
import it.clubaudiolibro.myborsello.ui.components.barSpace
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(Marea.cardShape).background(Marea.surface).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = Type.strong)
        content()
    }
}

@Composable
private fun Link(text: String, detail: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = Marea.touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = Type.body)
            if (detail != null) Text(detail, style = Type.caption.copy(color = Marea.textDimOnSurface))
        }
        Icon(AppIcons.next, null, Modifier.size(18.dp), tint = Marea.textDimOnSurface)
    }
}

@Composable
fun OtherScreen(
    model: AppViewModel,
    state: UiState,
    backup: BackupActions,
    nav: NavController,
    authenticate: (() -> Unit) -> Unit,
    hasScreenLock: () -> Boolean,
) {
    val data = state.data ?: return
    var editingStart by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = Marea.margin, end = Marea.margin, bottom = barSpace),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Altro", Modifier.padding(vertical = 20.dp), style = Type.screenTitle)
        Section("Conto e categorie") {
            Link(
                "Saldo iniziale",
                Format.euro(data.settings.initialBalanceCents) + " al " +
                    data.settings.initialDate?.let(Format::date).orEmpty(),
            ) { editingStart = true }
            Link("Categorie") { nav.navigate(Routes.CATEGORIES) }
        }
        Section("Sicurezza") {
            SwitchRow(
                "Blocco con impronta",
                "All'apertura e dopo un minuto fuori dall'app. Va bene anche il PIN o la sequenza.",
                data.settings.lockEnabled,
            ) { wanted ->
                if (wanted) {
                    model.setLock(true)
                    if (!hasScreenLock()) model.message("Metti un blocco schermo sul telefono, altrimenti non protegge")
                } else if (hasScreenLock()) {
                    // si spegne solo dopo essersi autenticati
                    authenticate { model.setLock(false) }
                } else {
                    model.setLock(false)
                }
            }
        }
        Section("Backup su Google Drive") {
            SwitchRow(
                "Copia settimanale",
                "Il file su Drive non è cifrato: chi entra nel tuo account lo può leggere.",
                backup.enabled,
            ) { backup.switchDrive(it) }
            Text(
                "Solo con il Wi-Fi, nella cartella «MyBorsello backup». Restano le ultime 4 copie.",
                style = Type.caption.copy(color = Marea.textDimOnSurface),
            )
            Text(
                backup.lastBackup?.let { "Ultimo backup: $it" } ?: "Nessun backup ancora",
                style = Type.caption.copy(color = Marea.textDimOnSurface),
            )
            backup.overdueNotice?.let { Text(it, style = Type.caption.copy(color = Marea.accent)) }
            if (backup.enabled) Link("Fai ora", enabled = !backup.busy) { backup.backUpNow() }
        }
        Section("Ripristino ed esportazione") {
            Link("Ripristina da Google Drive", enabled = !backup.busy) { backup.restoreFromDrive() }
            Link("Ripristina da un file del telefono", enabled = !backup.busy) { backup.restoreFromFile() }
            if (backup.hasSafetyCopy) {
                Link("Torna ai dati di prima dell'ultimo ripristino", enabled = !backup.busy) { backup.restoreSafetyCopy() }
            }
            Link("Esporta in JSON", "Tutti i dati") { backup.exportJson() }
            Link("Esporta in CSV", "Movimenti e acquisti, per Excel") { backup.exportCsv() }
        }
        Text("MyBorsello ${BuildConfig.VERSION_NAME}", style = Type.caption.copy(color = Marea.textDim))
    }

    BackupDialogs(backup)

    if (editingStart) {
        var amount by remember { mutableStateOf(Format.euro(data.settings.initialBalanceCents, symbol = false)) }
        var date by remember { mutableStateOf(data.settings.initialDate ?: state.today) }
        val cents = Format.parseCents(amount)
        Dialog(
            { editingStart = false }, "Saldo iniziale",
            confirm = {
                TextButton({ model.setStart(cents!!, date); editingStart = false }, enabled = cents != null) { Text("Salva") }
            },
            dismiss = { TextButton({ editingStart = false }) { Text("Annulla") } },
        ) {
            Field(amount, { amount = it }, "In euro", number = true, error = cents == null)
            DateField("Data del saldo", date, { date = it })
        }
    }
}
