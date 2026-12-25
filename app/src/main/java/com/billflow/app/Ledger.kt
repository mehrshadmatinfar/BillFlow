package com.billflow.app

import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

fun uid() = UUID.randomUUID().toString()
fun Long.grouped(): String = NumberFormat.getIntegerInstance(Locale.US).format(this).localDigits()
fun Long.money() = if (Display.persian) "${grouped()} تومان" else "${grouped()} toman"
const val MAX_AMOUNT = 999_999_999_999_999L
const val MAX_MONTHS = 600

data class Person(
    val id: String = uid(),
    val name: String,
    val alias: String = "",
    val bank: Boolean = false,
    val phones: List<String> = emptyList(),
    val photo: String = ""
) {
    val display get() = alias.ifBlank { name }
    val description get() = if (alias.isBlank()) { if (bank) word(R.string.bank) else word(R.string.person) } else name
}

enum class Kind(val textId: Int) {
    RENT(R.string.rent), LOAN(R.string.installment), CHARGE(R.string.charge), OTHER(R.string.other);
    val label get() = word(textId)
}

data class Plan(
    val id: String = uid(),
    val personId: String,
    val title: String,
    val kind: Kind,
    val incoming: Boolean,
    val amount: Long,
    val start: Jalali,
    val count: Int = 1,
    val interval: Int = 1,
    val remind: Boolean = true,
    val note: String = ""
) {
    fun due(index: Int) = start.atMonth(index * interval)
    val end get() = due(count - 1)
    val total get() = Math.multiplyExact(amount, count.toLong())
    val frequency get() = when {
        count == 1 -> word(R.string.once)
        interval == 1 -> word(R.string.monthly)
        interval == 12 -> word(R.string.yearly)
        else -> word(R.string.interval, interval)
    }
}

data class Payment(
    val id: String = uid(),
    val planId: String,
    val amount: Long,
    val date: Jalali,
    val note: String = "",
    val target: Int? = null
)

data class Due(val plan: Plan, val index: Int, val date: Jalali, val left: Long) {
    val paid get() = plan.amount - left
    val settled get() = left == 0L
}

data class Account(val plan: Plan, val payments: List<Payment>) {
    val paid: Long = payments.fold(0L) { total, p -> Math.addExact(total, p.amount) }
    val balance get() = plan.total - paid
    // Reserve payments explicitly assigned to a month first. Apply the rest oldest first.
    val dues = run {
        val specific = LongArray(plan.count)
        var pool = 0L
        payments.forEach { p ->
            if (p.target == null) pool += p.amount
            else specific[p.target] += p.amount
        }
        List(plan.count) { i ->
            val gap = plan.amount - specific[i]
            require(gap >= 0) { "A month has too many payments" }
            val applied = minOf(gap, pool)
            pool -= applied
            Due(plan, i, plan.due(i), gap - applied)
        }
    }
    val next get() = dues.firstOrNull { !it.settled }
}

/** Keep actual cash movements separate from amounts that have reached their due date. */
data class DirectionTotals(val paid: Long, val due: Long)

data class ContactBalance(val incoming: DirectionTotals, val outgoing: DirectionTotals) {
    val netPaid get() = incoming.paid - outgoing.paid
    val netDue get() = incoming.due - outgoing.due
}

fun List<Account>.contactBalance(personId: String, through: Jalali): ContactBalance {
    val mine = filter { it.plan.personId == personId }.map { account ->
        if (account.payments.all { it.date <= through }) account
        else account.copy(payments = account.payments.filter { it.date <= through })
    }
    fun totals(incoming: Boolean): DirectionTotals {
        val accounts = mine.filter { it.plan.incoming == incoming }
        return DirectionTotals(
            paid = accounts.sumOf { it.paid },
            due = accounts.sumOf { it.dues.sumOf { due -> if (due.date <= through) due.left else 0L } }
        )
    }
    return ContactBalance(totals(true), totals(false))
}

data class Book(
    val people: List<Person> = emptyList(),
    val plans: List<Plan> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val notifications: Boolean = true,
    val chargePrompt: Boolean = true,
    val hour: Int = 9,
    val handledMonth: Int = 0,
    val rateDeposit: Long = 100_000_000L,
    val rateRent: Long = 3_000_000L
) {
    fun byId(id: String) = people.first { it.id == id }
    fun account(plan: Plan) = Account(plan, payments.filter { it.planId == plan.id })
    fun accounts(): List<Account> {
        val all = payments.groupBy { it.planId }
        return plans.map { Account(it, all[it.id].orEmpty()) }
    }
    fun record(p: Payment): Book {
        val a = account(plans.first { it.id == p.planId })
        val available = p.target?.let { a.dues[it].left } ?: a.balance
        require(p.amount in 1..available) { "Amount exceeds the open balance of ${available.money()}" }
        return copy(payments = payments + p)
    }
    fun charge(ids: List<String>, amount: Long, date: Jalali, title: String, remind: Boolean, split: Boolean): Book {
        require(ids.isNotEmpty() && ids.distinct() == ids)
        require(amount in 1..MAX_AMOUNT && (!split || amount >= ids.size))
        val batch = ids.mapIndexed { i, id ->
            val share = if (!split) amount else amount / ids.size + (if (i < amount % ids.size) 1 else 0)
            Plan(personId = id, title = title, kind = Kind.CHARGE, incoming = true, amount = share,
                start = date, remind = remind)
        }
        return copy(plans = plans + batch, handledMonth = date.key)
    }
    fun needsCharge(d: Jalali) = chargePrompt && d.day == d.length && handledMonth != d.key &&
        people.any { !it.bank } && plans.none { it.kind == Kind.CHARGE && it.start.key == d.key }

    /** Validate all identifiers, references, dates and sums before replacing the current book. */
    fun checked(): Book {
        require(hour in 0..23 && rateDeposit in 1..MAX_AMOUNT && rateRent in 1..MAX_AMOUNT)
        val seen = hashSetOf<String>()
        fun checkId(id: String) = require(UUID.fromString(id).toString() == id && seen.add(id))
        people.forEach {
            checkId(it.id)
            require(it.name.isNotBlank() && it.name.length <= 180 && it.alias.length <= 180)
            require(it.phones.all { s -> s.length in 1..60 && s.any(Char::isDigit) })
            require(it.photo.length <= 250_000)
        }
        val partyIds = people.map { it.id }.toSet()
        var sum = 0L
        var entries = 0L
        plans.forEach {
            checkId(it.id)
            it.start.checkValid()
            require(it.title.isNotBlank() && it.title.length <= 180 && it.note.length <= 4000)
            require(it.personId in partyIds && it.kind in Kind.entries)
            require(it.count in 1..MAX_MONTHS && it.amount in 1..MAX_AMOUNT && it.interval in 1..12)
            require(it.end.year in Jalali.YEARS)
            sum = Math.addExact(sum, it.total)
            entries += it.count
            require(entries <= 200_000) { "Too many scheduled entries" }
        }
        val planIds = plans.map { it.id }.toSet()
        payments.forEach {
            checkId(it.id)
            it.date.checkValid()
            require(it.planId in planIds && it.note.length <= 4000 && it.amount > 0)
        }
        require(accounts().all { it.balance >= 0 }) { "Payments exceed the plan total" }
        return this
    }
}

data class Offer(val deposit: Long, val rent: Long)

/** A share of zero means full deposit. Round only the final amounts to whole tomans. */
fun convert(input: Long, fromDeposit: Boolean, rentPercent: Int, base: Long, rent: Long): Offer {
    require(input in 0..MAX_AMOUNT && base in 1..MAX_AMOUNT && rent in 1..MAX_AMOUNT && rentPercent in 0..100)
    fun part(percent: Int, multiplier: Long, divisor: Long): Long {
        val n = input.toBigDecimal() * percent.toBigDecimal() * multiplier.toBigDecimal()
        return n.divide(divisor.toBigDecimal() * 100.toBigDecimal(), 0, RoundingMode.HALF_UP).longValueExact()
    }
    return if (fromDeposit) Offer(part(100 - rentPercent, 1, 1), part(rentPercent, rent, base))
    else Offer(part(100 - rentPercent, base, rent), part(rentPercent, 1, 1))
}

fun internationalNumber(number: String): String {
    val digits = number.filter(Char::isDigit).map { it.digitToInt() }.joinToString("")
    return when {
        digits.startsWith("00") -> digits.drop(2)
        digits.startsWith("0") -> "98" + digits.drop(1)
        digits.length == 10 && digits.startsWith("9") -> "98$digits"
        else -> digits
    }
}
