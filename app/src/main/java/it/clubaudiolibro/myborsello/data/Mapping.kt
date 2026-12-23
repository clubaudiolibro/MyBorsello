package it.clubaudiolibro.myborsello.data

import it.clubaudiolibro.myborsello.core.Accrual
import it.clubaudiolibro.myborsello.core.AppSettings
import it.clubaudiolibro.myborsello.core.BondTerms
import it.clubaudiolibro.myborsello.core.Category
import it.clubaudiolibro.myborsello.core.Frequency
import it.clubaudiolibro.myborsello.core.Investment
import it.clubaudiolibro.myborsello.core.InvestmentKind
import it.clubaudiolibro.myborsello.core.Movement
import it.clubaudiolibro.myborsello.core.MovementType
import it.clubaudiolibro.myborsello.core.Occurrence
import it.clubaudiolibro.myborsello.core.Periodic
import it.clubaudiolibro.myborsello.core.PriceQuote
import it.clubaudiolibro.myborsello.core.ValueSnapshot
import java.time.LocalDate

private fun day(text: String): LocalDate = LocalDate.parse(text)

fun SettingsRow.toModel() = AppSettings(initialBalanceCents, initialDate?.let(::day), lockEnabled)
fun AppSettings.toRow() = SettingsRow(0, initialBalanceCents, initialDate?.toString(), lockEnabled)

fun CategoryRow.toModel() = Category(id, MovementType.valueOf(type), name, color, position)
fun Category.toRow() = CategoryRow(id, type.name, name, color, position)

fun MovementRow.toModel() = Movement(
    id, MovementType.valueOf(type), amountCents, categoryId, day(date), note, periodicId, periodicDue?.let(::day),
)
fun Movement.toRow() = MovementRow(
    id, type.name, amountCents, categoryId, date.toString(), note, periodicId, periodicDue?.toString(),
)

fun PeriodicRow.toModel() = Periodic(
    id, MovementType.valueOf(type), name, amountCents, categoryId, Frequency.valueOf(frequency),
    day(firstDue), endDate?.let(::day), paused, skipUntil?.let(::day),
)
fun Periodic.toRow() = PeriodicRow(
    id, type.name, name, amountCents, categoryId, frequency.name,
    firstDue.toString(), endDate?.toString(), paused, skipUntil?.toString(),
)

fun OccurrenceRow.toModel() = Occurrence(periodicId, day(due), movementId)
fun Occurrence.toRow() = OccurrenceRow(periodicId, due.toString(), movementId)

fun InvestmentRow.toModel() = Investment(
    id = id,
    kind = InvestmentKind.valueOf(kind),
    name = name,
    paidCents = paidCents,
    date = day(date),
    fromAccount = fromAccount,
    symbol = symbol,
    exchange = exchange,
    currency = currency,
    quantity = quantity,
    bond = bondYears?.let {
        BondTerms(
            years = it,
            rates = bondRates.orEmpty().split(';').filter(String::isNotEmpty),
            minMonths = bondMinMonths ?: 12,
            accrual = Accrual.valueOf(bondAccrual ?: Accrual.BIMONTHLY.name),
            indexed = bondIndexed ?: false,
        )
    },
    manualValueCents = manualValueCents,
    manualValueDate = manualValueDate?.let(::day),
)

fun Investment.toRow() = InvestmentRow(
    id, kind.name, name, paidCents, date.toString(), fromAccount, symbol, exchange, currency, quantity,
    bond?.years, bond?.rates?.joinToString(";"), bond?.minMonths, bond?.accrual?.name, bond?.indexed,
    manualValueCents, manualValueDate?.toString(),
)

fun QuoteRow.toModel() = PriceQuote(symbol, priceEur, priceTime, fetchedAt, manual)
fun PriceQuote.toRow() = QuoteRow(symbol, priceEur, priceTime, fetchedAt, manual)

fun SnapshotRow.toModel() = ValueSnapshot(investmentId, day(date), valueCents, investedCents)
fun ValueSnapshot.toRow() = SnapshotRow(investmentId, date.toString(), valueCents, investedCents)
