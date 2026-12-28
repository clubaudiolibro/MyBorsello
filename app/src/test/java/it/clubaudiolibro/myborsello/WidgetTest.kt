package it.clubaudiolibro.myborsello

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import it.clubaudiolibro.myborsello.core.InvestmentKind
import it.clubaudiolibro.myborsello.core.WidgetRules
import it.clubaudiolibro.myborsello.widget.InvestmentWidget
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Il widget disegnato davvero. Le immagini restano in build/outputs/widget. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val all = WidgetRules.kinds.toSet()

    private fun show(name: String, views: RemoteViews, width: Int): View {
        val density = context.resources.displayMetrics.density
        val w = (width * density).toInt()
        val h = (76 * density).toInt()
        val view = views.apply(context, FrameLayout(context))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        File("build/outputs/widget").apply { mkdirs() }.resolve("$name.png").outputStream()
            .use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return view
    }

    private fun View.image(id: Int) = findViewById<ImageView>(id)

    /** Il colore più presente tra i punti pieni della percentuale. */
    private fun View.percentColor(): Int {
        val bitmap = (image(R.id.widget_percent).drawable as BitmapDrawable).bitmap
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.filter { Color.alpha(it) == 255 }.groupingBy { it }.eachCount().maxBy { it.value }.key
    }

    @Test
    fun verdeSeGuadagniRossoSePerdi() {
        fun view(name: String, percent: String?, on: Set<InvestmentKind> = all, width: Int = 360) =
            show(name, InvestmentWidget.layout(context, percent?.toBigDecimal(), on, width >= 330), width)

        val gain = view("guadagno", "15.2")
        assertEquals(context.getColor(R.color.widget_gain), gain.percentColor())
        assertEquals("Investimenti: +15,2%", gain.image(R.id.widget_percent).contentDescription)
        val loss = view("perdita", "-3.4", setOf(InvestmentKind.BITCOIN))
        assertEquals(context.getColor(R.color.widget_loss), loss.percentColor())
        assertEquals("Fondi, spento", loss.image(R.id.widget_fund).contentDescription)
        assertEquals("Bitcoin, acceso", loss.image(R.id.widget_bitcoin).contentDescription)
        assertEquals(context.getColor(R.color.widget_ink), view("zero", "0.0").percentColor())
        assertEquals("Investimenti: nessun valore", view("vuoto", null).image(R.id.widget_percent).contentDescription)
        view("stretto", "-12.3", setOf(InvestmentKind.FUND, InvestmentKind.BOND), 290)
        view("lungo", "1234.5", width = 290)
        show("anteprima", RemoteViews(context.packageName, R.layout.widget_preview), 360)
    }

    @Test
    fun ITastiApronoLePagineGiuste() {
        val view = show("tasti", InvestmentWidget.layout(context, BigDecimal.ONE, all, true), 360)
        view.image(R.id.widget_add).performClick()
        assertEquals(MainActivity.OPEN_NEW_MOVEMENT, shadowOf(context).nextStartedActivity.action)
        view.image(R.id.widget_percent).performClick()
        assertEquals(MainActivity.OPEN_INVESTMENTS, shadowOf(context).nextStartedActivity.action)
        view.image(R.id.widget_bond).performClick()
        val sent = shadowOf(context).broadcastIntents.last()
        assertEquals(InvestmentWidget.TOGGLE, sent.action)
        assertEquals("BOND", sent.getStringExtra(InvestmentWidget.KIND))
    }

    @Test
    fun laSceltaRestaSalvata() {
        fun tap(kind: String) = InvestmentWidget().onReceive(
            context as Context,
            Intent(InvestmentWidget.TOGGLE).putExtra(InvestmentWidget.KIND, kind),
        )
        assertEquals(all, InvestmentWidget.selected(context))
        tap("FUND")
        tap("NON_ESISTE")
        assertEquals(setOf(InvestmentKind.BITCOIN, InvestmentKind.BOND), InvestmentWidget.selected(context))
        tap("BOND")
        tap("BITCOIN")
        assertTrue(InvestmentWidget.selected(context) == all)
    }
}
