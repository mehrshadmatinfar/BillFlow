package com.billflow.app

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private val vm: FlowModel by viewModels {
        viewModelFactory { initializer { FlowModel(application) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) vm.openReminder(intent.getStringExtra("show"))
        setContent { BillFlow(vm) }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.openReminder(intent.getStringExtra("show"))
    }
    override fun onResume() {
        super.onResume()
        vm.refresh()
    }
}

enum class Page(val textId: Int, val icon: ImageVector) {
    HOME(R.string.home, Icons.Rounded.Home),
    CALENDAR(R.string.calendar, Icons.Rounded.CalendarMonth),
    PLANS(R.string.plans, Icons.AutoMirrored.Rounded.ReceiptLong),
    PEOPLE(R.string.people, Icons.Rounded.People),
    CALCULATOR(R.string.calculator, Icons.Rounded.Calculate),
    HISTORY(R.string.history, Icons.Rounded.History),
    CHARGES(R.string.charges, Icons.Rounded.Apartment),
    BACKUP(R.string.backup_restore, Icons.Rounded.FolderCopy),
    SETTINGS(R.string.reminders, Icons.Rounded.Notifications),
    PREFERENCES(R.string.settings, Icons.Rounded.Settings),
    LANGUAGE(R.string.language, Icons.Rounded.Language),
    ABOUT(R.string.about, Icons.Rounded.Info),
    PROFILE(R.string.profile, Icons.Rounded.Person),
    PLAN(R.string.details, Icons.AutoMirrored.Rounded.EventNote),
    EDIT(R.string.new_plan, Icons.Rounded.Add),
    PAY(R.string.record, Icons.Rounded.Payments);

    val title get() = word(textId)
}

data class Screen(val page: Page, val id: String = "", val person: String = "",
    val kind: Kind = Kind.OTHER, val date: Jalali? = null, val target: Int? = null, val incoming: Boolean? = null)

class FlowModel(val app: Application) : AndroidViewModel(app) {
    var book by mutableStateOf(Book())
        private set
    var ready by mutableStateOf(false)
    var damaged by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var allowed by mutableStateOf(false)
    var today by mutableStateOf(Jalali.today())
    var selected by mutableStateOf(today)
    var hidden by mutableStateOf(false)
    var promptPermission by mutableStateOf(false)
    private var stack by mutableStateOf(listOf(Screen(Page.HOME)))
    val screen get() = stack.last()
    val root get() = stack.size == 1
    val accounts by derivedStateOf { book.accounts() }
    val dues by derivedStateOf { accounts.flatMap { it.dues }.sortedBy { it.date } }
    val people by derivedStateOf { book.people.associateBy { it.id } }
    fun show(page: Page) { stack = listOf(Screen(page)) }
    fun push(s: Screen) { stack = stack + s }
    fun selectProfileDirection(personId: String, incoming: Boolean) {
        if (screen.page == Page.PROFILE && screen.id == personId) {
            stack = stack.dropLast(1) + screen.copy(incoming = incoming)
        }
    }
    fun back() {
        if (root) show(Page.HOME) else stack = stack.dropLast(1)
    }
    fun openReminder(key: String?) {
        if (key == null) return
        show(Page.HOME)
        if (key == "charges") push(Screen(Page.CHARGES)) else push(Screen(Page.PLAN, key))
    }
    fun add(kind: Kind, person: String = "", date: Jalali = today, incoming: Boolean? = null) =
        push(Screen(Page.EDIT, person = person, kind = kind, date = date, incoming = incoming))
    fun message(s: String) = Toast.makeText(app, s, Toast.LENGTH_LONG).show()
    fun amount(value: Long) = if (hidden) "••••" else value.money()

    init {
        viewModelScope.launch {
            try {
                book = withContext(Dispatchers.IO) { Files.read(app) }
            } catch (_: Exception) {
                damaged = true
                show(Page.BACKUP)
            }
            ready = true
            refresh()
        }
    }

    fun refresh() {
        val now = Jalali.today()
        if (selected == today) selected = now
        today = now
        allowed = Reminders.available(app)
        if (ready && !damaged) viewModelScope.launch(Dispatchers.IO) {
            runCatching { Reminders.refresh(app, book) }
        }
    }

    fun save(b: Book, restoring: Boolean = false, done: () -> Unit = {}) {
        if (busy || (damaged && !restoring)) return
        busy = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { Files.write(app, b) }
                val newReminders = b.notifications && (!book.notifications || restoring ||
                    b.plans.any { p -> p.remind && book.plans.none { it.id == p.id && it.remind } })
                book = b
                damaged = false
                done()
                refresh()
                if (newReminders && !allowed) promptPermission = true
            } catch (e: Exception) {
                message(word(R.string.save_error))
            } finally { busy = false }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillFlow(vm: FlowModel) {
    AppTheme {
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            vm.refresh()
            if (!it) vm.message(word(R.string.notifications_off))
        }
        LaunchedEffect(vm.promptPermission) {
            if (vm.promptPermission && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            vm.promptPermission = false
        }
        LaunchedEffect(Unit) {
            while (true) {
                delay(60_000)
                if (vm.today != Jalali.today()) vm.refresh()
            }
        }
        if (!vm.ready) {
            Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@AppTheme
        }
        val drawer = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val s = vm.screen
        val tabs = Page.entries.take(4)
        val isTab = vm.root && s.page in tabs
        var quick by remember { mutableStateOf(false) }
        BackHandler(drawer.isOpen || !vm.root || s.page != Page.HOME && !vm.damaged || vm.busy) {
            if (drawer.isOpen) scope.launch { drawer.close() }
            else if (!vm.busy) vm.back()
        }
        ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = isTab, drawerContent = {
            ModalDrawerSheet(Modifier.width(310.dp), drawerContainerColor = Paper) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.logo), null, Modifier.size(68.dp).padding(6.dp))
                        Text("BillFlow", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Page.entries.takeWhile { it != Page.PROFILE }.forEachIndexed { index, p ->
                        if (index == 4 || index == 7 || index == 9) HorizontalDivider(Modifier.padding(12.dp), color = Line)
                        NavigationDrawerItem(label = { Text(p.title) }, icon = { Icon(p.icon, null) },
                            selected = p == s.page, onClick = {
                                scope.launch { drawer.close() }
                                if (p in tabs) vm.show(p) else vm.push(Screen(p))
                            })
                    }
                    Hint(word(R.string.stored, BuildConfig.VERSION_NAME), Modifier.padding(16.dp))
                }
            }
        }) {
            Scaffold(containerColor = Bg, topBar = {
                TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                    title = {
                        Text(if (s.page == Page.HOME) "BillFlow" else if (s.page == Page.EDIT && s.id.isNotBlank())
                            word(R.string.edit_plan) else s.page.title, fontWeight = FontWeight.Bold, color = Ink,
                            fontSize = if (s.page == Page.HOME) 25.sp else 21.sp)
                    }, navigationIcon = {
                        if (!vm.damaged) IconButton(onClick = {
                            if (isTab) scope.launch { drawer.open() } else vm.back()
                        }) {
                            Icon(if (isTab) Icons.Rounded.Menu else Icons.AutoMirrored.Rounded.ArrowBack,
                                if (isTab) word(R.string.menu) else word(R.string.back), tint = Ink)
                        }
                    }, actions = {
                        if (isTab) {
                            if (s.page == Page.HOME) {
                                IconButton(onClick = { vm.push(Screen(Page.HISTORY)) }) {
                                    Icon(Icons.Rounded.History, word(R.string.history), tint = Ink)
                                }
                            }
                            IconButton(onClick = { vm.push(Screen(Page.SETTINGS)) }) {
                                Icon(Icons.Rounded.NotificationsNone, word(R.string.reminders), tint = Ink)
                            }
                        }
                    })
            }, bottomBar = {
                if (isTab) Surface(shadowElevation = 6.dp, color = Paper) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        tabs.forEachIndexed { i, p ->
                            if (i == 2) FloatingActionButton(onClick = { quick = true },
                                containerColor = Accent, contentColor = MaterialTheme.colorScheme.onPrimary, shape = RoundedCornerShape(19.dp),
                                elevation = FloatingActionButtonDefaults.elevation(3.dp)) {
                                Icon(Icons.Rounded.Add, word(R.string.add), Modifier.size(30.dp))
                            }
                            val on = s.page == p
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                .clickable { vm.show(p) }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.clip(CircleShape).background(if (on) Mint else Color.Transparent)
                                    .padding(horizontal = 15.dp, vertical = 4.dp)) {
                                    Icon(p.icon, null, tint = if (on) Accent else Muted)
                                }
                                Text(p.title, fontSize = 12.sp, color = if (on) Accent else Muted,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                }
            }) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
                    contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
                            key(if (s.page == Page.PROFILE) s.id else s) {
                                when (s.page) {
                                    Page.HOME -> Home(vm)
                                    Page.CALENDAR -> CalendarScreen(vm)
                                    Page.PLANS -> Plans(vm)
                                    Page.PEOPLE -> People(vm)
                                    Page.CALCULATOR -> Calculator(vm)
                                    Page.HISTORY -> History(vm, s)
                                    Page.BACKUP -> Backup(vm)
                                    Page.SETTINGS -> Settings(vm)
                                    Page.PREFERENCES -> Preferences(vm)
                                    Page.LANGUAGE -> Form { LanguageChoices(vm) }
                                    Page.ABOUT -> About(vm)
                                    Page.PROFILE -> Profile(vm, s)
                                    Page.PLAN -> PlanDetail(vm, s)
                                    Page.EDIT -> EditPlan(vm, s)
                                    Page.CHARGES -> Charges(vm)
                                    Page.PAY -> Pay(vm, s)
                                }
                            }
                    }
                    if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        if (quick) AddSheet(vm, if (s.page == Page.CALENDAR) vm.selected else vm.today) { quick = false }
    }
}
