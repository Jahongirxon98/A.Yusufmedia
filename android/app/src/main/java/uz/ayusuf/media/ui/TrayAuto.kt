package uz.ayusuf.media.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.ayusuf.media.core.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface Mode { data object Auto : Mode; data object Manual : Mode; class Tpl(val rs: List<Recipe>) : Mode { val r get() = rs[0]; val kesma get() = rs.size > 1 || r.kesma.isNotEmpty(); val title get() = if (rs.size == 1) r.title.s else tr("${rs.size} ta shablon", "Шаблонов: ${rs.size}") } }
fun newName() = tr("Loyiha ", "Проект ") + SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date())

@Composable
private fun Top(title: String, onBack: () -> Unit) = Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) { IconBtn(I.back, tr("Orqaga", "Назад"), onClick = onBack); T(title, 17, bold = true, max = 1) }

/** Material tanlash: tartib raqami, tortib tartiblash, olib tashlash. O‘qilmagan fayl nomi bilan ko‘rsatiladi, qolganlari qoladi. */
@Composable
fun TrayScreen(mode: Mode, pid: String, clips: List<Clip>, setClips: (List<Clip>) -> Unit, onBack: () -> Unit, onNext: (Project) -> Unit, onAuto: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val busy = remember { Busy(scope) }; var bad by remember { mutableStateOf(listOf<String>()) }; val cur by rememberUpdatedState(clips); var auto by rememberSaveable { mutableStateOf(clips.isEmpty()) }
    fun take(u: List<Uri>) = busy.run(tr("Fayllar o‘qilmoqda", "Читаем файлы")) { on -> val b = ArrayList<String>(); u.forEachIndexed { i, x -> on(i.toFloat() / u.size, tr("Fayl ${i + 1}/${u.size}", "Файл ${i + 1}/${u.size}")); try { val c = Store.importVisual(ctx, pid, x); if (!c.isPhoto && mode !is Mode.Manual) Analyzer.start(Store.tmp(ctx), c); setClips(cur + c); withFrameNanos { } } catch (e: ImportError) { b += e.message!! } }; bad = b }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { if (it.isNotEmpty()) take(it) }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) take(it) }
    LaunchedEffect(Unit) { if (auto) { auto = false; pick.launch(VISUAL) } }; BackHandler(!busy.on, onBack)
    fun makeK(m: Mode.Tpl) = busy.run(tr("Loyiha yig‘ilmoqda", "Собираем проект")) { on ->
        val p = withContext(Dispatchers.Default) { val md = Kesma.media(Store.tmp(ctx), cur) { i -> on(i.toFloat() / cur.size, tr("Eng yaxshi joylar tanlanmoqda ${i + 1}/${cur.size}", "Выбираем лучшие места ${i + 1}/${cur.size}")) }; Kesma.build(ctx, pid, m.title, md, Kesma.Pick(m.rs.map { it.id })) }
        withContext(Dispatchers.IO) { Store.save(ctx, p); Store.writeCover(ctx, p) }; onNext(p) }
    fun make(total: Long? = null) { (mode as? Mode.Tpl)?.let { if (it.kesma) { makeK(it); return } }; val r = (mode as? Mode.Tpl)?.r; busy.run(tr("Loyiha yig‘ilmoqda", "Собираем проект")) { on ->
        val p = withContext(Dispatchers.Default) { if (r != null) { val st = LongArray(cur.size) { -1 }; cur.forEach { if (!it.isPhoto) Analyzer.start(Store.tmp(ctx), it) }
            for ((i, c) in cur.withIndex()) if (!c.isPhoto) { on(i.toFloat() / cur.size, tr("Eng yaxshi joylar tanlanmoqda ${i + 1}/${cur.size}", "Выбираем лучшие места ${i + 1}/${cur.size}")); val f = runCatching { Analyzer.analyze(Store.tmp(ctx), c) }.getOrDefault(emptyList()); st[i] = Analyzer.windows(f, c.srcDurUs, minOf(c.srcDurUs, (total ?: r.durUs) / cur.size + 300_000))[0].first }
            Templates.build(ctx, pid, r.title.s, cur, r, total ?: r.durUs, start = { i, _ -> maxOf(0, st[i]) }) } else Project(id = pid, name = newName(), clips = cur.map { it.copy(id = newId()) }) }
        withContext(Dispatchers.IO) { Store.save(ctx, p); Store.writeCover(ctx, p) }; onNext(p) } }
    Box(Modifier.fillMaxSize().background(C.bg)) { Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Top(when (mode) { is Mode.Tpl -> mode.title; Mode.Auto -> tr("Avtomontaj", "Автомонтаж"); else -> tr("Yangi loyiha", "Новый проект") }, onBack)
        T(when { clips.isEmpty() -> tr("Foto va videolarni belgilang", "Отметьте фото и видео"); mode is Mode.Tpl && !mode.kesma -> tr("Tanlandi: ${clips.size}. Tavsiya: ${mode.r.assets} ta. Bosib turib tartiblang.", "Выбрано: ${clips.size}. Рекомендуем: ${mode.r.assets}. Удерживайте, чтобы переставить."); else -> tr("Tanlandi: ${clips.size}. Bosib turib tartiblang.", "Выбрано: ${clips.size}. Удерживайте, чтобы переставить.") }, 13, C.dim, modifier = Modifier.padding(horizontal = 18.dp))
        if (bad.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(16.dp, 8.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF331A18)).padding(14.dp)) { bad.forEach { T("• $it", 13, C.bad) }; T(tr("Qolgan fayllar joyida. Shu faylni boshqasi bilan almashtiring.", "Остальные файлы на месте. Замените этот файл другим."), 12, C.dim) }
        Grid(clips, setClips, Modifier.weight(1f)) { pick.launch(VISUAL) }
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Galereya", "Галерея"), Modifier.weight(1f), I.photo) { pick.launch(VISUAL) }; Ghost(tr("Fayllardan", "Из файлов"), Modifier.weight(1f), I.folder) { docs.launch(arrayOf("video/*", "image/*")) } }
        Primary(when (mode) { Mode.Manual -> tr("Montajni boshlash", "Начать монтаж"); Mode.Auto -> tr("Davom etish", "Продолжить"); is Mode.Tpl -> tr("Yig‘ish", "Собрать") }, Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 14.dp), enabled = clips.isNotEmpty()) { if (mode == Mode.Auto) onAuto() else make() }
    }
        busy.short?.let { e -> ShortAsk(e, { busy.short = null; pick.launch(VISUAL) }, { busy.short = null }) { busy.short = null; make(it) } }; BusyUi(busy) }
}

/** Material yetmasa: roziliksiz takrorlanmaydi va qora joy qolmaydi. */
@Composable
fun ShortAsk(e: ShortageException, more: () -> Unit, close: () -> Unit, short: (Long) -> Unit) { val s = (e.possibleUs / US) * US
    Ask(tr("Material yetmayapti", "Не хватает материала"), tr("Rolik ${fmtTime(e.needUs)} bo‘lishi kerak, tanlangan videolar esa ${fmtTime(e.possibleUs, true)}. Yana fayl qo‘shing yoki qisqaroq rolik yig‘ing.", "Ролик должен длиться ${fmtTime(e.needUs)}, а выбрано ${fmtTime(e.possibleUs, true)}. Добавьте файлы или соберите короче."), tr("Yana fayl qo‘shish", "Добавить файлы"), if (s >= US) tr("Qisqaroq rolik (${fmtTime(s)})", "Короче (${fmtTime(s)})") else tr("Yopish", "Закрыть"), onNo = { if (s >= US) short(s) else close() }, onYes = more) }

@Composable
private fun Grid(l: List<Clip>, set: (List<Clip>) -> Unit, m: Modifier, add: () -> Unit) {
    val st = rememberLazyGridState(); val cur by rememberUpdatedState(l); var drag by remember { mutableStateOf<String?>(null) }; var off by remember { mutableStateOf(Offset.Zero) }
    LazyVerticalGrid(GridCells.Fixed(3), m.fillMaxWidth().pointerInput(Unit) { detectDragGesturesAfterLongPress(onDragStart = { o -> st.layoutInfo.visibleItemsInfo.firstOrNull { o.x.toInt() in it.offset.x..(it.offset.x + it.size.width) && o.y.toInt() - st.layoutInfo.beforeContentPadding in it.offset.y..(it.offset.y + it.size.height) }?.let { drag = it.key as? String; off = Offset.Zero } }, onDragEnd = { drag = null }, onDragCancel = { drag = null }) { c, d -> c.consume(); off += d
        val me = st.layoutInfo.visibleItemsInfo.firstOrNull { it.key == drag } ?: return@detectDragGesturesAfterLongPress; val cx = me.offset.x + me.size.width / 2 + off.x; val cy = me.offset.y + me.size.height / 2 + off.y
        val to = st.layoutInfo.visibleItemsInfo.firstOrNull { it.key != drag && it.key != "+" && cx.toInt() in it.offset.x..(it.offset.x + it.size.width) && cy.toInt() in it.offset.y..(it.offset.y + it.size.height) }
        if (to != null) { val a = cur.indexOfFirst { it.id == drag }; val b = cur.indexOfFirst { it.id == to.key }; if (a >= 0 && b >= 0) { off += Offset((me.offset.x - to.offset.x).toFloat(), (me.offset.y - to.offset.y).toFloat()); set(cur.toMutableList().also { it.add(b, it.removeAt(a)) }) } } } },
        st, PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(l, { it.id }) { c -> val on = drag == c.id; val b by produceState(Thumbs.peek(c.path, c.isPhoto, c.srcDurUs / 3), c.path) { value = value ?: Thumbs.get(c.path, c.isPhoto, c.srcDurUs / 3, 200) }
            Box((if (on) Modifier.zIndex(2f).graphicsLayer { translationX = off.x; translationY = off.y; scaleX = 1.06f; scaleY = 1.06f } else Modifier).aspectRatio(.8f).clip(RoundedCornerShape(14.dp)).background(C.card2)) { b?.let { Image(it.asImageBitmap(), c.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Box(Modifier.padding(6.dp).size(26.dp).clip(CircleShape).background(Color.White), Alignment.Center) { T("${l.indexOf(c) + 1}", 13, Color.Black, true) }
                Box(Modifier.align(Alignment.TopEnd).size(44.dp).clickable { set(l.filter { it.id != c.id }) }, Alignment.Center) { Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xB3000000)), Alignment.Center) { Icon(I.close, tr("Olib tashlash", "Убрать"), Modifier.size(16.dp)) } }
                Box(Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000)).padding(6.dp, 2.dp)) { T(if (c.isPhoto) tr("Foto", "Фото") else fmtTime(c.srcDurUs), 11) } } }
        item(key = "+") { Box(Modifier.aspectRatio(.8f).clip(RoundedCornerShape(14.dp)).border(1.dp, C.line, RoundedCornerShape(14.dp)).clickable(onClick = add), Alignment.Center) { Icon(I.add, tr("Qo‘shish", "Добавить"), Modifier.size(30.dp), C.dim) } }
    }
}

/** Avtomontaj sozlamasi va natijasi. */
@Composable
fun AutoScreen(pid: String, clips: List<Clip>, onBack: () -> Unit, onMore: () -> Unit, onEdit: (Project) -> Unit, onExport: (Project) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val busy = remember { Busy(scope) }; var sec by remember { mutableIntStateOf(15) }; var mood by remember { mutableStateOf(AutoMontage.moods[0]) }; var mus by remember { mutableStateOf<AudioTrack?>(null) }; var none by remember { mutableStateOf(false) }; var sheet by remember { mutableStateOf(false) }
    val hist = remember { mutableStateListOf<Project>() }; var at by remember { mutableIntStateOf(-1) }; var seed by remember { mutableIntStateOf(0) }; val p = hist.getOrNull(at); val name = remember { newName() }; var total by remember { mutableLongStateOf(0L) }
    val pv = remember { Preview(ctx.applicationContext) }; Ticker(pv); DisposableEffect(Unit) { onDispose { pv.release(); Listen.stop() } }; androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { pv.pause() }
    fun put(x: Project, play: Boolean = true) { while (hist.size > at + 1) hist.removeAt(hist.lastIndex); hist += x; at = hist.lastIndex; pv.set(x); if (play) { pv.seek(0); pv.play() }; scope.launch(Dispatchers.IO) { runCatching { Store.save(ctx, x); Store.writeCover(ctx, x) } } }
    fun build(again: Boolean, us: Long = 0) { pv.pause(); if (us > 0) total = us else if (!again) total = sec * US; if (again) seed++ else seed = 0; val pr = if (again) p else null; busy.run(tr("Rolik yig‘ilmoqda", "Собираем ролик")) { on -> put(AutoMontage.build(ctx, Store.tmp(ctx), pid, name, clips, AutoMontage.Setup(sec, mood, mus, none), seed, pr, total, on)) } }
    fun edit(f: (Project) -> Project) { val q = p ?: return; val x = f(q); hist[at] = x; pv.set(x); scope.launch(Dispatchers.IO) { runCatching { Store.save(ctx, x) } } }
    var swap by remember { mutableIntStateOf(-1) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> val q = p; if (u != null && q != null) busy.run(tr("Almashtirilmoqda", "Заменяем")) { put(AutoMontage.replace(q, swap, Store.importVisual(ctx, pid, u)), false) } }
    val audio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) busy.run(tr("Audio qo‘shilmoqda", "Добавляем аудио")) { mus = Store.importAudio(ctx, pid, u); none = false } }
    BackHandler(!busy.on) { if (p != null) { pv.pause(); at = -1; hist.clear() } else onBack() }
    Box(Modifier.fillMaxSize().background(C.bg)) { Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Top(if (p == null) tr("Avtomontaj", "Автомонтаж") else tr("Tayyor rolik", "Готовый ролик")) { if (p != null) { pv.pause(); at = -1; hist.clear() } else onBack() }
        if (p == null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Label(tr("Kayfiyat", "Настроение")); FlowRow2 { AutoMontage.moods.forEach { m -> val on = m === mood; Column(Modifier.width(102.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Color.White else C.card).clickable { mood = m }.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { T(m.icon, 26); Spacer(Modifier.height(4.dp)); T(m.name.s, 14, if (on) Color.Black else C.text, true) } } }
                Spacer(Modifier.height(14.dp)); Label(tr("Uzunligi", "Длительность")); Chips(AutoMontage.lengths, { it == sec }, { tr("$it s", "$it с") }) { sec = it }
                Spacer(Modifier.height(14.dp)); Label(tr("Musiqa", "Музыка")); FlowRow2 { Chip(tr("O‘zi tanlasin", "Подобрать"), mus == null && !none) { mus = null; none = false }; Chip(mus?.name ?: tr("Tanlash…", "Выбрать…"), mus != null) { sheet = true }; Chip(tr("Musiqasiz", "Без музыки"), none) { none = true; mus = null } }
                Label(tr("${clips.size} ta material: qorong‘i, xira va titragan joylar tashlab ketiladi, kesimlar musiqa urishiga tushadi.", "Материалов: ${clips.size}. Тёмные, смазанные и дрожащие места пропускаются, склейки попадают в ритм."))
            }
            Primary(tr("Yig‘ish", "Собрать"), Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 14.dp), I.auto) { build(false) }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().clickable { pv.toggle() }, Alignment.Center) { PreviewBox(pv, Modifier.fillMaxSize().padding(horizontal = 8.dp)); if (!pv.playing) Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0x99000000)), Alignment.Center) { Icon(I.play, tr("Ijro", "Играть"), Modifier.size(38.dp)) } }
            T("${fmtTime(pv.t, true)} / ${fmtTime(p.totalUs, true)}", 13, C.dim, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
            T(tr("Yoqqan lavhani qulflang, qolgani «Boshqa variant»da o‘zgaradi", "Закрепите удачные сцены — остальные сменятся"), 12, C.off, modifier = Modifier.fillMaxWidth().padding(4.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
            LazyRow(contentPadding = PaddingValues(16.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(p.clips, { _, c -> c.id }) { i, c -> val b by produceState(Thumbs.peek(c.path, c.isPhoto, c.inUs), c.path, c.inUs) { value = Thumbs.get(c.path, c.isPhoto, c.inUs) }; val on = pv.activeSegs().last().index == i
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(66.dp, 88.dp).clip(RoundedCornerShape(12.dp)).background(C.card2).border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(12.dp)).clickable { pv.seek(p.segs[i].startUs + p.segs.getOrNull(i - 1).let { it?.overlapUs ?: 0 }) }) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    Box(Modifier.align(Alignment.TopEnd).size(38.dp).clickable { edit { q -> q.copy(clips = q.clips.map { if (it.id == c.id) it.copy(locked = !it.locked) else it }) } }, Alignment.Center) { Box(Modifier.size(26.dp).clip(CircleShape).background(if (c.locked) Color.White else Color(0x99000000)), Alignment.Center) { Icon(if (c.locked) I.lock else I.unlock, if (c.locked) tr("Qulfni ochish", "Открепить") else tr("Qulflash", "Закрепить"), Modifier.size(15.dp), if (c.locked) Color.Black else Color.White) } }
                    Box(Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xB3000000)).padding(4.dp, 1.dp)) { T(fmtTime((if (i < p.clips.lastIndex) p.segs[i + 1].startUs else p.totalUs) - p.segs[i].startUs, true), 10) } }
                    T(tr("Almashtirish", "Заменить"), 10, C.dim, modifier = Modifier.clickable { swap = i; pv.pause(); pick.launch(VISUAL) }.padding(4.dp, 7.dp)) } } }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Oldingi", "Прежний"), Modifier.weight(1f), I.history, at > 0) { at--; pv.set(hist[at]); pv.seek(0); pv.play(); val x = hist[at]; scope.launch(Dispatchers.IO) { Store.save(ctx, x) } }; Ghost(tr("Boshqa variant", "Другой вариант"), Modifier.weight(1.5f), I.shuffle) { build(true) } }
            Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 14.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Tahrirlash", "Изменить"), Modifier.weight(1f), I.edit) { pv.pause(); onEdit(p) }; Primary(tr("Eksport", "Экспорт"), Modifier.weight(1.2f), I.export) { pv.pause(); onExport(p) } }
        }
    }
        if (sheet) MusicSheet({ sheet = false }, { sheet = false; audio.launch(arrayOf("audio/*", "video/*", "application/ogg")) }, { t -> sheet = false; mus = Music.track(ctx, pid, t); none = false })
        busy.short?.let { e -> ShortAsk(e, { busy.short = null; onMore() }, { busy.short = null }) { busy.short = null; build(false, it) } }; BusyUi(busy) }
}
