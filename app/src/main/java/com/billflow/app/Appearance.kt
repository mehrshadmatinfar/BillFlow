package com.billflow.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

class BillFlowApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Display.load(this)
    }
}

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** Device preferences are kept outside the 1.0 financial file so old backups stay readable. */
object Display {
    private const val PREFS = "appearance"
    var mode by mutableStateOf(ThemeMode.LIGHT)
        private set
    var persian by mutableStateOf(false)
        private set
    private var resources by mutableStateOf<Resources?>(null)
    val locale get() = if (persian) Locale.forLanguageTag("fa-IR") else Locale.US

    fun load(c: Context) {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = ThemeMode.entries.find { it.name == prefs.getString("theme", null) } ?: ThemeMode.LIGHT
        setLocale(c, prefs.getBoolean("persian", false))
    }

    private fun setLocale(c: Context, fa: Boolean) {
        persian = fa
        val config = Configuration(c.resources.configuration).apply { setLocale(Display.locale) }
        resources = c.applicationContext.createConfigurationContext(config).resources
    }

    fun setLanguage(c: Context, fa: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("persian", fa).apply()
        setLocale(c, fa)
    }

    fun setTheme(c: Context, theme: ThemeMode) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("theme", theme.name).apply()
        mode = theme
    }

    fun string(@StringRes id: Int, vararg args: Any): String {
        val res = checkNotNull(resources)
        if (args.isEmpty()) return res.getString(id)
        val formatted = args.map { if (it is Number) it.toString().localDigits() else it }
        return res.getString(id, *formatted.toTypedArray())
    }
}

fun word(@StringRes id: Int, vararg args: Any) = Display.string(id, *args)
fun String.localDigits(): String = if (!Display.persian) this else buildString {
    for (c in this@localDigits) append(if (c in '0'..'9') '۰' + (c - '0') else c)
}

private val light = lightColorScheme(
    primary = Color(0xFF0065D6), onPrimary = Color.White, primaryContainer = Color(0xFFE0EEFF),
    onPrimaryContainer = Color(0xFF073875), secondaryContainer = Color(0xFFDCEBFF),
    onSecondaryContainer = Color(0xFF064A9A), secondary = Color(0xFF0C62C5),
    background = Color(0xFFF3F7FD), surface = Color.White, onSurface = Color(0xFF102642),
    onBackground = Color(0xFF102642), surfaceContainer = Color(0xFFF0F5FB),
    surfaceVariant = Color(0xFFE6EDF8), onSurfaceVariant = Color(0xFF526681),
    outline = Color(0xFF798BA6), outlineVariant = Color(0xFFD9E4F3), error = Color(0xFFAB3B31)
)
private val night = darkColorScheme(
    primary = Color(0xFF95C7FF), onPrimary = Color(0xFF002D61), primaryContainer = Color(0xFF153C69),
    onPrimaryContainer = Color(0xFFD6E8FF), secondaryContainer = Color(0xFF153C69),
    onSecondaryContainer = Color(0xFFCCE4FF), secondary = Color(0xFF94C5FF),
    background = Color(0xFF091425), surface = Color(0xFF12223A), onSurface = Color(0xFFE9F2FF),
    onBackground = Color(0xFFE9F2FF), surfaceContainer = Color(0xFF182A45),
    surfaceVariant = Color(0xFF20344F), onSurfaceVariant = Color(0xFFB4C7E0),
    outline = Color(0xFF8DA1BE), outlineVariant = Color(0xFF304662), error = Color(0xFFFFAA9B)
)

val Accent @Composable get() = MaterialTheme.colorScheme.primary
val Mint @Composable get() = MaterialTheme.colorScheme.primaryContainer
val Ink @Composable get() = MaterialTheme.colorScheme.onSurface
val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val Line @Composable get() = MaterialTheme.colorScheme.outlineVariant
val Bg @Composable get() = MaterialTheme.colorScheme.background
val Paper @Composable get() = MaterialTheme.colorScheme.surface
val Coral @Composable get() = MaterialTheme.colorScheme.error
private val isDark @Composable get() = Paper == night.surface
val Income @Composable get() = if (isDark) Color(0xFF70E4C0) else Color(0xFF00725B)
val Peach @Composable get() = if (isDark) Color(0xFF502D2A) else Color(0xFFFFE6E0)
val Violet @Composable get() = if (isDark) Color(0xFFD1BBFF) else Color(0xFF5941A0)
val Lilac @Composable get() = if (isDark) Color(0xFF352C56) else Color(0xFFECE7FF)
val Blue @Composable get() = if (isDark) Color(0xFF7EDEEA) else Color(0xFF076C89)
val Sky @Composable get() = if (isDark) Color(0xFF133C4A) else Color(0xFFD5F3FC)
val Deep = Color(0xFF063975)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = when (Display.mode) {
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
    }
    val activity = LocalContext.current as? MainActivity
    val current = LocalConfiguration.current
    val config = remember(current, Display.persian) {
        Configuration(current).apply { setLocale(Display.locale) }
    }
    DisposableEffect(activity, dark) {
        val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        onDispose {}
    }
    val direction = if (Display.persian) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalConfiguration provides config, LocalLayoutDirection provides direction) {
        MaterialTheme(colorScheme = if (dark) night else light) {
            key(Display.persian) { content() }
        }
    }
}

@Composable
fun LanguageChoices(vm: FlowModel) {
    Panel {
        Heading(word(R.string.language))
        listOf("English", "فارسی").forEachIndexed { index, name ->
            val selected = Display.persian == (index == 1)
            fun select() {
                Display.setLanguage(vm.app, index == 1)
                vm.refresh()
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(if (selected) Mint else Color.Transparent)
                .clickable { select() }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected, { select() })
                Text(name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun Preferences(vm: FlowModel) {
    Form {
        Panel {
            Heading(word(R.string.theme))
            Options(listOf(word(R.string.light), word(R.string.dark), word(R.string.system_theme)), Display.mode.ordinal) {
                Display.setTheme(vm.app, ThemeMode.entries[it])
            }
            Hint(word(R.string.system_theme_detail))
        }
        LanguageChoices(vm)
        Panel {
            for (p in listOf(Page.SETTINGS, Page.BACKUP, Page.ABOUT)) {
                ActionRow(p.icon, p.title) { vm.push(Screen(p)) }
            }
        }
    }
}

private const val REPO = "https://github.com/mehrshadmatinfar/BillFlow"

@Composable
fun About(vm: FlowModel) {
    fun open(url: String) {
        try {
            vm.app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            vm.message(word(R.string.action_unavailable))
        }
    }
    Form {
        Panel {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(92.dp).clip(RoundedCornerShape(24.dp)).background(Color.White),
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.logo), null, Modifier.size(82.dp))
                }
                Text("BillFlow", fontSize = 27.sp, color = Ink, fontWeight = FontWeight.Bold)
                Hint(word(R.string.version) + BuildConfig.VERSION_NAME)
                Spacer(Modifier.height(15.dp))
                Hint(word(R.string.developed))
                Text("Mehrshad Matinfar", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider()
            Text(word(R.string.open_source), color = Ink)
            ActionRow(Icons.Rounded.Code, word(R.string.source_github), "mehrshadmatinfar/BillFlow") { open(REPO) }
        }
        Panel {
            Heading(word(R.string.feedback))
            Hint(word(R.string.feedback_message))
            ActionRow(Icons.Rounded.NearMe, word(R.string.telegram), "@mehrshadmatinfar") {
                open("https://t.me/mehrshadmatinfar")
            }
            ActionRow(Icons.Rounded.BugReport, word(R.string.issues), word(R.string.view_issues)) {
                open("$REPO/issues")
            }
        }
    }
}
