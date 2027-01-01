package uz.ayusuf.media.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.ayusuf.media.core.*
import uz.ayusuf.media.gl.Bezak

/** Shablonning harakatlanuvchi namunasi. */
@Composable
fun TemplateAnim(id: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val d by produceState<Drawable?>(null, id) { value = withContext(Dispatchers.IO) { runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.assets, "kesma/anim/$id.webp")) }.getOrNull() } }
    AndroidView({ ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }, modifier, update = { v -> if (v.drawable !== d) { (v.drawable as? AnimatedImageDrawable)?.stop(); v.setImageDrawable(d); (d as? AnimatedImageDrawable)?.start() } }, onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop(); it.setImageDrawable(null) })
}

/** Tanlangan tartib raqami. */
@Composable
fun OrderBadge(n: Int, modifier: Modifier = Modifier) = Box(modifier.size(28.dp).clip(CircleShape).background(Color.White), Alignment.Center) { T("$n", 14, Color.Black, true) }

/**
 * Tahrirlashdagi shablonlar qatori: har bir shablon odamning o‘z kadri ustida ko‘rinadi.
 * Bosilganda rolik shu shablon bo‘yicha qayta yig‘iladi; qo‘lda qo‘shilgan yozuv va ovozlar joyida qoladi.
 */
@Composable
fun TemplatePanel(es: EditorState, pv: Preview, busy: Busy, onCaptions: () -> Unit) {
    val ctx = LocalContext.current; val p = es.project; val now = Kesma.Pick.of(p.recipe); val ids = now?.ids ?: emptyList(); var multi by remember { mutableStateOf(ids.size > 1) }; var cat by remember { mutableStateOf("") }; var cap by remember { mutableStateOf(now?.captions ?: true) }
    val shots = remember { mutableStateMapOf<String, Bitmap>() }; val first = p.clips.firstOrNull()
    val frame by produceState<Bitmap?>(null, first?.path) { val c = first ?: return@produceState; value = withContext(Dispatchers.IO) { if (c.isPhoto) Render.image(c.path, 480) else Thumbs.frame(Store.previewPath(c.path), c.srcDurUs / 3, 480) }?.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) } }
    fun build(k: Kesma.Pick) = busy.run(tr("Shablon qo‘yilmoqda", "Применяем шаблон")) { on ->
        val cur = es.project; val src = Kesma.sources(cur); pv.pause()
        val r = withContext(Dispatchers.Default) { val m = Kesma.media(Store.tmp(ctx), src) { i -> on(i.toFloat() / src.size, tr("Eng yaxshi joylar tanlanmoqda ${i + 1}/${src.size}", "Выбираем лучшие места ${i + 1}/${src.size}")) }; Kesma.build(ctx, cur.id, cur.name, m, k, cur.ratio, cur) }
        es.commit(r); es.select(Sel.NONE); pv.seek(0); pv.play() }
    fun tap(id: String) { if (!multi) build(Kesma.Pick(listOf(id), 0, cap, now?.own ?: emptyMap())) else if (id in ids) { if (ids.size > 1) build(Kesma.Pick(ids - id, now!!.seed, cap, now.own)) } else if (ids.size >= Kesma.MAX) busy.say(tr("Ko‘pi bilan ${Kesma.MAX} ta shablon", "Не больше ${Kesma.MAX} шаблонов")) else build(Kesma.Pick(ids + id, now?.seed ?: 0, cap, now?.own ?: emptyMap())) }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        Chip(if (cap) tr("Yozuv yoniq", "Текст включён") else tr("Yozuv o‘chiq", "Текст выключен"), cap) { cap = !cap; if (now != null) build(Kesma.Pick(ids, now.seed, cap, now.own)) }
        Chip(tr("Yozuvni almashtirish", "Изменить текст"), false) { if (!cap && now != null) { cap = true; build(Kesma.Pick(ids, now.seed, true, now.own)) }; onCaptions() }
    }
    Spacer(Modifier.height(8.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Chip(tr("Boshqacha", "Иначе"), false) { if (now != null) build(Kesma.Pick(ids, now.seed + 1, cap, now.own)) else busy.say(tr("Avval shablon tanlang", "Сначала выберите шаблон")) } }
        item { Chip(tr("Bir nechta", "Несколько"), multi) { multi = !multi; if (!multi && ids.size > 1) build(Kesma.Pick(ids.take(1), now!!.seed, cap, now.own)) else if (multi) busy.say(tr("Shablonlarni ketma-ket bosing", "Нажимайте шаблоны по очереди")) } }
        items(listOf("" to Tx("Hammasi", "Все")) + Templates.categories.map { it.id to it.title }, { it.first }) { c -> Chip(c.second.s, cat == c.first) { cat = c.first } }
    }
    Spacer(Modifier.height(10.dp)); val list = remember(cat) { Templates.all.filter { cat.isEmpty() || it.category == cat } }; val st = rememberLazyListState(); LaunchedEffect(cat) { val i = list.indexOfFirst { it.id == ids.firstOrNull() }; st.scrollToItem(if (i > 1) i - 1 else 0) }
    LazyRow(state = st, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(list, { it.id }) { r ->
        val n = ids.indexOf(r.id); val key = r.id + cap
        LaunchedEffect(r.id, frame, cap) { val f = frame; val t = Kesma.find(r.id); if (f != null && first != null && t != null && shots[key] == null) { kotlinx.coroutines.delay(60); pv.engine().thumb(f, first, if (cap) t else t.bare(), 168, 272) { shots[key] = it } } }
        Column(Modifier.width(84.dp).clickable { tap(r.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(84.dp, 136.dp).clip(RoundedCornerShape(12.dp)).background(C.card2).border(if (n >= 0) 3.dp else 0.dp, if (n >= 0) Color.White else Color.Transparent, RoundedCornerShape(12.dp))) { shots[key]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }; if (n >= 0 && ids.size > 1) OrderBadge(n + 1, Modifier.align(Alignment.TopEnd).padding(6.dp)) }
            Spacer(Modifier.height(5.dp)); T(r.title.s, 11, if (n >= 0) C.text else C.dim, n >= 0, max = 2, align = TextAlign.Center) } } }
}

/** Roliklardagi hamma yozuv bitta ro‘yxatda: almashtirish, o‘chirish, o‘z yozuvini qo‘shish. */
@Composable
fun CaptionsPanel(es: EditorState, pv: Preview, onAdd: () -> Unit) {
    val l = es.project.layers.filter { it.kind == LayerKind.TEXT && !it.sub }.sortedBy { it.startUs }
    if (l.isEmpty()) Label(tr("Bu rolikda yozuv yo‘q", "В этом ролике нет текста"))
    l.forEach { x -> key(x.id) { var v by remember { mutableStateOf(x.text) }
        Row(Modifier.fillMaxWidth().padding(16.dp, 5.dp, 6.dp, 5.dp), verticalAlignment = Alignment.CenterVertically) {
            T(fmtTime(x.startUs, true), 12, C.dim, modifier = Modifier.width(58.dp).clickable { pv.pause(); pv.seek(minOf(x.startUs + 700_000, x.endUs - 50_000)) })
            Box(Modifier.weight(1f)) { Field(v, tr("Matn kiriting", "Введите текст"), lines = 2) { s -> v = s; if (pv.playing) pv.pause(); if (pv.t !in x.startUs until x.endUs) pv.seek(minOf(x.startUs + 700_000, x.endUs - 50_000)); es.live(if (s.isBlank()) es.project.copy(layers = es.project.layers.map { if (it.id == x.id) it.copy(text = " ") else it }) else Kesma.caption(es.project, x.id, s)) } }
            IconBtn(I.delete, tr("O‘chirish", "Удалить")) { es.done(); es.commit(if (Kesma.captionNo(x) != null) Kesma.caption(es.project, x.id, "") else es.project.copy(layers = es.project.layers.filter { it.id != x.id })) } } } }
    Box(Modifier.padding(16.dp, 8.dp)) { Ghost(tr("Yozuv qo‘shish", "Добавить текст"), icon = I.add, onClick = onAdd) }
}

/** Ramka, qor, konfetti kabi bezaklar. */
@Composable
fun BezakPanel(onPick: (String) -> Unit) = LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().height(300.dp), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(Kesma.ov, { it.id }) { o ->
    val b = remember(o.id) { runCatching { Bitmap.createBitmap(150, 200, Bitmap.Config.ARGB_8888).also { Bezak().on(android.graphics.Canvas(it), 150f, 200f).over(o.id, 2.35, 5.0, .5) }.asImageBitmap() }.getOrNull() }
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onPick(o.id) }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.fillMaxWidth().aspectRatio(.75f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF55595F))) { b?.let { Image(it, null, Modifier.fillMaxSize()) } }; Spacer(Modifier.height(3.dp)); T(o.title.s, 11, C.dim, max = 1) } } }

/** Shablon yozuvlari uslubi. */
@Composable
fun KstRow(l: Layer, set: ((Layer) -> Layer) -> Unit) {
    val prev = remember(l.color) { Kesma.styles.associate { s -> s.id to runCatching { Bitmap.createBitmap(220, 90, Bitmap.Config.ARGB_8888).also { b -> Bezak().on(android.graphics.Canvas(b), 220f, 90f).text(Bezak.Txt().apply { this.s = s.title.s; style = s.id; anim = "none"; size = .34f; t1 = 9.0; color = l.color }, 3.0) }.asImageBitmap() }.getOrNull() } }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Kesma.styles, { it.id }) { s -> Box(Modifier.size(112.dp, 52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF55595F)).border(if (l.kst == s.id) 2.5.dp else 0.dp, if (l.kst == s.id) Color.White else Color.Transparent, RoundedCornerShape(12.dp)).clickable { set { it.copy(kst = s.id, textAnim = if (Kesma.isK(it.textAnim)) it.textAnim else "k_pop", animIn = "none", animOut = "none") } }, Alignment.Center) { prev[s.id]?.let { Image(it, s.title.s, Modifier.fillMaxSize()) } } } }
}
