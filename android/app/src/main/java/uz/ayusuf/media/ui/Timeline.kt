package uz.ayusuf.media.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import kotlinx.coroutines.flow.distinctUntilChanged
import uz.ayusuf.media.core.*
import kotlin.math.*

private val CLIP_H = 62.dp
private val LANE = 34.dp

/** Vaqt chizig‘i: markazda belgi, kontent suriladi. Bir barmoq — vaqt, ikki barmoq — masshtab. */
@Composable
fun Timeline(es: EditorState, pv: Preview, modifier: Modifier, onAdd: () -> Unit, onMusic: () -> Unit, onTrans: (String) -> Unit) = BoxWithConstraints(modifier.clipToBounds().background(C.bg)) {
    val den = LocalDensity.current; val W = constraints.maxWidth.toFloat(); val p = es.project; val hap = LocalHapticFeedback.current
    val px by remember { derivedStateOf { es.zoom * den.density / 1e6f } } // px / µs
    fun x(us: Long) = W / 2 + (us - pv.t) * px
    val lanes = remember(p.layers, p.totalUs) { pack(p.layers.map { Triple(it.id, p.startOf(it), p.endOf(it)) }) }
    val alanes = remember(p.audios) { pack(p.audios.map { Triple(it.id, it.startUs, it.endUs) }) }
    val sv = rememberScrollState()
    Column(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false); var go = false; var ax = 0f; var ay = 0f
            while (true) {
                val e = awaitPointerEvent(); if (e.changes.none { it.pressed }) break
                val n = e.changes.count { it.pressed }
                if (n > 1) { val z = e.calculateZoom(); if (z != 1f) es.zoom = (es.zoom * z).coerceIn(6f, 420f); e.changes.forEach { it.consume() }; go = true; continue }
                val c = e.changes.first { it.pressed }; if (c.isConsumed) { if (!go) break else continue }
                val d = c.positionChange(); ax += d.x; ay += d.y
                if (!go && abs(ax) > viewConfiguration.touchSlop && abs(ax) > abs(ay)) { go = true; pv.pause() } else if (!go && abs(ay) > viewConfiguration.touchSlop) break
                if (go) { pv.seek(pv.t - (d.x / px).toLong()); c.consume() }
            }
        }
    }.pointerInput(Unit) { detectTapGestures { es.select(Sel.NONE) } }) {
        Ruler(pv, px, W)
        Box(Modifier.fillMaxWidth().height(CLIP_H + 12.dp).padding(vertical = 6.dp)) {
            p.segs.forEach { s -> key(s.clip.id) { ClipBar(es, pv, s, px, ::x, W, hap) } }
            for (s in p.segs.dropLast(1)) key("t" + s.clip.id) {
                val on = s.overlapUs > 0
                Box(Modifier.at { x(s.endUs - s.overlapUs / 2) - 13.dp.toPx() }.align(Alignment.CenterStart).size(26.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Color.White else Color(0xF22A2C30)).clickable { onTrans(s.clip.id) }.semantics { contentDescription = tr("O‘tish", "Переход") }, Alignment.Center) { Icon(if (on) I.transition else I.add, null, Modifier.size(16.dp), if (on) Color.Black else C.dim) }
            }
            Box(Modifier.at { x(p.videoUs) + if (es.sel == Sel.CLIP && es.selId == p.clips.lastOrNull()?.id) 30.dp.toPx() else 8.dp.toPx() }.size(54.dp, CLIP_H).clip(RoundedCornerShape(12.dp)).background(Color.White).clickable(onClick = onAdd), Alignment.Center) { Icon(I.add, tr("Qo‘shish", "Добавить"), tint = Color.Black) }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(sv)) {
            lanes.asReversed().forEach { ids -> Box(Modifier.fillMaxWidth().height(LANE + 5.dp)) { ids.forEach { id -> p.layers.firstOrNull { it.id == id }?.let { l -> key(id) { LayerBar(es, pv, l, px, ::x) } } } } }
            alanes.forEach { ids -> Box(Modifier.fillMaxWidth().height(LANE + 5.dp)) { ids.forEach { id -> p.audios.firstOrNull { it.id == id }?.let { a -> key(id) { AudioBar(es, pv, a, px, ::x) } } } } }
            if (p.clips.isNotEmpty() && p.audios.isEmpty()) Row(Modifier.at { max(12f, x(0)) }.height(LANE).clip(RoundedCornerShape(9.dp)).background(C.card).clickable(onClick = onMusic).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(I.music, null, Modifier.size(17.dp), C.silver); Spacer(Modifier.width(8.dp)); T(tr("Musiqa qo‘shish", "Добавить музыку"), 13, C.dim) }
            Spacer(Modifier.height(10.dp))
        }
    }
    Box(Modifier.align(Alignment.TopCenter).width(2.dp).fillMaxHeight().background(Color.White))
}

/** Gorizontal joylash: vaqt o‘zgarganda faqat joylash bosqichi qayta ishlaydi. */
private fun Modifier.at(x: Density.() -> Float) = layout { m, c -> val q = m.measure(c.copy(minWidth = 0, maxWidth = Constraints.Infinity)); layout(0, q.height) { q.place(x().roundToInt(), 0) } }

private fun pack(l: List<Triple<String, Long, Long>>): List<List<String>> {
    val end = ArrayList<Long>(); val r = ArrayList<MutableList<String>>()
    for ((id, a, b) in l) { val i = end.indexOfFirst { it <= a }; if (i < 0) { end += b; r += mutableListOf(id) } else { end[i] = b; r[i] += id } }
    return r
}

@Composable
private fun Ruler(pv: Preview, px: Float, W: Float) {
    val m = rememberTextMeasurer(); val st = TextStyle(C.off, 10.sp)
    Canvas(Modifier.fillMaxWidth().height(22.dp)) {
        val step = listOf(.5f, 1f, 2f, 5f, 10f, 15f, 30f, 60f, 120f, 300f).first { it * 1e6f * px > 64.dp.toPx() || it == 300f }; val su = (step * 1e6).toLong()
        val a = max(0L, ((pv.t - W / 2 / px).toLong() / su) - 1); val b = ((pv.t + W / 2 / px).toLong() / su) + 1
        for (i in a..b) { val x = W / 2 + (i * su - pv.t) * px; drawText(m.measure(fmtTime(i * su, step < 1), st, maxLines = 1, softWrap = false), topLeft = Offset(x + 4.dp.toPx(), 2.dp.toPx())); drawLine(C.off, Offset(x, 6.dp.toPx()), Offset(x, 20.dp.toPx())); drawLine(C.line, Offset(x + su * px / 2, 13.dp.toPx()), Offset(x + su * px / 2, 20.dp.toPx())) }
    }
}

/** Faqat ekranga tushgan qismini egallaydigan yo‘lak elementi; uzun klipda ham o‘lcham cheklovidan oshmaydi. */
private class Span { var shift by mutableFloatStateOf(0f); var w by mutableFloatStateOf(0f) }
private fun Modifier.span(sp: Span, W: Float, h: Dp, x: () -> Float, width: () -> Float) = layout { m, _ ->
    val a = x(); val w = max(2f, width()); val l = a.coerceIn(-60f, W + 60f); val r = (a + w).coerceIn(-60f, W + 60f); sp.shift = l - a; sp.w = w
    val q = m.measure(Constraints.fixed(max(0, (r - l).roundToInt()), h.roundToPx())); layout(0, q.height) { q.place(l.roundToInt(), 0) }
}

@Composable
private fun Handles(es: EditorState, h: Dp, l: () -> Float, r: () -> Float, px: Float, pv: Preview, snap: List<Long>, edge: (Boolean) -> Long, trim: (Boolean, Long) -> Unit) {
    val p by rememberUpdatedState(px); val sn by rememberUpdatedState(snap); val eg by rememberUpdatedState(edge); val hap = LocalHapticFeedback.current
    for (left in listOf(true, false)) Box(Modifier.at { if (left) l() - 24.dp.toPx() else r() }.size(24.dp, h).clip(if (left) RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp) else RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)).background(Color.White).semantics { contentDescription = if (left) tr("Boshini qisqartirish", "Обрезать начало") else tr("Oxirini qisqartirish", "Обрезать конец") }
        .pointerInput(left) { var acc = 0f; var want = 0L; detectHorizontalDragGestures(onDragStart = { acc = 0f; want = eg(left); pv.pause() }, onDragEnd = { es.done() }, onDragCancel = { es.done() }) { c, d -> c.consume(); acc += d
            // Yaqin chegaraga yopishadi
            var to = want + (acc / p).toLong(); val s = sn.minByOrNull { abs(it - to) }; if (s != null && abs(s - to) * p < 7.dp.toPx()) { if (eg(left) != s) hap.performHapticFeedback(HapticFeedbackType.TextHandleMove); to = s }
            val dx = to - eg(left); if (dx != 0L) trim(left, dx) } }, Alignment.Center) { Box(Modifier.size(3.dp, h * .45f).background(Color(0xFF6B6E75), RoundedCornerShape(2.dp))) }
}

@Composable
private fun ClipBar(es: EditorState, pv: Preview, s: Seg, px: Float, x: (Long) -> Float, W: Float, hap: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    val c = s.clip; val on = es.sel == Sel.CLIP && es.selId == c.id; val sp = remember { Span() }; val ver = remember { mutableIntStateOf(0) }; val den = LocalDensity.current; val h = with(den) { CLIP_H.toPx() }
    val tw = max(24f, h * c.aspect.coerceIn(.4f, 2f)); val m = rememberTextMeasurer(); val cn by rememberUpdatedState(c); val pn by rememberUpdatedState(px)
    LaunchedEffect(c.path, c.inUs, c.speed) { snapshotFlow { Triple((sp.shift / tw).toInt(), pn, sp.w.toInt() / 50) }.distinctUntilChanged().collect { (a, z, _) -> for (i in max(0, a - 1)..a + (W / tw).toInt() + 2) { if (i * tw > sp.w) break; val t = cn.inUs + (i * tw / z * cn.speed).toLong(); if (Thumbs.peek(cn.path, cn.isPhoto, t) == null && Thumbs.get(cn.path, cn.isPhoto, t) != null) ver.intValue++; if (cn.isPhoto) break } } }
    var drag by remember { mutableStateOf<Float?>(null) }
    Canvas(Modifier.span(sp, W, CLIP_H, { x(s.startUs) + 1 + (drag ?: 0f) }, { c.durUs * px - 2 }).clip(RoundedCornerShape(8.dp)).background(C.card2).semantics { contentDescription = tr("Klip ${s.index + 1}: ", "Клип ${s.index + 1}: ") + c.name }
        .pointerInput(c.id) { detectTapGestures { es.select(Sel.CLIP, c.id); val a = es.project.segs.firstOrNull { it.clip.id == c.id }; if (a != null && (pv.t < a.startUs || pv.t >= a.endUs)) pv.seek(a.startUs + 1000) } }
        .pointerInput(c.id) { detectDragGesturesAfterLongPress(onDragStart = { drag = 0f; es.select(Sel.CLIP, c.id); pv.pause(); hap.performHapticFeedback(HapticFeedbackType.LongPress) }, onDragEnd = { drag = null }, onDragCancel = { drag = null }) { ch, d -> ch.consume(); val v = (drag ?: 0f) + d.x; drag = v
            val i = es.clipIndex; val l = es.project.clips; val nx = if (v > 0) l.getOrNull(i + 1) else l.getOrNull(i - 1); if (nx != null && abs(v) > nx.durUs * pn / 2) { es.move(i, if (v > 0) i + 1 else i - 1); drag = 0f; hap.performHapticFeedback(HapticFeedbackType.TextHandleMove) } } }) {
        ver.intValue; var i = (sp.shift / tw).toInt(); var last: android.graphics.Bitmap? = null
        while (i * tw - sp.shift < size.width) { val t = if (c.isPhoto) 0 else c.inUs + (i * tw / px * c.speed).toLong(); (Thumbs.peek(c.path, c.isPhoto, t) ?: last)?.let { last = it; thumb(it, i * tw - sp.shift, tw, h) }; i++ }
        if (c.locked) drawRect(Color(0x33FFFFFF))
        val info = buildString { append(fmtTime(c.durUs, true)); if (c.speed != 1f) append("  ${n(c.speed.toDouble(), 2)}×"); if (c.muted || c.volume == 0f) append("  🔇"); if (c.keys.isNotEmpty()) append("  ◆${c.keys.size}") }
        val q = m.measure(info, TextStyle(Color.White, 10.sp, FontWeight.SemiBold)); drawRoundRect(Color(0xA6000000), Offset(5f, 5f), Size(q.size.width + 12f, q.size.height + 6f), CornerRadius(8f)); drawText(q, topLeft = Offset(11f, 8f))
        for (k in c.keys) { val kx = k.t * px - sp.shift; diamond(kx, h - 9.dp.toPx(), 5.dp.toPx()) }
        if (on) drawRoundRect(Color.White, style = Stroke(5f), cornerRadius = CornerRadius(8.dp.toPx()))
    }
    if (on && drag == null) Handles(es, CLIP_H, { x(s.startUs) }, { x(s.endUs) }, px, pv, listOf(pv.t), { l -> es.project.segs.firstOrNull { it.clip.id == c.id }?.let { if (l) it.endUs - it.clip.durUs else it.endUs } ?: 0 }) { l, d -> val b = es.clip; es.trimClip(c.id, l, d); if (l && b != null) { val a = es.project.segs.firstOrNull { it.clip.id == c.id }; if (a != null) pv.seek(a.startUs) } }
}
private fun DrawScope.diamond(x: Float, y: Float, r: Float) { drawPath(Path().apply { moveTo(x, y - r); lineTo(x + r, y); lineTo(x, y + r); lineTo(x - r, y); close() }, Color.White) }
private fun DrawScope.thumb(b: android.graphics.Bitmap, x: Float, w: Float, h: Float) {
    val a = w / h; val sw: Int; val sh: Int; if (b.width.toFloat() / b.height > a) { sh = b.height; sw = (sh * a).toInt() } else { sw = b.width; sh = (sw / a).toInt() }
    drawImage(b.asImageBitmap(), IntOffset((b.width - sw) / 2, (b.height - sh) / 2), IntSize(max(1, sw), max(1, sh)), IntOffset(x.roundToInt(), 0), IntSize(ceil(w).toInt() + 1, h.roundToInt()))
}

@Composable
private fun LayerBar(es: EditorState, pv: Preview, l: Layer, px: Float, x: (Long) -> Float) {
    val p = es.project; val a = p.startOf(l); val b = p.endOf(l); val on = es.sel == Sel.LAYER && es.selId == l.id
    val col = when (l.kind) { LayerKind.TEXT -> C.laneText; LayerKind.MEME, LayerKind.EMOJI, LayerKind.BEZAK -> C.laneMeme; else -> C.laneMedia }
    val name = when (l.kind) { LayerKind.VIDEO -> "▶ " + l.text; LayerKind.IMAGE -> "▣ " + l.text; LayerKind.MEME -> Memes.find(Memes.idOf(l)).name.s; LayerKind.BEZAK -> "✦ " + (Kesma.ov.firstOrNull { it.id == l.text }?.title?.s ?: l.text); else -> l.text.replace('\n', ' ') }
    Bar(es, pv, l.id, Sel.LAYER, on, col, name, a, b, px, x, l.keys.map { it.t }, null, if (l.pin) null else { d -> es.shiftLayer(l.id, d) })
    if (on && !l.pin) Handles(es, LANE, { x(l.startUs) }, { x(l.endUs) }, px, pv, listOf(pv.t, 0, p.videoUs) + p.segs.map { it.startUs }, { s -> es.layer?.let { if (s) it.startUs else it.endUs } ?: 0 }) { s, d -> es.trimLayer(l.id, s, d) }
}

@Composable
private fun AudioBar(es: EditorState, pv: Preview, a: AudioTrack, px: Float, x: (Long) -> Float) {
    val ctx = LocalContext.current; val on = es.sel == Sel.AUDIO && es.selId == a.id; var w by remember(a.path) { mutableStateOf(Thumbs.peekWave(a.path)) }
    LaunchedEffect(a.path) { if (w == null) w = Thumbs.wave(Store.tmp(ctx), a.path, a.srcDurUs) }
    Bar(es, pv, a.id, Sel.AUDIO, on, if (a.voice) C.laneVoice else C.laneMusic, (if (a.muted) "🔇 " else if (a.voice) "🎙 " else "♪ ") + a.name, a.startUs, a.endUs, px, x, a.beats.filter { it in a.inUs..a.outUs }.map { it - a.inUs }.takeIf { on } ?: emptyList(), w?.let { Wave(it, a.inUs, a.srcDurUs) }) { d -> es.shiftAudio(a.id, d) }
    if (on) Handles(es, LANE, { x(a.startUs) }, { x(a.endUs) }, px, pv, listOf(pv.t, 0, es.project.videoUs), { s -> es.audio?.let { if (s) it.startUs else it.endUs } ?: 0 }) { s, d -> es.trimAudio(a.id, s, d) }
}
private class Wave(val v: FloatArray, val inUs: Long, val src: Long)

@Composable
private fun Bar(es: EditorState, pv: Preview, id: String, kind: Sel, on: Boolean, col: Color, name: String, a: Long, b: Long, px: Float, x: (Long) -> Float, marks: List<Long>, wave: Wave?, shift: ((Long) -> Unit)?) = BoxWithConstraints(Modifier.fillMaxWidth().height(LANE)) {
    val W = constraints.maxWidth.toFloat(); val sp = remember { Span() }; val m = rememberTextMeasurer(); val p by rememberUpdatedState(px)
    Canvas(Modifier.span(sp, W, LANE, { x(a) + 1 }, { (b - a) * px - 2 }).clip(RoundedCornerShape(8.dp)).background(if (on) col else col.copy(alpha = .8f)).semantics { contentDescription = name }.pointerInput(id) { detectTapGestures { es.select(kind, id) } }
        .then(if (on && shift != null) Modifier.pointerInput(id) { detectHorizontalDragGestures(onDragStart = { pv.pause() }, onDragEnd = { es.done() }, onDragCancel = { es.done() }) { c, d -> c.consume(); shift((d / p).toLong()) } } else Modifier)) {
        if (wave != null && wave.v.isNotEmpty()) { val st = 3.dp.toPx(); var q = 0f; while (q < size.width) { val t = wave.inUs + ((q + sp.shift) / px).toLong(); val i = (t * wave.v.size / max(1L, wave.src)).toInt().coerceIn(0, wave.v.size - 1); val h = max(2f, wave.v[i] * size.height * .82f); drawLine(Color(0x73FFFFFF), Offset(q, (size.height - h) / 2), Offset(q, (size.height + h) / 2), 1.6.dp.toPx()); q += st } }
        val q = m.measure(name, TextStyle(Color.White, 11.sp, FontWeight.Medium, shadow = Shadow(Color(0x99000000), blurRadius = 4f)), maxLines = 1, softWrap = false); clipRect(right = size.width - 4) { drawText(q, topLeft = Offset(9.dp.toPx(), (size.height - q.size.height) / 2)) }
        for (k in marks) { val kx = k * px - sp.shift; if (kx in -9f..size.width + 9) { if (kind == Sel.AUDIO) drawCircle(Color(0xFFFFE08A), 2.dp.toPx(), Offset(kx, size.height - 4.dp.toPx())) else diamond(kx, size.height - 7.dp.toPx(), 4.dp.toPx()) } }
        if (on) drawRoundRect(Color.White, style = Stroke(4f), cornerRadius = CornerRadius(8.dp.toPx()))
    }
}
