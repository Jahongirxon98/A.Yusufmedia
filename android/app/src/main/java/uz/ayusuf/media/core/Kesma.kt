package uz.ayusuf.media.core

import android.content.Context
import android.graphics.Typeface
import org.json.JSONArray
import org.json.JSONObject
import uz.ayusuf.media.gl.Bezak
import uz.ayusuf.media.gl.Gl
import java.io.File
import kotlin.math.*

/**
 * Kesma uslubidagi shablonlar: musiqa taktiga mos kesimlar, o‘tishlar, effektlar, bezaklar va yozuvlar.
 * Bu uslubdagi qiymatlar "k_" bilan boshlanadi, tasvir esa OpenGL orqali chiziladi ([Scene], [GlEngine], [GlExport]).
 */
object Kesma {
    const val P = "k_"
    class Opt(val id: String, val title: Tx, val n: Int = 0)
    class Filter(val v: Map<String, Float>, val toneS: FloatArray, val toneH: FloatArray)
    class Win(val mode: Int, val r: FloatArray, val bg: FloatArray, val tilt: Float)
    class Txt(val tx: Tx, val style: String, val anim: String, val x: Float, val y: Float, val size: Float, val color: Int, val t0: Double, val t1: Double)
    /** Bitta shablon retsepti. O‘zimizning shablonlar ham shu ko‘rinishga o‘tkaziladi, shunda ularni aralashtirsa bo‘ladi. */
    class Tpl(val id: String, val title: Tx, val music: String, val len: Double, val cut: List<Double>, val tr: List<String>, val kb: List<String>, val cfx: List<String>, val ramp: List<String>, val speed: List<Double>,
              val filters: List<String>, val ov: List<String>, val hook: Boolean, val fx: Map<String, Float>, val gr: Map<String, Float>, val win: Win?, val tx: List<Txt>, val memes: List<Pair<String, Double>> = emptyList(), val look: Boolean = true) {
        fun bare() = Tpl(id, title, music, len, cut, tr, kb, cfx, ramp, speed, filters, ov, hook, fx, gr, win, emptyList(), memes, look)
    }

    var tr: List<Opt> = emptyList(); private set
    var kb: List<Opt> = emptyList(); private set
    var cfx: List<Opt> = emptyList(); private set
    var ov: List<Opt> = emptyList(); private set
    var anim: List<Opt> = emptyList(); private set
    var ramp: List<Opt> = emptyList(); private set
    var styles: List<Opt> = emptyList(); private set
    var filterNames: List<Opt> = emptyList(); private set
    val filters = HashMap<String, Filter>()
    private val tpl = LinkedHashMap<String, Tpl>()
    var recipes: List<Recipe> = emptyList(); private set
    var categories: List<Templates.Category> = emptyList(); private set
    var music: List<Music.Track> = emptyList(); private set

    fun isK(s: String) = s.startsWith(P)
    private fun tx(o: JSONObject) = Tx(o.getString("uz"), o.getString("ru"))
    private fun strs(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }
    private fun nums(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getDouble(it) }
    private fun fl(a: JSONArray?, d: FloatArray) = if (a == null) d else FloatArray(a.length()) { a.getDouble(it).toFloat() }
    private fun map(o: JSONObject?): Map<String, Float> { val m = HashMap<String, Float>(); if (o != null) for (k in o.keys()) (o.opt(k) as? Number)?.let { m[k] = it.toFloat() }; return m }

    fun load(c: Context) {
        if (tpl.isNotEmpty()) return
        fun text(f: String) = c.assets.open("kesma/$f").bufferedReader().readText()
        Gl.source(text("f1.glsl"), text("f2.glsl")); val j = JSONObject(text("kesma.json"))
        for (f in listOf("bold", "cond", "serif", "hand", "type", "pixel", "sans")) Bezak.FONT[f] = Typeface.createFromAsset(c.assets, "kesma/fonts/$f.ttf")
        fun opts(k: String, pre: String = P) = j.getJSONArray(k).let { a -> List(a.length()) { a.getJSONObject(it).let { o -> Opt(pre + o.getString("id"), tx(o.getJSONObject("title")), o.optInt("n")) } } }
        tr = opts("tr"); kb = opts("kb"); cfx = opts("cfx"); ramp = opts("ramp", ""); anim = opts("anim"); filterNames = opts("filters"); ov = opts("ov", ""); styles = opts("styles", "")
        j.getJSONArray("styles").let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { o -> Bezak.STYLE[o.getString("id")] = Bezak.Style().apply { id = o.getString("id"); font = o.getString("font"); box = o.optString("box"); outline = o.has("outline"); glow = o.has("glow"); up = o.has("up"); stack = o.has("stack"); shadow = o.has("shadow") } } }
        j.getJSONArray("filters").let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { o -> filters[P + o.getString("id")] = Filter(map(o), fl(o.optJSONArray("toneS"), FloatArray(3)), fl(o.optJSONArray("toneH"), floatArrayOf(1f, 1f, 1f))) } }
        music = j.getJSONArray("music").let { a -> List(a.length()) { a.getJSONObject(it).let { m -> val t = m.getString("title"); val b = m.getDouble("beat")
            Music.Track(P + m.getString("id"), Tx(t, t), m.getString("mood"), (60 / b).roundToInt(), 4, (m.getDouble("dur") * 1e6).toLong(), "kesma/music/${m.getString("id")}.ogg", m.getString("by"), "CC0: " + m.getString("src"), "", "app_distribution, export, commercial", b * 1e6, (m.getDouble("off") * 1e6).toLong()) } } }
        categories = j.getJSONArray("categories").let { a -> List(a.length()) { a.getJSONObject(it).let { o -> Templates.Category(o.getString("id"), tx(o.getJSONObject("title"))) } } }
        recipes = j.getJSONArray("templates").let { a -> List(a.length()) { a.getJSONObject(it).let { o ->
            val t = Tpl(P + o.getString("id"), tx(o.getJSONObject("title")), P + o.getString("music"), o.getDouble("len"), nums(o.getJSONArray("cut")), strs(o.getJSONArray("tr")).map { x -> if (x == "kes") "none" else P + x }, strs(o.optJSONArray("kb")).map(::k), strs(o.optJSONArray("cfx")).map(::k),
                strs(o.optJSONArray("ramp")), nums(o.optJSONArray("speed")), listOf(k(o.getString("filter").let { f -> if (f == "asl") "none" else f })), strs(o.optJSONArray("ov")), o.has("hook"), map(o.optJSONObject("fx")), map(o.optJSONObject("gr")),
                o.optJSONObject("win")?.let { w -> Win(w.getInt("mode"), fl(w.getJSONArray("r"), FloatArray(4)), fl(w.getJSONArray("bg"), FloatArray(3)), w.optDouble("tilt", 0.0).toFloat()) },
                o.getJSONArray("tx").let { l -> List(l.length()) { q -> l.getJSONObject(q).let { x -> Txt(tx(x), x.getString("style"), x.getString("anim"), x.getDouble("x").toFloat(), x.getDouble("y").toFloat(), x.getDouble("size").toFloat(), android.graphics.Color.parseColor(x.getString("color")), x.getDouble("t0"), x.getDouble("t1")) } } })
            tpl[t.id] = t
            Recipe(JSONObject().put("id", t.id).put("category", o.getString("category")).put("title", o.getJSONObject("title")).put("durationSeconds", t.len).put("suggestedAssets", 5).put("weights", JSONArray(t.cut)).put("music", t.music).put("kesma", o.getString("id"))) } } }
    }
    private fun k(s: String) = if (s == "none") s else P + s

    /** Shablon retsepti; eski shablon bo‘lsa shu ko‘rinishga o‘tkaziladi. */
    fun find(id: String): Tpl? = tpl[id] ?: Templates.find(id)?.let(::of)
    private fun of(r: Recipe): Tpl {
        // Ulushlar taktga yaqinlashtiriladi: eng qisqa lavha 1 urish
        val m = r.weights.min(); val sum = r.durUs / 1e6; val b = Music.find(r.music)?.let { it.beatUs / 1e6 } ?: .5; val n = r.assets.coerceAtLeast(1); val w = List(n) { r.weights[it % r.weights.size] }; val s = w.sum()
        val cut = w.map { max(1.0, (it / s * sum / b * 2).roundToInt() / 2.0) }.ifEmpty { listOf(m) }
        val ti = r.titles?.map { t -> val st = if (t.style >= 0) Render.styles[t.style] else null; val big = t.anim == "pop"
            Txt(t.tx, if (st?.bg != null) "label" else if (r.titleStyle == "italic_serif") "serif" else if (r.titleStyle == "uppercase") "cond" else "bold", if (big) "pop" else "fade", .5f, t.y, .065f * t.scale, (st?.color ?: 0xFFFFFFFF).toInt(), t.at * sum / b, (t.at * sum + t.len) / b) }
            ?: listOf(Txt(r.title, when (r.titleStyle) { "italic_serif" -> "serif"; "uppercase" -> "cond"; "box" -> "label"; else -> "bold" }, "fade", .5f, .5f, .1f, -1, 0.0, min(3.0, sum / 4) / b))
        return Tpl(r.id, r.title, r.music, sum, cut, r.transitions.map(Templates::transition), r.motions, r.effects, emptyList(), emptyList(), r.colors.map(Templates::color), emptyList(), false, emptyMap(), emptyMap(), null, ti, r.memes, false)
    }

    // ---------- Montaj ----------
    class Media(val clip: Clip, val frames: List<Analyzer.Frame>) {
        fun focus(t: Long) = frames.minByOrNull { abs(it.t - t) }?.fx ?: .5f
        /** Lavha bali: o‘rtacha ball; ichida sahna almashsa kamayadi. */
        fun score(a: Long, l: Long): Float {
            if (frames.isEmpty()) return .5f; var s = 0f; var n = 0; var cut = 0
            for (i in frames.indices) { val f = frames[i]; if (f.t >= a - 250_000 && f.t <= a + l + 100_000) { s += f.score; n++; if (i > 0 && f.t > a + 150_000 && f.t < a + l && Analyzer.distance(frames[i - 1].sig, f.sig) > 28) cut++ } }
            return if (n == 0) frames.minBy { abs(it.t - a) }.score else s / n - cut * .4f
        }
    }
    private val SLOW = setOf("fade", "qora", "burn", "wipe", "iris", "yurak", "soat", "yulduz", "mozaika", "romb", "xira", "tolqin").map { P + it }.toSet()
    private fun rnd(x: Double) = Bezak.rnd(x)
    private fun <T> at(l: List<T>, i: Int, d: T) = if (l.isEmpty()) d else l[i % l.size]
    const val MAX = 12

    /** Saqlangan tanlov: shablonlar, variant raqami, yozuvlar. */
    class Pick(val ids: List<String>, val seed: Int = 0, val captions: Boolean = true, /** Foydalanuvchi almashtirgan yozuvlar: tartib raqami → matn; bo‘sh matn — o‘chirilgan. */ val own: Map<Int, String> = emptyMap()) {
        fun json() = JSONObject().put("kesma", JSONArray(ids)).put("seed", seed).put("cap", captions).put("own", JSONObject().also { j -> own.forEach { (k, v) -> j.put("$k", v) } }).toString()
        companion object { fun of(s: String): Pick? = if (s.isBlank()) null else if (!s.contains("\"kesma\":[")) runCatching { JSONObject(s).getString("id") }.getOrNull()?.takeIf { Kesma.find(it) != null }?.let { Pick(listOf(it)) } else runCatching { val j = JSONObject(s); Pick(strs(j.getJSONArray("kesma")), j.optInt("seed"), j.optBoolean("cap", true), j.optJSONObject("own")?.let { o -> o.keys().asSequence().associate { it.toInt() to o.getString(it) } } ?: emptyMap()) }.getOrNull() }
    }

    /** Shablon yozuvi bo‘lsa, uning tartib raqami. */
    fun captionNo(l: Layer): Int? = if (l.auto && l.kind == LayerKind.TEXT && l.id.startsWith("yz")) l.id.drop(2).substringBefore('_').toIntOrNull() else null
    /** Shablon yozuvini almashtiradi yoki ([s] bo‘sh) olib tashlaydi; tanlov keyingi shablonga ham o‘tadi. */
    fun caption(p: Project, id: String, s: String): Project { val l = p.layers.firstOrNull { it.id == id } ?: return p; val n = captionNo(l); val k = Pick.of(p.recipe)
        return p.copy(layers = if (s.isBlank() && n != null) p.layers.filter { it.id != id } else p.layers.map { if (it.id == id) it.copy(text = s) else it }, recipe = if (n != null && k != null) Pick(k.ids, k.seed, k.captions, k.own + (n to s)).json() else p.recipe) }

    /**
     * Bir yoki bir nechta shablon bo‘yicha rolik yasaydi. Har bir shablon o‘z taktlarini o‘z naqshi bilan kesadi.
     * O‘tish kesim nuqtasining ikki tomoniga teng tushadi, shuning uchun kesim aniq urishda turadi.
     */
    fun build(ctx: Context?, pid: String, name: String, media: List<Media>, k: Pick, ratio: Ratio = Ratio.R9_16, keep: Project? = null, maxUs: Long = 0): Project {
        val ts = k.ids.mapNotNull(::find); require(ts.isNotEmpty() && media.isNotEmpty()); val n = ts.size
        val own = keep?.audios?.firstOrNull { !it.auto && !it.voice && it.beats.size > 4 }
        val m = if (own != null) null else Music.find(ts[0].music)
        val beat = own?.let { val b = Beats.onTimeline(it); if (b.size > 4) ((b.last() - b.first()).toDouble() / (b.size - 1) / 1e6).let { v -> var q = v; while (q < .3) q *= 2; while (q > .9) q /= 2; q } else .5 } ?: m?.let { it.beatUs / 1e6 } ?: .5
        val target = (if (n == 1) ts[0].len else min(60.0, max(16.0, n * 7.0))).let { if (maxUs > 0) min(it, maxUs / 1e6) else it }
        val bars = max(n, (target / beat / 4).roundToInt())
        class Slot(var d: Double, val g: Int, val i: Int)
        val slot = ArrayList<Slot>(); val segS = DoubleArray(n); val segL = DoubleArray(n); var pos = 0.0
        for (g in 0 until n) {
            val l = (bars * (g + 1) / n - bars * g / n) * 4.0; segS[g] = pos; segL[g] = l; val c = ts[g].cut; var s = 0.0; var i = 0
            while (s < l - .01) { var d = min(c[(i + k.seed % 3) % c.size], l - s); if (l - s - d < .5 && l - s - d > 0) d = l - s; slot += Slot(d, g, i++); s += d }
            pos += l
        }
        while (slot.size < media.size && slot.size < 160) { val a = slot.maxBy { it.d }; val h = a.d / 2; if (h < .5) break; a.d = h; slot.add(slot.indexOf(a) + 1, Slot(h, a.g, a.i)) }
        // Uzunroq videolarga ko‘proq lavha tegadi
        val mc = min(media.size, slot.size); val w = DoubleArray(mc) { if (media[it].clip.isPhoto) 1.0 else sqrt((media[it].clip.srcDurUs / 1e6).coerceIn(1.0, 120.0)) }; val ws = w.sum()
        val cnt = IntArray(mc) { max(1, (w[it] / ws * slot.size).toInt()) }; var left = slot.size - cnt.sum(); var j = 0
        while (left != 0) { if (left > 0) { cnt[j]++; left-- } else if (cnt[j] > 1) { cnt[j]--; left++ }; j = (j + 1) % mc }
        // Kesim nuqtalari va o‘tish uzunliklari (mikrosoniya)
        val cutAt = LongArray(slot.size + 1); var acc = 0.0; for (i in slot.indices) { acc += slot[i].d; cutAt[i + 1] = (acc * beat * 1e6).roundToLong() }
        fun trOf(i: Int): String { val q = slot[i]; return if (i == 0) "none" else at(ts[q.g].tr, max(0, q.i - 1) + k.seed, "none") }
        val td = LongArray(slot.size + 1) { i -> if (i == 0 || i == slot.size) 0 else { val t = trOf(i); if (t == "none") 0 else { val a = cutAt[i] - cutAt[i - 1]; val b = cutAt[i + 1] - cutAt[i]; (min(if (t in SLOW) 550_000L else if (isK(t)) 360_000L else Templates.transLen(t, 0).coerceAtMost(450_000), (min(a, b) * .62).toLong()) / 2 * 2).let { v -> if (v < 90_000) 0 else v } } } }
        val asp = ratio.let { if (it == Ratio.ORIGINAL) media[0].clip.aspect.coerceIn(.4f, 2.6f) else it.w.toFloat() / it.h }
        val clips = ArrayList<Clip>(); val rawIn = ArrayList<Long>(); var q = 0
        for (mi in 0 until mc) {
            val md = media[mi]; val src = md.clip; var last = -99_000_000L
            for (jj in 0 until cnt[mi]) {
                val sl = slot[q]; val t = ts[sl.g]; val i = sl.i; val len = cutAt[q + 1] - cutAt[q] + td[q] / 2 + td[q + 1] / 2; var sp = at(t.speed, i, 1.0); var a = 0L
                if (!src.isPhoto) {
                    val dur = src.srcDurUs; if (len * sp > dur - 60_000) sp = ((dur - 60_000).toDouble() / len).coerceIn(.02, sp); val need = (len * sp).roundToLong(); val room = max(0, dur - 40_000 - need)
                    val b0 = room * jj / cnt[mi]; val b1 = if (cnt[mi] == 1) room else room * (jj + 1) / cnt[mi]; val step = max(80_000L, (b1 - b0) / 9); var best = -9.0; var z = b0
                    while (z <= b1) { val v = md.score(z, need) + rnd(z / 1e6 * 7 + k.seed * 13 + q) * (if (k.seed > 0) .32 else .03); if (v > best) { best = v; a = z }; z += step }
                }
                // Bir joy ketma-ket kelsa, ikkinchisi yaqinroq olinadi
                val zoom = if (q % 2 == 1 && abs(a - last) < max(1_200_000.0, len * sp * .8)) 1.32f else 1f; last = a
                val fx = if (src.isPhoto) .5f else md.focus(a + (len * sp / 2).toLong()); val sa = src.aspect; val wide = max(1f, sa / asp) * zoom; val roomX = .5f - .5f / wide
                clips += Clip(path = src.path, name = src.name, isPhoto = src.isPhoto, srcDurUs = src.srcDurUs, hasAudio = src.hasAudio, width = src.width, height = src.height, hdr = src.hdr, origPath = src.origPath, origIn = src.origIn, origOut = src.origOut, rotate = src.rotate, flipH = src.flipH, flipV = src.flipV, cropL = src.cropL, cropT = src.cropT, cropR = src.cropR, cropB = src.cropB,
                    inUs = a, outUs = a + (len * sp).roundToLong(), speed = sp.toFloat(), volume = 0f, fill = true, zoom = zoom, panX = -(fx - .5f).coerceIn(-roomX, roomX) * wide, filter = at(t.filters, i, "none"), effect = at(t.cfx, i, "none"), motion = at(t.kb, i + k.seed, "none"),
                    ramp = at(t.ramp, i, "none"), transition = if (q < slot.lastIndex && td[q + 1] > 0) trOf(q + 1) else "none", transUs = td[q + 1], tpl = if (t.look) t.id else "")
                q++
            }
        }
        if (ts[0].hook && media.size == 1 && !media[0].clip.isPhoto && clips.size > 4) { // eng kuchli lahzadan boshlanadi
            val bi = (1 until clips.size).maxBy { media[0].score(clips[it].inUs, clips[it].outUs - clips[it].inUs) }; val a = clips[0]; val b = clips[bi]
            fun swap(c: Clip, o: Clip) = (o.inUs.coerceAtMost(c.srcDurUs - 20_000 - (c.outUs - c.inUs)).coerceAtLeast(0)).let { c.copy(inUs = it, outUs = it + c.outUs - c.inUs, panX = o.panX / o.zoom * c.zoom) }
            clips[0] = swap(a, b); clips[bi] = swap(b, a)
        }
        val tot = cutAt.last(); val ls = ArrayList<Layer>(); var no = 0; val au = ArrayList<AudioTrack>(); fun bt(x: Double) = (x * beat * 1e6).roundToLong()
        for (g in 0 until n) {
            val s = bt(segS[g]); val e = min(tot, bt(segS[g] + segL[g])); val t = ts[g]
            for (o in t.ov) ls += Layer(kind = LayerKind.BEZAK, text = o, startUs = s, endUs = e, beat = beat.toFloat(), auto = true)
            if (k.captions) for (x in t.tx) {
                val a = (if (x.t0 < 0) e + bt(x.t0) else s + bt(x.t0)).coerceIn(s, max(s, e - 500_000)); val b = (if (x.t1 <= 0) e else s + bt(x.t1)).coerceIn(min(e, s + 500_000), e); val i = no++; val s2 = k.own[i]; if (b > a && s2?.isBlank() != true) ls += text(x, a, b, beat.toFloat()).let { l -> l.copy(id = "yz${i}_${newId()}", text = s2 ?: l.text) }
            }
            for ((id, p) in t.memes) { val a = s + ((e - s) * p).toLong(); val kk = Memes.find(id); ls += Memes.layer(kk, a).let { it.copy(endUs = min(tot, it.endUs), auto = true) }; if (ctx != null) Music.sfx(ctx, pid, kk.sfx, a)?.let { au += it.copy(auto = true) } }
        }
        if (m != null && ctx != null) { var tr = Music.track(ctx, pid, m); val avail = tr.srcDurUs - m.offUs; tr = tr.copy(inUs = m.offUs, outUs = m.offUs + min(avail, tot), fadeOutUs = min(900_000, tot / 5), auto = true); au.add(0, tr) }
        val mine = keep?.layers?.filter { !it.auto } ?: emptyList(); val sound = keep?.audios?.filter { !it.auto } ?: emptyList()
        return (keep ?: Project(id = pid, name = name)).copy(ratio = ratio, clips = clips, layers = ls + mine, audios = au + sound, duck = false, recipe = k.json())
    }

    fun text(x: Txt, a: Long, b: Long, beat: Float) = Layer(kind = LayerKind.TEXT, text = x.tx.s, startUs = a, endUs = b, cx = x.x, cy = x.y, scale = x.size / .065f, color = x.color, kst = x.style, textAnim = k(x.anim), beat = beat, outline = false, auto = true)

    /** Loyihadagi kliplardan manba fayllarni tanlangan tartibida yig‘adi. */
    fun sources(p: Project): List<Clip> = p.clips.distinctBy { it.path }.map { it.copy(inUs = 0, outUs = it.srcDurUs, speed = 1f) }
    suspend fun media(tmp: File, src: List<Clip>, on: (Int) -> Unit = {}): List<Media> { src.forEach { if (!it.isPhoto) Analyzer.start(tmp, it) }; return src.mapIndexed { i, c -> on(i); Media(c, if (c.isPhoto) emptyList() else runCatching { Analyzer.analyze(tmp, c) }.getOrDefault(emptyList())) } }

    // ---------- Yozuv ----------
    fun txt(l: Layer, a: Long, b: Long): Bezak.Txt = Bezak.Txt().apply { s = if (l.caps) l.text.uppercase() else l.text; style = l.kst; anim = if (isK(l.textAnim)) l.textAnim.drop(2) else if (l.textAnim == "typewriter") "type" else "none"; x = l.cx; y = l.cy; size = l.scale * .065f; rot = (l.rotation * PI / 180).toFloat(); color = l.color; t0 = a / 1e6; t1 = b / 1e6; beat = l.beat.toDouble() }
}
