package uz.ayusuf.media.ui

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uz.ayusuf.media.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class Panel { NONE, SPEED, VOLUME, FIT, FILTER, ADJUST, EFFECT, MOTION, TRANSITION, BG, RATIO, PHOTO, VOICEFX, CURVE, SLOW, STABLE, FACE, BGREMOVE, SILENCE, TEXT, STYLE, ANIM, TRANSFORM, FRAME, BLEND, CHROMA, AVOL, AFX, LSPEED, COVER, BEAT, SUBS, SUBAUTO, QUICK, COLLAGE, STICKER, MEME, RECORD, TEMPLATE, BEZAK, CAPTIONS }

/** Panel sarlavhasi: ✕ — o‘zgarishni qaytarish, ✓ — tasdiqlash. O‘zgarish shu zahoti kadrda ko‘rinadi. */
@Composable
fun PanelBox(title: String, onCancel: (() -> Unit)?, onOk: () -> Unit, maxH: Int = 300, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().background(C.panel).navigationBarsPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { if (onCancel != null) IconBtn(I.close, tr("O‘zgarishni qaytarish", "Вернуть как было"), onClick = onCancel) else Spacer(Modifier.width(48.dp)); T(title, 15, bold = true, modifier = Modifier.weight(1f), max = 1, align = androidx.compose.ui.text.style.TextAlign.Center); IconBtn(I.check, tr("Tasdiqlash", "Готово"), onClick = onOk) }
    Column(Modifier.heightIn(max = maxH.dp).verticalScroll(rememberScrollState()).padding(bottom = 12.dp), content = content)
}

private fun pc(v: Float) = "${(v * 100).toInt()}%"

@Composable
fun FilterPanel(es: EditorState) {
    val k = es.clip ?: return; var b by remember { mutableStateOf(Thumbs.peek(k.path, k.isPhoto, k.inUs)) }; LaunchedEffect(k.path) { b = Thumbs.get(k.path, k.isPhoto, k.inUs) ?: b }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Looks.filters) { f ->
        Column(Modifier.width(70.dp).clickable { es.editClip(true) { it.copy(filter = f.id) } }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(70.dp, 84.dp).clip(RoundedCornerShape(10.dp)).background(Color(f.swatch)).border(if (k.filter == f.id) 2.5.dp else 0.dp, if (k.filter == f.id) Color.White else Color.Transparent, RoundedCornerShape(10.dp))) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = Looks.colorMatrix(Clip(path = "", srcDurUs = 1, filter = f.id))?.let { m -> ColorFilter.colorMatrix(ColorMatrix(m.array)) }) } }
            Spacer(Modifier.height(4.dp)); T(f.name, 11, if (k.filter == f.id) C.text else C.dim, max = 1) } } }
    Spacer(Modifier.height(8.dp)); if (k.filter != "none") Slide(tr("Kuchi", "Сила"), k.filterAmount, 0f..1f, ::pc) { v -> es.editClip(true) { it.copy(filterAmount = v) } }
    AllBtn { es.allClips { it.copy(filter = k.filter, filterAmount = k.filterAmount) } }
}
@Composable private fun AllBtn(f: () -> Unit) = Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { Ghost(tr("Hammasiga qo‘llash", "Применить ко всем"), onClick = f) }

@Composable
fun AdjustPanel(es: EditorState) { val a = es.clip?.adjust ?: return; 
    fun s(f: (Adjust) -> Adjust) = es.editClip(true) { it.copy(adjust = f(it.adjust)) }
    val z = { v: Float -> "%+d".format((v * 100).toInt()) }
    Slide(tr("Yorug‘lik", "Яркость"), a.brightness, -.5f..(.5f), { z(it * 2) }) { v -> s { it.copy(brightness = v) } }; Slide(tr("Kontrast", "Контраст"), a.contrast, .4f..1.6f, { z((it - 1) / .6f) }) { v -> s { it.copy(contrast = v) } }
    Slide(tr("Harorat", "Температура"), a.warmth, -1f..1f, z) { v -> s { it.copy(warmth = v) } }; Slide(tr("To‘yinganlik", "Насыщенность"), a.saturation, 0f..2f, { z(it - 1) }) { v -> s { it.copy(saturation = v) } }
    Slide(tr("Vinyetka", "Виньетка"), a.vignette, 0f..1f, ::pc) { v -> s { it.copy(vignette = v) } }; Slide(tr("Keskinlik (saqlangan videoda ko‘rinadi)", "Резкость (видна в готовом видео)"), a.sharpen, 0f..1f, ::pc) { v -> s { it.copy(sharpen = v) } }
    Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Tiklash", "Сбросить")) { s { Adjust() } }; Ghost(tr("Hammasiga", "Ко всем")) { es.allClips { it.copy(adjust = a) } } } }

@Composable
fun NamedGrid(l: List<Named>, sel: String, onPick: (String) -> Unit) = FlowRow2 { l.forEach { Chip(it.name, sel == it.id) { onPick(it.id) } } }
@OptIn(ExperimentalLayoutApi::class) @Composable fun FlowRow2(c: @Composable () -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { c() }

@Composable
fun SpeedPanel(es: EditorState) { val k = es.clip ?: return; Slide(tr("Tezlik", "Скорость"), k.speed, .25f..4f, { "${n(it.toDouble(), 2)}×" }) { v -> es.editClip(true) { it.copy(speed = (v * 20).toInt() / 20f) } }
    Chips(listOf(.25f, .5f, .75f, 1f, 1.5f, 2f, 3f, 4f), { abs(it - k.speed) < .01f }, { "${n(it.toDouble(), 2)}×" }) { v -> es.editClip(true) { it.copy(speed = v) } }; if (!k.isPhoto) { Label(tr("Klip ichida", "Внутри клипа")); Chips(Kesma.ramp, { it.id == k.ramp }, { it.title.s }) { r -> es.editClip(true) { it.copy(ramp = r.id) } } }; Label(tr("Natijaviy uzunlik: ", "Длина: ") + fmtTime(k.durUs, true)) }

@Composable
fun FitPanel(es: EditorState) { val k = es.clip ?: return
    FlowRow2 { Chip(tr("Sig‘dirish", "Вместить"), !k.fill) { es.editClip(true) { it.copy(fill = false) } }; Chip(tr("To‘ldirish", "Заполнить"), k.fill) { es.editClip(true) { it.copy(fill = true) } }
        Chip(tr("90° burish", "Повернуть 90°"), false) { es.editClip(true) { it.copy(rotate = (it.rotate + 90) % 360) } }; Chip(tr("Ko‘zgu ↔", "Зеркало ↔"), k.flipH) { es.editClip(true) { it.copy(flipH = !it.flipH) } }; Chip(tr("Ko‘zgu ↕", "Зеркало ↕"), k.flipV) { es.editClip(true) { it.copy(flipV = !it.flipV) } } }
    val b = Keys.at(k.keys, es.localTime(), k.base)
    Slide(tr("Masshtab", "Масштаб"), b.s, .3f..4f, ::pc) { v -> es.moveClip(k.id, true) { it.copy(s = v) } }; Slide(tr("Gorizontal", "По горизонтали"), b.x, -.8f..(.8f), ::pc) { v -> es.moveClip(k.id, true) { it.copy(x = v) } }; Slide(tr("Vertikal", "По вертикали"), b.y, -.8f..(.8f), ::pc) { v -> es.moveClip(k.id, true) { it.copy(y = v) } }
    Label(tr("Kadrni barmoq bilan ham suring va kattalashtiring. Kalit kadr qo‘ysangiz, harakat shu nuqtalar orasida silliq bo‘ladi.", "Кадр можно двигать и масштабировать пальцами. С ключевыми кадрами движение будет плавным."))
    Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Tiklash", "Сбросить")) { es.editClip(true) { it.copy(zoom = 1f, panX = 0f, panY = 0f, rotate = 0, flipH = false, flipV = false, keys = emptyList()) } }; Ghost(tr("Hammasi: to‘ldirish", "Все: заполнить")) { es.allClips { it.copy(fill = true) } } } }

@Composable
fun VolumePanel(es: EditorState, onListen: (Boolean) -> Unit) { val k = es.clip ?: return
    if (!k.hasAudio) { Label(tr("Bu klipda ovoz yo‘q", "В этом клипе нет звука")); return }
    Toggle(tr("Ovoz yoqilgan", "Звук включён"), !k.muted) { v -> es.editClip(true) { it.copy(muted = !v) } }; Slide(tr("Balandlik", "Громкость"), k.volume, 0f..2f, ::pc) { v -> es.editClip(true) { it.copy(volume = v) } }
    Toggle(tr("Shovqinni tozalash", "Очистка шума"), k.denoise) { v -> es.editClip(true) { it.copy(denoise = v) } }
    Label(tr("Tozalashni qo‘llashdan oldin solishtiring:", "Сравните до применения:")); Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Oldin", "До"), Modifier.weight(1f), if (Listen.now == "old") I.stop else I.play) { onListen(false) }; Ghost(tr("Keyin", "После"), Modifier.weight(1f), if (Listen.now == "new") I.stop else I.play) { onListen(true) } }
    AllBtn { es.allClips { it.copy(volume = k.volume, muted = k.muted) } } }

@Composable
fun TransitionPanel(es: EditorState, id: String) { val i = es.project.clips.indexOfFirst { it.id == id }; val k = es.project.clips.getOrNull(i)
    if (k == null || i == es.project.clips.lastIndex) { Label(tr("Bu oxirgi klip — undan keyin o‘tish yo‘q", "Это последний клип — перехода после него нет")); return }
    NamedGrid(Looks.transitions, k.transition) { t -> es.editClip(true, id) { it.copy(transition = t) } }
    if (k.transition != "none") { val lim = min(k.durUs, es.project.clips[i + 1].durUs) / 2; Slide(tr("Uzunligi", "Длительность"), min(k.transUs, lim) / 1e6f, .1f..max(.2f, min(2f, lim / 1e6f)), { "${n(it.toDouble(), 1)} s" }) { v -> es.editClip(true, id) { it.copy(transUs = (v * 1e6).toLong()) } } }
    AllBtn { es.commit(es.project.copy(clips = es.project.clips.mapIndexed { j, c -> if (j < es.project.clips.lastIndex) c.copy(transition = k.transition, transUs = k.transUs) else c })) } }

@Composable
fun RatioPanel(es: EditorState) { val p = es.project
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(Ratio.entries.toList()) { r -> val on = p.ratio == r; val a = if (r == Ratio.ORIGINAL) .8f else r.w.toFloat() / r.h
        Column(Modifier.width(74.dp).clip(RoundedCornerShape(12.dp)).background(if (on) C.card2 else Color.Transparent).clickable { es.live(p.copy(ratio = r)) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(54.dp), Alignment.Center) { Box(Modifier.then(if (a > 1) Modifier.width(48.dp) else Modifier.height(48.dp)).aspectRatio(a).border(2.dp, if (on) Color.White else C.off, RoundedCornerShape(4.dp))) }; T(if (r == Ratio.ORIGINAL) tr("Asl", "Исходный") else r.label, 13, bold = on)
            T(when (r) { Ratio.R9_16 -> "Reels, TikTok"; Ratio.R16_9 -> "YouTube"; Ratio.R1_1, Ratio.R4_5 -> "Instagram"; Ratio.R21_9 -> tr("Kino", "Кино"); else -> "" }, 10, C.off, max = 1) } } } }

@Composable
fun BgPanel(es: EditorState) { val p = es.project; Label(tr("Video kadrga to‘liq sig‘maganda bo‘sh joy shu fon bilan to‘ladi", "Пустое место вокруг видео заполняется этим фоном")); Toggle(tr("Xira fon", "Размытый фон"), p.bgBlur) { es.live(p.copy(bgBlur = it)) }; if (!p.bgBlur) Swatches(p.bgColor) { es.live(p.copy(bgColor = it)) } }

// ---------------- Qatlamlar ----------------
@Composable
fun TextPanel(es: EditorState) { val l = es.layer ?: return
    val meme = l.kind == LayerKind.MEME; var v by remember(l.id) { mutableStateOf(if (meme) Memes.captionOf(l) else l.text) }
    Column(Modifier.padding(horizontal = 16.dp)) { Field(v, tr("Matn kiriting", "Введите текст"), lines = 4) { s -> v = s; if (!meme && Kesma.captionNo(l) != null && s.isNotBlank()) es.live(Kesma.caption(es.project, l.id, s)) else es.editLayer(true) { it.copy(text = if (meme) Memes.idOf(it) + "|" + s else s) } } }
    if (!meme) Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { listOf("‘", "’", "«", "»", "—", "№").forEach { c -> Box(Modifier.size(44.dp, 38.dp).clip(RoundedCornerShape(10.dp)).background(C.card2).clickable { v += c; es.editLayer(true) { it.copy(text = v) } }, Alignment.Center) { T(c, 17) } } }
    if (l.sub || l.kind == LayerKind.TEXT) TimeRow(es, l) }

/** Boshlanish va tugash vaqtini aniq qo‘yish. */
@Composable
private fun TimeRow(es: EditorState, l: Layer) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
    for (s in listOf(true, false)) Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(C.card), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val st = 100_000L; IconBtn(I.left, tr("0.1 s oldin", "на 0.1 с раньше")) { es.trimLayer(l.id, s, -st); es.done() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { T(if (s) tr("Boshi", "Начало") else tr("Oxiri", "Конец"), 11, C.dim); T(fmtTime(if (s) l.startUs else l.endUs, true), 14, bold = true) }
        IconBtn(I.right, tr("0.1 s keyin", "на 0.1 с позже")) { es.trimLayer(l.id, s, st); es.done() } } }

@Composable
fun StylePanel(es: EditorState) { val l = es.layer ?: return; 
    fun s(f: (Layer) -> Layer) = es.editLayer(true, f = f)
    val prev = remember { Render.styles.associateWith { st -> runCatching { Render.text(st.name.s, Render.applyStyle(Layer(kind = LayerKind.TEXT, text = st.name.s), st), 34f, 400f, -1, -1f).asImageBitmap() }.getOrNull() } }
    if (l.kind == LayerKind.TEXT) { KstRow(l) { f -> s(f) }; if (l.kst.isNotEmpty()) { Label(tr("Rang", "Цвет")); Swatches(l.color) { c -> s { it.copy(color = c) } }; Label(tr("Oddiy uslublar", "Обычные стили")) } else Spacer(Modifier.height(8.dp)) }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Render.styles) { st -> Box(Modifier.height(52.dp).widthIn(min = 80.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF55595F)).clickable { s { Render.applyStyle(it, st).copy(kst = "", textAnim = if (Kesma.isK(it.textAnim)) "none" else it.textAnim) } }.padding(horizontal = 8.dp), Alignment.Center) { prev[st]?.let { Image(it, st.name.s, Modifier.height(34.dp)) } ?: T(st.name.s) } } }
    if (l.kst.isNotEmpty()) return
    Label(tr("Shrift", "Шрифт")); Chips(Render.fontNames.indices.toList(), { it == l.font }, { Render.fontNames[it].s }) { i -> s { it.copy(font = i) } }; Label(tr("Rang", "Цвет")); Swatches(l.color) { c -> s { it.copy(color = c) } }
    FlowRow2 { Chip(tr("Qalin", "Жирный"), l.bold) { s { it.copy(bold = !it.bold) } }; Chip(tr("Kursiv", "Курсив"), l.italic) { s { it.copy(italic = !it.italic) } }; Chip(tr("KATTA", "ЗАГЛАВНЫЕ"), l.caps) { s { it.copy(caps = !it.caps) } }; Chip(tr("Soya", "Тень"), l.shadow) { s { it.copy(shadow = !it.shadow) } }
        Chip(listOf(tr("Chapga", "Влево"), tr("Markazda", "По центру"), tr("O‘ngga", "Вправо"))[l.align], false) { s { it.copy(align = (it.align + 1) % 3) } } }
    Toggle(tr("Fon", "Фон"), l.bgOn) { v -> s { it.copy(bgOn = v) } }; if (l.bgOn) Swatches(l.bgColor or (255 shl 24)) { c -> s { it.copy(bgColor = (c and 0xFFFFFF) or (0xE6 shl 24)) } }
    Toggle(tr("Kontur", "Контур"), l.outline) { v -> s { it.copy(outline = v) } }; if (l.outline) Swatches(l.outlineColor) { c -> s { it.copy(outlineColor = c) } }
    if (l.sub) AllSub(es, l) }
@Composable private fun AllSub(es: EditorState, l: Layer) = Box(Modifier.padding(16.dp, 6.dp)) { Ghost(tr("Hamma subtitrga shu uslub", "Стиль для всех субтитров")) { es.commit(es.project.copy(layers = es.project.layers.map { if (!it.sub) it else l.copy(id = it.id, text = it.text, startUs = it.startUs, endUs = it.endUs, keys = emptyList()) })) } }

@Composable
fun AnimPanel(es: EditorState) { val l = es.layer ?: return; Label(tr("Kirish", "Появление")); NamedGrid(Looks.layerIn, l.animIn) { v -> es.editLayer(true) { it.copy(animIn = v) } }; Label(tr("Chiqish", "Исчезание")); NamedGrid(Looks.layerOut, l.animOut) { v -> es.editLayer(true) { it.copy(animOut = v) } }
    if (l.kind == LayerKind.TEXT) { Label(tr("Matn effekti", "Эффект текста")); NamedGrid(if (l.kst.isNotEmpty()) Looks.textAnimsK else Looks.textAnims, l.textAnim) { v -> es.editLayer(true) { it.copy(textAnim = v) } }; if (l.textAnim == "karaoke") { Label(tr("Karaoke rangi", "Цвет караоке")); Swatches(l.karaokeColor) { c -> es.editLayer(true) { it.copy(karaokeColor = c) } } } } }

@Composable
fun TransformPanel(es: EditorState) { val l = es.layer ?: return; val k = Keys.at(l.keys, es.localTime(), l.base)
    fun s(f: (Key) -> Key) = es.moveLayer(l.id, true, f)
    Slide(tr("O‘lcham", "Размер"), k.s, .1f..5f, ::pc) { v -> s { it.copy(s = v) } }; Slide(tr("Burilish", "Поворот"), k.r, -180f..180f, { "${it.toInt()}°" }) { v -> s { it.copy(r = v) } }; Slide(tr("Shaffoflik", "Непрозрачность"), k.o, 0f..1f, ::pc) { v -> s { it.copy(o = v) } }
    Slide(tr("Gorizontal", "По горизонтали"), k.x, 0f..1f, ::pc) { v -> s { it.copy(x = v) } }; Slide(tr("Vertikal", "По вертикали"), k.y, 0f..1f, ::pc) { v -> s { it.copy(y = v) } }
    Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("O‘rtaga", "В центр")) { s { it.copy(x = .5f, y = .5f) } }; Ghost(tr("To‘liq kadr", "На весь кадр")) { s { q -> val a = es.project.aspect; val w = if (a < 1) 2f else 2f * a; q.copy(x = .5f, y = .5f, r = 0f, s = if (l.media) max(w, (if (a < 1) 2f / a else 2f) / l.ratioHW) else q.s) } } } }

@Composable
fun FramePanel(es: EditorState) { val l = es.layer ?: return; Label(tr("Shakl (niqob)", "Форма (маска)")); NamedGrid(Looks.masks, l.mask) { v -> es.editLayer(true) { it.copy(mask = v) } }; Slide(tr("Ramka", "Рамка"), l.border, 0f..(.12f), { "${(it * 100).toInt()}" }) { v -> es.editLayer(true) { it.copy(border = v) } }; if (l.border > 0) Swatches(l.borderColor) { c -> es.editLayer(true) { it.copy(borderColor = c) } } }

@Composable
fun ChromaPanel(es: EditorState, onAuto: () -> Unit) { val l = es.layer ?: return; Toggle(tr("Rangli fonni olib tashlash", "Убрать цветной фон"), l.chroma, tr("Yashil yoki ko‘k fonda olingan video uchun", "Для видео на зелёном или синем фоне")) { v -> es.editLayer(true) { it.copy(chroma = v) } }
    FlowRow2 { Chip(tr("Yashil", "Зелёный"), l.chromaColor == 0xFF00FF00.toInt()) { es.editLayer(true) { it.copy(chroma = true, chromaColor = 0xFF00FF00.toInt()) } }; Chip(tr("Ko‘k", "Синий"), l.chromaColor == 0xFF0000FF.toInt()) { es.editLayer(true) { it.copy(chroma = true, chromaColor = 0xFF0000FF.toInt()) } }; Chip(tr("Avto aniqlash", "Определить"), false, onClick = onAuto); Box(Modifier.size(40.dp).clip(CircleShape).background(Color(l.chromaColor)).border(1.dp, C.line, CircleShape)) }
    Slide(tr("Sezgirlik", "Чувствительность"), l.chromaSim, .02f..(.7f), ::pc) { v -> es.editLayer(true) { it.copy(chromaSim = v) } }; Slide(tr("Chet yumshoqligi", "Мягкость края"), l.chromaBlend, 0f..(.5f), ::pc) { v -> es.editLayer(true) { it.copy(chromaBlend = v) } }
    if (android.os.Build.VERSION.SDK_INT < 33) Label(tr("Bu telefonda natija faqat saqlangan videoda ko‘rinadi.", "На этом телефоне результат виден только в готовом видео.")) }

@Composable
fun AudioPanel(es: EditorState, onListen: (Boolean) -> Unit) { val a = es.audio ?: return; 
    fun s(f: (AudioTrack) -> AudioTrack) = es.editAudio(true, f = f)
    Toggle(tr("Yoqilgan", "Включено"), !a.muted) { v -> s { it.copy(muted = !v) } }; Slide(tr("Balandlik", "Громкость"), a.volume, 0f..2f, ::pc) { v -> s { it.copy(volume = v) } }
    val m = min(10f, a.durUs / 2e6f).coerceAtLeast(.2f); Slide(tr("Ohista boshlash", "Плавное начало"), a.fadeInUs / 1e6f, 0f..m, { "${n(it.toDouble(), 1)} s" }) { v -> s { it.copy(fadeInUs = (v * 1e6).toLong()) } }; Slide(tr("Ohista tugatish", "Плавный конец"), a.fadeOutUs / 1e6f, 0f..m, { "${n(it.toDouble(), 1)} s" }) { v -> s { it.copy(fadeOutUs = (v * 1e6).toLong()) } }
    Toggle(tr("Bu nutq", "Это речь"), a.voice, tr("Shu yo‘lak yangraganda musiqa pasayadi", "Музыка становится тише под эту дорожку")) { v -> s { it.copy(voice = v) } }; Toggle(tr("Gapirganda musiqa pasaysin", "Приглушать музыку под речь"), es.project.duck) { es.live(es.project.copy(duck = it)) }
    Toggle(tr("Shovqinni tozalash", "Очистка шума"), a.denoise) { v -> s { it.copy(denoise = v) } }; Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Oldin", "До"), Modifier.weight(1f), if (Listen.now == "old") I.stop else I.play) { onListen(false) }; Ghost(tr("Keyin", "После"), Modifier.weight(1f), if (Listen.now == "new") I.stop else I.play) { onListen(true) } } }

@Composable
fun StickerPanel(onPick: (String) -> Unit, onImage: () -> Unit) { Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { Ghost(tr("Telefondan rasm yoki PNG stiker", "Фото или PNG-стикер с телефона"), icon = I.photo, onClick = onImage) }
    LazyVerticalGrid(GridCells.Adaptive(50.dp), Modifier.fillMaxWidth().height(230.dp), contentPadding = PaddingValues(12.dp)) { items(Render.emojis) { e -> Box(Modifier.size(50.dp).clickable { onPick(e) }, Alignment.Center) { T(e, 28) } } } }

@Composable
fun MemePanel(onPick: (Memes.Meme) -> Unit, onVideo: () -> Unit) { val c = LocalContext.current; DisposableEffect(Unit) { onDispose { Listen.stop() } }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { Ghost(tr("O‘z mem videongiz (yashil fon avtomatik olinadi)", "Своё мем-видео (зелёный фон уберётся сам)"), icon = I.pip, onClick = onVideo) }
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().height(330.dp), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(Memes.list) { m ->
        val b = remember(m.id, Lang.ru) { val l = Memes.layer(m, 0); runCatching { Memes.render(l, 220, (m.durUs * .55).toLong()).asImageBitmap() }.getOrNull() }
        Column(Modifier.clip(RoundedCornerShape(12.dp)).background(C.card2).clickable { Listen.stop(); Music.effects.firstOrNull { it.id == m.sfx }?.let { Listen.asset(c, "m" + m.id, it.file) }; onPick(m) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.fillMaxWidth().height(74.dp), Alignment.Center) { b?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }; T(m.name.s, 11, max = 1) } } } }

// ---------------- Kesish oynasi ----------------
/** Alohida Dialog emas, shu oynaning ustki qatlami: Dialog oynasida tizim tugmalari uchun joy hisobga olinmay, pastki tugmalar yopilib qolardi. */
@Composable
fun CropDialog(bmp: Bitmap, l0: Float, t0: Float, r0: Float, b0: Float, onClose: () -> Unit, onOk: (Float, Float, Float, Float) -> Unit) {
    var r by remember { mutableStateOf(floatArrayOf(l0, t0, r0, b0)) }; val a = bmp.width.toFloat() / bmp.height; val pad = 26.dp
    androidx.activity.compose.BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }.systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { IconBtn(I.close, tr("Bekor", "Отмена"), onClick = onClose); T(tr("Kesib olish", "Обрезка"), 16, bold = true); IconBtn(I.check, tr("Tayyor", "Готово")) { onOk(r[0], r[1], r[2], r[3]) } }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            val mw = maxWidth - pad * 2; val mh = maxHeight - pad * 2; val w = if (mw / mh > a) mh * a else mw; val h = w / a
            // Sezgir maydon tasvirdan kattaroq: burchakdagi doirani chetidan ham ushlash mumkin
            Box(Modifier.requiredSize(w + pad * 2, h + pad * 2).pointerInput(w, h) {
                val o = pad.toPx(); val W = size.width - o * 2; val H = size.height - o * 2; var m = 0
                detectDragGestures(onDragStart = { q -> val x = (q.x - o) / W; val y = (q.y - o) / H; val ex = max(.06f, 30.dp.toPx() / W); val ey = max(.05f, 30.dp.toPx() / H)
                    val L = abs(x - r[0]) < ex; val R = abs(x - r[2]) < ex; val T = abs(y - r[1]) < ey; val B = abs(y - r[3]) < ey; m = (if (L) 1 else 0) or (if (R && !L) 4 else 0) or (if (T) 2 else 0) or (if (B && !T) 8 else 0) }) { c, d -> c.consume(); val dx = d.x / W; val dy = d.y / H; val v = r.copyOf()
                    if (m == 0) { val x = dx.coerceIn(-v[0], 1 - v[2]); val y = dy.coerceIn(-v[1], 1 - v[3]); v[0] += x; v[2] += x; v[1] += y; v[3] += y }
                    else { if (m and 1 != 0) v[0] = (v[0] + dx).coerceIn(0f, v[2] - .1f); if (m and 4 != 0) v[2] = (v[2] + dx).coerceIn(v[0] + .1f, 1f); if (m and 2 != 0) v[1] = (v[1] + dy).coerceIn(0f, v[3] - .1f); if (m and 8 != 0) v[3] = (v[3] + dy).coerceIn(v[1] + .1f, 1f) }; r = v }
            }.padding(pad)) {
                Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                Canvas(Modifier.fillMaxSize()) {
                    val x0 = r[0] * size.width; val y0 = r[1] * size.height; val x1 = r[2] * size.width; val y1 = r[3] * size.height; val d = Color(0xA6000000)
                    drawRect(d, size = Size(size.width, y0)); drawRect(d, Offset(0f, y1), Size(size.width, size.height - y1)); drawRect(d, Offset(0f, y0), Size(x0, y1 - y0)); drawRect(d, Offset(x1, y0), Size(size.width - x1, y1 - y0)); drawRect(Color.White, Offset(x0, y0), Size(x1 - x0, y1 - y0), style = Stroke(3f))
                    for (i in 1..2) { drawLine(Color(0x66FFFFFF), Offset(x0 + (x1 - x0) * i / 3, y0), Offset(x0 + (x1 - x0) * i / 3, y1)); drawLine(Color(0x66FFFFFF), Offset(x0, y0 + (y1 - y0) * i / 3), Offset(x1, y0 + (y1 - y0) * i / 3)) }
                    for (x in listOf(x0, x1)) for (y in listOf(y0, y1)) drawCircle(Color.White, 9.dp.toPx(), Offset(x, y)) } } }
        val cw = (r[2] - r[0]) * a / (r[3] - r[1])
        Chips(listOf<Pair<String, Float>>(tr("To‘liq", "Целиком") to 0f, "9:16" to 9f / 16, "1:1" to 1f, "4:5" to .8f, "16:9" to 16f / 9, "4:3" to 4f / 3), { (_, q) -> if (q == 0f) r[2] - r[0] > .999f && r[3] - r[1] > .999f else abs(cw - q) < .01f }, { it.first }, Modifier.padding(vertical = 14.dp)) { (_, q) -> r = if (q == 0f) floatArrayOf(0f, 0f, 1f, 1f) else { val k = q / a; val w = if (k < 1) k else 1f; val h = if (k < 1) 1f else 1 / k; floatArrayOf((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2) } }
    }
}
