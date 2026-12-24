package it.clubaudiolibro.myborsello.core

import java.text.Collator
import java.time.LocalDate
import java.util.Locale
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

typealias Day = @Serializable(with = LocalDateSerializer::class) LocalDate

/** Entrata o uscita. */
enum class MovementType { IN, OUT }

enum class Frequency(val months: Int, val weeks: Int) {
    WEEKLY(0, 1), MONTHLY(1, 0), BIMONTHLY(2, 0), QUARTERLY(3, 0), SEMIANNUAL(6, 0), ANNUAL(12, 0);

    /** La n-esima scadenza contata sempre dalla prima, così il 31 torna 31 dopo febbraio. */
    fun dateAt(first: LocalDate, n: Int): LocalDate =
        if (weeks > 0) first.plusWeeks((n * weeks).toLong()) else first.plusMonths((n * months).toLong())
}

@Serializable
data class Category(
    val id: Long,
    val type: MovementType,
    val name: String,
    /** "#RRGGBB" */
    val color: String,
    val position: Int,
)

@Serializable
data class Movement(
    val id: Long,
    val type: MovementType,
    val amountCents: Long,
    val categoryId: Long,
    val date: Day,
    val note: String = "",
    val periodicId: Long? = null,
    val periodicDue: Day? = null,
) {
    val signedCents: Long get() = if (type == MovementType.IN) amountCents else -amountCents
}

@Serializable
data class Periodic(
    val id: Long,
    val type: MovementType,
    val name: String,
    val amountCents: Long,
    val categoryId: Long,
    val frequency: Frequency,
    val firstDue: Day,
    val endDate: Day? = null,
    val paused: Boolean = false,
    /** Le scadenze fino a questo giorno compreso non vanno più proposte. */
    val skipUntil: Day? = null,
)

/** Una scadenza già gestita: confermata (con il movimento creato) oppure saltata. */
@Serializable
data class Occurrence(
    val periodicId: Long,
    val due: Day,
    val movementId: Long? = null,
)

enum class InvestmentKind { BITCOIN, STOCK, BOND, OTHER, FUND }

enum class Accrual { BIMONTHLY, YEARLY, AT_MATURITY }

@Serializable
data class BondTerms(
    val years: Int,
    /** Tasso nominale annuo lordo in percentuale, uno per anno: "0.75" vuol dire 0,75%. */
    val rates: List<String>,
    val minMonths: Int = 12,
    val accrual: Accrual = Accrual.BIMONTHLY,
    /** Buono indicizzato: non si può calcolare, vale solo il valore scritto a mano. */
    val indexed: Boolean = false,
)

/**
 * Un acquisto. Ogni acquisto è una riga a sé con un id stabile: vendite e
 * dividendi futuri potranno puntare a questo id senza cambiare i dati esistenti.
 */
@Serializable
data class Investment(
    val id: Long,
    val kind: InvestmentKind,
    val name: String,
    val paidCents: Long,
    val date: Day,
    val fromAccount: Boolean,
    val symbol: String? = null,
    val exchange: String? = null,
    val currency: String? = null,
    /** Numero di quote o di bitcoin, come testo decimale. */
    val quantity: String? = null,
    val bond: BondTerms? = null,
    val manualValueCents: Long? = null,
    val manualValueDate: Day? = null,
) {
    /** Chiave del prezzo di mercato, se l'investimento ne ha uno. */
    val priceKey: String?
        get() = when (kind) {
            InvestmentKind.BITCOIN -> BITCOIN_KEY
            InvestmentKind.STOCK -> symbol
            InvestmentKind.FUND -> symbol ?: fundKey(name)
            else -> null
        }

    /** Chiave da chiedere alla rete: null per i fondi senza titolo, che hanno solo il prezzo scritto a mano. */
    val networkKey: String?
        get() = priceKey.takeUnless { kind == InvestmentKind.FUND && symbol == null }
}

const val BITCOIN_KEY = "BTC"

/** Un fondo senza titolo ha il prezzo legato al nome: più acquisti dello stesso fondo lo condividono. */
fun fundKey(name: String): String = "fondo:" + name.trim().lowercase()

@Serializable
data class PriceQuote(
    val symbol: String,
    /** Prezzo di un'unità in euro, come testo decimale. */
    val priceEur: String,
    /** Quando il mercato ha fatto quel prezzo (millisecondi). */
    val priceTime: Long,
    /** Quando l'app l'ha ricevuto o tu l'hai scritto. */
    val fetchedAt: Long,
    val manual: Boolean = false,
)

@Serializable
data class ValueSnapshot(
    val investmentId: Long,
    val date: Day,
    val valueCents: Long,
    val investedCents: Long,
)

@Serializable
data class AppSettings(
    val initialBalanceCents: Long = 0,
    /** null finché non si fa il primo avvio. */
    val initialDate: Day? = null,
    val lockEnabled: Boolean = true,
)

/** Tutti i dati dell'app: è quello che finisce nel backup. */
@Serializable
data class Dataset(
    val settings: AppSettings = AppSettings(),
    val categories: List<Category> = emptyList(),
    val movements: List<Movement> = emptyList(),
    val periodics: List<Periodic> = emptyList(),
    val occurrences: List<Occurrence> = emptyList(),
    val investments: List<Investment> = emptyList(),
    val quotes: List<PriceQuote> = emptyList(),
    val history: List<ValueSnapshot> = emptyList(),
) {
    /** Le categorie di un tipo in ordine alfabetico: maiuscole e accenti non contano. */
    fun categoriesOf(type: MovementType): List<Category> {
        val italian = Collator.getInstance(Locale.ITALIAN).apply { strength = Collator.PRIMARY }
        return categories.filter { it.type == type }.sortedWith { a, b -> italian.compare(a.name, b.name) }
    }

    /** La categoria già scelta quando si apre un nuovo movimento: la prima creata, non la prima in alfabeto. */
    fun defaultCategory(type: MovementType): Category? =
        categories.filter { it.type == type }.minByOrNull { it.position }
}
