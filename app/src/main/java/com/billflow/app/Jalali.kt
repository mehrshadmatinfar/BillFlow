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
    val heading get() = "$monthName $year".localDigits()
    val label get() = "$day $heading".localDigits()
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
        val months get() = if (Display.persian) persianMonths else englishMonths
        private val persianMonths = listOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")
        private val englishMonths = listOf("Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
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
    private class Event(val english: String, val persian: String) {
        val title get() = if (Display.persian) persian else english
    }

    private val fixed = linkedMapOf(
        101 to Event("Nowruz", "نوروز"), 102 to Event("Nowruz holiday", "تعطیلات نوروز"), 103 to Event("Nowruz holiday", "تعطیلات نوروز"), 104 to Event("Nowruz holiday", "تعطیلات نوروز"),
        112 to Event("Islamic Republic Day", "روز جمهوری اسلامی"), 113 to Event("Nature Day (Sizdah Bedar)", "روز طبیعت (سیزده‌به‌در)"),
        212 to Event("Teachers’ Day", "روز معلم"), 225 to Event("Ferdowsi Day", "روز فردوسی"), 228 to Event("Khayyam Day", "روز خیام"),
        314 to Event("Anniversary of Imam Khomeini’s passing", "رحلت امام خمینی"), 315 to Event("Khordad uprising", "قیام ۱۵ خرداد"),
        413 to Event("Tirgan", "تیرگان"), 604 to Event("Employees’ Day", "روز کارمند"), 716 to Event("Mehregan", "مهرگان"), 720 to Event("Hafez Day", "روز حافظ"),
        813 to Event("School Students’ Day", "روز دانش‌آموز"), 916 to Event("University Students’ Day", "روز دانشجو"), 930 to Event("Yalda Night", "شب یلدا"),
        1110 to Event("Sadeh", "جشن سده"), 1122 to Event("Revolution Day", "پیروزی انقلاب اسلامی"), 1215 to Event("Tree Planting Day", "روز درختکاری"),
        1229 to Event("Oil Nationalization Day", "ملی شدن صنعت نفت")
    )
    private val lunar = mapOf(109 to Event("Tasu’a", "تاسوعا"), 110 to Event("Ashura", "عاشورا"), 220 to Event("Arbaeen", "اربعین"),
        317 to Event("Prophet Muhammad’s birthday", "میلاد پیامبر اسلام"), 713 to Event("Father’s Day", "روز پدر"), 727 to Event("Mab’ath", "مبعث"),
        815 to Event("Mid-Sha’ban", "نیمهٔ شعبان"), 901 to Event("Beginning of Ramadan", "آغاز ماه رمضان"), 921 to Event("Martyrdom of Imam Ali", "شهادت امام علی"),
        1001 to Event("Eid al-Fitr", "عید فطر"), 1210 to Event("Eid al-Adha", "عید قربان"), 1218 to Event("Eid al-Ghadir", "عید غدیر"))
    fun forDate(d: Jalali): String? {
        val solar = fixed[d.month * 100 + d.day]?.title
        // Umm al-Qura dates can differ from local Iranian moon sightings.
        val islamic = runCatching {
            val h = HijrahDate.from(d.toCivil())
            lunar[h[ChronoField.MONTH_OF_YEAR] * 100 + h[ChronoField.DAY_OF_MONTH]]?.title
        }.getOrNull()
        return listOfNotNull(solar, islamic?.let { if (Display.persian) "$it (تقریبی)" else "$it (estimated)" })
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
