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
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.*
import kotlin.math.roundToInt
import java.util.Locale

@Composable
fun Calculator(vm: FlowModel) {
    var fromDeposit by rememberSaveable { mutableStateOf(true) }
    var input by rememberSaveable { mutableStateOf("1000000000") }
    var ratio by rememberSaveable { mutableFloatStateOf(0f) }
    var base by rememberSaveable { mutableStateOf(vm.book.rateDeposit.toString()) }
    var rent by rememberSaveable { mutableStateOf(vm.book.rateRent.toString()) }
    val percent = ratio.roundToInt()
    val rateD = base.toLongOrNull() ?: 0L
    val rateR = rent.toLongOrNull() ?: 0L
    val offer = runCatching { convert(input.toLong(), fromDeposit, percent, rateD, rateR) }.getOrNull()
    Form {
        Options(listOf("Full deposit", "Full rent"), if (fromDeposit) 0 else 1) {
            if (fromDeposit != (it == 0)) {
                val equivalent = runCatching {
                    convert(input.toLong(), fromDeposit, if (fromDeposit) 100 else 0, rateD, rateR)
                }.getOrNull()
                input = (if (fromDeposit) equivalent?.rent else equivalent?.deposit)?.takeIf { it <= MAX_AMOUNT }
                    ?.toString().orEmpty()
                fromDeposit = !fromDeposit
                ratio = if (fromDeposit) 0f else 100f
            }
        }
        MoneyField(if (fromDeposit) "Full deposit (toman)" else "Full monthly rent (toman)", input) { input = it }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Deep).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Hint("Refundable deposit", color = Mint)
            Text(offer?.deposit?.money() ?: "—", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 23.sp)
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = .2f))
            Hint("Monthly rent", color = Mint)
            Text(offer?.rent?.money() ?: "—", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 23.sp)
        }
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${100 - percent}% deposit", color = Teal, fontWeight = FontWeight.SemiBold)
                Text("$percent% rent", color = Teal, fontWeight = FontWeight.SemiBold)
            }
            Slider(value = ratio, onValueChange = { ratio = it }, valueRange = 0f..100f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { ratio = 0f }) { Text("All deposit") }
                TextButton(onClick = { ratio = 50f }) { Text("50 / 50") }
                TextButton(onClick = { ratio = 100f }) { Text("All rent") }
            }
            if (offer == null) Hint("Enter valid amounts and a positive conversion rate.", color = Coral)
        }
        Panel {
            Heading("Conversion rate", "Reset") { base = "100000000"; rent = "3000000" }
            MoneyField("Deposit (toman)", base) { base = it }
            MoneyField("Equivalent monthly rent (toman)", rent) { rent = it }
            Hint("The slider uses this rate. Results are rounded to the nearest toman.")
            Primary("Save rate", rateD > 0 && rateR > 0 && !vm.busy) {
                vm.save(vm.book.copy(rateDeposit = rateD, rateRent = rateR)) { vm.message("Rate saved") }
            }
        }
    }
}

@Composable
fun Settings(vm: FlowModel) {
    val b = vm.book
    Form {
        Panel {
            Toggle("Payment reminders", b.notifications, "Notify me on unpaid due dates") {
                vm.save(b.copy(notifications = it))
            }
            if (!vm.allowed) {
                Hint("Android notifications are disabled. Allow them to receive reminders.", color = Coral)
                OutlinedButton(onClick = {
                    val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, vm.app.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { vm.app.startActivity(intent) }.onFailure { vm.message("Open BillFlow in Android settings.") }
                }) { Text("Open notification settings") }
            }
            HorizontalDivider()
            Toggle("Month-end charges", b.chargePrompt, "Prompt me on the last Jalali day if charges are missing.") {
                vm.save(b.copy(chargePrompt = it))
            }
            HorizontalDivider()
            var hour by remember(b.hour) { mutableFloatStateOf(b.hour.toFloat()) }
            Heading("Daily check   " + String.format(Locale.US, "%02d:00", hour.roundToInt()))
            Slider(value = hour, onValueChange = { hour = it }, valueRange = 0f..23f, steps = 22,
                onValueChangeFinished = { vm.save(b.copy(hour = hour.roundToInt())) })
            Hint("Uses your device’s local time. Android battery settings can delay alerts.")
        }
        Heading("Individual plans")
        if (vm.accounts.none { it.balance > 0 }) Hint("Your open plans will appear here.")
        vm.accounts.filter { it.balance > 0 }.forEach { a ->
            val p = a.plan
            Panel {
                Toggle(p.title, p.remind, vm.people.getValue(p.personId).display) { enabled ->
                    vm.save(b.copy(plans = b.plans.map { if (p.id == it.id) p.copy(remind = enabled) else it }))
                }
            }
        }
    }
}

@Composable
fun Backup(vm: FlowModel) {
    val context = vm.app
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var protecting by rememberSaveable { mutableStateOf(true) }
    var restoreMode by rememberSaveable { mutableStateOf(vm.damaged) }
    var restore by remember { mutableStateOf<Book?>(null) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            loading = true
            result = try {
                withContext(Dispatchers.IO) {
                    if (protecting) require(password.length >= 8 && password == repeated)
                    val bytes = Files.export(vm.book, if (protecting) password else "")
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                }
                "Backup saved successfully."
            } catch (_: Exception) { "Could not save this backup. Try a different folder." }
            loading = false
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            loading = true
            result = ""
            try {
                restore = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { Files.restore(it, password) }.also {
                        it.people.filter { p -> p.photo.isNotEmpty() }.forEach { p -> requireNotNull(Photos.bitmap(p.photo)) }
                    }
                }
            } catch (_: Exception) {
                result = "Could not read the backup. Check your password and file. No data has changed."
            } finally { loading = false }
        }
    }
    Form {
        if (vm.damaged) Hint("Unable to read local data. Restore a backup to recover. The current file is preserved until you confirm.", color = Coral)
        else Options(listOf("Back up", "Restore"), if (restoreMode) 1 else 0) {
            if (!loading) { restoreMode = it == 1; result = ""; password = ""; repeated = "" }
        }
        Panel {
            Glyph(Icons.Rounded.FolderCopy)
            Heading(if (restoreMode) "Load a backup" else "Save a local copy")
            Hint("Includes contacts, photos, plans, payment history and preferences. BillFlow does not sync your data to a server.")
            if (!restoreMode) {
                Text("${vm.people.size} contacts  •  ${vm.accounts.size} plans  •  ${vm.book.payments.size} payments")
                Toggle("Protect with password", protecting) { protecting = it }
                if (!protecting) Hint("Anyone with the file can read your financial and contact data.", color = Coral)
                else Hint("Use at least eight characters. Keep this password safe. It cannot be recovered.")
            }
            if (restoreMode || protecting) Field(if (restoreMode) "Password (if protected)" else "Password",
                password, KeyboardType.Password) { password = it }
            if (!restoreMode && protecting) Field("Confirm password", repeated, KeyboardType.Password) { repeated = it }
            if (restoreMode) Primary("Choose backup file", !loading && !vm.busy) { pick.launch(arrayOf("*/*")) }
            else Primary("Save backup", !loading && (!protecting || password.length >= 8 && password == repeated)) {
                create.launch("BillFlow-" + vm.today.numeric.replace('/', '-') + ".billflow")
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (result.isNotEmpty()) Text(result)
        }
    }
    restore?.let { book ->
        Confirm("Replace local data?", "Restore ${book.people.size} contacts, ${book.plans.size} plans and " +
            "${book.payments.size} payments? This replaces everything currently in BillFlow.",
            "Restore", { restore = null }) {
            vm.save(book, restoring = true) {
                vm.selected = vm.today
                vm.show(Page.HOME)
                vm.message("Backup restored")
            }
        }
    }
}
