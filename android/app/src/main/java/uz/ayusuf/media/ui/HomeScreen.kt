package uz.ayusuf.media.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.ayusuf.media.core.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(tab: Int, setTab: (Int) -> Unit, onAuto: () -> Unit, onManual: () -> Unit, onOpen: (Project) -> Unit, onUse: (Recipe) -> Unit, onSample: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var list by remember { mutableStateOf<List<Project>?>(null) }; var n by remember { mutableIntStateOf(0) }; var help by remember { mutableStateOf(false) }
    LaunchedEffect(n) { list = withContext(Dispatchers.IO) { Store.list(ctx) } }
    val io: (() -> Unit) -> Unit = { f -> scope.launch { withContext(Dispatchers.IO) { f() }; n++ } }
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { Logo(50.dp); Spacer(Modifier.width(10.dp)); T("A.Yusuf Media", 18, bold = true, modifier = Modifier.weight(1f), max = 1); IconBtn(I.help, tr("Yordam", "Помощь")) { help = true }; LangSwitch() }
        Box(Modifier.weight(1f)) { when (tab) {
            0 -> Main(list, onAuto, onManual, onOpen, onSample, { setTab(2) }, io)
            1 -> TemplatesTab(onUse)
            else -> Projects(list, onOpen, onManual, io)
        } }
        Row(Modifier.fillMaxWidth().background(C.panel).navigationBarsPadding().padding(vertical = 6.dp), Arrangement.SpaceEvenly) { listOf(Triple(0, I.home, tr("Bosh sahifa", "Главная")), Triple(1, I.templates, tr("Shablonlar", "Шаблоны")), Triple(2, I.projects, tr("Loyihalar", "Проекты"))).forEach { (i, ic, s) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { setTab(i) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(ic, null, Modifier.size(24.dp), if (tab == i) Color.White else C.off); Spacer(Modifier.height(3.dp)); T(s, 11, if (tab == i) Color.White else C.off, tab == i, max = 1) } } }
    }
    if (help) HelpSheet { help = false }
}

@Composable
private fun Main(list: List<Project>?, onAuto: () -> Unit, onManual: () -> Unit, onOpen: (Project) -> Unit, onSample: () -> Unit, all: () -> Unit, io: (() -> Unit) -> Unit) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item { BigCard(I.auto, tr("Avtomontaj", "Автомонтаж"), tr("Foto va videolarni tanlang, tayyor rolikni ilova yig‘adi", "Выберите фото и видео, ролик соберётся сам"), true, onAuto) }
    item { BigCard(I.manual, tr("Qo‘lda montaj", "Ручной монтаж"), tr("Vaqt chizig‘ida o‘zingiz kesing, matn va musiqa qo‘shing", "Режьте сами, добавляйте текст и музыку"), false, onManual) }
    if (list != null && list.isEmpty()) item { Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(C.card).padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(tr("Birinchi martami?", "Впервые здесь?"), 16, bold = true); T(tr("Tayyor namuna loyihani oching, tugmalarni bosib ko‘ring", "Откройте готовый пример и попробуйте кнопки"), 13, C.dim) }; Spacer(Modifier.width(10.dp)); Chip(tr("Namuna", "Пример"), true, onClick = onSample) } }
    if (!list.isNullOrEmpty()) { item { Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(tr("Oxirgi loyihalar", "Последние проекты"), 17, bold = true); if (list.size > 4) T(tr("Hammasi", "Все"), 14, C.dim, modifier = Modifier.clickable(onClick = all).padding(8.dp)) } }; items(list.take(4), { it.id }) { ProjectRow(it, onOpen, io) } }
}

@Composable
private fun BigCard(ic: ImageVector, t: String, s: String, light: Boolean, go: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 112.dp).clip(RoundedCornerShape(22.dp)).then(if (light) Modifier.background(C.metal) else Modifier.background(C.card).border(1.dp, C.line, RoundedCornerShape(22.dp))).clickable(onClick = go).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(if (light) Color.Black else C.card2), Alignment.Center) { Icon(ic, null, Modifier.size(28.dp), Color.White) }; Spacer(Modifier.width(16.dp)); Column { T(t, 20, if (light) Color.Black else C.text, true); Spacer(Modifier.height(3.dp)); T(s, 13, if (light) Color(0xFF33353A) else C.dim) } }

@Composable
fun ProjectRow(p: Project, onOpen: (Project) -> Unit, io: (() -> Unit) -> Unit) {
    val ctx = LocalContext.current; var menu by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }; var ren by remember { mutableStateOf(false) }
    val b by produceState<android.graphics.Bitmap?>(null, p.id, p.updated) { value = withContext(Dispatchers.IO) { Store.coverFile(ctx, p.id).let { if (!it.exists()) runCatching { Store.writeCover(ctx, p) }; android.graphics.BitmapFactory.decodeFile(it.path) } } }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.panel).clickable { onOpen(p) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(58.dp, 76.dp).clip(RoundedCornerShape(10.dp)).background(C.card2), Alignment.Center) { val k = b; if (k != null) Image(k.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(I.projects, null, tint = C.off) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { T(p.name, 15, bold = true, max = 2); Spacer(Modifier.height(3.dp)); T("${fmtTime(p.totalUs)} · ${p.ratio.label}", 13, C.dim); T(SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(Date(p.updated)), 12, C.off) }
        Box { IconBtn(I.more, tr("Amallar", "Действия")) { menu = true }; DropdownMenu(menu, { menu = false }, containerColor = C.card2) {
            DropdownMenuItem({ T(tr("Nomini o‘zgartirish", "Переименовать"), 15) }, { menu = false; ren = true }); DropdownMenuItem({ T(tr("Nusxa olish", "Дублировать"), 15) }, { menu = false; io { Store.duplicate(ctx, p) } }); DropdownMenuItem({ T(tr("O‘chirish", "Удалить"), 15, C.bad) }, { menu = false; del = true }) } }
    }
    if (del) Ask(tr("Loyiha o‘chirilsinmi?", "Удалить проект?"), tr("«${p.name}» va undagi nusxa fayllar butunlay o‘chadi. Galereyadagi asl fayllar joyida qoladi.", "«${p.name}» и его копии файлов удалятся навсегда. Оригиналы в галерее останутся."), tr("O‘chirish", "Удалить"), danger = true, onNo = { del = false }) { del = false; io { Store.delete(ctx, p.id) } }
    if (ren) { var v by remember { mutableStateOf(p.name) }; Ask(tr("Loyiha nomi", "Название проекта"), "", tr("Saqlash", "Сохранить"), onNo = { ren = false }, extra = { Field(v, tr("Nom", "Название")) { v = it } }) { ren = false; if (v.isNotBlank()) io { Store.load(ctx, p.id)?.let { Store.save(ctx, it.copy(name = v.trim())) } } } }
}

@Composable
private fun Projects(l: List<Project>?, onOpen: (Project) -> Unit, onNew: () -> Unit, io: (() -> Unit) -> Unit) {
    if (l != null && l.isEmpty()) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) { Icon(I.projects, null, Modifier.size(44.dp), C.off); Spacer(Modifier.height(12.dp)); T(tr("Hali loyiha yo‘q", "Проектов пока нет"), 17, bold = true); T(tr("Yangi loyiha shu yerda avtomatik saqlanadi", "Новый проект сохранится здесь автоматически"), 13, C.dim, align = androidx.compose.ui.text.style.TextAlign.Center); Spacer(Modifier.height(16.dp)); Primary(tr("Yangi loyiha", "Новый проект"), icon = I.add, onClick = onNew) }
    else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { item { Ghost(tr("Yangi loyiha", "Новый проект"), Modifier.fillMaxWidth(), I.add, onClick = onNew) }; items(l ?: emptyList(), { it.id }) { ProjectRow(it, onOpen, io) } }
}

// ---------------- Shablonlar ----------------
private val pics = mapOf("travel" to listOf(0, 1, 2, 4), "wedding" to listOf(7, 4), "energy" to listOf(3, 6), "family" to listOf(4, 7, 1), "blog" to listOf(1, 3, 4), "food" to listOf(5), "business" to listOf(3, 2, 1), "sport" to listOf(6, 2), "meme" to listOf(1, 6, 5, 3))

@Composable
fun TemplatesTab(onUse: (Recipe) -> Unit) {
    val ctx = LocalContext.current; var cat by remember { mutableStateOf("") }; var show by remember { mutableStateOf<Recipe?>(null) }
    Column(Modifier.fillMaxSize()) {
        Chips(listOf("" to Tx("Hammasi", "Все")) + Templates.categories.map { it.id to it.title }, { it.first == cat }, { it.second.s }, Modifier.padding(vertical = 8.dp)) { cat = it.first }
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(Templates.all.filter { cat.isEmpty() || it.category == cat }, { it.id }) { r -> TemplateCard(r, { show = r }) { onUse(r) } } }
    }
    show?.let { r -> TemplatePreview(r, { show = null }) { show = null; onUse(r) } }
}

@Composable
private fun TemplateCard(r: Recipe, view: () -> Unit, use: () -> Unit) {
    val ctx = LocalContext.current; val num = r.id.filter { it.isDigit() }.toIntOrNull() ?: 0; val pic = r.json.optInt("cover", (pics[r.category] ?: listOf(2)).let { it[num % it.size] })
    val b by produceState(Thumbs.peek(Sample.file2(ctx, pic).path, true, 0), pic) { if (value == null) value = withContext(Dispatchers.IO) { Sample.file(ctx, pic) }.let { Thumbs.get(it.path, true, 0) } }
    val cf = remember(r.id) { Looks.colorMatrix(Clip(path = "", srcDurUs = 1, filter = Templates.color(r.colors[0])))?.let { ColorFilter.colorMatrix(ColorMatrix(it.array)) } }
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(C.panel)) {
        Box(Modifier.fillMaxWidth().height(170.dp).background(C.card2).clickable(onClick = view)) {
            b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = cf) }; Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Color(0xCC000000)))))
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) { T(r.title.s, 17, bold = true, max = 2); T(tr("${fmtTime(r.durUs)} · ${r.assets} ta fayl", "${fmtTime(r.durUs)} · файлов: ${r.assets}"), 12, C.silver, max = 1) }
            if (r.extra) Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color.White).padding(7.dp, 3.dp)) { T(if (r.category == "meme") "😂" else "PRO", 11, Color.Black, true) }
        }
        Row(Modifier.padding(8.dp), Arrangement.spacedBy(6.dp)) { Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(11.dp)).background(C.card2).clickable(onClick = view), Alignment.Center) { T(tr("Ko‘rish", "Смотреть"), 13, bold = true, max = 1) }; Box(Modifier.weight(1.1f).height(42.dp).clip(RoundedCornerShape(11.dp)).background(Color.White).clickable(onClick = use), Alignment.Center) { T(tr("Ishlatish", "Выбрать"), 13, Color.Black, true, max = 1) } }
    }
}

/** Namuna: shablon chizilgan suratlar bilan shu joyning o‘zida yig‘ilib ijro etiladi. */
@Composable
private fun TemplatePreview(r: Recipe, onClose: () -> Unit, onUse: () -> Unit) {
    val ctx = LocalContext.current; val pv = remember { Preview(ctx.applicationContext) }; Ticker(pv); var ok by remember { mutableStateOf(false) }
    LaunchedEffect(r.id) { val p = withContext(Dispatchers.IO) { val s = Sample.clips(ctx, r.assets, r.id.hashCode().and(7)); Templates.build(ctx, "_namuna", "", s, r) }; pv.set(p); ok = true; delay(150); pv.play() }
    LaunchedEffect(pv.playing, pv.t) { if (ok && !pv.playing && pv.t > 0 && pv.t >= pv.project.totalUs) { delay(700); pv.play() } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { pv.pause() }
    DisposableEffect(Unit) { onDispose { pv.release() } }
    Sheet(r.title.s, onClose, full = true) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp).clickable { pv.toggle() }, Alignment.Center) { if (ok) PreviewBox(pv, Modifier.fillMaxSize()) }
        T(tr("Namuna chizilgan suratlar bilan. O‘zingizning ${r.assets} ta faylingiz bilan ajoyib chiqadi.", "Пример на рисованных кадрах. Для своего ролика возьмите ${r.assets} файлов."), 12, C.dim, modifier = Modifier.padding(18.dp, 8.dp).fillMaxWidth(), align = androidx.compose.ui.text.style.TextAlign.Center)
        Primary(tr("Ishlatish", "Использовать"), Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 14.dp), onClick = onUse)
    }
}

@Composable
private fun HelpSheet(onClose: () -> Unit) = Sheet(tr("Qisqa qo‘llanma", "Краткая инструкция"), onClose, full = true) {
    val ctx = LocalContext.current; var lic by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp)) {
        if (lic) { val s = remember { runCatching { ctx.assets.open("litsenziyalar.txt").bufferedReader().readText() }.getOrDefault("") }; T(s, 11, C.dim, max = 9999) } else {
        listOf(tr("Avtomontaj", "Автомонтаж") to tr("Fayllarni tanlang, uzunlik va kayfiyatni belgilang, «Yig‘ish»ni bosing. Yoqqan lavhani qulflab, «Boshqa variant» bilan qolganini almashtiring.", "Выберите файлы, длину и настроение, нажмите «Собрать». Закрепите удачные сцены и смените остальные кнопкой «Другой вариант»."),
            tr("Qo‘lda montaj", "Ручной монтаж") to tr("Vaqt chizig‘ini bir barmoq bilan suring, ikki barmoq bilan kattalashtiring. Klipni bosing — pastda uning vositalari chiqadi. Oq chetini tortsangiz qisqaradi, bosib tursangiz ko‘chadi.", "Двигайте шкалу одним пальцем, масштабируйте двумя. Нажмите клип — внизу появятся инструменты. Тяните белый край, чтобы обрезать, удерживайте, чтобы перенести."),
            tr("Xato bo‘lsa", "Если ошиблись") to tr("Tepadagi ↶ tugmasi oxirgi 100 ta amalni qaytaradi. Loyiha o‘zi saqlanadi.", "Кнопка ↶ сверху отменяет до 100 действий. Проект сохраняется сам."),
            tr("Memlar", "Мемы") to tr("«Memlar» bo‘limida ovozli tayyor effektlar bor. O‘zingizdagi yashil fonli videoni ham qo‘shsangiz, foni avtomatik olinadi.", "В разделе «Мемы» есть готовые эффекты со звуком. Можно добавить своё видео на зелёном фоне — фон уберётся сам."),
            tr("Maxfiylik", "Приватность") to tr("Foto, video va ovozingiz telefondan chiqmaydi. Internet faqat trendlar ro‘yxati va subtitr til modeli uchun kerak.", "Фото, видео и голос не покидают телефон. Интернет нужен только для списка трендов и языковой модели субтитров.")).forEach { (a, b) -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).padding(16.dp)) { T(a, 16, bold = true); Spacer(Modifier.height(4.dp)); T(b, 14, C.dim, max = 20) } } }
        Ghost(if (lic) tr("Qo‘llanmaga qaytish", "Вернуться к инструкции") else tr("Litsenziyalar", "Лицензии")) { lic = !lic }; T("A.Yusuf Media ${uz.ayusuf.media.BuildConfig.VERSION_NAME}", 12, C.off); Spacer(Modifier.height(20.dp))
    }
}
