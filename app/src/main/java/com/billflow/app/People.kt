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
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*

@Composable
fun PersonDialog(vm: FlowModel, original: Person?, dismiss: () -> Unit, done: (Person) -> Unit) {
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var alias by rememberSaveable { mutableStateOf(original?.alias.orEmpty()) }
    var bank by rememberSaveable { mutableStateOf(original?.bank ?: false) }
    var phones by rememberSaveable { mutableStateOf(original?.phones?.ifEmpty { listOf("") } ?: listOf("")) }
    var photo by remember { mutableStateOf(original?.photo.orEmpty()) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            try {
                photo = withContext(Dispatchers.IO) { Photos.load(vm.app, uri) }
            } catch (_: Exception) { vm.message(word(R.string.choose_image)) }
            finally { loading = false }
        }
    }
    val draft = Person(original?.id ?: remember { uid() }, name.trim(), alias.trim(), bank,
        phones.map { it.trim() }.filter { it.isNotBlank() }, photo)
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp)) {
                Heading(if (original == null) word(R.string.new_contact) else word(R.string.edit_contact), word(R.string.cancel), dismiss)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Options(listOf(word(R.string.person), word(R.string.bank)), if (bank) 1 else 0) { bank = it == 1 }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(draft)
                        TextButton(onClick = { photoPicker.launch("image/*") }) { Text(word(R.string.choose_photo)) }
                        if (photo.isNotBlank()) TextButton(onClick = { photo = "" }) { Text(word(R.string.remove)) }
                    }
                    Field(if (bank) word(R.string.bank_name) else word(R.string.name), name) { name = it }
                    Field(word(R.string.nickname), alias) { alias = it }
                    phones.forEachIndexed { index, phone ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Field(word(R.string.phone, index + 1), phone, KeyboardType.Phone, 60, Modifier.weight(1f)) {
                                phones = phones.toMutableList().apply { set(index, it) }
                            }
                            if (phones.size > 1) IconButton(onClick = {
                                phones = phones.toMutableList().apply { removeAt(index) }
                            }) { Icon(Icons.Rounded.RemoveCircleOutline, word(R.string.remove_phone)) }
                        }
                    }
                    TextButton(onClick = { phones = phones + "" }) { Text(word(R.string.add_phone)) }
                }
                Spacer(Modifier.height(8.dp))
                Primary(word(R.string.save_contact), name.isNotBlank() && !loading && !vm.busy &&
                    draft.phones.all { it.any(Char::isDigit) }) {
                    val list = if (original == null) vm.book.people + draft
                        else vm.book.people.map { if (it.id == draft.id) draft else it }
                    vm.save(vm.book.copy(people = list)) { done(draft) }
                }
            }
        }
    }
}

@Composable
fun ContactPicker(vm: FlowModel, selected: String, onChange: (String) -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val person = vm.people[selected]
    if (person == null) ActionRow(Icons.Rounded.PersonAdd, word(R.string.choose_contact_type),
        if (vm.people.isEmpty()) word(R.string.first_contact) else word(R.string.choose_existing)) {
        mode = if (vm.people.isEmpty()) 2 else 1
    } else PersonRow(person) { mode = 1 }
    if (mode == 1) {
        var query by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { mode = 0 }, title = { Text(word(R.string.choose_contact)) }, text = {
            Column {
                Field(word(R.string.search), query) { query = it }
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(vm.book.people.filter { it.matches(query) }) {
                        PersonRow(it) { onChange(it.id); mode = 0 }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { mode = 2 }) { Text(word(R.string.new_contact)) } },
            dismissButton = { TextButton(onClick = { mode = 0 }) { Text(word(R.string.cancel)) } })
    }
    if (mode == 2) PersonDialog(vm, null, { mode = 0 }) { onChange(it.id); mode = 0 }
}

private fun Person.matches(q: String) = (name + " " + alias + " " + phones.joinToString()).contains(q.trim(), true)

@Composable
private fun PersonRow(person: Person, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Paper)
        .clickable(onClick = click).padding(14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(person)
        Column(Modifier.weight(1f)) {
            Text(person.display, fontWeight = FontWeight.SemiBold)
            Hint(person.description)
        }
        Icon(if (Display.persian) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

@Composable
fun People(vm: FlowModel) {
    var add by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val list = vm.book.people.filter { it.matches(search) && (filter == 0 || it.bank == (filter == 2)) }
        .sortedBy { it.display.lowercase() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 8.dp, 18.dp, 30.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Primary(word(R.string.add_contact)) { add = true } }
        if (vm.people.isNotEmpty()) {
            item { Field(word(R.string.search_contact), search) { search = it } }
            item { Options(listOf(word(R.string.all_filter), word(R.string.people), word(R.string.banks)), filter) { filter = it } }
        }
        if (list.isEmpty()) item {
            Empty(Icons.Rounded.Contacts, if (vm.people.isEmpty()) word(R.string.your_contacts) else word(R.string.no_matches),
                if (vm.people.isEmpty()) word(R.string.contact_help) else word(R.string.try_search))
        }
        items(list, key = { it.id }) { p -> PersonRow(p) { vm.push(Screen(Page.PROFILE, p.id)) } }
    }
    if (add) PersonDialog(vm, null, { add = false }) { add = false; vm.push(Screen(Page.PROFILE, it.id)) }
}

@Composable
fun Profile(vm: FlowModel, s: Screen) {
    val p = vm.people[s.id] ?: return
    var edit by rememberSaveable { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    val accounts = vm.accounts.filter { it.plan.personId == p.id }
    val balance = accounts.contactBalance(p.id, vm.today)
    val incoming = s.incoming ?: accounts.firstOrNull()?.plan?.incoming ?: !p.bank
    val selected = accounts.filter { it.plan.incoming == incoming }
        .sortedBy { it.next?.date ?: it.plan.end }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 8.dp, 18.dp, 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Avatar(p, true)
                    Column(Modifier.weight(1f)) {
                        Text(p.display, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Hint(p.description)
                    }
                    IconButton(onClick = { edit = true }) { Icon(Icons.Rounded.Edit, word(R.string.edit_contact), tint = Accent) }
                }
                p.phones.forEach { number ->
                    ActionRow(Icons.Rounded.Phone, number, word(R.string.phone_actions)) { phone = number }
                }
            }
        }
        item {
            Panel {
                Heading(word(R.string.cash_flow), word(R.string.short_history)) { vm.push(Screen(Page.HISTORY, person = p.id)) }
                BalanceLine(word(R.string.they_paid), vm.amount(balance.incoming.paid), Income)
                BalanceLine(word(R.string.i_paid), vm.amount(balance.outgoing.paid), Coral)
                HorizontalDivider()
                BalanceLine(word(R.string.net_received), vm.signed(balance.netPaid),
                    if (balance.netPaid >= 0) Ink else Coral, true)
                Hint(word(R.string.through_today))
                HorizontalDivider()
                BalanceLine(word(R.string.they_owe), vm.amount(balance.incoming.due), Income)
                BalanceLine(word(R.string.i_owe), vm.amount(balance.outgoing.due), Coral)
                val dueLabel = when {
                    balance.netDue > 0 -> word(R.string.net_collect)
                    balance.netDue < 0 -> word(R.string.net_pay)
                    else -> word(R.string.net_due)
                }
                BalanceLine(dueLabel, vm.amount(kotlin.math.abs(balance.netDue)), Ink, true)
                Hint(word(R.string.exclude_future))
            }
        }
        item {
            Options(listOf(word(R.string.incoming), word(R.string.outgoing)), if (incoming) 0 else 1) {
                vm.selectProfileDirection(p.id, it == 0)
            }
            Spacer(Modifier.height(12.dp))
            Panel {
                Text(if (incoming) word(R.string.money_in) else word(R.string.money_out), fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, color = Ink)
                if (!p.bank) {
                    ActionRow(Icons.Rounded.House, if (incoming) word(R.string.collect_rent) else word(R.string.pay_rent),
                        if (incoming) word(R.string.landlord) else word(R.string.tenant)) {
                        vm.add(Kind.RENT, p.id, incoming = incoming)
                    }
                }
                ActionRow(if (incoming) Icons.Rounded.SouthWest else Icons.Rounded.NorthEast,
                    if (incoming) word(R.string.add_receivable) else word(R.string.add_payable), word(R.string.one_or_recurring),
                    if (incoming) Mint else Peach, if (incoming) Accent else Coral) {
                    vm.add(if (p.bank) Kind.LOAN else Kind.OTHER, p.id, incoming = incoming)
                }
                if (selected.any { it.balance > 0 }) {
                    Primary(if (incoming) word(R.string.record_in) else word(R.string.record_out)) {
                        vm.push(Screen(Page.PAY, person = p.id, incoming = incoming))
                    }
                }
            }
        }
        item {
            Heading(if (incoming) word(R.string.in_plans) else word(R.string.out_plans), word(R.string.short_history)) {
                vm.push(Screen(Page.HISTORY, person = p.id, incoming = incoming))
            }
            if (selected.isEmpty()) Hint(word(R.string.no_plans_section))
        }
        items(selected, key = { it.plan.id }) { PlanRow(vm, it) }
        if (accounts.isEmpty()) item {
            TextButton(onClick = { delete = true }) { Text(word(R.string.delete_contact), color = Coral) }
        }
    }
    if (phone.isNotBlank()) {
        val n = internationalNumber(phone)
        fun open(action: String, uri: Uri) {
            try { vm.app.startActivity(Intent(action, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { vm.message(word(R.string.action_unavailable)) }
            phone = ""
        }
        AlertDialog(onDismissRequest = { phone = "" }, title = { Text(phone) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ActionRow(Icons.Rounded.Call, word(R.string.call)) { open(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)) }
                ActionRow(Icons.Rounded.Sms, word(R.string.sms)) { open(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone, null)) }
                ActionRow(Icons.Rounded.Forum, word(R.string.whatsapp), "+$n") { open(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n")) }
                ActionRow(Icons.Rounded.NearMe, word(R.string.telegram), "+$n", Sky, Blue) {
                    open(Intent.ACTION_VIEW, Uri.parse("https://t.me/+$n"))
                }
            }
        }, confirmButton = { TextButton(onClick = { phone = "" }) { Text(word(R.string.close)) } })
    }
    if (edit) PersonDialog(vm, p, { edit = false }) { edit = false }
    if (delete) Confirm(word(R.string.confirm_contact), p.name, word(R.string.delete), { delete = false }) {
        vm.save(vm.book.copy(people = vm.book.people - p)) { vm.back() }
    }
}

private fun FlowModel.signed(value: Long) = when {
    hidden -> "••••"
    value > 0 -> "+" + amount(value)
    value < 0 -> "−" + amount(-value)
    else -> amount(0)
}

@Composable
private fun BalanceLine(name: String, amount: String, color: Color, bold: Boolean = false) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Medium
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, Modifier.weight(1f), fontSize = 14.sp, color = if (bold) Ink else Muted, fontWeight = weight)
        Text(amount, Modifier.weight(1.25f), fontWeight = weight, color = color, fontSize = 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
