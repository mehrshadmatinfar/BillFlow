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
            } catch (_: Exception) { vm.message("Choose a supported image.") }
            finally { loading = false }
        }
    }
    val draft = Person(original?.id ?: remember { uid() }, name.trim(), alias.trim(), bank,
        phones.map { it.trim() }.filter { it.isNotBlank() }, photo)
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp)) {
                Heading(if (original == null) "New contact" else "Edit contact", "Cancel", dismiss)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Options(listOf("Person", "Bank"), if (bank) 1 else 0) { bank = it == 1 }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(draft)
                        TextButton(onClick = { photoPicker.launch("image/*") }) { Text("Choose photo") }
                        if (photo.isNotBlank()) TextButton(onClick = { photo = "" }) { Text("Remove") }
                    }
                    Field(if (bank) "Bank name" else "Full name", name) { name = it }
                    Field("Nickname or unit (optional)", alias) { alias = it }
                    phones.forEachIndexed { index, phone ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Field("Phone ${index + 1}", phone, KeyboardType.Phone, 60, Modifier.weight(1f)) {
                                phones = phones.toMutableList().apply { set(index, it) }
                            }
                            if (phones.size > 1) IconButton(onClick = {
                                phones = phones.toMutableList().apply { removeAt(index) }
                            }) { Icon(Icons.Rounded.RemoveCircleOutline, "Remove phone") }
                        }
                    }
                    TextButton(onClick = { phones = phones + "" }) { Text("+ Add phone number") }
                }
                Spacer(Modifier.height(8.dp))
                Primary("Save contact", name.isNotBlank() && !loading && !vm.busy &&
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
    if (person == null) ActionRow(Icons.Rounded.PersonAdd, "Choose person or bank",
        if (vm.people.isEmpty()) "Create a contact to get started" else "Select an existing contact or add one") {
        mode = if (vm.people.isEmpty()) 2 else 1
    } else PersonRow(person) { mode = 1 }
    if (mode == 1) {
        var query by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { mode = 0 }, title = { Text("Choose contact") }, text = {
            Column {
                Field("Search", query) { query = it }
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(vm.book.people.filter { it.matches(query) }) {
                        PersonRow(it) { onChange(it.id); mode = 0 }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { mode = 2 }) { Text("New contact") } },
            dismissButton = { TextButton(onClick = { mode = 0 }) { Text("Cancel") } })
    }
    if (mode == 2) PersonDialog(vm, null, { mode = 0 }) { onChange(it.id); mode = 0 }
}

private fun Person.matches(q: String) = (name + " " + alias + " " + phones.joinToString()).contains(q.trim(), true)

@Composable
private fun PersonRow(person: Person, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Color.White)
        .clickable(onClick = click).padding(14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(person)
        Column(Modifier.weight(1f)) {
            Text(person.display, fontWeight = FontWeight.SemiBold)
            Hint(person.description)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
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
        item { Primary("Add person or bank") { add = true } }
        if (vm.people.isNotEmpty()) {
            item { Field("Search name, nickname or phone", search) { search = it } }
            item { Options(listOf("All", "People", "Banks"), filter) { filter = it } }
        }
        if (list.isEmpty()) item {
            Empty(Icons.Rounded.Contacts, if (vm.people.isEmpty()) "Your contacts" else "No matches",
                if (vm.people.isEmpty()) "Add a tenant or a bank to track their payments and due dates." else "Try another search.")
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
    val due = accounts.flatMap { it.dues }.filter { it.date <= vm.today && !it.settled }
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
                    IconButton(onClick = { edit = true }) { Icon(Icons.Rounded.Edit, "Edit contact", tint = Teal) }
                }
                p.phones.forEach { number ->
                    ActionRow(Icons.Rounded.Phone, number, "Call, SMS, Telegram or WhatsApp") { phone = number }
                }
                HorizontalDivider()
                Hint("Open through today")
                Text("To collect   " + vm.amount(due.filter { it.plan.incoming }.sumOf { it.left }), color = Teal)
                Text("To pay   " + vm.amount(due.filterNot { it.plan.incoming }.sumOf { it.left }), color = Coral)
            }
        }
        item {
            Primary("Add entry") { vm.add(Kind.OTHER, p.id) }
            if (accounts.any { it.balance > 0 }) OutlinedButton(onClick = {
                vm.push(Screen(Page.PAY, person = p.id))
            }, modifier = Modifier.fillMaxWidth()) { Text("Record payment") }
            Heading("Plans", "History") { vm.push(Screen(Page.HISTORY, person = p.id)) }
        }
        items(accounts) { PlanRow(vm, it) }
        if (accounts.isEmpty()) item {
            TextButton(onClick = { delete = true }) { Text("Delete contact", color = Coral) }
        }
    }
    if (phone.isNotBlank()) {
        val n = internationalNumber(phone)
        fun open(action: String, uri: Uri) {
            try { vm.app.startActivity(Intent(action, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { vm.message("No app is available for this action.") }
            phone = ""
        }
        AlertDialog(onDismissRequest = { phone = "" }, title = { Text(phone) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ActionRow(Icons.Rounded.Call, "Call") { open(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)) }
                ActionRow(Icons.Rounded.Sms, "SMS") { open(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone, null)) }
                ActionRow(Icons.Rounded.Forum, "WhatsApp", "+$n") { open(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n")) }
                ActionRow(Icons.Rounded.NearMe, "Telegram", "+$n", Sky, Blue) {
                    open(Intent.ACTION_VIEW, Uri.parse("https://t.me/+$n"))
                }
            }
        }, confirmButton = { TextButton(onClick = { phone = "" }) { Text("Close") } })
    }
    if (edit) PersonDialog(vm, p, { edit = false }) { edit = false }
    if (delete) Confirm("Delete contact?", p.name, "Delete", { delete = false }) {
        vm.save(vm.book.copy(people = vm.book.people - p)) { vm.back() }
    }
}
