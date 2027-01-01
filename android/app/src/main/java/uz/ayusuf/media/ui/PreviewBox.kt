package uz.ayusuf.media.ui

import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import uz.ayusuf.media.core.*
import java.io.File
import kotlin.math.*

/** Barmoq amallari uchun: tanlash, surish, kattalashtirish. */
interface Touch { fun tap(x: Float, y: Float, hit: String?); fun drag(id: String?, dx: Float, dy: Float, zoom: Float, rot: Float); fun end() }

/** Kadr nisbatidagi ko‘rish maydoni. Joylashuv hisobi [Exporter] bilan bir xil. */
@Composable
fun PreviewBox(pv: Preview, modifier: Modifier = Modifier, sel: String = "", touch: Touch? = null, onRelink: ((String) -> Unit)? = null) {
    val p = pv.project
    BoxWithConstraints(modifier, Alignment.Center) {
        val a = p.aspect; val mw = maxWidth; val mh = maxHeight
        val w = if (mw / mh > a) mh * a else mw; val h = w / a
        val den = LocalDensity.current; val W = with(den) { w.toPx() }; val H = with(den) { h.toPx() }
        val cur by rememberUpdatedState(p); val selNow by rememberUpdatedState(sel); val tc by rememberUpdatedState(touch)
        Box(Modifier.size(w, h).clipToBounds().background(Color(p.bgColor)).then(if (touch == null) Modifier else Modifier.pointerInput(W, H) {
            awaitEachGesture {
                val d = awaitFirstDown(); var moved = false; val hit = hit(cur, pv.t, d.position.x, d.position.y, W, H, selNow); var acc = Offset.Zero; val target = if (selNow.isNotEmpty() && (hit == selNow || cur.clips.any { it.id == selNow } && hit == null)) selNow else hit
                do {
                    val e = awaitPointerEvent(); val pan = e.calculatePan(); val z = e.calculateZoom(); val r = e.calculateRotation(); acc += pan
                    if (!moved && (acc.getDistance() > viewConfiguration.touchSlop || abs(z - 1) > .01f && e.changes.size > 1)) { moved = true; tc?.tap(-1f, -1f, target) }
                    if (moved) { tc?.drag(target, pan.x / W, pan.y / H, z, if (abs(r) < 45) r else 0f); e.changes.forEach { if (it.positionChanged()) it.consume() } }
                } while (e.changes.any { it.pressed })
                if (moved) tc?.end() else tc?.tap(d.position.x / W, d.position.y / H, hit)
            }
        })) {
            if (p.gl) GlBox(pv, onRelink) else Segments(pv, w, h, W, H, onRelink)
            Layers(pv, W, H, sel)
        }
    }
}

private fun hit(p: Project, t: Long, x: Float, y: Float, W: Float, H: Float, sel: String): String? {
    fun inside(l: Layer): Boolean {
        val s = p.startOf(l); if (l.kind == LayerKind.BEZAK || t < s || t >= p.endOf(l)) return false; val k = Keys.at(l.keys, t - s, l.base); val (w, h) = sizeOf(l, k.s, W, H); val a = -k.r * PI / 180; val dx = x - k.x * W; val dy = y - k.y * H
        val u = dx * cos(a) - dy * sin(a); val v = dx * sin(a) + dy * cos(a); return abs(u) <= max(w / 2, 40f) && abs(v) <= max(h / 2, 40f)
    }
    p.layers.firstOrNull { it.id == sel && inside(it) }?.let { return it.id }; return p.layers.lastOrNull { inside(it) }?.id
}

fun sizeOf(l: Layer, s: Float, W: Float, H: Float): Pair<Float, Float> {
    val b = min(W, H)
    return when (l.kind) {
        LayerKind.IMAGE, LayerKind.VIDEO -> Render.mediaSize(l, b.roundToInt(), s)
        LayerKind.MEME -> (b * .5f * s).let { it to it * Memes.find(Memes.idOf(l)).hw }
        LayerKind.BEZAK -> W to H
        else -> if (l.kst.isNotEmpty()) uz.ayusuf.media.gl.Bezak().box(Kesma.txt(l, 0, 1).also { it.size = s * .065f }, W, H).let { it.w + b * .04f to it.h + b * .02f } else { val z = b * (if (l.kind == LayerKind.EMOJI) .16f else .065f) * s; val ls = l.text.split('\n'); min(W * .92f * max(1f, s), ls.maxOf { it.length } * z * .58f) + z * .8f to ls.size * z * 1.3f + z * .4f }
    }
}

// ---------------- Kliplar ----------------
/** Shablonli loyiha: kliplar, o‘tish va effektlar OpenGL oynasida chiziladi. */
@Composable
private fun GlBox(pv: Preview, onRelink: ((String) -> Unit)?) {
    val e = pv.engine(); VideoView(e.view, null, Modifier.fillMaxSize()); val c = pv.activeSegs().firstOrNull()?.clip ?: return; val ok = remember(c.path) { File(c.path).exists() }
    if (!ok) Column(Modifier.fillMaxSize().background(C.card), Arrangement.Center, Alignment.CenterHorizontally) { Icon(I.warn, null, Modifier.size(30.dp), C.bad); T(tr("Fayl topilmadi", "Файл не найден"), 14, bold = true); T(c.name, 12, C.dim, max = 2); if (onRelink != null) { Spacer(Modifier.height(10.dp)); Ghost(tr("Qayta bog‘lash", "Привязать заново"), icon = I.link) { onRelink(c.path) } } }
    else if (e.failed) Box(Modifier.fillMaxSize().background(C.card), Alignment.Center) { T(tr("Bu telefon shablon ko‘rinishini chiza olmadi", "Этот телефон не смог показать шаблон"), 13, C.dim) }
}
@Composable
private fun Segments(pv: Preview, w: Dp, h: Dp, W: Float, H: Float, onRelink: ((String) -> Unit)?) {
    val act = pv.activeSegs(); if (act.isEmpty()) return
    if (act.size == 1) SegView(pv, act[0], w, h, W, H, Modifier, onRelink)
    else {
        val a = act[act.size - 2]; val b = act.last(); val p = ((pv.t - b.startUs).toFloat() / max(1L, a.overlapUs)).coerceIn(0f, 1f); val id = a.clip.transition
        val bBelow = id == "circleclose" || id == "squeezev"
        val ma = outMod(id, p, W, H); val mb = inMod(id, p, W, H)
        key(a.clip.id) { if (bBelow) SegView(pv, b, w, h, W, H, Modifier, null); SegView(pv, a, w, h, W, H, ma, null) }
        if (!bBelow) SegView(pv, b, w, h, W, H, mb, null)
        when (id) {
            "fadeblack" -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (1 - abs(p * 2 - 1)).coerceIn(0f, 1f))))
            "fadewhite" -> Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = (1 - abs(p * 2 - 1)).coerceIn(0f, 1f))))
            "rectcrop" -> Canvas(Modifier.fillMaxSize()) { val k = abs(p * 2 - 1); val x = size.width * (1 - k) / 2; val y = size.height * (1 - k) / 2; drawRect(Color.Black, size = Size(size.width, y)); drawRect(Color.Black, Offset(0f, size.height - y), Size(size.width, y)); drawRect(Color.Black, size = Size(x, size.height)); drawRect(Color.Black, Offset(size.width - x, 0f), Size(x, size.height)) }
        }
    }
}

private fun shape(f: Path.(Size) -> Unit) = GenericShape { s, _ -> f(s) }
private fun Modifier.shaped(f: Path.(Size) -> Unit) = this.clip(shape(f))
private fun rect(l: Float, t: Float, r: Float, b: Float) = androidx.compose.ui.geometry.Rect(l, t, r, b)

private fun outMod(id: String, p: Float, W: Float, H: Float): Modifier = when (id) {
    "slideleft" -> Modifier.offset { IntOffset((-p * W).roundToInt(), 0) }; "slideright" -> Modifier.offset { IntOffset((p * W).roundToInt(), 0) }
    "slideup" -> Modifier.offset { IntOffset(0, (-p * H).roundToInt()) }; "slidedown" -> Modifier.offset { IntOffset(0, (p * H).roundToInt()) }
    "circleclose" -> Modifier.shaped { s -> val r = hypot(s.width, s.height) / 2 * (1 - p); addOval(androidx.compose.ui.geometry.Rect(s.center(), r)) }
    "squeezev" -> Modifier.graphicsLayer { scaleX = max(.001f, 1 - p) }
    "zoomin" -> Modifier.graphicsLayer { val k = 1 + p * 3; scaleX = k; scaleY = k }
    else -> Modifier
}
private fun Size.center() = Offset(width / 2, height / 2)

private fun inMod(id: String, p: Float, W: Float, H: Float): Modifier = when (id) {
    "fade", "dissolve", "pixelize", "hblur" -> Modifier.graphicsLayer { alpha = p }
    "fadeblack", "fadewhite", "rectcrop" -> Modifier.graphicsLayer { alpha = if (p < .5f) 0f else 1f }
    "zoomin" -> Modifier.graphicsLayer { alpha = ((p - .5f) * 2).coerceIn(0f, 1f) }
    "slideleft" -> Modifier.offset { IntOffset(((1 - p) * W).roundToInt(), 0) }; "slideright" -> Modifier.offset { IntOffset((-(1 - p) * W).roundToInt(), 0) }
    "slideup" -> Modifier.offset { IntOffset(0, ((1 - p) * H).roundToInt()) }; "slidedown" -> Modifier.offset { IntOffset(0, (-(1 - p) * H).roundToInt()) }
    "wipeleft", "smoothleft" -> Modifier.shaped { s -> addRect(rect(s.width * (1 - p), 0f, s.width, s.height)) }
    "wiperight", "smoothright" -> Modifier.shaped { s -> addRect(rect(0f, 0f, s.width * p, s.height)) }
    "wipeup" -> Modifier.shaped { s -> addRect(rect(0f, s.height * (1 - p), s.width, s.height)) }
    "vertopen" -> Modifier.shaped { s -> addRect(rect(s.width / 2 * (1 - p), 0f, s.width / 2 * (1 + p), s.height)) }
    "circleopen" -> Modifier.shaped { s -> addOval(androidx.compose.ui.geometry.Rect(s.center(), hypot(s.width, s.height) / 2 * p)) }
    "blinds" -> Modifier.shaped { s -> val n = 10; val k = s.width / n; for (i in 0 until n) { val q = ((p * 1.6f - (n - 1 - i) * .06f)).coerceIn(0f, 1f); addRect(rect(i * k + k * (1 - q), 0f, i * k + k, s.height)) } }
    "diagtl" -> Modifier.shaped { s -> val d = (s.width + s.height) * p; moveTo(s.width, s.height); lineTo(s.width - d, s.height); lineTo(s.width, s.height - d); close() }
    "radial" -> Modifier.shaped { s -> val c = s.center(); val r = hypot(s.width, s.height); moveTo(c.x, c.y); arcTo(androidx.compose.ui.geometry.Rect(c, r), -90f, min(359.9f, 360 * p), false); close() }
    else -> Modifier
}

@Composable
private fun SegView(pv: Preview, s: Seg, w: Dp, h: Dp, W: Float, H: Float, mod: Modifier, onRelink: ((String) -> Unit)?) = Box(mod.fillMaxSize().clipToBounds()) {
    val p = pv.project; val c = s.clip; val lt = (pv.t - s.startUs).coerceIn(0, c.durUs); val exists = remember(c.path) { File(c.path).exists() }
    if (!exists) { Column(Modifier.fillMaxSize().background(C.card), Arrangement.Center, Alignment.CenterHorizontally) { Icon(I.warn, null, Modifier.size(30.dp), C.bad); Spacer(Modifier.height(6.dp)); T(tr("Fayl topilmadi", "Файл не найден"), 14, bold = true); T(c.name, 12, C.dim, max = 2); if (onRelink != null) { Spacer(Modifier.height(10.dp)); Ghost(tr("Qayta bog‘lash", "Привязать заново"), icon = I.link) { onRelink(c.path) } } }; return@Box }
    val k = Keys.at(c.keys, lt, c.base); val sec = lt / 1e6f
    var thumb by remember(c.path) { mutableStateOf(Thumbs.peek(c.path, c.isPhoto, c.inUs)) }
    LaunchedEffect(c.path) { if (thumb == null) thumb = Thumbs.get(c.path, c.isPhoto, c.inUs) }
    val cf = remember(c.filter, c.filterAmount, c.adjust, c.effect) { Looks.colorMatrix(c) }; val ccf = remember(cf) { cf?.let { ColorFilter.colorMatrix(ColorMatrix(it.array)) } }
    if (p.bgBlur) thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { if (Build.VERSION.SDK_INT >= 31) renderEffect = BlurEffect(40f, 40f, TileMode.Clamp) }, contentScale = ContentScale.Crop, colorFilter = ccf); Box(Modifier.fillMaxSize().background(Color(0x22000000))) }
    val (mz, mx) = Looks.motionAt(c.motion, lt.toFloat() / c.durUs, sec)
    val shake = c.effect == "shake"; val bright = c.effect == "strobe" && sec % .25f < .05f
    // Harakat butun kadrga qo‘llanadi — eksportdagi zoompan kabi.
    Box(Modifier.fillMaxSize().graphicsLayer {
        val z = mz * if (shake) 1 / .92f else 1f; scaleX = z; scaleY = z; translationX = -(mx - .5f) * (mz - 1) * W; if (shake) { translationX -= sin(sec * 23) * .03f * W; translationY = -cos(sec * 29) * .03f * H }
        if (Build.VERSION.SDK_INT >= 31 && c.effect == "blur") renderEffect = BlurEffect(W * .02f, W * .02f, TileMode.Clamp)
    }, Alignment.Center) {
        val a = c.aspect; val wide = a > W / H; val cw = (if (wide != c.fill) W else H * a) * k.s; val ch = cw / a; val den = LocalDensity.current.density
        Box(Modifier.offset { IntOffset((k.x * W).roundToInt(), (k.y * H).roundToInt()) }.requiredSize((cw / den).dp, (ch / den).dp).clipToBounds(), Alignment.TopStart) {
            // Kesish: butun manba kattaroq chiziladi, kerakli qismi ko‘rinadi.
            val fw = cw / c.cropW; val fh = ch / c.cropH; val rot = ((c.rotate % 360) + 360) % 360; val iw = if (rot % 180 == 0) fw else fh; val ih = if (rot % 180 == 0) fh else fw
            Box(Modifier.offset { IntOffset((-c.cropL * fw).roundToInt(), (-c.cropT * fh).roundToInt()) }.wrapContentSize(Alignment.TopStart, true).requiredSize((fw / den).dp, (fh / den).dp), Alignment.Center) {
                Box(Modifier.requiredSize((iw / den).dp, (ih / den).dp).graphicsLayer { rotationZ = rot.toFloat(); val t = rot % 180 != 0; scaleX = if (if (t) c.flipV else c.flipH) -1f else 1f; scaleY = if (if (t) c.flipH else c.flipV) -1f else 1f }) {
                    if (c.isPhoto) { val b by produceState(Thumbs.peek(c.path, true, 0), c.path) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Render.image(c.path, 1600) } ?: value }; b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = ccf) } }
                    else { val sl = pv.slotFor(s); VideoView(sl.view!!, cf, Modifier.fillMaxSize()); if (sl.key != c.id || !sl.shown) thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = ccf) }
                        if (sl.failed && sl.key == c.id) Box(Modifier.fillMaxSize().background(Color(0x99000000)), Alignment.Center) { T(tr("Bu videoni ko‘rsatib bo‘lmadi, eksportda ishlaydi", "Предпросмотр недоступен, экспорт сработает"), 12, C.dim) } }
                }
            }
        }
    }
    Overlay(c, sec, bright)
}

@Composable
private fun Overlay(c: Clip, sec: Float, bright: Boolean) = Canvas(Modifier.fillMaxSize()) {
    if (c.adjust.vignette > .01f) drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = c.adjust.vignette * .75f)), radius = hypot(size.width, size.height) / 2))
    when (c.effect) {
        "bars" -> { drawRect(Color.Black, size = Size(size.width, size.height * .11f)); drawRect(Color.Black, Offset(0f, size.height * .89f), Size(size.width, size.height * .12f)) }
        "grain", "vhs" -> { val r = kotlin.random.Random((sec * 24).toInt()); repeat(420) { drawRect(if (it % 2 == 0) Color(0x30FFFFFF) else Color(0x30000000), Offset(r.nextFloat() * size.width, r.nextFloat() * size.height), Size(2.5f, 2.5f)) }; if (c.effect == "vhs") { val y = (sec * .35f % 1f) * size.height; drawRect(Color(0x18FFFFFF), Offset(0f, y), Size(size.width, size.height * .05f)) } }
    }
    if (bright) drawRect(Color(0x59FFFFFF))
}

/** Bitta TextureView kompozitsiyalar orasida ko‘chib yura oladi. */
@Composable
fun VideoView(v: View, cm: android.graphics.ColorMatrix?, modifier: Modifier) {
    AndroidView({ FrameLayout(it) }, modifier, update = { f ->
        if (v.parent !== f) { (v.parent as? ViewGroup)?.removeView(v); f.removeAllViews(); f.addView(v, FrameLayout.LayoutParams(-1, -1)) }
        val key = cm?.array?.contentHashCode() ?: 0; if (v.getTag(uz.ayusuf.media.R.id.rang_kaliti) != key) { v.setTag(uz.ayusuf.media.R.id.rang_kaliti, key); v.setLayerPaint(if (cm == null) null else android.graphics.Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }) }
    }, onRelease = { it.removeAllViews() })
}

// ---------------- Qatlamlar ----------------
@Composable
private fun Layers(pv: Preview, W: Float, H: Float, sel: String) {
    val p = pv.project; val t = pv.t
    for (l in p.layers) { val s = p.startOf(l); val e = p.endOf(l); if (t < s || t >= e) continue; key(l.id) { LayerView(pv, l, s, e, W, H, l.id == sel) } }
}

private const val CHROMA = "uniform shader content;uniform float3 k;uniform float sim;uniform float bl;half2 uv(half3 c){return half2(-0.169*c.r-0.331*c.g+0.5*c.b,0.5*c.r-0.419*c.g-0.081*c.b);}half4 main(float2 p){half4 c=content.eval(p);half3 r=c.a>0.001?c.rgb/c.a:c.rgb;float d=distance(uv(r),uv(half3(k)))/1.4142;float a=bl>0.0001?clamp((d-sim)/bl,0.0,1.0):(d>sim?1.0:0.0);return half4(r*a*c.a,a*c.a);}"

@Composable
private fun LayerView(pv: Preview, l: Layer, s: Long, e: Long, W: Float, H: Float, on: Boolean) {
    if (l.kind == LayerKind.BEZAK || l.kst.isNotEmpty()) {
        val bz = remember { uz.ayusuf.media.gl.Bezak() }; val now = pv.t
        Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { c -> val n = c.nativeCanvas; bz.on(n, size.width, size.height)
            if (l.kind == LayerKind.BEZAK) bz.over(l.text, (now - s) / 1e6, (e - s) / 1e6, l.beat.toDouble()) else { val q = Keys.at(l.keys, now - s, l.base); val a = Render.anim(l, now - s, e - s); val o = (q.o * a.o).coerceIn(0f, 1f); val x = Kesma.txt(l, s, e); x.x = q.x + a.dx; x.y = q.y + a.dy; x.size = q.s * a.s * .065f; x.rot = (q.r * PI / 180).toFloat()
                val sv = if (o < .999f) n.saveLayerAlpha(null, (o * 255).toInt()) else n.save(); bz.text(x, now / 1e6); n.restoreToCount(sv)
                if (on) { val (w, h) = sizeOf(l, q.s, size.width, size.height); val z = n.save(); n.rotate(q.r, q.x * size.width, q.y * size.height); n.drawRect(q.x * size.width - w / 2, q.y * size.height - h / 2, q.x * size.width + w / 2, q.y * size.height + h / 2, android.graphics.Paint(1).apply { style = android.graphics.Paint.Style.STROKE; color = -1; strokeWidth = 4f }); n.restoreToCount(z) } } } }
        return
    }
    val t = pv.t - s; val k = Keys.at(l.keys, t, l.base); val an = Render.anim(l, t, e - s); val base = min(W, H).roundToInt(); val den = LocalDensity.current.density
    val rs = if (l.keys.size > 1) max(.2f, l.keys.maxOf { it.s }) else k.s
    val exists = remember(l.path) { l.path.isEmpty() || File(l.path).exists() }
    Box(Modifier.fillMaxSize().blended(if (l.media) l.blend else "normal")) {
        val place = Modifier.align(Alignment.TopStart).layoutCenter(k.x + an.dx, k.y + an.dy, W, H).graphicsLayer { rotationZ = k.r; alpha = (k.o * an.o).coerceIn(0f, 1f); val z = an.s * k.s / rs; scaleX = z; scaleY = z }
        val frame = if (on) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(3.dp)) else Modifier
        if (!exists) Box(place.then(frame).background(C.card).padding(10.dp)) { T(tr("Fayl topilmadi", "Файл не найден"), 11, C.bad) }
        else if (l.kind == LayerKind.VIDEO) {
            val (w, h) = Render.mediaSize(l, base, rs); val sl = pv.pip(l.id)
            Box(place.then(frame).requiredSize((w / den).dp, (h / den).dp)) {
                val m = if (l.mask == "none") Modifier.clipToBounds() else Modifier.clip(GenericShape { z, _ -> Render.shape(l.mask, z.width, z.height)?.let { addPath(it.asComposePath()) } })
                Box(m.fillMaxSize().then(if (l.chroma && Build.VERSION.SDK_INT >= 33) Modifier.graphicsLayer { val c = l.chromaColor; renderEffect = RenderEffect.createRuntimeShaderEffect(RuntimeShader(CHROMA).apply { setFloatUniform("k", (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f); setFloatUniform("sim", l.chromaSim); setFloatUniform("bl", l.chromaBlend) }, "content").asComposeRenderEffect() } else Modifier)) {
                    val cw = l.cropR - l.cropL; val ch = l.cropB - l.cropT
                    Box(Modifier.offset { IntOffset((-l.cropL * w / cw).roundToInt(), (-l.cropT * h / ch).roundToInt()) }.wrapContentSize(Alignment.TopStart, true).requiredSize((w / cw / den).dp, (h / ch / den).dp)) { if (sl != null) VideoView(sl.view!!, null, Modifier.fillMaxSize()) }
                }
                if (l.border > 0) Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { Render.drawBorder(it.nativeCanvas, l, size.width, size.height) } }
            }
        } else {
            val step = when { l.kind == LayerKind.MEME -> t / 41_000; l.textAnim == "typewriter" -> Render.revealAt(l.copy(startUs = s, endUs = e), t).toLong(); l.textAnim == "karaoke" -> t / 60_000; else -> 0L }
            val lk = l.copy(startUs = 0, endUs = e - s, cx = 0f, cy = 0f, scale = 1f, rotation = 0f, opacity = 1f, keys = emptyList(), animIn = "", animOut = "")
            val b = remember(lk, base, (rs * 100).roundToInt(), step) { runCatching { Render.render(lk, base, W.roundToInt(), rs, if (l.textAnim == "typewriter") step.toInt() else -1, if (l.textAnim == "karaoke") Render.karaokeAt(lk, t) else -1f, t) }.getOrNull() }
            if (b != null) Image(b.asImageBitmap(), null, place.then(frame).requiredSize((b.width / den).dp, (b.height / den).dp), contentScale = ContentScale.FillBounds)
        }
    }
}

private fun blendOf(b: String) = when (b) { "screen" -> BlendMode.Screen; "multiply" -> BlendMode.Multiply; "addition" -> BlendMode.Plus; "lighten" -> BlendMode.Lighten; "darken" -> BlendMode.Darken; "overlay" -> BlendMode.Overlay; "softlight" -> BlendMode.Softlight; "difference" -> BlendMode.Difference; else -> BlendMode.SrcOver }
private fun Modifier.blended(b: String) = if (b == "normal") this else drawWithContent { drawIntoCanvas { c -> c.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), Paint().apply { blendMode = blendOf(b) }); drawContent(); c.restore() } }

/** Elementni markazi bo‘yicha joylaydi; o‘zi kadrdan katta bo‘lishi ham mumkin. */
private fun Modifier.layoutCenter(x: Float, y: Float, W: Float, H: Float) = this.layout { m, _ -> val q = m.measure(Constraints()); layout(q.width, q.height) { q.place((x * W - q.width / 2f).roundToInt(), (y * H - q.height / 2f).roundToInt()) } }
