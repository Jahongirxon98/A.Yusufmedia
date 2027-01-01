package uz.ayusuf.media.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.ayusuf.media.R
import uz.ayusuf.media.core.Render
import uz.ayusuf.media.core.tr

object C {
    val bg = Color(0xFF000000); val panel = Color(0xFF121315); val card = Color(0xFF1C1D20); val card2 = Color(0xFF2A2C30)
    val line = Color(0xFF35373C); val text = Color(0xFFF7F7F8); val dim = Color(0xFFA3A6AD); val off = Color(0xFF5F636B)
    val silver = Color(0xFFD5D7DB); val bad = Color(0xFFFF6B60); val good = Color(0xFF58D68D)
    // Yo‘laklarni farqlash uchun sokin ranglar
    val laneText = Color(0xFF6E6A9C); val laneMedia = Color(0xFF3F7C86); val laneMusic = Color(0xFF3E7A5C); val laneVoice = Color(0xFF9A6B45); val laneMeme = Color(0xFF96566B)
    val metal = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFB9BCC2), Color(0xFFF2F3F5), Color(0xFFA7AAB1)))
}

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = Color.White, onPrimary = Color.Black, background = C.bg, surface = C.panel, onSurface = C.text, onBackground = C.text, secondary = C.silver, surfaceVariant = C.card, onSurfaceVariant = C.dim, surfaceContainerHigh = C.card, surfaceContainer = C.card, outline = C.line, secondaryContainer = C.card2, onSecondaryContainer = C.text, error = C.bad),
) { CompositionLocalProvider(LocalContentColor provides C.text, content = content) }

@Composable
fun T(s: String, size: Int = 14, color: Color = C.text, bold: Boolean = false, modifier: Modifier = Modifier, max: Int = 9, align: TextAlign? = null) =
    Text(s, modifier, color, size.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = max, overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = (size * 1.32f).sp)

@Composable
fun Logo(size: Dp) = Image(painterResource(R.drawable.logo), "Ramz-film media", Modifier.size(size))

@Composable
fun Primary(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Row(modifier.heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp)).background(if (enabled) Color.White else C.card2).clickable(enabled, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), if (enabled) Color.Black else C.off); Spacer(Modifier.width(8.dp)) }
        T(label, 15, if (enabled) Color.Black else C.off, true, max = 2, align = TextAlign.Center)
    }

@Composable
fun Ghost(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color = C.text, onClick: () -> Unit) =
    Row(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, C.line, RoundedCornerShape(14.dp)).background(C.card).clickable(enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp).alpha(if (enabled) 1f else .4f), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(19.dp), color); Spacer(Modifier.width(7.dp)) }
        T(label, 14, color, true, max = 2, align = TextAlign.Center)
    }

@Composable
fun Chip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) Color.White else C.card2).clickable(onClick = onClick).padding(horizontal = 15.dp, vertical = 9.dp), Alignment.Center) { T(label, 13, if (on) Color.Black else C.text, on, max = 1) }

@Composable
fun <X> Chips(items: List<X>, sel: (X) -> Boolean, label: (X) -> String, modifier: Modifier = Modifier, onPick: (X) -> Unit) =
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) { items(items) { Chip(label(it), sel(it)) { onPick(it) } } }

/** Belgi va tagida qisqa nom. */
@Composable
fun ToolBtn(icon: ImageVector, label: String, on: Boolean = false, enabled: Boolean = true, tint: Color = C.text, onClick: () -> Unit) =
    Column(Modifier.width(76.dp).heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(if (on) C.card2 else Color.Transparent).clickable(enabled, onClick = onClick).padding(vertical = 8.dp, horizontal = 2.dp).alpha(if (enabled) 1f else .35f), Arrangement.Top, Alignment.CenterHorizontally) {
        Icon(icon, label, Modifier.size(24.dp), if (tint == C.text && on) Color.White else tint); Spacer(Modifier.height(5.dp)); T(label, 11, if (on) C.text else C.dim, max = 2, align = TextAlign.Center)
    }

@Composable
fun IconBtn(icon: ImageVector, desc: String, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = C.text, onClick: () -> Unit) =
    Box(modifier.size(48.dp).clip(CircleShape).clickable(enabled, onClick = onClick), Alignment.Center) { Icon(icon, desc, Modifier.size(24.dp), if (enabled) tint else C.off) }

@Composable
fun Slide(label: String, v: Float, range: ClosedFloatingPointRange<Float>, show: (Float) -> String, onDone: () -> Unit = {}, onChange: (Float) -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(label, 13, C.dim); T(show(v), 13, bold = true) }
        Slider(v.coerceIn(range), onChange, onValueChangeFinished = onDone, valueRange = range, modifier = Modifier.height(36.dp), colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = C.silver, inactiveTrackColor = C.card2))
    }

@Composable
fun Toggle(label: String, on: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 18.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { T(label, 14); if (sub != null) T(sub, 12, C.dim) }
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Color.White, uncheckedThumbColor = C.dim, uncheckedTrackColor = C.card2, uncheckedBorderColor = C.line))
    }

@Composable
fun Swatches(sel: Int?, onPick: (Int) -> Unit) = LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
    items(Render.colors) { c -> Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c)).border(if (sel == c) 3.dp else 1.dp, if (sel == c) Color.White else C.line, CircleShape).clickable { onPick(c) }) }
}

@Composable
fun Label(s: String) = T(s, 13, C.dim, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 6.dp))

/** Pastdan chiqadigan oyna. Yopishda animatsiya; orqaga tugmasi ham yopadi. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, full: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var vis by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { vis = true }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color(0xA6000000)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        AnimatedVisibility(vis, Modifier.align(Alignment.BottomCenter), slideInVertically(tween(220)) { it / 2 } + fadeIn(), slideOutVertically { it } + fadeOut()) {
            Column(Modifier.fillMaxWidth().then(if (full) Modifier.fillMaxHeight(.92f) else Modifier.heightIn(max = 620.dp)).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(C.panel).pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(title, 17, bold = true, modifier = Modifier.weight(1f)); IconBtn(I.close, tr("Yopish", "Закрыть"), onClick = onClose) }
                content()
            }
        }
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, no: String = tr("Bekor", "Отмена"), danger: Boolean = false, onNo: () -> Unit, extra: (@Composable () -> Unit)? = null, onYes: () -> Unit) = AlertDialog(onDismissRequest = onNo, containerColor = C.card,
    title = { T(title, 18, bold = true) }, text = { Column { if (text.isNotEmpty()) T(text, 14, C.dim, max = 14); extra?.invoke() } },
    confirmButton = { TextButton(onYes) { T(yes, 15, if (danger) C.bad else Color.White, true) } }, dismissButton = { if (no.isNotEmpty()) TextButton(onNo) { T(no, 15, C.dim) } })

@Composable
fun Field(v: String, hint: String, modifier: Modifier = Modifier, lines: Int = 1, onChange: (String) -> Unit) = OutlinedTextField(v, onChange, modifier.fillMaxWidth(), placeholder = { T(hint, 15, C.off) }, singleLine = lines == 1, maxLines = lines, textStyle = TextStyle(C.text, 16.sp),
    shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.silver, unfocusedBorderColor = C.line, cursorColor = Color.White, focusedContainerColor = C.card, unfocusedContainerColor = C.card))

/** Uzoq ish: foiz, matn va bekor qilish. Xato bo‘lsa sababi va qayta urinish. */
class Busy(private val scope: CoroutineScope) {
    var p by mutableStateOf<Float?>(null); var msg by mutableStateOf(""); var error by mutableStateOf<String?>(null); var toast by mutableStateOf<String?>(null); var short by mutableStateOf<uz.ayusuf.media.core.ShortageException?>(null)
    private var job: Job? = null; private var again: (() -> Unit)? = null; private var next: (() -> Unit)? = null
    val on get() = p != null
    fun run(start: String, block: suspend (uz.ayusuf.media.core.OnP) -> Unit) {
        if (on) { next = { run(start, block) }; return }; p = 0f; msg = start; error = null; again = { run(start, block) }
        job = scope.launch { try { block { q, m -> p = q; if (m.isNotEmpty()) msg = m } } catch (e: CancellationException) { } catch (e: uz.ayusuf.media.core.ShortageException) { short = e } catch (e: Throwable) { error = e.message ?: e.toString() } finally { p = null; next?.let { next = null; it() } } }
    }
    fun cancel() { next = null; job?.cancel(); p = null }
    fun retry() { error = null; again?.invoke() }
    fun say(s: String) { toast = s }
}

@Composable
fun BusyUi(b: Busy) {
    if (b.on) {
        BackHandler { b.cancel() }
        Box(Modifier.fillMaxSize().background(Color(0xCC000000)).pointerInput(Unit) { detectTapGestures { } }, Alignment.Center) {
            Column(Modifier.padding(32.dp).widthIn(max = 340.dp).clip(RoundedCornerShape(20.dp)).background(C.card).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) { CircularProgressIndicator({ b.p ?: 0f }, Modifier.size(84.dp), Color.White, 5.dp, C.card2); T("${((b.p ?: 0f) * 100).toInt()}%", 17, bold = true) }
                Spacer(Modifier.height(16.dp)); T(b.msg, 14, C.dim, align = TextAlign.Center); Spacer(Modifier.height(16.dp)); Ghost(tr("Bekor qilish", "Отменить")) { b.cancel() }
            }
        }
    }
    b.error?.let { e -> Ask(tr("Bajarilmadi", "Не получилось"), e, tr("Qayta urinish", "Повторить"), tr("Yopish", "Закрыть"), onNo = { b.error = null }) { b.retry() } }
    ToastUi(b)
}

@Composable
fun ToastUi(b: Busy) {
    LaunchedEffect(b.toast) { if (b.toast != null) { delay(3200); b.toast = null } }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 58.dp, start = 24.dp, end = 24.dp), Alignment.TopCenter) {
        AnimatedVisibility(b.toast != null, enter = fadeIn(), exit = fadeOut()) { var s by remember { mutableStateOf("") }; b.toast?.let { s = it }; Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xF2F2F3F5)).padding(horizontal = 16.dp, vertical = 11.dp)) { T(s, 14, Color.Black, align = TextAlign.Center) } }
    }
}

@Composable
fun LangSwitch() {
    val c = androidx.compose.ui.platform.LocalContext.current
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(C.card2).padding(3.dp)) {
        for (r in listOf(false, true)) Box(Modifier.size(44.dp, 38.dp).clip(RoundedCornerShape(18.dp)).background(if (uz.ayusuf.media.core.Lang.ru == r) Color.White else Color.Transparent).clickable { uz.ayusuf.media.core.Lang.set(c, r) }, Alignment.Center) { T(if (r) "RU" else "UZ", 13, if (uz.ayusuf.media.core.Lang.ru == r) Color.Black else C.dim, true) }
    }
}
