package com.billflow.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LedgerTest {
    private val tenant = Person(name = "Hassan Rezaei", alias = "Unit 3", phones = listOf("09121234567"))
    private val rent = Plan(personId = tenant.id, title = "Unit rent", kind = Kind.RENT, incoming = true,
        amount = 25_000_000L, start = Jalali(1403, 12, 25), count = 12)
    private val book = Book(people = listOf(tenant), plans = listOf(rent))
    private fun pay(amount: Long, month: Int, specific: Int? = null) =
        Payment(planId = rent.id, amount = amount, date = rent.due(month), target = specific)

    @Test fun carryForward() {
        val partial = book.record(pay(20_000_000, 0))
        assertEquals(5_000_000L, partial.account(rent).next!!.left)
        val later = partial.record(pay(30_000_000, 1)).checked()
        val a = later.account(rent)
        assertTrue(a.dues.take(2).all { it.settled })
        assertEquals(Jalali(1404, 2, 25), a.next!!.date)
        assertEquals(250_000_000L, a.balance)
        assertNull(later.record(pay(a.balance, 2)).account(rent).next)
    }

    @Test fun specificAndEarlyPayment() {
        val b = book.record(pay(25_000_000, 0, 3)).record(pay(60_000_000, 1))
        assertEquals(listOf(0L, 0L, 15_000_000L, 0L), b.account(rent).dues.take(4).map { it.left })
        assertThrows(IllegalArgumentException::class.java) { b.record(pay(300_000_000L, 2)) }
        assertThrows(IllegalArgumentException::class.java) { b.record(pay(25_000_000L, 2, 2)) }
    }

    @Test fun jalaliBoundaries() {
        listOf(1399 to "2020-03-20", 1400 to "2021-03-21", 1402 to "2023-03-21",
            1403 to "2024-03-20", 1404 to "2025-03-21", 1405 to "2026-03-21",
            1406 to "2027-03-21", 1407 to "2028-03-20", 1408 to "2029-03-20").forEach { (y, date) ->
            assertEquals(LocalDate.parse(date), Jalali(y, 1, 1).toCivil())
        }
        assertEquals(30, Jalali(1403, 6, 31).atMonth(6).day)
        assertEquals(29, Jalali(1404, 6, 31).atMonth(6).day)
        assertEquals(31, Jalali(1404, 6, 31).atMonth(7).day)
        assertNull(Jalali.parse("1404/12/30"))
        assertEquals(Jalali(1403, 12, 30), Jalali.parse("۱۴۰۳/۱۲/۳۰"))
        assertTrue(Occasions.forDate(Jalali(1404, 1, 1))!!.contains("Nowruz"))
        var prev: LocalDate? = null
        for (y in Jalali.YEARS) for (m in 1..12) for (d in 1..Jalali(y, m, 1).length) {
            val value = Jalali(y, m, d)
            val civil = value.toCivil()
            if (prev != null) assertEquals(prev.plusDays(1), civil)
            assertEquals(value, Jalali.fromCivil(civil))
            prev = civil
        }
    }

    @Test fun chargeSplitAndPrompt() {
        val b = book.copy(people = book.people + Person(name = "Unit 2"))
        val date = Jalali(1403, 12, 30)
        assertTrue(b.needsCharge(date))
        assertFalse(b.needsCharge(date.copy(day = 29)))
        val c = b.charge(b.people.map { it.id }, 31L, date, "Water", true, true).checked()
        assertFalse(c.needsCharge(date))
        assertEquals(listOf(16L, 15L), c.plans.drop(1).map { it.amount })
        assertEquals(62L, b.charge(b.people.map { it.id }, 31L, date, "Gas", true, false)
            .plans.drop(1).sumOf { it.amount })
    }

    @Test fun conversion() {
        assertEquals(Offer(0, 30_000_000), convert(1_000_000_000, true, 100, 100_000_000, 3_000_000))
        assertEquals(Offer(1_000_000_000, 0), convert(30_000_000, false, 0, 100_000_000, 3_000_000))
        assertEquals(Offer(500_000_000, 15_000_000), convert(30_000_000, false, 50, 100_000_000, 3_000_000))
        assertEquals(Offer(25_000_000, 3_000_000), convert(100_000_000, true, 75, 100_000_000, 4_000_000))
    }

    @Test fun restore() {
        val original = book.record(pay(25_000_000, 0, 0))
        for (key in listOf("", "my test password")) {
            val raw = Files.export(original, key)
            assertEquals(original, Files.restore(raw.inputStream(), key))
            assertThrows(Exception::class.java) { Files.restore(raw.copyOf(raw.size - 2).inputStream(), key) }
        }
        val invalid = book.copy(people = emptyList())
        assertThrows(Exception::class.java) { Files.decode(Files.encode(invalid)) }
        assertThrows(Exception::class.java) { Files.decode("{}".toByteArray()) }
    }

    @Test fun normalizePhones() {
        assertEquals("989121234567", internationalNumber("۰۹۱۲ ۱۲۳ ۴۵۶۷"))
        assertEquals("44201234", internationalNumber("00 44 20 1234"))
    }

    @Test fun eachContactHasIndependentCashAndDueBalances() {
        val date = rent.start
        val second = Person(name = "Someone else")
        val debit = rent.copy(id = uid(), incoming = false, amount = 15_000_000)
        val other = rent.copy(id = uid(), personId = second.id)
        val entries = book.copy(people = listOf(tenant, second), plans = listOf(rent, debit, other))
            .record(pay(20_000_000, 0))
            .record(Payment(planId = debit.id, amount = 7_000_000, date = date))
            .record(Payment(planId = other.id, amount = 1_000_000, date = date))
        val account = entries.accounts().contactBalance(tenant.id, date)
        assertEquals(13_000_000L, account.netPaid)
        assertEquals(-3_000_000L, account.netDue)
        assertEquals(DirectionTotals(20_000_000L, 5_000_000L), account.incoming)
        assertEquals(DirectionTotals(7_000_000L, 8_000_000L), account.outgoing)
        assertEquals(24_000_000L, entries.accounts().contactBalance(second.id, date).netDue)
        assertEquals(7_000_000L, entries.accounts().contactBalance(tenant.id, date.atMonth(1)).netDue)
        assertEquals(0L, entries.accounts().contactBalance(tenant.id, date.atMonth(-1)).netPaid)
    }

    @Test fun laterPaymentDoesNotEraseAnEarlierBalance() {
        val history = book.record(Payment(planId = rent.id, amount = 5_000_000, date = rent.start.atMonth(1)))
        val firstMonth = history.accounts().contactBalance(tenant.id, rent.start)
        assertEquals(DirectionTotals(0, rent.amount), firstMonth.incoming)
        assertEquals(DirectionTotals(5_000_000L, 2 * rent.amount - 5_000_000L),
            history.accounts().contactBalance(tenant.id, rent.start.atMonth(1)).incoming)
    }
}
