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
    var incoming by rememberSaveable { mutableStateOf(old?.incoming ?: s.incoming ?: (kind != Kind.LOAN)) }
    var choseDirection by rememberSaveable { mutableStateOf(s.incoming != null || old != null) }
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
        Options(if (kind == Kind.RENT) listOf(word(R.string.receive_rent), word(R.string.send_rent)) else
            listOf(word(R.string.incoming), word(R.string.outgoing)), if (incoming) 0 else 1) {
            incoming = it == 0
            choseDirection = true
        }
        if (kind == Kind.RENT) {
            Hint(if (incoming) word(R.string.rent_owner_detail)
                else word(R.string.rent_tenant_detail))
        }
        Panel {
            ContactPicker(vm, person) { person = it }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Kind.entries.sortedBy { it == Kind.CHARGE }.forEach { k ->
                    FilterChip(kind == k, onClick = {
                        if (title.isBlank() || title == kind.label) title = k.label.takeIf { k != Kind.OTHER }.orEmpty()
                        kind = k
                        if (old == null) {
                            if (!choseDirection) incoming = k != Kind.LOAN
                            repeat = k == Kind.RENT || k == Kind.LOAN
                        }
                    }, label = { Text(k.label) })
                }
            }
            Field(word(R.string.title_label), title) { title = it }
            MoneyField(if (repeat) word(R.string.per_payment) else word(R.string.amount), amount) { amount = it }
            DateField(if (repeat) word(R.string.first_due) else word(R.string.due_date), date) { start = it.numeric }
        }
        Panel {
            Toggle(word(R.string.repeat_entry), repeat, word(R.string.repeat_same_day)) { repeat = it }
            if (repeat) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(word(R.string.payments), count, KeyboardType.Number, 3, Modifier.weight(1f)) { count = it }
                    Field(word(R.string.month_interval), gap, KeyboardType.Number, 2, Modifier.weight(1f)) { gap = it }
                }
                if (end != null && n >= 2) {
                    Hint(word(R.string.last_due, end.label))
                    Text(word(R.string.total) + (n * value).money(), color = Accent, fontWeight = FontWeight.SemiBold)
                    if (date.day > 29) Hint(word(R.string.short_months))
                } else Hint(word(R.string.valid_schedule), color = Coral)
            } else if (old == null) {
                Toggle(if (incoming) word(R.string.already_received) else word(R.string.already_paid), settled,
                    word(R.string.record_full)) { settled = it }
                if (settled && date > vm.today) Hint(word(R.string.no_future), color = Coral)
            }
            if (repeat || !settled) Toggle(word(R.string.remind_due), notify,
                if (vm.book.notifications) word(R.string.while_open) else word(R.string.global_off)) { notify = it }
            Field(word(R.string.notes), note, limit = 4000) { note = it }
        }
        if (linked) Hint(word(R.string.changes_note))
        val valid = title.isNotBlank() && person.isNotEmpty() && value > 0 && end != null &&
            (!repeat || n >= 2) && (repeat || !settled || date <= vm.today)
        Primary(if (old == null) word(R.string.create_plan) else word(R.string.save_changes), valid && !vm.busy) {
            val p = Plan(old?.id ?: uid(), person, title.trim(), kind, incoming, value, date,
                n, interval, notify, note.trim())
            val base = vm.book
            val list = if (old == null) base.plans + p else base.plans.map { if (it.id == p.id) p else it }
            var b = base.copy(plans = list)
            if (old == null && !repeat && settled) b = b.record(Payment(planId = p.id, amount = value, date = date))
            if (linked && runCatching { b.account(p).balance >= 0 }.getOrDefault(false).not()) {
                vm.message(word(R.string.conflict))
            } else vm.save(b) {
                vm.back()
                if (old == null) {
                    vm.selectProfileDirection(p.personId, p.incoming)
                    vm.push(Screen(Page.PLAN, p.id))
                }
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
        item { Options(listOf(word(R.string.open_filter), word(R.string.overdue), word(R.string.settled), word(R.string.all_filter)), filter) { filter = it } }
        if (vm.accounts.isNotEmpty()) item {
            Field(word(R.string.find_plan), search) { search = it }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Kind.entries.forEach { k ->
                    FilterChip(kind == k, onClick = { kind = if (kind == k) null else k }, label = { Text(k.label) })
                }
            }
        }
        if (list.isEmpty()) item {
            Empty(Icons.AutoMirrored.Rounded.EventNote, word(R.string.empty_plans), word(R.string.new_schedule_hint),
                word(R.string.new_plan)) { vm.add(Kind.OTHER) }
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
            Icon(if (Display.persian) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, null, tint = Muted)
        }
        if (p.count > 1 || a.paid > 0) LinearProgressIndicator(
            progress = { a.paid.toFloat() / p.total }, modifier = Modifier.fillMaxWidth(), trackColor = Line)
        val next = a.next
        if (next == null) Text(word(R.string.settled), color = Accent, fontWeight = FontWeight.Medium)
        else {
            val verb = if (p.incoming) word(R.string.collect) else word(R.string.pay)
            Text("$verb  " + vm.amount(next.left), fontWeight = FontWeight.SemiBold,
                color = if (p.incoming) Income else Coral)
            Hint((if (next.date < vm.today) word(R.string.overdue) else word(R.string.due)) + word(R.string.progress, next.date.label, next.index + 1, p.count),
                color = if (next.date < vm.today) Coral else Muted)
        }
    }
}

@Composable
fun PlanDetail(vm: FlowModel, s: Screen) {
    val a = vm.accounts.firstOrNull { it.plan.id == s.id }
    if (a == null) { Empty(Icons.Rounded.SearchOff, word(R.string.unavailable), word(R.string.may_deleted)); return }
    val p = a.plan
    val who = vm.people.getValue(p.personId)
    var deleting by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf<Payment?>(null) }
    var history by rememberSaveable { mutableStateOf(false) }
    val next = a.next
    val focused = s.target?.let { a.dues.getOrNull(it) }?.takeUnless { it.settled } ?: next
    fun settleDue(d: Due) {
        settle = Payment(planId = p.id, amount = d.left, date = vm.today, target = d.index,
            note = word(R.string.settled_month, d.date.heading))
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 6.dp, 18.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Panel {
                Heading(p.title, word(R.string.edit)) { vm.push(Screen(Page.EDIT, p.id)) }
                Row(Modifier.fillMaxWidth().clickable { vm.push(Screen(Page.PROFILE, who.id)) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(who)
                    Column(Modifier.weight(1f)) { Text(who.display); Hint(who.description) }
                    Icon(if (Display.persian) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, null)
                }
                Hint("${p.kind.label}  •  ${p.frequency}  •  ${p.count.toString().localDigits()} × ${vm.amount(p.amount)}")
                Hint(if (p.count == 1) p.start.label else "${p.start.label} – ${p.end.label}")
                if (p.note.isNotBlank()) Text(p.note)
                HorizontalDivider()
                Hint(if (p.incoming) word(R.string.remaining_in) else word(R.string.remaining_out))
                Text(vm.amount(a.balance), fontSize = 23.sp, color = if (p.incoming) Income else Coral, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(progress = { a.paid.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth(), trackColor = Line)
                Hint(word(R.string.settled_progress, vm.amount(a.paid), vm.amount(p.total)))
                if (focused != null) {
                    Text(word(R.string.focused_due, focused.date.label, vm.amount(focused.left)), fontWeight = FontWeight.Medium)
                    Primary(word(R.string.record)) { vm.push(Screen(Page.PAY, p.id)) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        if (p.count > 1) TextButton(onClick = { settleDue(focused) }) { Text(word(R.string.settle_month)) }
                        TextButton(onClick = { settle = Payment(planId = p.id, amount = a.balance,
                            date = vm.today, note = word(R.string.settled_full)) }) { Text(word(R.string.settle_full)) }
                    }
                } else Text(word(R.string.settled_full), fontWeight = FontWeight.SemiBold, color = Accent)
                Toggle(word(R.string.due_reminder), p.remind) { on ->
                    vm.save(vm.book.copy(plans = vm.book.plans.map { if (it.id == p.id) p.copy(remind = on) else it }))
                }
            }
        }
        item { Options(listOf(word(R.string.schedule), word(R.string.count_payments, a.payments.size)), if (history) 1 else 0) { history = it == 1 } }
        if (history) {
            if (a.payments.isEmpty()) item { Hint(word(R.string.no_payments)) }
            items(a.payments.reversed().sortedByDescending { it.date }, key = { it.id }) { PaymentRow(vm, it, p) }
        } else items(a.dues) { d ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${(d.index + 1).toString().localDigits()}.  ${d.date.label}", fontWeight = FontWeight.SemiBold)
                        val overdue = d.date < vm.today && !d.settled
                        Hint(if (d.settled) word(R.string.settled) else (if (overdue) word(R.string.past_due) else "") + vm.amount(d.left) + word(R.string.left),
                            color = if (overdue) Coral else Accent)
                        if (!d.settled && d.paid > 0L) Hint(word(R.string.paid_amount, vm.amount(d.paid)))
                    }
                    if (!d.settled) TextButton(onClick = { settleDue(d) }) { Text(word(R.string.settle)) }
                    else Icon(Icons.Rounded.CheckCircle, word(R.string.paid), tint = Accent)
                }
            }
        }
        item { TextButton(onClick = { deleting = true }) { Text(word(R.string.delete_plan), color = Coral) } }
    }
    if (deleting) Confirm(word(R.string.delete_confirm), word(R.string.delete_warning, a.payments.size),
        word(R.string.delete), { deleting = false }) {
        vm.save(vm.book.copy(plans = vm.book.plans - p, payments = vm.book.payments.filterNot { it.planId == p.id })) { vm.back() }
    }
    settle?.let { payment ->
        Confirm(payment.note + "?", word(R.string.delete_payment_confirm, payment.amount.money(), who.display, vm.today.label),
            word(R.string.confirm), { settle = null }) {
            vm.save(vm.book.record(payment)) { settle = null; vm.message(word(R.string.payment_recorded)) }
        }
    }
}
