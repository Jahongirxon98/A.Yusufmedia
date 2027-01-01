package uz.ayusuf.media.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
fun HomeScreen(tab: Int, setTab: (Int) -> Unit, onAuto: () -> Unit, onManual: () -> Unit, onOpen: (Project) -> Unit, onUse: (List<Recipe>) -> Unit, onSample: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var list by remember { mutableStateOf<List<Project>?>(null) }; var n by remember { mutableIntStateOf(0) }; var help by remember { mutableStateOf(false) }
    LaunchedEffect(n) { list = withContext(Dispatchers.IO) { Store.list(ctx) } }
    val io: (() -> Unit) -> Unit = { f -> scope.launch { withContext(Dispatchers.IO) { f() }; n++ } }
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { Logo(50.dp); Spacer(Modifier.width(10.dp)); T("Ramz-film media", 18, bold = true, modifier = Modifier.weight(1f), max = 1); IconBtn(I.help, tr("Yordam", "Помощь")) { help = true }; LangSwitch() }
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
/** Ixcham ro‘yxat: bir qatorda uchta, har biri haqiqiy video bilan harakatlanib turadi. Kartaning o‘zi bosiladi. */
@Composable
fun TemplatesTab(onUse: (List<Recipe>) -> Unit) {
    var cat by remember { mutableStateOf("") }; var show by remember { mutableStateOf<Recipe?>(null) }; var multi by remember { mutableStateOf(false) }; var picked by remember { mutableStateOf(listOf<Recipe>()) }
    fun pick(r: Recipe) { picked = if (r in picked) picked - r else if (picked.size >= Kesma.MAX) picked else picked + r }
    Column(Modifier.fillMaxSize()) {
        LazyRow(Modifier.padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip(if (multi) tr("Bir nechta: yoniq", "Несколько: вкл.") else tr("Bir nechta tanlash", "Выбрать несколько"), multi) { multi = !multi; picked = emptyList() } }
            items(listOf("" to Tx("Hammasi", "Все")) + Templates.categories.map { it.id to it.title }, { it.first }) { c -> Chip(c.second.s, cat == c.first) { cat = c.first } } }
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { items(Templates.all.filter { cat.isEmpty() || it.category == cat }, { it.id }) { r -> TemplateCard(r, if (multi) picked.indexOf(r) else -1, { if (!multi) show = r }) { if (multi) pick(r) else onUse(listOf(r)) } } }
        if (multi) Row(Modifier.fillMaxWidth().background(C.panel).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { T(if (picked.isEmpty()) tr("Shablonlarni ketma-ket bosing", "Нажимайте шаблоны по очереди") else tr("${picked.size} ta shablon tanlandi", "Выбрано шаблонов: ${picked.size}"), 14, C.dim, modifier = Modifier.weight(1f).padding(end = 10.dp), max = 2); Primary(tr("Davom etish", "Продолжить"), enabled = picked.isNotEmpty()) { onUse(picked) } }
    }
    show?.let { r -> TemplatePreview(r, { show = null }) { show = null; onUse(listOf(r)) } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TemplateCard(r: Recipe, n: Int, big: () -> Unit, use: () -> Unit) = Column(Modifier.combinedClickable(onClick = use, onLongClick = big)) {
    Box(Modifier.fillMaxWidth().aspectRatio(9f / 16).clip(RoundedCornerShape(14.dp)).background(C.card2).border(if (n >= 0) 3.dp else 0.dp, if (n >= 0) Color.White else Color.Transparent, RoundedCornerShape(14.dp))) { TemplateAnim(r.id, Modifier.fillMaxSize()); if (n >= 0) OrderBadge(n + 1, Modifier.align(Alignment.TopEnd).padding(7.dp)) }
    Spacer(Modifier.height(7.dp)); T(r.title.s, 14, bold = true, max = 1); T(tr("${r.durUs / US} soniya", "${r.durUs / US} секунд"), 12, C.dim, max = 1)
}

/** Kattaroq namuna: kartani bosib turganda ochiladi. */
@Composable
private fun TemplatePreview(r: Recipe, onClose: () -> Unit, onUse: () -> Unit) = Sheet(r.title.s, onClose, full = true) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), Alignment.Center) { TemplateAnim(r.id, Modifier.fillMaxHeight().aspectRatio(9f / 16, true).clip(RoundedCornerShape(16.dp))) }
    T(if (r.kesma.isNotEmpty()) tr("${r.durUs / US} soniya. Bitta video ham, bir nechta ham bo‘ladi.", "${r.durUs / US} секунд. Подойдёт и одно видео, и несколько.") else tr("${r.durUs / US} soniya. Tavsiya: ${r.assets} ta fayl.", "${r.durUs / US} секунд. Рекомендуем файлов: ${r.assets}."), 12, C.dim, modifier = Modifier.padding(18.dp, 8.dp).fillMaxWidth(), align = androidx.compose.ui.text.style.TextAlign.Center)
    Primary(tr("Ishlatish", "Использовать"), Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 14.dp), onClick = onUse)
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
        Ghost(if (lic) tr("Qo‘llanmaga qaytish", "Вернуться к инструкции") else tr("Litsenziyalar", "Лицензии")) { lic = !lic }; T("Ramz-film media ${uz.ayusuf.media.BuildConfig.VERSION_NAME}", 12, C.off); Spacer(Modifier.height(20.dp))
    }
}
