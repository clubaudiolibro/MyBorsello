package it.clubaudiolibro.myborsello.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupFile(
    val app: String,
    val formatVersion: Int,
    val createdAt: Long,
    /** Sempre falso in questa versione: lascia spazio alla cifratura. */
    val encrypted: Boolean = false,
    val data: Dataset,
)

class BackupException(message: String) : Exception(message)

object Backup {
    /** 2: aggiunti i fondi, che le versioni precedenti dell'app non sanno leggere. */
    const val FORMAT_VERSION = 2
    private const val APP = "MyBorsello"

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(data: Dataset, createdAt: Long): String =
        json.encodeToString(BackupFile.serializer(), BackupFile(APP, FORMAT_VERSION, createdAt, data = data))

    /** Legge e controlla una copia per intero prima che i dati attuali vengano toccati. */
    fun decode(text: String): Dataset {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text.removePrefix("\uFEFF"))
        } catch (e: Exception) {
            throw BackupException("Il file non è un backup di MyBorsello o è rovinato")
        }
        if (file.app != APP) throw BackupException("Il file non è un backup di MyBorsello")
        if (file.formatVersion > FORMAT_VERSION) {
            throw BackupException("Il backup viene da una versione più nuova: aggiorna l'app")
        }
        if (file.encrypted) throw BackupException("Il backup è cifrato: questa versione non lo può leggere")
        validate(file.data)
        return file.data
    }

    private fun validate(data: Dataset) {
        fun check(ok: Boolean) {
            if (!ok) throw BackupException("Il backup è incompleto o rovinato")
        }
        val categories = data.categories.map { it.id }.toSet()
        val periodics = data.periodics.map { it.id }.toSet()
        val investments = data.investments.map { it.id }.toSet()
        check(categories.size == data.categories.size)
        check(periodics.size == data.periodics.size)
        check(investments.size == data.investments.size)
        check(data.movements.map { it.id }.toSet().size == data.movements.size)
        check(data.movements.all { it.categoryId in categories })
        check(data.periodics.all { it.categoryId in categories })
        check(data.occurrences.all { it.periodicId in periodics })
        check(data.occurrences.map { it.periodicId to it.due }.toSet().size == data.occurrences.size)
        check(data.quotes.map { it.symbol }.toSet().size == data.quotes.size)
        check(data.history.all { it.investmentId in investments })
        check(data.history.map { it.investmentId to it.date }.toSet().size == data.history.size)
        check(data.quotes.all { it.priceEur.toBigDecimalOrNull() != null })
        check(data.investments.all { it.quantity == null || it.quantity.toBigDecimalOrNull() != null })
    }

    private fun cell(text: String): String {
        // un testo che inizia così in Excel diventerebbe una formula
        val safe = if (text.isNotEmpty() && text[0] in "=+-@\t\r") "'$text" else text
        return if (safe.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else safe
    }

    /** CSV per Excel italiano: punto e virgola, virgola decimale, UTF-8 con BOM. */
    fun csv(data: Dataset): String {
        val names = data.categories.associate { it.id to it.name }
        data class Row(val date: java.time.LocalDate, val type: String, val cents: Long, val category: String, val text: String)

        val rows = data.movements.map {
            Row(it.date, if (it.type == MovementType.IN) "Entrata" else "Uscita", it.signedCents, names[it.categoryId] ?: "", it.note)
        } + data.investments.map {
            Row(it.date, if (it.fromAccount) "Investimento dal conto" else "Investimento", if (it.fromAccount) -it.paidCents else it.paidCents, "", it.name)
        }
        val out = StringBuilder("\uFEFFData;Tipo;Importo;Categoria;Descrizione\r\n")
        rows.sortedByDescending { it.date }.forEach {
            val amount = (if (it.cents < 0) "-" else "") +
                "${Math.abs(it.cents) / 100},${(Math.abs(it.cents) % 100).toString().padStart(2, '0')}"
            out.append("%02d/%02d/%04d".format(it.date.dayOfMonth, it.date.monthValue, it.date.year))
                .append(';').append(it.type)
                .append(';').append(amount)
                .append(';').append(cell(it.category))
                .append(';').append(cell(it.text))
                .append("\r\n")
        }
        return out.toString()
    }
}
