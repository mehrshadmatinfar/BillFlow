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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.style.TextAlign

@Composable
fun Home(vm: FlowModel) {
    val month = vm.selected
    val current = vm.dues.filter { it.date.key == month.key }
    val overdue = vm.dues.filter { it.date.key < month.key && it.date < vm.today && !it.settled }
    val open = current.filterNot { it.settled }
    val thisMonth = month.key == vm.today.key
    val planMap = vm.book.plans.associateBy { it.id }
    val net = vm.book.payments.filter { it.date.key == month.key }.sumOf {
        if (planMap.getValue(it.planId).incoming) it.amount else -it.amount
    }
    var choose by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 24.dp)) {
        item {
            MonthBar(month, { vm.selected = it }, { choose = true })
            Spacer(Modifier.height(8.dp))
            Summary(vm, net, open.filter { it.plan.incoming }.sumOf { it.left },
                open.filterNot { it.plan.incoming }.sumOf { it.left })
        }
        item {
            if (!thisMonth) TextButton(onClick = { vm.selected = vm.today }) { Text("Back to this month") }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Quick("Rent", Icons.Rounded.House, Mint, Teal) { vm.add(Kind.RENT, date = month) }
                Quick("Installment", Icons.Rounded.AccountBalance, Lilac, Violet) { vm.add(Kind.LOAN, date = month) }
                Quick("Charges", Icons.Rounded.Apartment, Peach, Coral) { vm.push(Screen(Page.CHARGES, date = month)) }
                Quick("Payment", Icons.Rounded.Payments, Sky, Blue) { vm.push(Screen(Page.PAY)) }
            }
        }
        if (thisMonth && vm.book.needsCharge(vm.today)) item {
            Panel {
                Text("Set this month’s charges", fontWeight = FontWeight.Bold)
                Hint("It’s the last day of ${month.monthName}. Choose an amount and the residents who owe it.")
                Row {
                    TextButton(onClick = { vm.push(Screen(Page.CHARGES)) }) { Text("Add charges") }
                    TextButton(onClick = { vm.save(vm.book.copy(handledMonth = month.key)) }) { Text("Skip month") }
                }
            }
        }
        if (overdue.isNotEmpty() && thisMonth) {
            item { Heading("Earlier unpaid bills", "See all") { vm.show(Page.PLANS) } }
            items(overdue.take(3)) { DueRow(vm, it) }
        }
        item {
            Heading(if (thisMonth) "Due this month" else "Due in ${month.monthName}", "Calendar") {
                vm.show(Page.CALENDAR)
            }
        }
        if (open.isEmpty()) item {
            if (current.isNotEmpty()) Empty(Icons.Rounded.TaskAlt, "Month settled", "All scheduled amounts have been paid.")
            else Welcome(vm, month)
        }
        items(open) { DueRow(vm, it) }
        if (open.size != current.size) {
            item { Heading("Settled") }
            items(current.filter { it.settled }) { DueRow(vm, it) }
        }
    }
    if (choose) DatePicker(month, { choose = false }) { vm.selected = it; choose = false }
}

@Composable
private fun RowScope.Quick(label: String, icon: ImageVector, bg: Color, fg: Color, click: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = click)
        .padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(19.dp)).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Summary(vm: FlowModel, net: Long, collect: Long, pay: Long) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(
        listOf(Color(0xFF073F41), Color(0xFF076C60))))) {
        if (vm.hidden || net.grouped().length <= 12) {
            Skyline(Modifier.align(Alignment.TopEnd).fillMaxWidth(.42f).height(114.dp))
        }
        Column(Modifier.padding(20.dp, 12.dp, 20.dp, 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Net cash flow", color = Color(0xFFCAEBE3), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                IconButton(onClick = { vm.hidden = !vm.hidden }, modifier = Modifier.size(38.dp)) {
                    Icon(if (vm.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        if (vm.hidden) "Show amounts" else "Hide amounts", tint = Mint, modifier = Modifier.size(18.dp))
                }
            }
            val main = if (vm.hidden) "••••" else net.grouped()
            Text(main, fontSize = if (main.length > 14) 23.sp else if (main.length > 10) 28.sp else 36.sp,
                fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = (-0.5).sp)
            Text("Toman  •  Received minus paid", color = Color(0xFFC7E9DE), fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.19f))
            Spacer(Modifier.height(15.dp))
            Row(Modifier.fillMaxWidth()) {
                Metric("To collect", collect, true, vm.hidden)
                Metric("To pay", pay, false, vm.hidden)
            }
        }
    }
}

@Composable
private fun RowScope.Metric(name: String, value: Long, incoming: Boolean, hidden: Boolean) {
    Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(if (incoming) Icons.Rounded.SouthWest else Icons.Rounded.NorthEast, null, Modifier.size(17.dp),
                tint = if (incoming) Color(0xFF90F5CE) else Color(0xFFFFC69B))
            Text(name, fontSize = 13.sp, color = Color(0xFFDAF0EC))
        }
        Spacer(Modifier.height(4.dp))
        val text = if (hidden) "••••" else value.grouped()
        Text(text, fontSize = if (text.length > 13) 13.sp else 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** Layered apartment skyline drawn at the density of the device. */
@Composable
private fun Skyline(modifier: Modifier) {
    Canvas(modifier) {
        withTransform({ scale(size.width / 168f, size.height / 121f, Offset.Zero) }) {
            val sky = Color(0xFF82DDC0)
            for (r in listOf(50f, 64f, 78f)) drawCircle(sky.copy(.15f), r, Offset(111f, 87f), style = Stroke(.7f))
            drawCircle(Color(0xFFFFD998), 13f, Offset(127f, 38f))
            fun block(x: Float, y: Float, w: Float, color: Color, rows: Int, cols: Int) {
                drawRect(color, Offset(x, y), Size(w, 121f - y))
                drawRect(Color(0xFF063E42).copy(.38f), Offset(x + w * .72f, y), Size(w * .28f, 121f - y))
                for (i in 0 until rows) for (j in 0 until cols) {
                    drawRect(if ((i + j) % 4 == 0) Color(0xFFFFE6AC) else Color(0xFF0B5554).copy(.62f),
                        Offset(x + 4f + 7f * j, y + 6f + 11f * i), Size(3.6f, 6f))
                }
            }
            block(55f, 73f, 29f, Color(0xFF318D7F), 4, 2)
            block(136f, 63f, 41f, Color(0xFF318E80), 5, 3)
            block(82f, 45f, 38f, Color(0xFF6AC0A6), 7, 3)
            drawRect(Color(0xFF94D8BC), Offset(79f, 42f), Size(44f, 4f))
            drawRect(Color(0xFF6AC0A6), Offset(88f, 35f), Size(16f, 7f))
            block(110f, 83f, 42f, Color(0xFF98D7BA), 3, 3)
            val roof = Path().apply { moveTo(105f, 84f); lineTo(126f, 67f); lineTo(143f, 67f)
                lineTo(157f, 84f); close() }
            drawPath(roof, Color(0xFF053F42))
            for (x in listOf(48f, 67f, 156f)) {
                drawOval(Color(0xFF0B4B47), Offset(x - 9f, 90f), Size(18f, 32f))
                drawLine(sky.copy(.45f), Offset(x, 101f), Offset(x, 121f), 1f)
            }

        }
    }
}

@Composable
private fun Welcome(vm: FlowModel, month: Jalali) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White)
        .padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(106.dp, 70.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawOval(Mint, Offset(size.width * .15f, size.height * .05f), Size(size.width * .7f, size.height * .9f))
                drawCircle(Color(0xFFFFBA78), 4.dp.toPx(), Offset(size.width * .12f, size.height * .24f))
                drawCircle(Color(0xFF91BDFF), 3.dp.toPx(), Offset(size.width * .94f, size.height * .6f))
            }
            Icon(Icons.Rounded.EventAvailable, null, Modifier.size(43.dp), tint = Teal)
        }
        Text("No bills scheduled", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
        Text("Add a rent, installment or one-time bill\nto see its due date here.", textAlign = TextAlign.Center,
            color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(2.dp))
        FilledTonalButton(onClick = { vm.add(Kind.OTHER, date = month) }) {
            Icon(Icons.Rounded.Add, null, Modifier.size(19.dp))
            Text("  Create a plan", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun DueRow(vm: FlowModel, due: Due) {
    val p = due.plan
    val person = vm.people.getValue(p.personId)
    val color = if (due.settled) Muted else if (p.incoming) Teal else Coral
    val status = when {
        due.settled -> "Settled"
        due.date < vm.today -> "Overdue"
        due.date == vm.today -> "Today"
        due.paid > 0 -> "Partial"
        else -> if (p.incoming) "Collect" else "Pay"
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
        .clickable { vm.push(Screen(Page.PLAN, p.id, target = due.index)) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(person)
        Column(Modifier.weight(1f)) {
            Text(p.title, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint(person.display)
            Hint(due.date.label)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 146.dp)) {
            Text(if (vm.hidden) "••••" else (if (p.incoming) "+" else "−") +
                (if (due.settled) p.amount else due.left).grouped(), fontWeight = FontWeight.Bold, color = color)
            Hint(status, color = if (status == "Overdue") Coral else Muted)
        }
    }
}
