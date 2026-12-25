package com.billflow.app

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.Locale

/** Solar Hijri civil dates. Financial recurrences always retain the original day. */
data class Jalali(val year: Int, val month: Int, val day: Int) : Comparable<Jalali> {
    init { checkValid() }

    fun checkValid() {
        require(year in YEARS && month in 1..12 && day in 1..length) { "Invalid Jalali date" }
    }
    val length: Int get() = when {
        month <= 6 -> 31
        month < 12 || isLeap(year) -> 30
        else -> 29
    }
    val key get() = year * 12 + month - 1
    val monthName get() = months[month - 1]
    val heading get() = "$monthName $year"
    val label get() = "$day $heading"
    val numeric get() = String.format(Locale.US, "%04d/%02d/%02d", year, month, day)
    override fun compareTo(other: Jalali) = compareValuesBy(this, other, Jalali::key, Jalali::day)
    fun atMonth(offset: Int): Jalali {
        val dest = key + offset
        val first = Jalali(dest / 12, dest % 12 + 1, 1)
        return first.copy(day = day.coerceAtMost(first.length))
    }
    fun toCivil(): LocalDate = LocalDate.ofEpochDay(starts[year - YEARS.first] +
        (month - 1) * 30 + minOf(month - 1, 6) + day - 1)

    companion object {
        val YEARS = 1250..1599
        val months = listOf("Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
            "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand")

        // In this span of Borkowski's break table the 33-year pattern starts at AP 1210.
        fun isLeap(year: Int) = (year - 1210) % 33 % 4 == 0 && (year - 1210) % 33 != 32

        private val starts = LongArray(YEARS.count()).apply {
            val anchor = 1399 - YEARS.first
            this[anchor] = LocalDate.of(2020, 3, 20).toEpochDay()
            fun days(y: Int) = if (isLeap(y)) 366L else 365L
            for (i in anchor + 1..lastIndex) this[i] = this[i - 1] + days(YEARS.first + i - 1)
            for (i in anchor - 1 downTo 0) this[i] = this[i + 1] - days(YEARS.first + i)
        }
        fun today() = fromCivil(LocalDate.now())
        fun fromCivil(date: LocalDate): Jalali {
            val epoch = date.toEpochDay()
            val found = starts.binarySearch(epoch)
            val index = if (found >= 0) found else -found - 2
            require(index >= 0)
            val days = (epoch - starts[index]).toInt()
            return if (days < 186) Jalali(YEARS.first + index, days / 31 + 1, days % 31 + 1)
            else Jalali(YEARS.first + index, 7 + (days - 186) / 30, (days - 186) % 30 + 1)
        }
        fun parse(text: String): Jalali? = runCatching {
            val fields = text.trim().split('/', '-')
            require(fields.size == 3)
            Jalali(fields[0].toInt(), fields[1].toInt(), fields[2].toInt())
        }.getOrNull()
    }
}

object Occasions {
    val fixed = linkedMapOf(
        101 to "Nowruz", 102 to "Nowruz holiday", 103 to "Nowruz holiday", 104 to "Nowruz holiday",
        112 to "Islamic Republic Day", 113 to "Nature Day (Sizdah Bedar)",
        212 to "Teachers’ Day", 225 to "Ferdowsi Day", 228 to "Khayyam Day",
        314 to "Anniversary of Imam Khomeini’s passing", 315 to "Khordad uprising",
        413 to "Tirgan", 604 to "Employees’ Day", 716 to "Mehregan", 720 to "Hafez Day",
        813 to "School Students’ Day", 916 to "University Students’ Day", 930 to "Yalda Night",
        1110 to "Sadeh", 1122 to "Revolution Day", 1215 to "Tree Planting Day",
        1229 to "Oil Nationalization Day"
    )
    private val lunar = mapOf(109 to "Tasu’a", 110 to "Ashura", 220 to "Arbaeen",
        317 to "Prophet Muhammad’s birthday", 713 to "Father’s Day", 727 to "Mab’ath",
        815 to "Mid-Sha’ban", 901 to "Beginning of Ramadan", 921 to "Martyrdom of Imam Ali",
        1001 to "Eid al-Fitr", 1210 to "Eid al-Adha", 1218 to "Eid al-Ghadir")
    fun forDate(d: Jalali): String? {
        val solar = fixed[d.month * 100 + d.day]
        // Umm al-Qura dates can differ from local Iranian moon sightings.
        val islamic = runCatching {
            val h = HijrahDate.from(d.toCivil())
            lunar[h[ChronoField.MONTH_OF_YEAR] * 100 + h[ChronoField.DAY_OF_MONTH]]
        }.getOrNull()
        return listOfNotNull(solar, islamic?.let { "$it (estimated)" })
            .joinToString(" • ").ifBlank { null }
    }

    fun inYear(year: Int): List<Pair<Jalali, String>> = buildList {
        val first = Jalali(year, 1, 1)
        repeat(12) {
            val m = first.atMonth(it)
            for (i in 1..m.length) {
                val d = m.copy(day = i)
                forDate(d)?.let { text -> add(d to text) }
            }
        }
    }
}
