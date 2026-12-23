package it.clubaudiolibro.myborsello.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.core.Backup
import it.clubaudiolibro.myborsello.core.BackupException
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.data.DriveAuthorization
import it.clubaudiolibro.myborsello.data.DriveBackup
import it.clubaudiolibro.myborsello.data.DriveCopy
import it.clubaudiolibro.myborsello.data.Ledger
import it.clubaudiolibro.myborsello.data.Restore
import it.clubaudiolibro.myborsello.ui.components.ConfirmDialog
import it.clubaudiolibro.myborsello.ui.components.Dialog
import it.clubaudiolibro.myborsello.ui.components.SecondaryButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tutto quello che la schermata "Altro" può fare con backup ed esportazioni. */
class BackupActions(
    private val context: Context,
    private val model: AppViewModel,
    private val drive: DriveBackup,
    private val scope: CoroutineScope,
) {
    private val ledger = Ledger.get(context)

    var busy by mutableStateOf(false)
        private set
    var enabled by mutableStateOf(drive.enabled)
        private set
    private var lastMillis by mutableStateOf(drive.lastBackupMillis)
    var overdueNotice by mutableStateOf(drive.overdueNotice())
        private set
    var hasSafetyCopy by mutableStateOf(Restore.safetyCopy(context).exists())
        private set

    /** Copie su Drive tra cui scegliere. */
    var copies by mutableStateOf<List<DriveCopy>?>(null)
    /** Il contenuto scelto, in attesa di conferma. */
    var pendingRestore by mutableStateOf<String?>(null)

    val lastBackup: String?
        get() = lastMillis.takeIf { it > 0 }?.let {
            Format.date(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate())
        }

    internal var launchConsent: (IntentSenderRequest) -> Unit = {}
    internal var launchOpen: () -> Unit = {}
    internal var launchJson: (String) -> Unit = {}
    internal var launchCsv: (String) -> Unit = {}
    private var afterConsent: (suspend (String) -> Unit)? = null

    private fun refresh() {
        enabled = drive.enabled
        lastMillis = drive.lastBackupMillis
        overdueNotice = drive.overdueNotice()
        hasSafetyCopy = Restore.safetyCopy(context).exists()
    }

    private fun work(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                model.message(e.message.orEmpty())
            } catch (e: Exception) {
                model.message("Non riuscito (${e.javaClass.simpleName})")
            } finally {
                busy = false
                refresh()
            }
        }
    }

    /** Chiede a Google il permesso, se serve con la sua schermata, poi esegue [then]. */
    private suspend fun withDrive(then: suspend (String) -> Unit) {
        when (val a = drive.authorize()) {
            is DriveAuthorization.Granted -> then(a.token)
            is DriveAuthorization.Failed -> model.message("Collegamento a Google Drive non riuscito. ${a.reason}")
            is DriveAuthorization.NeedsConsent -> {
                afterConsent = then
                launchConsent(IntentSenderRequest.Builder(a.intent.intentSender).build())
            }
        }
    }

    internal fun consentResult(data: android.content.Intent?) {
        val then = afterConsent ?: return
        afterConsent = null
        work {
            when (val a = drive.consentResult(data)) {
                is DriveAuthorization.Granted -> then(a.token)
                is DriveAuthorization.Failed -> model.message("Collegamento a Google Drive non riuscito. ${a.reason}")
                is DriveAuthorization.NeedsConsent -> model.message("Collegamento a Google Drive non riuscito")
            }
        }
    }

    private fun report(problem: String?) {
        model.message(problem?.let { "Backup non riuscito. $it" } ?: "Backup fatto su Google Drive")
    }

    fun switchDrive(on: Boolean) {
        if (!on) {
            drive.disconnect()
            refresh()
        } else {
            work { withDrive { report(drive.connect(it)) } }
        }
    }

    fun backUpNow() = work { report(drive.backUpNow()) }

    fun restoreFromDrive() = work {
        withDrive { token ->
            val found = drive.copies(token)
            if (found.isEmpty()) model.message("Su Drive non ci sono copie") else copies = found
        }
    }

    fun pickCopy(copy: DriveCopy) {
        copies = null
        work { withDrive { token -> prepare(drive.download(token, copy.id)) } }
    }

    fun restoreFromFile() = launchOpen()

    fun restoreSafetyCopy() = work { prepare(Restore.safetyCopy(context).readText()) }

    /** Controlla il file prima di chiedere conferma. */
    private fun prepare(text: String) {
        Backup.decode(text)
        pendingRestore = text
    }

    internal fun opened(uri: Uri?) {
        if (uri == null) return
        work {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            }
            prepare(text)
        }
    }

    fun confirmRestore() {
        val text = pendingRestore ?: return
        pendingRestore = null
        work {
            Restore.run(context, ledger, text)
            model.message("Dati ripristinati")
        }
    }

    fun exportJson() = launchJson("myborsello-${LocalDate.now()}.json")

    fun exportCsv() = launchCsv("myborsello-${LocalDate.now()}.csv")

    internal fun export(uri: Uri?, csv: Boolean) {
        if (uri == null) return
        work {
            val data = ledger.load()
            val text = if (csv) Backup.csv(data) else Backup.encode(data, System.currentTimeMillis())
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.encodeToByteArray()) }
            }
            model.message("File salvato")
        }
    }
}

@Composable
fun rememberBackupActions(model: AppViewModel): BackupActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actions = remember { BackupActions(context, model, DriveBackup(context), scope) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        actions.consentResult(it.data)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { actions.opened(it) }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        actions.export(it, csv = false)
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        actions.export(it, csv = true)
    }
    actions.launchConsent = consent::launch
    actions.launchOpen = { open.launch(arrayOf("*/*")) }
    actions.launchJson = json::launch
    actions.launchCsv = csv::launch
    return actions
}

@Composable
fun BackupDialogs(actions: BackupActions) {
    actions.copies?.let { list ->
        Dialog(
            { actions.copies = null }, "Quale copia?",
            confirm = { TextButton({ actions.copies = null }) { Text("Annulla") } },
        ) {
            list.forEach { copy ->
                val name = copy.name.removePrefix("myborsello-backup-").removeSuffix(".json")
                val label = runCatching { Format.date(LocalDate.parse(name)) }.getOrDefault(copy.name)
                SecondaryButton("Copia del $label", Modifier.fillMaxWidth()) { actions.pickCopy(copy) }
            }
        }
    }
    if (actions.pendingRestore != null) {
        ConfirmDialog(
            "Ripristinare?",
            "Tutti i dati di adesso vengono sostituiti con quelli del file. Prima ne salvo una copia di sicurezza.",
            "Ripristina",
            onConfirm = actions::confirmRestore,
            onDismiss = { actions.pendingRestore = null },
        )
    }
}
