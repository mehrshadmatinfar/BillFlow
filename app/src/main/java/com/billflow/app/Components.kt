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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.*
import androidx.compose.ui.window.Dialog

@Composable
fun Form(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp, 10.dp, 20.dp, 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Paper).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun Heading(title: String, action: String? = null, click: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 19.sp, color = Ink, fontWeight = FontWeight.Bold)
        if (action != null) TextButton(onClick = click) { Text(action, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable fun Hint(text: String, mod: Modifier = Modifier, color: Color = Muted) {
    Text(text, mod, fontSize = 13.sp, lineHeight = 19.sp, color = color)
}

@Composable fun Glyph(icon: ImageVector, bg: Color = Mint, tint: Color = Accent) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun Avatar(person: Person, large: Boolean = false) {
    val image = remember(person.photo) { if (person.photo.isBlank()) null else Photos.bitmap(person.photo)?.asImageBitmap() }
    val shape = if (person.bank) RoundedCornerShape(16.dp) else CircleShape
    val bg = if (person.bank) Lilac else Mint
    Box(Modifier.size(if (large) 82.dp else 46.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, person.display, Modifier.fillMaxSize())
        else if (person.bank) Icon(Icons.Rounded.AccountBalance, null,
            Modifier.size(if (large) 40.dp else 24.dp), tint = Violet)
        else Text(person.name.trim().split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.take(1).uppercase() }, fontSize = if (large) 26.sp else 16.sp,
            fontWeight = FontWeight.Bold, color = Accent)
    }
}

@Composable
fun ActionRow(icon: ImageVector, title: String, sub: String = "", bg: Color = Mint,
    tint: Color = Accent, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = click)
        .padding(6.dp, 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Glyph(icon, bg, tint)
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold)
            if (sub.isNotBlank()) Hint(sub)
        }
        Icon(if (Display.persian) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

@Composable
fun Empty(icon: ImageVector, title: String, sub: String, button: String? = null, click: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Paper).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Glyph(icon)
        Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Text(sub, color = Muted, fontSize = 14.sp, lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (button != null) TextButton(onClick = click) { Text(button) }
    }
}

@Composable
fun Primary(title: String, enabled: Boolean = true, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp)) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Options(names: List<String>, index: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp)) {
        names.forEachIndexed { i, text ->
            val selected = i == index
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .background(if (selected) Paper else Color.Transparent)
                .clickable { onSelect(i) }.heightIn(min = 42.dp).padding(3.dp), contentAlignment = Alignment.Center) {
                Text(text, fontSize = 14.sp, color = if (selected) Accent else Muted, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun Toggle(title: String, value: Boolean, sub: String = "", set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { set(!value) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, color = Ink)
            if (sub.isNotEmpty()) Hint(sub)
        }
        Switch(value, onCheckedChange = set)
    }
}

private object Thousands : VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): TransformedText {
        val n = text.length
        val out = buildString {
            text.forEachIndexed { i, c ->
                if (i > 0 && (n - i) % 3 == 0) append(',')
                append(c)
            }
        }
        return TransformedText(androidx.compose.ui.text.AnnotatedString(out.localDigits()), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset == 0) 0 else
                offset + (n - 1) / 3 - (n - offset) / 3
            override fun transformedToOriginal(offset: Int) = out.take(offset).count { it != ',' }
        })
    }
}

fun digits(value: String) = value.filter { it.isDigit() }.map { it.digitToInt() }.joinToString("")
@Composable
fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text,
    limit: Int = 180, mod: Modifier = Modifier, set: (String) -> Unit) {
    val money = keyboard == KeyboardType.Number && limit == 15
    OutlinedTextField(value = value, onValueChange = { input ->
        val v = if (keyboard == KeyboardType.Number) digits(input) else input
        if (v.length <= limit) set(v)
    }, label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = mod.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        singleLine = limit != 4000, maxLines = if (limit == 4000) 5 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = when {
            money -> Thousands
            keyboard == KeyboardType.Password -> PasswordVisualTransformation()
            else -> VisualTransformation.None
        })
}

@Composable
fun MoneyField(label: String, value: String, set: (String) -> Unit) =
    Field(label, value, KeyboardType.Number, 15, set = set)

@Composable
fun Confirm(title: String, text: String, accept: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = confirm) { Text(accept) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(word(R.string.cancel)) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(vm: FlowModel, date: Jalali, close: () -> Unit) {
    var contact by remember { mutableStateOf(false) }
    if (contact) {
        PersonDialog(vm, null, close) { close() }
        return
    }
    ModalBottomSheet(onDismissRequest = close, containerColor = Paper,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 0.dp, 20.dp, 28.dp)) {
            Heading(word(R.string.add_to_app))
            Hint(date.label)
            ActionRow(Icons.Rounded.House, word(R.string.rent), word(R.string.rent_directions)) { close(); vm.add(Kind.RENT, date = date) }
            ActionRow(Icons.Rounded.AccountBalance, word(R.string.installment), word(R.string.loan_hint), Lilac, Violet) {
                close(); vm.add(Kind.LOAN, date = date)
            }
            ActionRow(Icons.Rounded.Apartment, word(R.string.charges), word(R.string.apply_people), Peach, Coral) {
                close(); vm.push(Screen(Page.CHARGES, date = date))
            }
            ActionRow(Icons.Rounded.SwapVert, word(R.string.other_entry), word(R.string.one_or_recurring), Sky, Blue) {
                close(); vm.add(Kind.OTHER, date = date)
            }
            ActionRow(Icons.Rounded.Payments, word(R.string.record), word(R.string.part_or_full)) {
                close(); vm.push(Screen(Page.PAY))
            }
            ActionRow(Icons.Rounded.PersonAdd, word(R.string.person_bank), bg = Lilac, tint = Violet) { contact = true }
        }
    }
}
