package it.clubaudiolibro.myborsello

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import it.clubaudiolibro.myborsello.ui.AppRoot
import it.clubaudiolibro.myborsello.ui.Routes
import it.clubaudiolibro.myborsello.ui.theme.MyBorselloTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()

    // l'interfaccia è solo in italiano, calendario compreso
    override fun attachBaseContext(base: Context) {
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.ITALY)
        Locale.setDefault(Locale.ITALY)
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // gli screenshot sono permessi, ma nelle app recenti il contenuto resta nascosto (da Android 13)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        // non dopo una rotazione, né riaprendo l'app dalle recenti: lì il tocco sul widget è già servito
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) openFromWidget(intent)
        setContent {
            MyBorselloTheme {
                AppRoot(model, hasScreenLock = ::hasScreenLock, authenticate = ::authenticate)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFromWidget(intent)
    }

    /** L'attività è aperta anche alle altre app: si accettano solo le due pagine del widget. */
    private fun openFromWidget(intent: Intent) {
        when (intent.action) {
            OPEN_NEW_MOVEMENT -> model.request(Routes.movement())
            OPEN_INVESTMENTS -> model.request(Routes.INVESTMENTS)
        }
    }

    override fun onStart() {
        super.onStart()
        model.onForeground()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model.onBackground()
    }

    private fun hasScreenLock(): Boolean = getSystemService(KeyguardManager::class.java).isDeviceSecure

    /** Impronta, oppure PIN o sequenza del telefono. */
    private fun authenticate(onSuccess: () -> Unit) {
        BiometricPrompt.Builder(this)
            .setTitle("MyBorsello")
            .setSubtitle("Sblocca per continuare")
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(
                CancellationSignal(),
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                },
            )
    }

    companion object {
        const val OPEN_NEW_MOVEMENT = "it.clubaudiolibro.myborsello.NUOVO_MOVIMENTO"
        const val OPEN_INVESTMENTS = "it.clubaudiolibro.myborsello.INVESTIMENTI"
    }
}
