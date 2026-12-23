package it.clubaudiolibro.myborsello.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.DateField
import it.clubaudiolibro.myborsello.ui.components.Field
import it.clubaudiolibro.myborsello.ui.components.PrimaryButton
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import java.time.LocalDate

@Composable
fun LockScreen(authenticate: () -> Unit) {
    // la richiesta dell'impronta parte da sola
    LaunchedEffect(Unit) { authenticate() }
    Column(
        Modifier.fillMaxSize().padding(Marea.margin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Icon(AppIcons.lock, null, Modifier.size(48.dp), tint = Marea.accent)
        Text("MyBorsello è bloccato", style = Type.total, textAlign = TextAlign.Center)
        PrimaryButton("Sblocca", onClick = authenticate)
    }
}

/** Primo avvio: saldo iniziale e la sua data. */
@Composable
fun OnboardingScreen(today: LocalDate, onDone: (Long, LocalDate) -> Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today.toString()) }
    val cents = Format.parseCents(amount)
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(Marea.margin),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Benvenuto in MyBorsello", Modifier.padding(top = 32.dp), style = Type.total)
        Text(
            "Scrivi quanto c'è in banca e a che giorno si riferisce. I movimenti contano da quella data in poi.",
            style = Type.body.copy(color = Marea.textDim),
        )
        Field(amount, { amount = it }, "Saldo iniziale in euro", number = true, error = amount.isNotBlank() && cents == null)
        DateField("Data del saldo", LocalDate.parse(date), { date = it.toString() })
        PrimaryButton("Inizia", Modifier.fillMaxSize(), enabled = cents != null) {
            onDone(cents!!, LocalDate.parse(date))
        }
    }
}
