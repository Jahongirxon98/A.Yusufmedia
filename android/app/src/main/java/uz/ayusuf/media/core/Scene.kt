package uz.ayusuf.media.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import uz.ayusuf.media.gl.Bezak
import uz.ayusuf.media.gl.Dec
import uz.ayusuf.media.gl.Gl
import kotlin.math.*

/** Loyihaning bir lahzasi OpenGL uchun sonlarga aylantiriladi. Ko‘rish va eksport shu hisobdan foydalanadi. */
class Scene(val frame: Gl.Frame, val a: Item, val b: Item?) {
    class Item(val seg: Seg, val srcUs: Long, val l: Gl.L) { val clip get() = seg.clip; val mip get() = !clip.fill }

    companion object {
        /** O‘zimizning o‘tishlar shaderda qaysi raqamda. */
        private val TR = mapOf("fade" to 1, "dissolve" to 1, "fadewhite" to 2, "fadeblack" to 3, "vertopen" to 30, "circleopen" to 9, "wipeup" to 31, "blinds" to 32, "slideleft" to 16, "slideright" to 33, "slideup" to 34, "slidedown" to 35,
            "wipeleft" to 36, "wiperight" to 37, "smoothleft" to 38, "smoothright" to 39, "circleclose" to 40, "radial" to 19, "zoomin" to 6, "pixelize" to 13, "hblur" to 26, "diagtl" to 10, "squeezev" to 41, "rectcrop" to 42)
        private val LAY = mapOf("split3" to 1, "mirror" to 2, "grid" to 3, "kaleido" to 4, "split3v" to 5, "suv" to 6, "tasma" to 7, "ikki" to 8, "nine" to 9)
        private val TN by lazy { Kesma.tr.associate { it.id to it.n } }
        fun trans(id: String) = TR[id] ?: TN[id] ?: 1

        /** Tezlik egri chizig‘i: x vaqt ulushida bosib o‘tilgan manba ulushi; o‘rtacha tezlik 1. */
        fun ramp(r: String, x: Double): Double { val v = x.coerceIn(0.0, 1.0); return when (r) { "in" -> .45 * v + .55 * (1 - (1 - v).pow(3)); "out" -> .45 * v + .55 * v * v * v; "hero" -> .35 * v + .325 * ((2 * v - 1).pow(3) + 1); else -> v } }

        private class G { var z = 1f; var r = 0f; var x = 0f; var y = 0f }

        private fun item(p: Project, s: Seg, t: Long, W: Float, H: Float): Item {
            val c = s.clip; val lt = (t - s.startUs).coerceIn(0, c.durUs); val sec = lt / 1e6f; val u = lt.toFloat() / c.durUs; val l = Gl.L(); val k = Keys.at(c.keys, lt, c.base); val g = G(); var kx = 0f; var ky = 0f; val d = .13f * (c.durUs / 2e6f).coerceIn(.7f, 1.4f)
            when (c.motion) {
                "k_in" -> g.z = 1 + d * u; "k_out" -> g.z = 1 + d * (1 - u)
                "k_left" -> { g.z = 1.12f; kx = (.5f - u) * .14f }; "k_right" -> { g.z = 1.12f; kx = (u - .5f) * .14f }; "k_up" -> { g.z = 1.12f; ky = (.5f - u) * .16f }; "k_down" -> { g.z = 1.12f; ky = (u - .5f) * .16f }
                else -> { val (z, mx) = Looks.motionAt(c.motion, u, sec); g.z = z; g.x = -(mx - .5f) * (z - 1) }
            }
            when (c.effect) {
                "k_swing" -> { g.r += sin(sec * 5) * .06f * exp(-sec * .8f); g.z *= 1.1f }
                "shake" -> { g.z *= 1 / .92f; g.x -= sin(sec * 23) * .03f; g.y -= cos(sec * 29) * .03f }
            }
            // Manba o‘lchami va kesish/burish xaritasi
            val a = c.aspect; l.s[0] = a * 1000; l.s[1] = 1000f; val rot = ((c.rotate % 360) + 360) % 360
            fun src(x: Float, y: Float): FloatArray { var qx = c.cropL + x * c.cropW; var qy = c.cropT + y * c.cropH; if (c.flipH) qx = 1 - qx; if (c.flipV) qy = 1 - qy; return when (rot) { 90 -> floatArrayOf(qy, 1 - qx); 180 -> floatArrayOf(1 - qx, 1 - qy); 270 -> floatArrayOf(1 - qy, qx); else -> floatArrayOf(qx, qy) } }
            val o = src(0f, 0f); val ex = src(1f, 0f); val ey = src(0f, 1f); l.o[0] = o[0]; l.o[1] = o[1]; l.m[0] = ex[0] - o[0]; l.m[1] = ey[0] - o[0]; l.m[2] = ex[1] - o[1]; l.m[3] = ey[1] - o[1]
            val z = max(.05f, k.s * g.z); l.x[0] = z; l.x[1] = g.r
            if (c.fill) { val pan = if (c.motion == "pan") g.x.also { g.x = 0f } else 0f; val cover = max(W / l.s[0], H / l.s[1]); val zz = max(z, 1f); l.f[0] = .5f - k.x * W / (l.s[0] * cover * zz) * g.z - pan * W / (l.s[0] * cover * zz) + kx; l.f[1] = .5f - k.y * H / (l.s[1] * cover * zz) * g.z + ky; l.x[2] = g.x; l.x[3] = g.y }
            else { l.x[2] = k.x + g.x; l.x[3] = k.y + g.y; l.f[3] = if (p.bgBlur) 1f else 2f }
            val at = if (c.isPhoto) 0L else (c.inUs + ((c.outUs - c.inUs) * ramp(c.ramp, u.toDouble())).toLong()).coerceIn(0, max(0, c.srcDurUs - 30_000))
            return Item(s, at, l)
        }

        fun at(p: Project, t0: Long, W: Int, H: Int, fade: Boolean = true): Scene? {
            val sg = p.segs; if (sg.isEmpty()) return null; val t = t0.coerceIn(0, max(0, p.totalUs - 1)); val act = sg.filter { t >= it.startUs && t < it.endUs }.takeLast(2).ifEmpty { listOf(sg.last()) }
            val f = Gl.Frame(); val a = item(p, act[0], t, W.toFloat(), H.toFloat()); val b = act.getOrNull(1)?.let { item(p, it, t, W.toFloat(), H.toFloat()) }; f.a = a.l; f.b = b?.l; f.time = t / 1e6f
            if (b != null) { f.tr = trans(a.clip.transition); f.pr = ((t - b.seg.startUs).toFloat() / max(1L, a.seg.overlapUs)).coerceIn(0f, 1f) }
            val cur = if (b != null && f.pr >= .5f) b else a; look(f, cur.clip, (t - cur.seg.startUs) / 1e6f, cur.clip.durUs / 1e6f)
            f.bgc[0] = (p.bgColor shr 16 and 255) / 255f; f.bgc[1] = (p.bgColor shr 8 and 255) / 255f; f.bgc[2] = (p.bgColor and 255) / 255f
            val left = (p.totalUs - t) / 1e6f; if (fade && left < .5f && sg.last().clip.tpl.isNotEmpty()) f.put("black", max(f.v("black").toDouble(), 1.0 - left / .5))
            return Scene(f, a, b)
        }

        fun look(f: Gl.Frame, c: Clip, sec: Float, dur: Float, full: Boolean = true) {
            val t = if (full && c.tpl.isNotEmpty()) Kesma.find(c.tpl) else null; val q = max(0f, sec); t?.fx?.forEach { (k, v) -> f.put(k, v.toDouble()) }
            f.win = 0; t?.win?.let { f.win = it.mode; f.r = it.r; f.bg = it.bg; f.tilt = it.tilt }
            when (val e = c.effect) {
                "k_rgb" -> f.put("rgb", .012); "k_glitch" -> { f.put("glitch", .5); f.put("rgb", .007) }; "k_blurin" -> f.put("rad", .35 * exp(-q * 6)); "k_wave" -> f.put("wave", 1.0); "k_pix" -> f.put("pix", (26 + 84 * (q / max(.1f, dur)).coerceIn(0f, 1f)).roundToInt().toDouble())
                "k_invert", "negate" -> f.put("invert", 1.0); "k_neon" -> f.put("edge", 1.0); "k_komiks" -> f.put("poster", 1.0); "k_leak" -> f.put("leak", 1.0); "k_vhs", "vhs" -> { f.put("scan", 1.0); f.put("rgb", .005) }
                "k_glow", "glow" -> f.put("glow", .8); "k_fish" -> f.put("fish", 1.0); "k_sketch" -> f.put("sketch", 1.0); "k_thermal" -> f.put("thermal", 1.0); "k_tilt" -> f.put("tilt", 1.0)
                "blur" -> f.put("blur", 1.0); "bars" -> f.put("bars", 1.0); "mirror" -> f.lay = 10; "strobe" -> if (q % .25f < .05f) f.put("flash", .35)
                else -> if (Kesma.isK(e)) f.lay = LAY[e.drop(2)] ?: 0
            }
            val m = Looks.combine(c); for (i in 0..8) f.cm[i] = m.mix[i]; f.put("cb", m.b.toDouble()); f.put("cc", m.c.toDouble()); f.put("cs", (m.s * if (c.effect == "vhs") 1.3f else 1f).toDouble()); f.put("sharp", c.adjust.sharpen.toDouble())
            val k = Kesma.filters[c.filter]; val a = c.filterAmount.coerceIn(0f, 1f); fun g(n: String, d: Float) { f.put(n, (d + ((k?.v?.get(n) ?: d) - d) * a).toDouble()) }
            g("expo", 1f); g("contr", 1f); g("sat", 1f); for (n in listOf("temp", "tint", "fade", "vig", "grain", "toneAmt")) g(n, 0f); if (k != null) { f.toneS = k.toneS; f.toneH = k.toneH }
            f.put("vig", (f.v("vig") + c.adjust.vignette + (t?.gr?.get("vig") ?: 0f)).coerceIn(0f, 1.2f).toDouble()); f.put("grain", (f.v("grain") + (t?.gr?.get("grain") ?: 0f) + (if (c.effect == "grain") .7f else if (c.effect == "vhs") .3f else 0f)).coerceIn(0f, 1.5f).toDouble())
        }

        fun src(c: Clip, preview: Boolean) = Dec.Src(if (preview && !c.isPhoto) Store.previewPath(c.path) else c.path, c.width, c.height, c.isPhoto)

        /** GL orqali to‘g‘ridan-to‘g‘ri chiziladigan qatlam: video va aralashtirish rejimi bundan mustasno. */
        fun soft(l: Layer) = l.kind != LayerKind.VIDEO && (l.blend == "normal" || !l.media)
        /** Birinchi murakkab qatlamgacha bo‘lganlar + shablon bezaklari. Qolganini FFmpeg qo‘shadi. */
        fun split(p: Project): Pair<List<Layer>, List<Layer>> { val i = p.layers.indexOfFirst { !soft(it) }; return if (i < 0) p.layers to emptyList() else p.layers.filterIndexed { j, l -> j < i || own(l) } to p.layers.filterIndexed { j, l -> j >= i && !own(l) } }
        private fun own(l: Layer) = l.kind == LayerKind.BEZAK || l.kst.isNotEmpty()
    }
}

/** Qatlamlarni (yozuv, stiker, rasm, mem, bezak) bitta shaffof rasmga chizadi. */
class Overlay(private val p: Project, private val layers: List<Layer>, private val W: Int, private val H: Int) {
    private val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); private val c = Canvas(bmp); private val bz = Bezak(); private val base = min(W, H); private val cache = HashMap<String, Bitmap>(); private val pt = Paint(Paint.FILTER_BITMAP_FLAG or 1); private var clean = true

    fun draw(t: Long): Bitmap? {
        val on = layers.filter { t >= p.startOf(it) && t < p.endOf(it) }; if (on.isEmpty()) return null
        if (!clean) bmp.eraseColor(0); clean = false; for (l in on) one(l, t); return bmp
    }
    private fun one(l: Layer, t: Long) {
        val s = p.startOf(l); val e = p.endOf(l); val lt = t - s
        if (l.kind == LayerKind.BEZAK) { bz.on(c, W.toFloat(), H.toFloat()).over(l.text, lt / 1e6, (e - s) / 1e6, l.beat.toDouble()); return }
        val k = Keys.at(l.keys, lt, l.base); val an = Render.anim(l, lt, e - s)
        if (l.kst.isNotEmpty()) { val x = Kesma.txt(l, s, e); x.x = k.x + an.dx; x.y = k.y + an.dy; x.size = k.s * an.s * .065f; x.rot = (k.r * PI / 180).toFloat(); val o = (k.o * an.o).coerceIn(0f, 1f); val n = if (o < .999f) c.saveLayerAlpha(null, (o * 255).toInt()) else c.save(); bz.on(c, W.toFloat(), H.toFloat()).text(x, t / 1e6); c.restoreToCount(n); return }
        val sref = if (l.keys.size > 1) l.keys.maxOf { it.s } else k.s; val live = l.kind == LayerKind.MEME || l.textAnim != "none"
        val b = (if (live) Render.render(l.copy(startUs = s, endUs = e), base, W, sref, if (l.textAnim == "typewriter") Render.revealAt(l, lt) else -1, if (l.textAnim == "karaoke") Render.karaokeAt(l, lt) else -1f, lt) else cache.getOrPut(l.id) { Render.render(l, base, W, sref) ?: return }) ?: return
        val z = an.s * k.s / sref; val m = Matrix().apply { postTranslate(-b.width / 2f, -b.height / 2f); postScale(z, z); postRotate(k.r); postTranslate((k.x + an.dx) * W, (k.y + an.dy) * H) }
        pt.alpha = ((k.o * an.o).coerceIn(0f, 1f) * 255).roundToInt(); c.drawBitmap(b, m, pt); if (live) b.recycle()
    }
    fun release() { cache.values.forEach { it.recycle() }; cache.clear(); bmp.recycle() }
}
