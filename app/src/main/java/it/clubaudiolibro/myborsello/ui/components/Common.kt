package it.clubaudiolibro.myborsello.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.ui.theme.LocalPanel
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Spazio in fondo agli elenchi perché la barra non copra l'ultima riga. */
val barSpace = 108.dp

/** L'importo principale: si riduce quanto serve per stare su una riga. */
@Composable
fun BigAmount(cents: Long, modifier: Modifier = Modifier) {
    val whole = Format.euroWhole(cents)
    val fraction = Format.euroFraction(cents)
    val text = buildAnnotatedString {
        append(whole)
        withStyle(SpanStyle(fontSize = Type.amountCents, color = Marea.textDim, letterSpacing = (-0.5).sp)) {
            append(fraction)
        }
    }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth().semantics { contentDescription = Format.euro(cents) }) {
        val available = constraints.maxWidth
        val width = measurer.measure(text, Type.amountHuge, softWrap = false, maxLines = 1).size.width
        val scale = if (width > available) available.toFloat() / width * 0.97f else 1f
        val scaled = buildAnnotatedString {
            append(whole)
            withStyle(SpanStyle(fontSize = Type.amountCents * scale, color = Marea.textDim)) { append(fraction) }
        }
        Text(
            scaled,
            style = Type.amountHuge.copy(
                fontSize = Type.amountHuge.fontSize * scale,
                lineHeight = Type.amountHuge.lineHeight * scale,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Un testo su una riga che si rimpicciolisce invece di tagliarsi. */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val available = constraints.maxWidth
        val width = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
        val scale = if (width > available && width > 0) available.toFloat() / width * 0.97f else 1f
        Text(text, style = style.copy(fontSize = style.fontSize * scale), maxLines = 1, softWrap = false)
    }
}

/** Una pagina secondaria: freccia indietro, titolo, contenuto che scorre, eventuale pulsante fisso in fondo. */
@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    bottom: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onBack) { Icon(AppIcons.previous, "Indietro", Modifier.size(20.dp)) }
            Text(title, Modifier.weight(1f).padding(start = 4.dp), style = Type.screenTitle)
            actions()
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = Marea.margin, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        if (bottom != null) Box(Modifier.padding(horizontal = Marea.margin, vertical = 12.dp)) { bottom() }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = Marea.cardShape) {
        Text(text, style = Type.strong.copy(color = if (enabled) Marea.onAccent else Marea.textDim))
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(Marea.cardShape).background(LocalPanel.current)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = Marea.touch).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.strong.copy(color = if (enabled) Marea.text else Marea.textDimOnSurface), textAlign = TextAlign.Center)
    }
}

/** Pulsante a pillola per le scelte: pieno del suo colore quando è scelto. */
@Composable
fun Chip(
    label: String,
    selected: Boolean,
    color: Color = Marea.accent,
    dot: Boolean = false,
    role: Role = Role.RadioButton,
    onClick: () -> Unit,
) {
    Row(
        Modifier.clip(Marea.cardShape)
            .background(if (selected) color else LocalPanel.current)
            .clickable(onClick = onClick)
            .semantics { this.selected = selected; this.role = role }
            .heightIn(min = Marea.touch).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!selected && dot) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            style = if (selected) Type.strong.copy(color = darkOrLight(color)) else Type.body,
        )
    }
}

/** In coda alle scelte: ne crea una nuova senza lasciare la pagina. */
@Composable
fun NewChip(label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(Marea.cardShape).border(1.dp, Marea.textDim, Marea.cardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Marea.touch).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.plus, null, Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = Type.body)
    }
}

private fun darkOrLight(color: Color): Color =
    if (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue > 0.45f) Marea.background else Marea.text

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> Chip(label, value == selected) { onSelect(value) } }
    }
}

@Composable
fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = LocalPanel.current,
    unfocusedContainerColor = LocalPanel.current,
    errorContainerColor = LocalPanel.current,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
    focusedLabelColor = Marea.accent,
    unfocusedLabelColor = Marea.textDimOnSurface,
    errorLabelColor = Marea.accent,
)

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    number: Boolean = false,
    error: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    TextField(
        value,
        onChange,
        modifier.fillMaxWidth(),
        label = { Text(label) },
        // il valore non valido si riconosce anche senza colore
        supportingText = if (error) ({ Text("Controlla questo valore") }) else null,
        singleLine = true,
        isError = error,
        textStyle = Type.body,
        shape = Marea.cardShape,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
    )
}

/** Finestra di dialogo: i riquadri al suo interno usano un tono che si distingue. */
@Composable
fun Dialog(
    onDismiss: () -> Unit,
    title: String,
    confirm: @Composable () -> Unit,
    dismiss: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        // con la tastiera aperta la finestra si restringe: i pulsanti non finiscono sotto
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(title) },
        text = {
            CompositionLocalProvider(LocalPanel provides Marea.divider) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
            }
        },
        confirmButton = confirm,
        dismissButton = dismiss,
    )
}

@Composable
fun SwitchRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.heightIn(min = Marea.touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = Type.body)
            if (detail != null) Text(detail, style = Type.caption.copy(color = Marea.textDim))
        }
        Switch(checked, null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, date: LocalDate?, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clip(Marea.cardShape).background(LocalPanel.current)
            .clickable { open = true }.heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = Type.caption.copy(color = Marea.textDimOnSurface))
        Text(date?.let(Format::date) ?: "Nessuna", style = Type.body)
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ open = false }) { Text("Annulla") } },
        ) { DatePicker(state) }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton({ onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Annulla") } },
    )
}

/** Stato vuoto: una frase che dice cosa fare e il pulsante per farlo. */
@Composable
fun EmptyState(text: String, button: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Marea.margin, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text, style = Type.body.copy(color = Marea.textDim), textAlign = TextAlign.Center)
        PrimaryButton(button, onClick = onClick)
    }
}

/** Un avviso discreto. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(Marea.cardShape).background(Marea.surface).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text(text, style = Type.caption.copy(color = Marea.textDimOnSurface))
    }
}
