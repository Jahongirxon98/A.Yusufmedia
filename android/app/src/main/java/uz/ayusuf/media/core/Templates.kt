package uz.ayusuf.media.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private fun JSONObject.strs(k: String): List<String> = optJSONArray(k)?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()

/** Montaj retsepti. Asosiy maydonlar AYusuf_48_shablon.json sxemasi, qolganlari kengaytma. */
class Recipe(val json: JSONObject) {
    val id: String = json.getString("id")
    val category: String = json.getString("category")
    val title = json.getJSONObject("title").let { Tx(it.getString("uz"), it.getString("ru")) }
    val durUs = (json.getDouble("durationSeconds") * 1e6).roundToLong()
    val assets = json.optInt("suggestedAssets", 5)
    val weights = json.getJSONArray("weights").let { a -> List(a.length()) { a.getDouble(it) } }
    val transitions = json.strs("transitions").ifEmpty { listOf(json.optString("transition", "cut")) }
    val transMs = json.optLong("transitionMs", 0)
    val colors = json.strs("colors").ifEmpty { listOf(json.optString("color", "original")) }
    /** Shablonlarda tasvir urishga qarab sakramaydi: puls va zarb o‘rniga mayin yaqinlashish. */
    val motions = json.strs("motions").ifEmpty { listOf(json.optString("motion", "none")) }.map { if (it == "pulse" || it == "punch") "zoom_in" else it }
    val effects = json.strs("effects")
    val titleStyle: String = json.optString("titleStyle", "bold")
    val music: String = json.optString("music", "")
    val beat = json.optBoolean("beat", false)
    val cutSfx: String = json.optString("cutSfx", "")
    val extra = json.optBoolean("pro", false)
    /** Kesma uslubidagi shablon: namunasi kesma/anim papkasida */
    val kesma: String = json.optString("kesma", "")
    val memes: List<Pair<String, Double>> = json.optJSONArray("memes")?.let { a -> List(a.length()) { a.getJSONObject(it).let { m -> m.getString("id") to m.getDouble("at") } } } ?: emptyList()
    class Title(val tx: Tx, val at: Double, val len: Double, val y: Float, val scale: Float, val style: Int, val anim: String)
    val titles: List<Title>? = json.optJSONArray("titles")?.let { a -> List(a.length()) { a.getJSONObject(it).let { t -> Title(Tx(t.getString("uz"), t.getString("ru")), t.optDouble("at", 0.0), t.optDouble("len", 2.5), t.optDouble("y", .5).toFloat(), t.optDouble("scale", 1.4).toFloat(), t.optInt("style", -1), t.optString("anim", "pop")) } } }
}

/** Material yetishmadi: foydalanuvchi yana fayl qo‘shadi yoki [possibleUs] uzunlikdagi rolikka rozi bo‘ladi. */
class ShortageException(val needUs: Long, val possibleUs: Long) : Exception()

object Templates {
    class Category(val id: String, val title: Tx)
    var categories: List<Category> = emptyList(); private set
    var base: List<Recipe> = emptyList(); private set
    var all: List<Recipe> = emptyList(); private set

    fun load(c: Context) {
        if (all.isNotEmpty()) return
        val a = parse(c.assets.open("AYusuf_48_shablon.json").bufferedReader().readText()); val b = parse(c.assets.open("AYusuf_qoshimcha.json").bufferedReader().readText())
        Kesma.load(c); val ks = Kesma.categories; categories = ks.take(1) + b.first + ks.drop(1) + a.first; base = a.second; all = Kesma.recipes + b.second + a.second
    }
    private fun parse(s: String): Pair<List<Category>, List<Recipe>> {
        val j = JSONObject(s); fun arr(k: String): JSONArray = j.optJSONArray(k) ?: JSONArray()
        return List(arr("categories").length()) { arr("categories").getJSONObject(it).let { c -> Category(c.getString("id"), c.getJSONObject("title").let { t -> Tx(t.getString("uz"), t.getString("ru")) }) } } to List(arr("templates").length()) { Recipe(arr("templates").getJSONObject(it)) }
    }
    fun find(id: String) = all.firstOrNull { it.id == id }

    fun transition(id: String) = when (id) { "cut" -> "none"; "dissolve" -> "fade"; "wipe" -> "vertopen"; "from_black" -> "fadeblack"; "flash" -> "fadewhite"; else -> id }
    fun transLen(id: String, ms: Long) = if (ms > 0) ms * 1000 else when (id) { "none" -> 0L; "fadewhite" -> 300_000; "vertopen" -> 400_000; else -> 500_000 }
    fun color(id: String) = when (id) { "original" -> "none"; "cinema" -> "cine"; else -> id }

    // ---------- Vaqt hisobi ----------
    const val FPS = 30
    fun f2us(f: Int) = (f * 1e6 / FPS).roundToLong()
    fun us2f(us: Long) = (us * FPS / 1e6).roundToInt()

    /** Ulushlarni n tagacha aylantirib takrorlaydi, yig‘ilib boruvchi chegaralarni kadrga yaxlitlaydi. Oxirgisi aniq [totalUs]. */
    fun bounds(w: List<Double>, n: Int, totalUs: Long): List<Int> {
        val x = List(n) { w[it % w.size] }; val s = x.sum(); val f = us2f(totalUs); var a = 0.0
        return listOf(0) + x.map { a += it; (f * a / s).roundToInt() }.toMutableList().also { it[n - 1] = f }
    }

    /** Qisqa manbali lavhaning yetmagan vaqtini boshqalariga ulushiga qarab taqsimlaydi. */
    fun redistribute(b: List<Int>, caps: List<Int>): List<Int> {
        val n = caps.size; val tot = b.last(); val sum = caps.sumOf { it.toLong() }
        if (sum < tot) throw ShortageException(f2us(tot), f2us(sum.toInt()))
        val want = DoubleArray(n) { (b[it + 1] - b[it]).toDouble() }; val r = DoubleArray(n); val open = (0 until n).toMutableSet(); var left = tot.toDouble()
        while (open.isNotEmpty()) {
            val s = open.sumOf { want[it] }.coerceAtLeast(1e-9); val over = open.filter { want[it] / s * left > caps[it] + 1e-6 }
            if (over.isEmpty()) { for (i in open) r[i] = want[i] / s * left; break }
            for (i in over) { r[i] = caps[i].toDouble(); left -= r[i]; open -= i }
        }
        val o = ArrayList<Int>(); o += 0; var a = 0.0; for (i in 0 until n) { a += r[i]; o += a.roundToInt() }; o[n] = tot
        for (i in 0 until n) if (o[i + 1] - o[i] > caps[i]) o[i + 1] = o[i] + caps[i] // yaxlitlash manbadan oshib ketmasin
        if (o[n] < tot) { // qolgan 1-2 kadrni bo‘sh joyi bor lavhaga beramiz
            var d = tot - o[n]; for (i in 0 until n) { val room = caps[i] - (o[i + 1] - o[i]); val g = min(room, d); if (g > 0) { for (j in i + 1..n) o[j] += g; d -= g }; if (d == 0) break }
        }
        return o
    }

    fun capOf(c: Clip) = if (c.isPhoto) us2f(PHOTO_MAX_US) - 60 else max(0, ((c.srcDurUs - 20_000) / c.speed.toDouble() * FPS / 1e6).toInt())

    /**
     * Kliplarni chegaralar bo‘yicha joylaydi. O‘tish keyingi klip ustiga tushadi va umumiy vaqtni uzaytirmaydi:
     * klip o‘tish uchun zarur zaxirani o‘z manbasidan oladi, zaxira yo‘q bo‘lsa o‘tish qisqaradi.
     */
    fun place(src: List<Clip>, b: List<Int>, trans: (Int) -> Pair<String, Long>, start: (Int, Long) -> Long = { i, _ -> src[i].inUs }): List<Clip> = src.mapIndexed { i, c ->
        val slot = b[i + 1] - b[i]; var (t, len) = trans(i); if (i == src.lastIndex) t = "none"
        var ov = if (t == "none") 0 else min(us2f(len), min(slot, if (i < src.lastIndex) b[i + 2] - b[i + 1] else slot) / 2)
        ov = min(ov, capOf(c) - slot); if (ov < 3) { ov = 0; t = "none" }
        val need = ((f2us(b[i + 1] + ov) - f2us(b[i])) * c.speed.toDouble()).roundToLong()
        val a = if (c.isPhoto) 0L else start(i, need).coerceIn(0, max(0, c.srcDurUs - need))
        c.copy(inUs = a, outUs = min(c.srcDurUs, a + need), transition = t, transUs = f2us(b[i + 1] + ov) - f2us(b[i + 1]))
    }

    /** Shablondan tahrirlanadigan loyiha yasaydi. */
    fun build(ctx: Context?, pid: String, name: String, src: List<Clip>, r: Recipe, totalUs: Long = r.durUs, beats: List<Long> = emptyList(), start: ((Int, Long) -> Long)? = null, withMusic: Boolean = true): Project {
        val n = src.size; val caps = src.map(::capOf); var b = redistribute(bounds(r.weights, n, totalUs), caps)
        val m = Music.find(r.music); val bs = beats.ifEmpty { if (r.beat && m != null) m.beats() else emptyList() }
        if (bs.isNotEmpty()) b = Beats.snap(b.map(::f2us), bs, ok = { i, q -> us2f(q) - b[i - 1] <= caps[i - 1] && b[i + 1] - us2f(q) <= caps[i] }).map(::us2f).also { it2 -> require(it2.last() == us2f(totalUs)) }
        val placed = place(src, b, { i -> transition(r.transitions[i % r.transitions.size]).let { it to transLen(it, r.transMs) } }, start ?: { i, need -> if (src[i].inUs > 0) src[i].inUs else max(0, (src[i].srcDurUs - need) / 2) })
            .mapIndexed { i, c -> c.copy(filter = color(r.colors[i % r.colors.size]), motion = r.motions[i % r.motions.size], effect = if (r.effects.isEmpty()) "none" else r.effects[i % r.effects.size], fill = true, volume = if (m != null) .35f else 1f) }
        val tot = f2us(b.last()); val ls = ArrayList<Layer>()
        val ti = r.titles
        if (ti == null) ls += Render.titleStyle(Layer(kind = LayerKind.TEXT, text = r.title.s, startUs = 0, endUs = min(tot, max(1_500_000, min(3 * US, tot / 4))), cy = .5f, scale = 1.5f, animIn = "fade", animOut = "fade"), r.titleStyle)
        else for (t in ti) { val a = (t.at * tot).toLong(); val l = Layer(kind = LayerKind.TEXT, text = t.tx.s, startUs = a, endUs = min(tot, a + (t.len * 1e6).toLong()), cy = t.y, scale = t.scale, animIn = t.anim, animOut = "fade")
            ls += if (t.style >= 0) Render.applyStyle(l, Render.styles[t.style]) else Render.titleStyle(l, r.titleStyle) }
        val au = ArrayList<AudioTrack>()
        if (withMusic && m != null && ctx != null) au += Music.track(ctx, pid, m).let { it.copy(outUs = min(it.srcDurUs, tot), fadeOutUs = min(1_200_000, tot / 5), beats = m.beats()) }
        for ((id, at) in r.memes) { val a = (at * tot).toLong().coerceIn(0, max(0, tot - 500_000)); val k = Memes.find(id); val l = Memes.layer(k, a); ls += l.copy(endUs = min(tot, l.endUs)); if (ctx != null) Music.sfx(ctx, pid, k.sfx, a)?.let { au += it } }
        if (r.cutSfx.isNotEmpty() && ctx != null) for (i in 1 until n) Music.sfx(ctx, pid, r.cutSfx, max(0, f2us(b[i]) - 180_000))?.let { au += it.copy(volume = .5f) }
        return Project(id = pid, name = name, clips = placed, layers = ls, audios = au, duck = false, recipe = r.json.toString())
    }

    // ---------- Tezkor uslublar (eski ilovadagi 9 ta) ----------
    class Quick(val id: String, uz: String, ru: String, val c1: Long, val c2: Long, val filter: String, val effect: String, val motion: String, val tr: List<String>, val ms: Long, val emoji: List<String>, val style: Int, tUz: String, tRu: String) { val name = Tx(uz, ru); val title = Tx(tUz, tRu) }
    val quick = listOf(
        Quick("kino", "Kino", "Кино", 0xFF134E66, 0xFF111827, "cine", "bars", "none", listOf("fadeblack"), 900, emptyList(), 9, "Kino", "Кино"),
        Quick("vlog", "Vlog", "Влог", 0xFFF59E0B, 0xFFEF4444, "warm", "none", "none", listOf("slideleft", "slideright"), 400, listOf("✨"), 0, "Mening kunim", "Мой день"),
        Quick("retro", "Retro", "Ретро", 0xFFD97706, 0xFF7C3AED, "retro", "vhs", "none", listOf("pixelize"), 600, listOf("📼"), 4, "Retro", "Ретро"),
        Quick("dinamik", "Dinamik", "Динамика", 0xFF22D3EE, 0xFF8B5CF6, "vivid", "none", "zoom_in", listOf("zoomin", "wiperight"), 300, listOf("⚡"), 6, "Boshladik!", "Поехали!"),
        Quick("sevgi", "Sevgi", "Любовь", 0xFFEC4899, 0xFFFBCFE8, "pink", "glow", "none", listOf("dissolve"), 1000, listOf("❤️", "💕"), 8, "Seni sevaman", "Люблю тебя"),
        Quick("toy", "To‘y", "Свадьба", 0xFFEAB308, 0xFFFFFBEB, "gold", "glow", "zoom_in", listOf("fadewhite"), 1000, listOf("💍", "🌹"), 14, "Baxtli kun", "Счастливый день"),
        Quick("sport", "Sport", "Спорт", 0xFFDC2626, 0xFF111827, "drama", "none", "zoom_in", listOf("wipeleft"), 300, listOf("🔥"), 12, "G‘alaba!", "Победа!"),
        Quick("xotira", "Xotiralar", "Воспоминания", 0xFF6B7280, 0xFF1F2937, "mono", "grain", "zoom_out", listOf("fade"), 1200, emptyList(), 8, "Xotiralar…", "Воспоминания…"),
        Quick("tugilgan", "Tug‘ilgan kun", "День рождения", 0xFF8B5CF6, 0xFFFACC15, "vivid", "none", "zoom_in", listOf("circleopen", "slideup"), 500, listOf("🎂", "🎉", "🎈"), 7, "Tug‘ilgan kuning bilan!", "С днём рождения!"),
    )
    fun apply(p: Project, q: Quick): Project {
        if (p.clips.isEmpty()) return p
        val k = p.clips.mapIndexed { i, c -> c.copy(filter = q.filter, filterAmount = 1f, effect = q.effect, motion = q.motion, transition = if (i < p.clips.lastIndex) q.tr[i % q.tr.size] else "none", transUs = q.ms * 1000) }
        val r = p.copy(clips = k); val e = min(r.totalUs, 3 * US)
        val t = Render.applyStyle(Layer(kind = LayerKind.TEXT, text = q.title.s, endUs = e, cy = .45f, scale = 1.3f, animIn = "pop", animOut = "fade", textAnim = if (q.id == "xotira") "typewriter" else "none"), Render.styles[q.style])
        val em = q.emoji.mapIndexed { i, s -> Layer(kind = LayerKind.EMOJI, text = s, startUs = 300_000L * i, endUs = e, cx = if (i % 2 == 0) .2f else .8f, cy = if (i < 2) .3f else .65f, scale = .8f, animIn = "pop", animOut = "fade") }
        return r.copy(layers = p.layers + em + t)
    }
}
