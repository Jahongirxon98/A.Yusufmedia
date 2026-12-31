package uz.ayusuf.media

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.ayusuf.media.core.*
import uz.ayusuf.media.ui.*

class App : Application() {
    override fun onCreate() { super.onCreate(); Lang.load(this); Render.init(this); Templates.load(this); Music.load(this); Thread { Store.clean(this) }.start() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) { enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0)); super.onCreate(b); setContent { AppTheme { Root() } } }
}

private sealed interface Screen {
    data object Home : Screen
    class Tray(val mode: Mode, val pid: String) : Screen
    class Auto(val pid: String) : Screen
    class Edit(val p: Project) : Screen
    class Export(val p: Project, val from: Screen) : Screen
}

@Composable
fun Root() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var s by remember { mutableStateOf<Screen>(Screen.Home) }; var tab by remember { mutableIntStateOf(0) }; var tray by remember { mutableStateOf(listOf<Clip>()) }; val busy = remember { Busy(scope) }
    fun begin(m: Mode) { tray = emptyList(); s = Screen.Tray(m, newId()) }
    fun drop(pid: String) { scope.launch(Dispatchers.IO) { if (!java.io.File(Store.dir(ctx, pid), "project.json").exists()) Store.delete(ctx, pid) }; s = Screen.Home }
    fun export(p: Project) { val from = s; s = Screen.Export(p, from) }
    Box(Modifier.fillMaxSize().background(C.bg)) {
        when (val x = s) {
            Screen.Home -> HomeScreen(tab, { tab = it }, { begin(Mode.Auto) }, { begin(Mode.Manual) }, { p -> s = Screen.Edit(Store.load(ctx, p.id) ?: p) }, { begin(Mode.Tpl(it)) }, { busy.run(tr("Namuna tayyorlanmoqda", "Готовим пример")) { val p = withContext(Dispatchers.IO) { Sample.project(ctx).also { Store.save(ctx, it); Store.writeCover(ctx, it) } }; s = Screen.Edit(p) } })
            is Screen.Tray -> TrayScreen(x.mode, x.pid, tray, { tray = it }, { drop(x.pid) }, { s = Screen.Edit(it) }, { s = Screen.Auto(x.pid) })
            is Screen.Auto -> AutoScreen(x.pid, tray, { s = Screen.Tray(Mode.Auto, x.pid) }, { s = Screen.Tray(Mode.Auto, x.pid) }, { s = Screen.Edit(it) }, ::export)
            is Screen.Edit -> key(x) { EditorScreen(x.p, { s = Screen.Home }, ::export) }
            is Screen.Export -> ExportScreen(x.p, { p -> scope.launch(Dispatchers.IO) { runCatching { Store.save(ctx, p) } }; s = Screen.Edit(p) }, { tab = 0; s = Screen.Home })
        }
        if (s == Screen.Home) BusyUi(busy)
    }
}
