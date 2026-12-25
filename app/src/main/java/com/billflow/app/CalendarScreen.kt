package com.billflow.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MonthBar(date: Jalali, select: (Jalali) -> Unit, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = { select(date.atMonth(-1)) }, enabled = date.key > Jalali.YEARS.first * 12) {
            Icon(Icons.Rounded.ChevronLeft, "Previous month")
        }
        Row(Modifier.clip(CircleShape).clickable(onClick = choose).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = Teal, modifier = Modifier.size(19.dp))
            Text(date.heading, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Rounded.ExpandMore, "Choose date", tint = Muted, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { select(date.atMonth(1)) }, enabled = date.key < Jalali.YEARS.last * 12 + 11) {
            Icon(Icons.Rounded.ChevronRight, "Next month")
        }
    }
}

@Composable
fun MonthGrid(selected: Jalali, entries: List<Due>, select: (Jalali) -> Unit) {
    val first = selected.copy(day = 1)
    val offset = (first.toCivil().dayOfWeek.value + 1) % 7
    val today = Jalali.today()
    val dates = remember(first) { (1..first.length).map { first.copy(day = it) } }
    val occasions = remember(first) { dates.filter { Occasions.forDate(it) != null }.toSet() }
    Row(Modifier.fillMaxWidth()) {
        listOf("Sa", "Su", "Mo", "Tu", "We", "Th", "Fr").forEach {
            Text(it, Modifier.weight(1f), color = if (it == "Fr") Coral else Muted, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
    repeat((offset + first.length + 6) / 7) { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { i ->
                val d = dates.getOrNull(week * 7 + i - offset)
                if (d == null) Spacer(Modifier.weight(1f)) else {
                    val on = selected == d
                    val dues = entries.filter { it.date == d && !it.settled }
                    val bg = when { on -> Teal; d == today -> Mint; else -> Color.Transparent }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(bg)
                        .clickable { select(d) }.height(44.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Text(d.day.toString(), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                            color = when { on -> Color.White; i == 6 -> Coral; else -> Ink })
                        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (d in occasions) Dot(if (on) Color(0xFFFFCF84) else Color(0xFFD98615))
                            if (dues.any { it.plan.incoming }) Dot(if (on) Mint else Teal)
                            if (dues.any { !it.plan.incoming }) Dot(if (on) Peach else Coral)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(5.dp).background(color, CircleShape))
}

@Composable
fun DatePicker(initial: Jalali, dismiss: () -> Unit, select: (Jalali) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial.numeric) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val current = Jalali.parse(value)
    val chosen = current ?: initial
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 468.dp).fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(26.dp)) {
            Column(Modifier.padding(16.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    Heading("Jalali date", "Today") { value = Jalali.today().numeric; mode = 0 }
                    Field("Year / month / day", value, limit = 10) { value = it }
                    if (current == null) Hint("Use a date like 1404/06/23 (years 1250–1599).", color = Coral)
                    Spacer(Modifier.height(12.dp))
                    Options(listOf("Calendar", "Occasions", "Month & year"), mode) { mode = it }
                    MonthBar(chosen, { value = it.numeric }, { mode = if (mode == 2) 0 else 2 })
                    when (mode) {
                        0 -> {
                            MonthGrid(chosen, emptyList()) { value = it.numeric }
                            Occasions.forDate(chosen)?.let { Hint(it, color = Teal) }
                        }
                        1 -> {
                            Hint("Iranian occasions in ${chosen.year}. Lunar dates are estimates.")
                            val days = remember(chosen.year) { Occasions.inYear(chosen.year) }
                            days.forEach { (date, title) ->
                                Row(Modifier.fillMaxWidth().clickable { value = date.numeric; mode = 0 }.padding(10.dp)) {
                                    Text(title, Modifier.weight(1f), fontSize = 14.sp)
                                    Hint("${date.day} ${date.monthName}", color = Teal)
                                }
                            }
                        }
                        else -> {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly) {
                                IconButton(onClick = { value = chosen.atMonth(-12).numeric },
                                    enabled = chosen.year > Jalali.YEARS.first) { Icon(Icons.Rounded.Remove, "Previous year") }
                                Text(chosen.year.toString(), fontSize = 20.sp)
                                IconButton(onClick = { value = chosen.atMonth(12).numeric },
                                    enabled = chosen.year < Jalali.YEARS.last) { Icon(Icons.Rounded.Add, "Next year") }
                            }
                            Jalali.months.chunked(2).forEachIndexed { i, pair ->
                                Row { pair.forEachIndexed { j, name ->
                                    TextButton(modifier = Modifier.weight(1f), onClick = {
                                        value = chosen.atMonth(2 * i + j + 1 - chosen.month).numeric
                                        mode = 0
                                    }) { Text(name) }
                                } }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = dismiss) { Text("Cancel") }
                    Button(onClick = { current?.let(select) }, enabled = current != null) { Text("Use date") }
                }
            }
        }
    }
}

@Composable
fun DateField(title: String, date: Jalali, change: (Jalali) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    ActionRow(Icons.Rounded.CalendarMonth, title, "${date.label}  •  ${date.numeric}") { picking = true }
    if (picking) DatePicker(date, { picking = false }) { change(it); picking = false }
}

@Composable
fun CalendarScreen(vm: FlowModel) {
    var picking by remember { mutableStateOf(false) }
    val date = vm.selected
    val month = vm.dues.filter { it.date.key == date.key }
    val day = month.filter { it.date == date }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Color.White).padding(10.dp)) {
                MonthBar(date, { vm.selected = it }, { picking = true })
                MonthGrid(date, month) { vm.selected = it }
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    Dot(Teal); Hint("Collect"); Dot(Coral); Hint("Pay"); Dot(Color(0xFFD98615)); Hint("Occasion")
                }
            }
        }
        item {
            Heading(date.label, "Today") { vm.selected = vm.today }
            Hint(date.toCivil().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)))
            Occasions.forDate(date)?.let { Text(it, color = Teal, fontWeight = FontWeight.SemiBold) }
        }
        items(day) { DueRow(vm, it) }
        item {
            if (day.isEmpty()) Hint("No bills due on this date.")
            TextButton(onClick = { vm.add(Kind.OTHER, date = date) }) {
                Icon(Icons.Rounded.Add, null); Text("Add for ${date.day} ${date.monthName}")
            }
        }
    }
    if (picking) DatePicker(date, { picking = false }) { vm.selected = it; picking = false }
}
