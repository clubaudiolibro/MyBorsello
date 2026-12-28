package it.clubaudiolibro.myborsello.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.clubaudiolibro.myborsello.MainActivity
import it.clubaudiolibro.myborsello.R
import it.clubaudiolibro.myborsello.core.Dataset
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.InvestmentKind
import it.clubaudiolibro.myborsello.core.WidgetRules
import it.clubaudiolibro.myborsello.data.Ledger
import it.clubaudiolibro.myborsello.data.PriceUpdates
import java.math.BigDecimal
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.ceil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Il widget 4x1: "+", percentuale di guadagno e un interruttore per fondi, Bitcoin e buoni. */
class InvestmentWidget : AppWidgetProvider() {
    override fun onEnabled(context: Context) = schedule(context)

    override fun onDisabled(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // anche dopo un aggiornamento dell'app o un riavvio
        schedule(context)
        redraw(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != TOGGLE) return
        val kind = WidgetRules.kinds.firstOrNull { it.name == intent.getStringExtra(KIND) } ?: return
        select(context, WidgetRules.toggle(selected(context), kind))
        redraw(context)
    }

    private fun redraw(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                update(context, Ledger.get(context).load())
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        const val TOGGLE = "it.clubaudiolibro.myborsello.INTERRUTTORE"
        const val KIND = "tipo"
        private const val WORK = "widgetPrices"
        private const val PREFS = "widget"
        private const val KINDS = "tipi"

        /** Sotto questa larghezza gli interruttori si stringono, per lasciare spazio alla percentuale. */
        private const val WIDE = 330f

        private class Switch(val view: Int, val name: String)

        private val switches = mapOf(
            InvestmentKind.FUND to Switch(R.id.widget_fund, "Fondi"),
            InvestmentKind.BITCOIN to Switch(R.id.widget_bitcoin, "Bitcoin"),
            InvestmentKind.BOND to Switch(R.id.widget_bond, "Buoni"),
        )

        fun selected(context: Context): Set<InvestmentKind> {
            val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KINDS, null)
            val kinds = WidgetRules.kinds.toSet()
            return if (saved == null) kinds else kinds.filter { it.name in saved }.toSet().ifEmpty { kinds }
        }

        private fun select(context: Context, kinds: Set<InvestmentKind>) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putStringSet(KINDS, kinds.map { it.name }.toSet()).apply()
        }

        /** Ridisegna i widget presenti sulla Home; senza widget non fa niente. */
        fun update(context: Context, data: Dataset) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, InvestmentWidget::class.java))
            if (ids.isEmpty()) return
            val on = selected(context)
            manager.updateAppWidget(ids, views(context, WidgetRules.percent(data, on, LocalDate.now()), on))
        }

        fun views(context: Context, percent: BigDecimal?, on: Set<InvestmentKind>) = RemoteViews(
            mapOf(
                SizeF(180f, 40f) to layout(context, percent, on, wide = false),
                SizeF(WIDE, 40f) to layout(context, percent, on, wide = true),
            ),
        )

        fun layout(context: Context, percent: BigDecimal?, on: Set<InvestmentKind>, wide: Boolean): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_investments)
            val text = percent?.let { Format.percent(it) } ?: "–"
            val color = when (percent?.signum()) {
                1 -> R.color.widget_gain
                -1 -> R.color.widget_loss
                else -> R.color.widget_ink
            }
            views.setImageViewBitmap(R.id.widget_percent, draw(context, text, context.getColor(color)))
            views.setContentDescription(
                R.id.widget_percent,
                if (percent == null) "Investimenti: nessun valore" else "Investimenti: $text",
            )
            views.setOnClickPendingIntent(R.id.widget_percent, open(context, MainActivity.OPEN_INVESTMENTS))
            views.setOnClickPendingIntent(R.id.widget_add, open(context, MainActivity.OPEN_NEW_MOVEMENT))
            switches.forEach { (kind, switch) ->
                val active = kind in on
                views.setInt(switch.view, "setBackgroundResource", if (active) R.drawable.widget_on else 0)
                views.setInt(
                    switch.view, "setColorFilter",
                    context.getColor(if (active) R.color.icon_foreground else R.color.widget_off),
                )
                views.setContentDescription(switch.view, "${switch.name}, ${if (active) "acceso" else "spento"}")
                if (!wide) views.setViewLayoutWidth(switch.view, 34f, TypedValue.COMPLEX_UNIT_DIP)
                views.setOnClickPendingIntent(switch.view, toggle(context, kind))
            }
            return views
        }

        /** La percentuale in Sora, con il simbolo % più piccolo. Se non ci sta, la Home la rimpicciolisce. */
        private fun draw(context: Context, text: String, color: Int): Bitmap {
            val metrics = context.resources.displayMetrics
            val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = context.resources.getFont(R.font.sora_semibold)
                textSize = 38 * metrics.density
                letterSpacing = -0.045f
                this.color = color
            }
            val symbol = Paint(number).apply { textSize = 23 * metrics.density }
            val digits = text.removeSuffix("%")
            val gap = 2 * metrics.density
            val digitsWidth = number.measureText(digits)
            val width = digitsWidth + if (digits != text) gap + symbol.measureText("%") else 0f
            // l'altezza è quella delle cifre, con lo stesso spazio sopra e sotto: così restano centrate
            val cap = Rect().also { number.getTextBounds("0", 0, 1, it) }.height()
            val margin = 9 * metrics.density
            val bitmap = Bitmap.createBitmap(
                metrics, ceil(width).toInt().coerceAtLeast(1), ceil(cap + margin * 2).toInt(), Bitmap.Config.ARGB_8888,
            )
            Canvas(bitmap).apply {
                drawText(digits, 0f, margin + cap, number)
                if (digits != text) drawText("%", digitsWidth + gap, margin + cap, symbol)
            }
            return bitmap
        }

        private fun open(context: Context, action: String): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun toggle(context: Context, kind: InvestmentKind): PendingIntent = PendingIntent.getBroadcast(
            context, kind.ordinal,
            Intent(context, InvestmentWidget::class.java).setAction(TOGGLE).putExtra(KIND, kind.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WidgetPricesWorker>(3, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
    }
}

/** Solo se c'è un widget sulla Home: cerca i prezzi vecchi di più di 6 ore e ridisegna. */
class WidgetPricesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ledger = Ledger.get(applicationContext)
        PriceUpdates.refresh(ledger, force = false)
        InvestmentWidget.update(applicationContext, ledger.load())
        return Result.success()
    }
}
