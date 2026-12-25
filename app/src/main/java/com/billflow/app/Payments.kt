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

@Composable
fun Pay(vm: FlowModel, s: Screen) {
    var id by rememberSaveable { mutableStateOf(s.id) }
    var amount by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(vm.today.numeric) }
    var note by rememberSaveable { mutableStateOf("") }
    val a = vm.accounts.find { it.plan.id == id }
    if (a == null) {
        var search by rememberSaveable { mutableStateOf("") }
        val choices = vm.accounts.filter { account ->
            val p = account.plan
            val who = vm.people.getValue(p.personId)
            account.balance > 0 && (s.person.isBlank() || p.personId == s.person) &&
                "${who.display} ${who.name} ${p.title}".contains(search, true)
        }.sortedBy { it.next?.date }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Heading("Choose an open plan")
                Field("Search plans or contacts", search) { search = it }
            }
            if (choices.isEmpty()) item {
                Empty(Icons.Rounded.Payments, "No open plans found",
                    "For a separate payment, create a one-time entry and mark it paid.", "Add entry") {
                    vm.back()
                    vm.add(Kind.OTHER, s.person)
                }
            }
            items(choices) { account -> PlanRow(vm, account) { id = account.plan.id } }
        }
        return
    }
    val p = a.plan
    val day = Jalali.parse(date)!!
    val value = amount.toLongOrNull() ?: 0L
    val next = a.next ?: return
    Form {
        Panel {
            Heading(p.title, if (s.id.isBlank()) "Change" else null) { id = ""; amount = "" }
            Hint(vm.people.getValue(p.personId).display)
            Text("Remaining   ${a.balance.money()}", fontSize = 18.sp, color = Teal, fontWeight = FontWeight.Bold)
            Hint("Oldest open due date   •   ${next.date.label}")
            MoneyField(if (p.incoming) "Amount received (toman)" else "Amount paid (toman)", amount) { amount = it }
            if (value > a.balance) Hint("Enter at most ${a.balance.money()}.", color = Coral)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { amount = next.left.toString() }, label = { Text("Next due") })
                AssistChip(onClick = { amount = a.balance.toString() }, label = { Text("Full balance") })
            }
            if (value in 1..a.balance) {
                val complete = a.dues.filter { !it.settled }.runningFold(0L) { total, d -> total + d.left }
                    .count { it in 1..value }
                Hint("After this payment   •   ${(a.balance - value).money()} left")
                if (complete > 0) Hint("Fully covers $complete open payment(s).")
            }
            Hint("Payments cover the oldest unpaid amount first. Extra money goes toward later dates.")
            DateField("Payment date", day) { date = it.numeric }
            if (day > vm.today) Hint("Choose today or an earlier date.", color = Coral)
            Field("Notes or reference (optional)", note, limit = 4000) { note = it }
        }
        Primary("Save payment", value in 1..a.balance && day <= vm.today && !vm.busy) {
            val record = Payment(planId = id, amount = value, date = day, note = note.trim())
            vm.save(vm.book.record(record)) {
                vm.back()
                vm.message("Payment recorded")
            }
        }
    }
}

@Composable
fun History(vm: FlowModel, s: Screen) {
    val plans = vm.book.plans.associateBy { it.id }
    var search by rememberSaveable { mutableStateOf("") }
    val payments = vm.book.payments.filter {
        val p = plans.getValue(it.planId)
        val who = vm.people.getValue(p.personId)
        (s.person.isBlank() || p.personId == s.person) &&
            "${who.name} ${who.alias} ${p.title} ${it.note} ${it.date.heading}".contains(search, true)
    }.reversed().sortedByDescending { it.date }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 8.dp, 18.dp, 30.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Field("Search payments", search) { search = it } }
        if (payments.isEmpty()) item {
            Empty(Icons.Rounded.History, "No payments here", "Recorded payments and settlements appear here.")
        }
        items(payments, key = { it.id }) { PaymentRow(vm, it, plans.getValue(it.planId)) }
    }
}

@Composable
fun PaymentRow(vm: FlowModel, pay: Payment, p: Plan) {
    var reverse by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
        .clickable(enabled = vm.screen.page != Page.PLAN) { vm.push(Screen(Page.PLAN, p.id)) }
        .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${p.title}  •  ${vm.people.getValue(p.personId).display}", fontWeight = FontWeight.SemiBold)
            Text((if (p.incoming) "Received   " else "Paid   ") + vm.amount(pay.amount),
                color = if (p.incoming) Teal else Coral)
            Hint(pay.date.label)
            if (pay.note.isNotBlank()) Hint(pay.note)
        }
        IconButton(onClick = { reverse = true }) { Icon(Icons.Rounded.Restore, "Undo payment", tint = Muted) }
    }
    if (reverse) Confirm("Undo payment?", "Remove ${pay.amount.money()} and recalculate the remaining balance?",
        "Undo", { reverse = false }) {
        vm.save(vm.book.copy(payments = vm.book.payments - pay)) { reverse = false }
    }
}

@Composable
fun Charges(vm: FlowModel) {
    var title by rememberSaveable { mutableStateOf("Building charge") }
    var amount by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf((vm.screen.date ?: vm.today).numeric) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var split by rememberSaveable { mutableStateOf(false) }
    var notify by rememberSaveable { mutableStateOf(true) }
    var add by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val people = vm.book.people.filterNot { it.bank }
    val ids = people.map { it.id }
    val value = amount.toLongOrNull() ?: 0L
    val n = selected.size
    val day = Jalali.parse(date)!!
    val total = runCatching { if (split) value else Math.multiplyExact(value, n.toLong()) }.getOrNull()
    val valid = n > 0 && value >= (if (split) n.toLong() else 1L) && title.isNotBlank() && total != null
    val existing = vm.book.plans.count {
        it.kind == Kind.CHARGE && it.personId in selected && it.start.key == day.key
    }
    Form {
        Panel {
            Field("Charge name", title) { title = it }
            Options(listOf("Per person", "Split total"), if (split) 1 else 0) { split = it == 1 }
            MoneyField(if (split) "Total (toman)" else "Each person (toman)", amount) { amount = it }
            DateField("Due date", day) { date = it.numeric }
            Toggle("Remind me on the due date", notify) { notify = it }
        }
        Panel {
            Heading("Residents ($n)", if (n == people.size && n > 0) "Clear" else "Select all") {
                selected = if (n == people.size) emptyList() else ids
            }
            if (people.isEmpty()) Hint("Add people to assign their share of this bill.")
            people.forEach { p ->
                val on = p.id in selected
                fun toggle() { selected = if (on) selected - p.id else selected + p.id }
                Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(p.display, fontWeight = FontWeight.Medium)
                        if (on) {
                            val share = if (!split) value else value / n + if (selected.indexOf(p.id) < value % n) 1 else 0
                            Hint(share.money(), color = Teal)
                        } else Hint(p.description)
                    }
                    Checkbox(on, { toggle() })
                }
            }
            TextButton(onClick = { add = true }) { Text("+ New contact") }
        }
        if (valid) Text("Total   ${total!!.money()}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (existing > 0) Hint("$existing other charge(s) already exist for these residents this month.", color = Coral)
        Primary("Apply charges", valid && !vm.busy) { confirm = true }
    }
    if (add) PersonDialog(vm, null, { add = false }) {
        if (!it.bank) selected = selected + it.id
        add = false
    }
    if (confirm) Confirm("Add charges?", "Create $n individual bills totaling ${total!!.money()} due ${day.label}?",
        "Apply", { confirm = false }) {
        vm.save(vm.book.charge(selected, value, day, title.trim(), notify, split)) {
            vm.selected = day
            vm.back()
            vm.message("Added $n charges")
        }
    }
}
