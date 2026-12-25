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
        Options(listOf(word(R.string.full_deposit), word(R.string.full_rent)), if (fromDeposit) 0 else 1) {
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
        MoneyField(if (fromDeposit) word(R.string.full_deposit_amount) else word(R.string.full_rent_amount), input) { input = it }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Deep).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Hint(word(R.string.deposit_return), color = Color(0xFFDCEBFF))
            Text(offer?.deposit?.money() ?: "—", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 23.sp)
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = .2f))
            Hint(word(R.string.monthly_rent), color = Color(0xFFDCEBFF))
            Text(offer?.rent?.money() ?: "—", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 23.sp)
        }
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(word(R.string.deposit_share, 100 - percent), color = Accent, fontWeight = FontWeight.SemiBold)
                Text(word(R.string.rent_share, percent), color = Accent, fontWeight = FontWeight.SemiBold)
            }
            Slider(value = ratio, onValueChange = { ratio = it }, valueRange = 0f..100f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { ratio = 0f }) { Text(word(R.string.all_deposit)) }
                TextButton(onClick = { ratio = 50f }) { Text("50 / 50".localDigits()) }
                TextButton(onClick = { ratio = 100f }) { Text(word(R.string.all_rent)) }
            }
            if (offer == null) Hint(word(R.string.rate_error), color = Coral)
        }
        Panel {
            Heading(word(R.string.conversion), word(R.string.reset_rate)) { base = "100000000"; rent = "3000000" }
            MoneyField(word(R.string.deposit), base) { base = it }
            MoneyField(word(R.string.rent_equiv), rent) { rent = it }
            Hint(word(R.string.rate_hint))
            Primary(word(R.string.save_rate), rateD > 0 && rateR > 0 && !vm.busy) {
                vm.save(vm.book.copy(rateDeposit = rateD, rateRent = rateR)) { vm.message(word(R.string.saved_rate)) }
            }
        }
    }
}

@Composable
fun Settings(vm: FlowModel) {
    val b = vm.book
    Form {
        Panel {
            Toggle(word(R.string.payment_reminder), b.notifications, word(R.string.notify_unpaid)) {
                vm.save(b.copy(notifications = it))
            }
            if (!vm.allowed) {
                Hint(word(R.string.blocked), color = Coral)
                OutlinedButton(onClick = {
                    val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, vm.app.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { vm.app.startActivity(intent) }.onFailure { vm.message(word(R.string.open_android)) }
                }) { Text(word(R.string.notification_settings)) }
            }
            HorizontalDivider()
            Toggle(word(R.string.end_charges), b.chargePrompt, word(R.string.charge_prompt)) {
                vm.save(b.copy(chargePrompt = it))
            }
            HorizontalDivider()
            var hour by remember(b.hour) { mutableFloatStateOf(b.hour.toFloat()) }
            Heading(word(R.string.daily) + String.format(Locale.US, "%02d:00", hour.roundToInt()).localDigits())
            Slider(value = hour, onValueChange = { hour = it }, valueRange = 0f..23f, steps = 22,
                onValueChangeFinished = { vm.save(b.copy(hour = hour.roundToInt())) })
            Hint(word(R.string.local_time))
        }
        Heading(word(R.string.individual))
        if (vm.accounts.none { it.balance > 0 }) Hint(word(R.string.open_plans_hint))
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
                word(R.string.backup_success)
            } catch (_: Exception) { word(R.string.backup_error) }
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
                result = word(R.string.read_error)
            } finally { loading = false }
        }
    }
    Form {
        if (vm.damaged) Hint(word(R.string.damaged), color = Coral)
        else Options(listOf(word(R.string.back_up), word(R.string.restore)), if (restoreMode) 1 else 0) {
            if (!loading) { restoreMode = it == 1; result = ""; password = ""; repeated = "" }
        }
        Panel {
            Glyph(Icons.Rounded.FolderCopy)
            Heading(if (restoreMode) word(R.string.load) else word(R.string.local_copy))
            Hint(word(R.string.privacy))
            if (!restoreMode) {
                Text(word(R.string.backup_counts, vm.people.size, vm.accounts.size, vm.book.payments.size))
                Toggle(word(R.string.encrypt), protecting) { protecting = it }
                if (!protecting) Hint(word(R.string.privacy_warning), color = Coral)
                else Hint(word(R.string.password_hint))
            }
            if (restoreMode || protecting) Field(if (restoreMode) word(R.string.if_password) else word(R.string.password),
                password, KeyboardType.Password) { password = it }
            if (!restoreMode && protecting) Field(word(R.string.confirm_password), repeated, KeyboardType.Password) { repeated = it }
            if (restoreMode) Primary(word(R.string.choose_backup), !loading && !vm.busy) { pick.launch(arrayOf("*/*")) }
            else Primary(word(R.string.save_backup), !loading && (!protecting || password.length >= 8 && password == repeated)) {
                create.launch("BillFlow-" + vm.today.numeric.replace('/', '-') + ".billflow")
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (result.isNotEmpty()) Text(result)
        }
    }
    restore?.let { book ->
        Confirm(word(R.string.replace_data), word(R.string.restore_warning, book.people.size, book.plans.size, book.payments.size),
            word(R.string.restore), { restore = null }) {
            vm.save(book, restoring = true) {
                vm.selected = vm.today
                vm.show(Page.HOME)
                vm.message(word(R.string.restored))
            }
        }
    }
}
