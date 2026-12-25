package com.billflow.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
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
import androidx.compose.ui.text.input.KeyboardType

@Composable
fun EditPlan(vm: FlowModel, s: Screen) {
    val old = vm.book.plans.find { it.id == s.id }
    val startKind = old?.kind ?: s.kind
    var person by rememberSaveable { mutableStateOf(old?.personId ?: s.person) }
    var kind by rememberSaveable { mutableStateOf(startKind) }
    var title by rememberSaveable { mutableStateOf(old?.title ?: if (kind == Kind.OTHER) "" else kind.label) }
    var incoming by rememberSaveable { mutableStateOf(old?.incoming ?: (kind != Kind.LOAN)) }
    var amount by rememberSaveable { mutableStateOf(old?.amount?.toString().orEmpty()) }
    var start by rememberSaveable { mutableStateOf((old?.start ?: s.date ?: vm.today).numeric) }
    var repeat by rememberSaveable { mutableStateOf(old?.let { it.count > 1 } ?: (kind != Kind.OTHER)) }
    var count by rememberSaveable { mutableStateOf(old?.count?.takeIf { it > 1 }?.toString() ?: "12") }
    var gap by rememberSaveable { mutableStateOf(old?.interval?.toString() ?: "1") }
    var notify by rememberSaveable { mutableStateOf(old?.remind ?: true) }
    var note by rememberSaveable { mutableStateOf(old?.note.orEmpty()) }
    var settled by rememberSaveable { mutableStateOf(false) }
    val date = Jalali.parse(start)!!
    val n = if (repeat) count.toIntOrNull() ?: 0 else 1
    val interval = if (repeat) gap.toIntOrNull() ?: 0 else 1
    val value = amount.toLongOrNull() ?: 0L
    val end = if (n in 1..MAX_MONTHS && interval in 1..12)
        runCatching { date.atMonth((n - 1) * interval) }.getOrNull() else null
    val linked = old != null && vm.book.payments.any { it.planId == old.id }

    Form {
        Options(listOf("To collect", "To pay"), if (incoming) 0 else 1) { incoming = it == 0 }
        Panel {
            ContactPicker(vm, person) { person = it }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Kind.entries.sortedBy { it == Kind.CHARGE }.forEach { k ->
                    FilterChip(kind == k, onClick = {
                        if (title.isBlank() || title == kind.label) title = k.label.takeIf { k != Kind.OTHER }.orEmpty()
                        kind = k
                        if (old == null) {
                            incoming = k != Kind.LOAN
                            repeat = k == Kind.RENT || k == Kind.LOAN
                        }
                    }, label = { Text(k.label) })
                }
            }
            Field("Title", title) { title = it }
            MoneyField(if (repeat) "Amount per payment (toman)" else "Amount (toman)", amount) { amount = it }
            DateField(if (repeat) "First due date" else "Due date", date) { start = it.numeric }
        }
        Panel {
            Toggle("Repeat", repeat, "Use the same Jalali day each time") { repeat = it }
            if (repeat) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field("Payments", count, KeyboardType.Number, 3, Modifier.weight(1f)) { count = it }
                    Field("Every (months)", gap, KeyboardType.Number, 2, Modifier.weight(1f)) { gap = it }
                }
                if (end != null && n >= 2) {
                    Hint("Last deadline   •   ${end.label}")
                    Text("Total   " + (n * value).money(), color = Teal, fontWeight = FontWeight.SemiBold)
                    if (date.day > 29) Hint("Shorter months use their final day.")
                } else Hint("Enter 2–600 payments, 1–12 months apart, ending by 1599.", color = Coral)
            } else if (old == null) {
                Toggle(if (incoming) "Already received" else "Already paid", settled,
                    "Record the full amount on the selected date") { settled = it }
                if (settled && date > vm.today) Hint("Choose today or an earlier date.", color = Coral)
            }
            if (repeat || !settled) Toggle("Remind me on the due date", notify,
                if (vm.book.notifications) "Only while a balance is open" else "Global reminders are off") { notify = it }
            Field("Notes (optional)", note, limit = 4000) { note = it }
        }
        if (linked) Hint("Existing payments stay on this plan. Schedule changes can reallocate amounts between months.")
        val valid = title.isNotBlank() && person.isNotEmpty() && value > 0 && end != null &&
            (!repeat || n >= 2) && (repeat || !settled || date <= vm.today)
        Primary(if (old == null) "Create plan" else "Save changes", valid && !vm.busy) {
            val p = Plan(old?.id ?: uid(), person, title.trim(), kind, incoming, value, date,
                n, interval, notify, note.trim())
            val base = vm.book
            val list = if (old == null) base.plans + p else base.plans.map { if (it.id == p.id) p else it }
            var b = base.copy(plans = list)
            if (old == null && !repeat && settled) b = b.record(Payment(planId = p.id, amount = value, date = date))
            if (linked && runCatching { b.account(p).balance >= 0 }.getOrDefault(false).not()) {
                vm.message("This schedule conflicts with existing payments. Review the history first.")
            } else vm.save(b) {
                vm.back()
                if (old == null) vm.push(Screen(Page.PLAN, p.id))
            }
        }
    }
}

@Composable
fun Plans(vm: FlowModel) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) }
    val list = vm.accounts.filter { a ->
        val p = a.plan
        val who = vm.people.getValue(p.personId)
        val match = (p.title + " " + who.alias + " " + who.name).contains(search.trim(), true)
        match && (kind == null || p.kind == kind) && when (filter) {
            0 -> a.balance > 0
            1 -> a.next?.date?.let { it < vm.today } == true
            2 -> a.balance == 0L
            else -> true
        }
    }.sortedBy { it.next?.date ?: it.plan.end }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 6.dp, 18.dp, 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Options(listOf("Open", "Overdue", "Settled", "All"), filter) { filter = it } }
        if (vm.accounts.isNotEmpty()) item {
            Field("Find a plan or contact", search) { search = it }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Kind.entries.forEach { k ->
                    FilterChip(kind == k, onClick = { kind = if (kind == k) null else k }, label = { Text(k.label) })
                }
            }
        }
        if (list.isEmpty()) item {
            Empty(Icons.AutoMirrored.Rounded.EventNote, "No plans here", "Create a schedule for money you pay or collect.",
                "New plan") { vm.add(Kind.OTHER) }
        }
        items(list, key = { it.plan.id }) { PlanRow(vm, it) }
    }
}

@Composable
fun PlanRow(vm: FlowModel, a: Account, click: () -> Unit = { vm.push(Screen(Page.PLAN, a.plan.id)) }) {
    val p = a.plan
    val who = vm.people.getValue(p.personId)
    Panel(Modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = click)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(who)
            Column(Modifier.weight(1f)) {
                Text(p.title, fontWeight = FontWeight.Bold)
                Hint("${who.display}  •  ${p.frequency}")
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
        }
        if (p.count > 1 || a.paid > 0) LinearProgressIndicator(
            progress = { a.paid.toFloat() / p.total }, modifier = Modifier.fillMaxWidth(), trackColor = Line)
        val next = a.next
        if (next == null) Text("Settled", color = Teal, fontWeight = FontWeight.Medium)
        else {
            val verb = if (p.incoming) "Collect" else "Pay"
            Text("$verb  " + vm.amount(next.left), fontWeight = FontWeight.SemiBold,
                color = if (p.incoming) Teal else Coral)
            Hint((if (next.date < vm.today) "Overdue" else "Due") + "  •  ${next.date.label}  •  ${next.index + 1} of ${p.count}",
                color = if (next.date < vm.today) Coral else Muted)
        }
    }
}

@Composable
fun PlanDetail(vm: FlowModel, s: Screen) {
    val a = vm.accounts.firstOrNull { it.plan.id == s.id }
    if (a == null) { Empty(Icons.Rounded.SearchOff, "Plan unavailable", "This plan may have been deleted."); return }
    val p = a.plan
    val who = vm.people.getValue(p.personId)
    var deleting by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf<Payment?>(null) }
    var history by rememberSaveable { mutableStateOf(false) }
    val next = a.next
    val focused = s.target?.let { a.dues.getOrNull(it) }?.takeUnless { it.settled } ?: next
    fun settleDue(d: Due) {
        settle = Payment(planId = p.id, amount = d.left, date = vm.today, target = d.index,
            note = "Settled ${d.date.heading}")
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 6.dp, 18.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Panel {
                Heading(p.title, "Edit") { vm.push(Screen(Page.EDIT, p.id)) }
                Row(Modifier.fillMaxWidth().clickable { vm.push(Screen(Page.PROFILE, who.id)) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(who)
                    Column(Modifier.weight(1f)) { Text(who.display); Hint(who.description) }
                    Icon(Icons.Rounded.ChevronRight, null)
                }
                Hint("${p.kind.label}  •  ${p.frequency}  •  ${p.count} × ${vm.amount(p.amount)}")
                Hint(if (p.count == 1) p.start.label else "${p.start.label} – ${p.end.label}")
                if (p.note.isNotBlank()) Text(p.note)
                HorizontalDivider()
                Hint(if (p.incoming) "Remaining to collect" else "Remaining to pay")
                Text(vm.amount(a.balance), fontSize = 23.sp, color = if (p.incoming) Teal else Coral, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(progress = { a.paid.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth(), trackColor = Line)
                Hint("${vm.amount(a.paid)} of ${vm.amount(p.total)} settled")
                if (focused != null) {
                    Text("Due ${focused.date.label}  •  ${vm.amount(focused.left)}", fontWeight = FontWeight.Medium)
                    Primary("Record payment") { vm.push(Screen(Page.PAY, p.id)) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        if (p.count > 1) TextButton(onClick = { settleDue(focused) }) { Text("Settle month") }
                        TextButton(onClick = { settle = Payment(planId = p.id, amount = a.balance,
                            date = vm.today, note = "Settled in full") }) { Text("Settle in full") }
                    }
                } else Text("Settled in full", fontWeight = FontWeight.SemiBold, color = Teal)
                Toggle("Due-date reminder", p.remind) { on ->
                    vm.save(vm.book.copy(plans = vm.book.plans.map { if (it.id == p.id) p.copy(remind = on) else it }))
                }
            }
        }
        item { Options(listOf("Schedule", "Payments (${a.payments.size})"), if (history) 1 else 0) { history = it == 1 } }
        if (history) {
            if (a.payments.isEmpty()) item { Hint("No payments recorded.") }
            items(a.payments.reversed().sortedByDescending { it.date }, key = { it.id }) { PaymentRow(vm, it, p) }
        } else items(a.dues) { d ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${d.index + 1}.  ${d.date.label}", fontWeight = FontWeight.SemiBold)
                        val overdue = d.date < vm.today && !d.settled
                        Hint(if (d.settled) "Settled" else (if (overdue) "Overdue  •  " else "") + vm.amount(d.left) + " left",
                            color = if (overdue) Coral else Teal)
                        if (!d.settled && d.paid > 0L) Hint("${vm.amount(d.paid)} paid")
                    }
                    if (!d.settled) TextButton(onClick = { settleDue(d) }) { Text("Settle") }
                    else Icon(Icons.Rounded.CheckCircle, "Paid", tint = Teal)
                }
            }
        }
        item { TextButton(onClick = { deleting = true }) { Text("Delete plan", color = Coral) } }
    }
    if (deleting) Confirm("Delete this plan?", "This removes the schedule and all ${a.payments.size} payments.",
        "Delete", { deleting = false }) {
        vm.save(vm.book.copy(plans = vm.book.plans - p, payments = vm.book.payments.filterNot { it.planId == p.id })) { vm.back() }
    }
    settle?.let { payment ->
        Confirm(payment.note + "?", "Record ${payment.amount.money()} for ${who.display} on ${vm.today.label}?",
            "Confirm", { settle = null }) {
            vm.save(vm.book.record(payment)) { settle = null; vm.message("Payment recorded") }
        }
    }
}
