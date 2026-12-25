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
            (s.incoming == null || p.incoming == s.incoming) &&
                "${who.display} ${who.name} ${p.title}".contains(search, true)
        }.sortedBy { it.next?.date }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Heading(word(R.string.open_plan))
                Field(word(R.string.search_plans), search) { search = it }
            }
            if (choices.isEmpty()) item {
                Empty(Icons.Rounded.Payments, word(R.string.no_open),
                    word(R.string.separate_hint), word(R.string.add_entry)) {
                    vm.back()
                    vm.add(Kind.OTHER, s.person, incoming = s.incoming)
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
            Heading(p.title, if (s.id.isBlank()) word(R.string.change) else null) { id = ""; amount = "" }
            Hint(vm.people.getValue(p.personId).display)
            Text(word(R.string.remaining, a.balance.money()), fontSize = 18.sp, color = Accent, fontWeight = FontWeight.Bold)
            Hint(word(R.string.oldest, next.date.label))
            MoneyField(if (p.incoming) word(R.string.amount_received) else word(R.string.amount_paid), amount) { amount = it }
            if (value > a.balance) Hint(word(R.string.maximum_amount, a.balance.money()), color = Coral)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { amount = next.left.toString() }, label = { Text(word(R.string.next_due)) })
                AssistChip(onClick = { amount = a.balance.toString() }, label = { Text(word(R.string.full_balance)) })
            }
            if (value in 1..a.balance) {
                val complete = a.dues.filter { !it.settled }.runningFold(0L) { total, d -> total + d.left }
                    .count { it in 1..value }
                Hint(word(R.string.after_payment, (a.balance - value).money()))
                if (complete > 0) Hint(word(R.string.complete_payments, complete))
            }
            Hint(word(R.string.oldest_first))
            DateField(word(R.string.payment_date), day) { date = it.numeric }
            if (day > vm.today) Hint(word(R.string.no_future), color = Coral)
            Field(word(R.string.reference), note, limit = 4000) { note = it }
        }
        Primary(word(R.string.save_payment), value in 1..a.balance && day <= vm.today && !vm.busy) {
            val record = Payment(planId = id, amount = value, date = day, note = note.trim())
            vm.save(vm.book.record(record)) {
                vm.back()
                vm.message(word(R.string.payment_recorded))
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
            (s.incoming == null || p.incoming == s.incoming) &&
            "${who.name} ${who.alias} ${p.title} ${it.note} ${it.date.heading}".contains(search, true)
    }.reversed().sortedByDescending { it.date }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 8.dp, 18.dp, 30.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (s.person.isNotBlank()) item {
            val name = vm.people.getValue(s.person).display
            Heading(name)
            when (s.incoming) {
                true -> Hint(word(R.string.they_paid))
                false -> Hint(word(R.string.i_paid))
                null -> Unit
            }
        }
        item { Field(word(R.string.search_payments), search) { search = it } }
        if (payments.isEmpty()) item {
            Empty(Icons.Rounded.History, word(R.string.empty_payments), word(R.string.payments_hint))
        }
        items(payments, key = { it.id }) { PaymentRow(vm, it, plans.getValue(it.planId)) }
    }
}

@Composable
fun PaymentRow(vm: FlowModel, pay: Payment, p: Plan) {
    var reverse by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper)
        .clickable(enabled = vm.screen.page != Page.PLAN) { vm.push(Screen(Page.PLAN, p.id)) }
        .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${p.title}  •  ${vm.people.getValue(p.personId).display}", fontWeight = FontWeight.SemiBold)
            Text((if (p.incoming) word(R.string.received_cash) else word(R.string.paid_cash)) + vm.amount(pay.amount),
                color = if (p.incoming) Income else Coral)
            Hint(pay.date.label)
            if (pay.note.isNotBlank()) Hint(pay.note)
        }
        IconButton(onClick = { reverse = true }) { Icon(Icons.Rounded.Restore, word(R.string.undo_payment), tint = Muted) }
    }
    if (reverse) Confirm(word(R.string.undo_question), word(R.string.undo_detail, pay.amount.money()),
        word(R.string.undo), { reverse = false }) {
        vm.save(vm.book.copy(payments = vm.book.payments - pay)) { reverse = false }
    }
}

@Composable
fun Charges(vm: FlowModel) {
    var title by rememberSaveable { mutableStateOf(word(R.string.charge)) }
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
            Field(word(R.string.charge_name), title) { title = it }
            Options(listOf(word(R.string.per_person), word(R.string.split_total)), if (split) 1 else 0) { split = it == 1 }
            MoneyField(if (split) word(R.string.charge_total) else word(R.string.each_person), amount) { amount = it }
            DateField(word(R.string.due_date), day) { date = it.numeric }
            Toggle(word(R.string.remind_due), notify) { notify = it }
        }
        Panel {
            Heading(word(R.string.residents, n), if (n == people.size && n > 0) word(R.string.clear_selection) else word(R.string.select_all)) {
                selected = if (n == people.size) emptyList() else ids
            }
            if (people.isEmpty()) Hint(word(R.string.add_residents))
            people.forEach { p ->
                val on = p.id in selected
                fun toggle() { selected = if (on) selected - p.id else selected + p.id }
                Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(p.display, fontWeight = FontWeight.Medium)
                        if (on) {
                            val share = if (!split) value else value / n + if (selected.indexOf(p.id) < value % n) 1 else 0
                            Hint(share.money(), color = Accent)
                        } else Hint(p.description)
                    }
                    Checkbox(on, { toggle() })
                }
            }
            TextButton(onClick = { add = true }) { Text(word(R.string.new_person)) }
        }
        if (valid) Text(word(R.string.total_due, total!!.money()), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (existing > 0) Hint(word(R.string.already_charged, existing), color = Coral)
        Primary(word(R.string.apply_charges), valid && !vm.busy) { confirm = true }
    }
    if (add) PersonDialog(vm, null, { add = false }) {
        if (!it.bank) selected = selected + it.id
        add = false
    }
    if (confirm) Confirm(word(R.string.confirm_charges), word(R.string.batch_detail, n, total!!.money(), day.label),
        word(R.string.apply), { confirm = false }) {
        vm.save(vm.book.charge(selected, value, day, title.trim(), notify, split)) {
            vm.selected = day
            vm.back()
            vm.message(word(R.string.added_charges, n))
        }
    }
}
