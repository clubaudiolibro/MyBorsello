package it.clubaudiolibro.myborsello.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import it.clubaudiolibro.myborsello.AppViewModel
import it.clubaudiolibro.myborsello.ui.components.AppIcons
import it.clubaudiolibro.myborsello.ui.components.FitText
import it.clubaudiolibro.myborsello.ui.screens.CategoriesScreen
import it.clubaudiolibro.myborsello.ui.screens.InvestmentDetailScreen
import it.clubaudiolibro.myborsello.ui.screens.InvestmentEditScreen
import it.clubaudiolibro.myborsello.ui.screens.InvestmentsScreen
import it.clubaudiolibro.myborsello.ui.screens.LockScreen
import it.clubaudiolibro.myborsello.ui.screens.MovementEditScreen
import it.clubaudiolibro.myborsello.ui.screens.MovementsScreen
import it.clubaudiolibro.myborsello.ui.screens.OnboardingScreen
import it.clubaudiolibro.myborsello.ui.screens.OtherScreen
import it.clubaudiolibro.myborsello.ui.screens.PeriodicEditScreen
import it.clubaudiolibro.myborsello.ui.screens.PeriodicsScreen
import it.clubaudiolibro.myborsello.ui.screens.rememberBackupActions
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type

object Routes {
    const val MOVEMENTS = "movimenti"
    const val PERIODICS = "periodici"
    const val INVESTMENTS = "investimenti"
    const val OTHER = "altro"
    const val CATEGORIES = "categorie"

    fun movement(id: Long = 0) = "movimento/$id"
    fun periodic(id: Long = 0) = "periodico/$id"
    fun investment(id: Long) = "dettaglio/$id"
    fun editInvestment(id: Long = 0) = "acquisto/$id"
}

private val tabs = listOf(Routes.MOVEMENTS, Routes.PERIODICS, Routes.INVESTMENTS, Routes.OTHER)

@Composable
fun AppRoot(model: AppViewModel, hasScreenLock: () -> Boolean, authenticate: (() -> Unit) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val unlocked by model.unlocked.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    // qui in alto, così un file o un permesso scelto arriva anche se nel frattempo l'app si è bloccata
    val backup = rememberBackupActions(model)

    LaunchedEffect(Unit) {
        model.messageFlow.collect { message ->
            val result = snackbar.showSnackbar(
                message.text,
                actionLabel = if (message.undo != null) "Annulla" else null,
                duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) model.undo(message)
        }
    }

    Surface(Modifier.fillMaxSize(), color = Marea.background, contentColor = Marea.text) {
        val data = state.data ?: return@Surface
        val locked = data.settings.lockEnabled && !unlocked
        if (locked && hasScreenLock()) {
            LockScreen(authenticate = { authenticate(model::unlock) })
            return@Surface
        }
        if (locked) {
            // senza blocco schermo si entra, con un avviso
            LaunchedEffect(Unit) {
                model.unlock()
                model.message("Il telefono non ha un blocco schermo: chiunque può aprire l'app")
            }
        }
        if (data.settings.initialDate == null) {
            OnboardingScreen(state.today, model::setStart)
            return@Surface
        }

        Box(Modifier.fillMaxSize()) {
            val entry by nav.currentBackStackEntryAsState()
            val route = entry?.destination?.route
            NavHost(nav, startDestination = Routes.MOVEMENTS, Modifier.fillMaxSize()) {
                val id = listOf(navArgument("id") { type = NavType.LongType })
                composable(Routes.MOVEMENTS) { MovementsScreen(model, state, backup, nav) }
                composable(Routes.PERIODICS) { PeriodicsScreen(state, nav) }
                composable(Routes.INVESTMENTS) { InvestmentsScreen(model, state, nav) }
                composable(Routes.OTHER) { OtherScreen(model, state, backup, nav, authenticate, hasScreenLock) }
                composable(Routes.CATEGORIES) { CategoriesScreen(model, state, nav) }
                composable("movimento/{id}", id) { MovementEditScreen(model, state, nav, it.arguments!!.getLong("id")) }
                composable("periodico/{id}", id) { PeriodicEditScreen(model, state, nav, it.arguments!!.getLong("id")) }
                composable("dettaglio/{id}", id) { InvestmentDetailScreen(model, state, nav, it.arguments!!.getLong("id")) }
                composable("acquisto/{id}", id) { InvestmentEditScreen(model, state, nav, it.arguments!!.getLong("id")) }
            }
            val requested by model.requested.collectAsStateWithLifecycle()
            LaunchedEffect(requested) {
                val target = requested ?: return@LaunchedEffect
                model.request(null)
                val current = nav.currentBackStackEntry
                val writing = current?.destination?.route == "movimento/{id}" && current.arguments?.getLong("id") == 0L
                when {
                    target == Routes.INVESTMENTS -> nav.tab(target)
                    // un movimento nuovo già aperto resta com'è, con quello che si stava scrivendo
                    !writing -> nav.navigate(target)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                SnackbarHost(snackbar) { Snackbar(it, shape = Marea.cardShape) }
                if (route in tabs) {
                    // le etichette della barra crescono solo un poco, per restare tutte intere
                    val density = LocalDensity.current
                    val capped = Density(density.density, density.fontScale.coerceAtMost(1.15f))
                    CompositionLocalProvider(LocalDensity provides capped) { BottomBar(nav, route!!) }
                }
            }
        }
    }
}

private fun NavHostController.tab(route: String) {
    navigate(route) {
        popUpTo(Routes.MOVEMENTS) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Barra a pillola con il pulsante + al centro. */
@Composable
private fun BottomBar(nav: NavHostController, route: String) {
    Row(
        Modifier.padding(16.dp).fillMaxWidth().clip(CircleShape).background(Marea.surface)
            .heightIn(min = 68.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        @Composable
        fun Item(target: String, label: String, icon: ImageVector, weight: Float) {
            val active = route == target
            Column(
                Modifier.weight(weight).clip(Marea.cardShape)
                    .clickable(role = Role.Tab) { if (!active) nav.tab(target) }
                    .semantics { selected = active }
                    .heightIn(min = 56.dp).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, null, Modifier.size(22.dp), tint = if (active) Marea.accent else Marea.textDimOnSurface)
                FitText(
                    label,
                    Type.bar.copy(
                        color = if (active) Marea.text else Marea.textDimOnSurface,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    Modifier.fillMaxWidth().padding(top = 4.dp, start = 1.dp, end = 1.dp),
                )
            }
        }
        Item(Routes.MOVEMENTS, "Movimenti", AppIcons.movements, 1.1f)
        Item(Routes.PERIODICS, "Periodici", AppIcons.periodics, 1f)
        val label = when (route) {
            Routes.PERIODICS -> "Nuovo periodico"
            Routes.INVESTMENTS -> "Nuovo acquisto"
            else -> "Nuovo movimento"
        }
        Box(
            Modifier.padding(horizontal = 2.dp).size(52.dp).clip(CircleShape).background(Marea.accent)
                .clickable(onClickLabel = label, role = Role.Button) {
                    nav.navigate(
                        when (route) {
                            Routes.PERIODICS -> Routes.periodic()
                            Routes.INVESTMENTS -> Routes.editInvestment()
                            else -> Routes.movement()
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.plus, label, Modifier.size(24.dp), tint = Marea.onAccent) }
        Item(Routes.INVESTMENTS, "Investimenti", AppIcons.investments, 1.2f)
        Item(Routes.OTHER, "Altro", AppIcons.other, 0.8f)
    }
}
