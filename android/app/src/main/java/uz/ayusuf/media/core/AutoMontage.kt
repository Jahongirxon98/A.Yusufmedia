package uz.ayusuf.media.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.*
import kotlin.random.Random

/** Kadr sifatini kichik o‘lchamda baholaydi: qorong‘i, xira, titragan va takror joylar past ball oladi. */
object Analyzer {
    const val W = 48; const val H = 48
    class Frame(val t: Long, val luma: Float, val sharp: Float, val diff: Float, val sig: IntArray, val fx: Float = .5f) { var score = 0f }

    private val bg = CoroutineScope(SupervisorJob() + Dispatchers.IO); private val gate = Semaphore(2)
    private val jobs = HashMap<String, Deferred<List<Frame>>>()

    /** Fayl tanlangan zahoti fonda boshlanadi; bir fayl ikki marta tahlil qilinmaydi. */
    fun start(tmp: File, c: Clip): Deferred<List<Frame>> = synchronized(jobs) {
        jobs[c.path]?.takeIf { !it.isCancelled } ?: bg.async {
            gate.withPermit {
                val p = runCatching { Sampler.hard(c.path, c.srcDurUs) }.getOrElse { runCatching { Sampler.soft(tmp, c.path, c.srcDurUs) }.getOrDefault(emptyList()) }
                Sampler.frames(p).also(::rate)
            }
        }.also { jobs[c.path] = it }
    }
    suspend fun analyze(tmp: File, c: Clip): List<Frame> = start(tmp, c).await()

    /** Faylning kadr tezligi va yozuv to‘xtab qayta boshlangan joylari. */
    class Meta(val cuts: List<Long> = emptyList(), val fps: Float = 30f)
    private val metas = HashMap<String, Meta>()
    fun meta(path: String): Meta = synchronized(metas) { metas[path] } ?: runCatching { Sampler.meta(path) }.getOrDefault(Meta()).also { synchronized(metas) { metas[path] = it } }

    /** Shundan kichik farq — o‘sha sahnaning o‘zi: ular orasidan kesilsa, video sakragandek ko‘rinadi. */
    const val FAR = 45f
    /** Boshida va oxirida telefon ko‘tariladi yoki tushiriladi: bu joylar olinmaydi. */
    fun usable(dur: Long): LongRange = if (dur > 5 * US) 300_000L..dur - 700_000 else 0L..max(0, dur - 40_000)

    /** [a] dan [l] uzunlikdagi joyning bali: o‘rtachasi, eng yomon kadri, ichidagi uzilish va chetidagi keskin burilish. */
    fun score(f: List<Frame>, cuts: List<Long>, a: Long, l: Long): Float {
        val x = f.filter { it.t >= a - 250_000 && it.t <= a + l + 150_000 }; var s = if (x.isEmpty()) f.minByOrNull { abs(it.t - a - l / 2) }?.score ?: .5f else x.map { it.score }.average().toFloat() * .6f + x.minOf { it.score } * .4f
        s -= cuts.count { it > a + 60_000 && it < a + l - 60_000 } * .6f
        if (x.any { (it.t < a + 500_000 || it.t > a + l - 900_000) && it.diff > 16 }) s -= .25f
        return s
    }

    fun measure(b: ByteArray, q: Int, prev: Int, t: Long): Frame {
        var s = 0L; var lap = 0.0; var d = 0L; val sig = IntArray(64)
        val col = FloatArray(W)
        fun p(x: Int, y: Int, o: Int = q) = b[o + y * W + x].toInt() and 255
        for (y in 0 until H) for (x in 0 until W) {
            val v = p(x, y); s += v; sig[(y * 8 / H) * 8 + x * 8 / W] += v
            if (x in 1 until W - 1 && y in 1 until H - 1) { val l = 4 * v - p(x - 1, y) - p(x + 1, y) - p(x, y - 1) - p(x, y + 1); lap += l * l; col[x] += abs(l) * .5f }
            if (prev >= 0) { val z = abs(v - p(x, y, prev)); d += z; col[x] += z * 2f }
        }
        val k = (W * H).toFloat(); for (i in sig.indices) sig[i] = sig[i] * 64 / (W * H)
        // Diqqat markazi: harakat va mayda tafsilot ko‘proq bo‘lgan ustun
        val base = col.average().toFloat(); var m = 0f; var mx = 0f; for (x in col.indices) { val z = max(0f, col[x] - base); m += z; mx += z * (x + .5f) / W }
        return Frame(t, s / k, sqrt(lap / k).toFloat(), if (prev >= 0) d / k else 0f, sig, if (m > 0) (.5f + (mx / m - .5f) * .8f) else .5f)
    }

    fun rate(f: List<Frame>) {
        if (f.isEmpty()) return
        val top = f.map { it.sharp }.sorted()[(f.size * .9).toInt().coerceAtMost(f.size - 1)].coerceAtLeast(3f)
        for (x in f) {
            var s = (x.sharp / top).coerceIn(0f, 1.1f)
            if (x.luma < 45) s -= (45 - x.luma) / 45 * 1.1f
            if (x.luma > 225) s -= (x.luma - 225) / 30 * .8f
            if (x.diff > 22) s -= ((x.diff - 22) / 25).coerceAtMost(1f) * .8f else s += (x.diff / 22) * .15f
            x.score = s
        }
    }

    fun distance(a: IntArray, b: IntArray): Float { var s = 0f; val ma = a.average().toFloat(); val mb = b.average().toFloat(); for (i in a.indices) s += abs((a[i] - ma) - (b[i] - mb)); return s / a.size }

    /** [len] uzunlikdagi uzluksiz joylarni balidan kelib chiqib saralaydi; bir-birini yopadiganlari olib tashlanadi. */
    fun windows(f: List<Frame>, dur: Long, len: Long, used: List<IntArray> = emptyList(), cuts: List<Long> = emptyList()): List<Pair<Long, Float>> {
        val last = max(0, dur - len); if (f.isEmpty()) return listOf(last / 2 to 0f)
        val all = ArrayList<Pair<Long, Float>>(); var t = 0L; val step = max(100_000L, min(500_000L, last / 40 + 1))
        while (true) {
            val x = f.filter { it.t >= t - 60_000 && it.t < t + len }
            if (x.isNotEmpty()) {
                var s = score(f, cuts, t, len); val mid = x[x.size / 2]
                if (used.any { distance(it, mid.sig) < 7f }) s -= .6f
                s -= .06f * abs(mid.t - t - len / 2) / len // tekshirilgan kadr lavha o‘rtasiga tushsin
                all += t to s
            }
            if (t >= last) break; t = min(last, t + step)
        }
        val o = ArrayList<Pair<Long, Float>>(); for (w in all.sortedByDescending { it.second }) if (o.none { abs(it.first - w.first) < len * .6 }) o += w
        return o.ifEmpty { listOf(last / 2 to 0f) }
    }
    /** Videoni [m] qismga bo‘ladi; qo‘shni qismlarning eng yaxshi joylari bir-biriga o‘xshasa, ular birlashtiriladi. */
    class Zone(val a: Long, var b: Long, var n: Int = 1)
    fun scenes(f: List<Frame>, cuts: List<Long>, lo: Long, hi: Long, m: Int, len: Long): List<Zone> {
        val o = ArrayList<Zone>(); var prev: IntArray? = null; val w = hi - lo; if (m < 2 || f.size < 4) return listOf(Zone(lo, hi, max(1, m)))
        for (j in 0 until m) {
            val a = lo + w * j / m; val b = lo + w * (j + 1) / m; val l = min(len, b - a); var best = a; var v = -99f; var t = a; val st = max(100_000L, (b - a - l) / 8 + 1)
            while (t <= b - l) { val q = score(f, cuts, t, l); if (q > v) { v = q; best = t }; t += st }
            val g = sigAt(f, best + l / 2); val p = prev; if (o.isNotEmpty() && (g == null || p == null || distance(p, g) < FAR)) { o.last().b = b; o.last().n++ } else o += Zone(a, b); prev = g
        }
        return o
    }
    fun sigAt(f: List<Frame>, t: Long) = f.minByOrNull { abs(it.t - t) }?.sig
}

object AutoMontage {
    class Mood(val id: String, uz: String, ru: String, val icon: String, val w: List<Int>, val tr: List<String>, val color: List<String>, val motion: List<String>, val style: String, val music: List<String>, val fx: List<String> = emptyList()) { val name = Tx(uz, ru) }
    val moods = listOf(
        Mood("kino", "Kino", "Кино", "🎬", listOf(2, 3, 4, 3, 3), listOf("dissolve", "from_black"), listOf("cinema"), listOf("zoom_in", "pan", "zoom_out"), "italic_serif", listOf("epik", "ufq", "silk", "visol")),
        Mood("quvnoq", "Quvnoq", "Весёлый", "🎉", listOf(2, 1, 2, 1, 3), listOf("slideleft", "circleopen", "zoomin"), listOf("vivid"), listOf("zoom_in", "zoom_out"), "bold", listOf("bahor", "oila", "bolalik", "kafe")),
        Mood("nafis", "Nafis", "Нежный", "🌹", listOf(3, 2, 3), listOf("dissolve", "flash"), listOf("warm"), listOf("zoom_in", "zoom_out"), "italic_serif", listOf("visol", "oqlibos", "onajon")),
        Mood("energiya", "Energiya", "Энергия", "⚡", listOf(2, 1, 1, 2, 1), listOf("cut", "flash", "cut", "wiperight"), listOf("drama"), listOf("zoom_in", "pan"), "uppercase", listOf("zarba", "gala", "mashq", "raqs")),
        Mood("blog", "Blog", "Блог", "📱", listOf(2, 2, 1, 2, 3), listOf("cut", "slideleft", "cut", "slideup"), listOf("original"), listOf("none", "zoom_in"), "box", listOf("lofi", "kunim", "qahva")),
        Mood("retro", "Retro", "Ретро", "📼", listOf(3, 2, 2, 1), listOf("pixelize", "dissolve"), listOf("retro"), listOf("zoom_out"), "box", listOf("neon", "retro", "lofi"), listOf("vhs", "grain")),
        Mood("mem", "Mem", "Мем", "😂", listOf(2, 1, 2, 1, 1), listOf("cut", "zoomin", "cut"), listOf("vivid"), listOf("zoom_in", "none", "zoom_out"), "bold", listOf("kulgi", "ayyor", "retro")),
    )
    val lengths = listOf(7, 15, 30, 60)

    class Setup(val sec: Int, val mood: Mood, val music: AudioTrack? = null, val noMusic: Boolean = false)

    private fun recipe(s: Setup, seed: Int): Recipe {
        val m = s.mood; fun <T> rot(l: List<T>) = List(l.size) { l[(it + seed) % l.size] }
        return Recipe(JSONObject().put("id", "auto-${m.id}").put("category", "auto").put("title", JSONObject().put("uz", m.name.uz).put("ru", m.name.ru)).put("durationSeconds", s.sec).put("weights", JSONArray(m.w))
            .put("transitions", JSONArray(rot(m.tr))).put("colors", JSONArray(m.color)).put("motions", JSONArray(rot(m.motion))).put("effects", JSONArray(m.fx)).put("titles", JSONArray()).put("titleStyle", m.style))
    }

    /** Uzun rolikda bitta fayldan bir nechta lavha olinadi, lekin faqat sahnalari rostdan har xil bo‘lsa: bir sahnaning ichidan kesilmaydi. */
    suspend fun expand(tmp: File, src: List<Clip>, totalUs: Long): List<Clip> {
        val each = totalUs / src.size; val k = if (each <= 5 * US) 1 else ceil(each / (4.5 * US)).toInt()
        return src.flatMap { c ->
            val m = if (c.isPhoto) 1 else min(k, max(1, (c.srcDurUs / (3 * US)).toInt())); if (m == 1) return@flatMap listOf(c)
            val f = runCatching { Analyzer.analyze(tmp, c) }.getOrDefault(emptyList()); val z = Analyzer.scenes(f, Analyzer.meta(c.path).cuts, 0, c.srcDurUs, m, each / m)
            if (z.size == 1) listOf(c) else z.map { c.copy(id = newId(), inUs = it.a, outUs = it.b) }
        }
    }

    /** [prev] berilsa, qulflangan lavhalar o‘zgarmaydi. [seed] — variant raqami. */
    suspend fun build(ctx: Context?, tmp: File, pid: String, name: String, src: List<Clip>, s: Setup, seed: Int = 0, prev: Project? = null, totalUs: Long = s.sec * US, on: OnP = { _, _ -> }): Project = withContext(Dispatchers.Default) {
        val r = recipe(s, seed); src.forEach { if (!it.isPhoto) Analyzer.start(tmp, it) }; on(.01f, tr("Videolar ko‘rib chiqilmoqda", "Просматриваем видео")); val part = expand(tmp, src, totalUs); val multi = part.size > src.size
        // Bir faylning bir nechta lavhasi umumiy manbadan oshib ketmasin
        val caps = part.map { c -> if (c.isPhoto) Templates.capOf(c) else if (multi && c.outUs - c.inUs < c.srcDurUs) ((c.outUs - c.inUs) * 30 / US).toInt() else Templates.capOf(c) }
        val music = if (s.noMusic) null else s.music ?: ctx?.let { c -> Music.find(s.mood.music[seed % s.mood.music.size])?.let { Music.track(c, pid, it) } }
        var beats = music?.beats ?: emptyList()
        if (music != null && beats.isEmpty()) { on(.02f, tr("Ritm aniqlanmoqda", "Определяем ритм")); beats = runCatching { Beats.detect(tmp, music.path) }.getOrDefault(emptyList()) }
        val lockedSame = prev != null && prev.clips.size == part.size && prev.clips.any { it.locked } && abs(prev.totalUs - totalUs) < 1000
        val b0 = Templates.redistribute(Templates.bounds(r.weights, part.size, totalUs), caps)
        val b = if (lockedSame) listOf(0) + prev!!.segs.map { Templates.us2f(if (it.index < prev.clips.lastIndex) prev.segs[it.index + 1].startUs else it.endUs) }
        else Beats.snap(b0.map(Templates::f2us), music?.copy(beats = beats)?.let(Beats::onTimeline) ?: emptyList(), ok = { i, q -> Templates.us2f(q) - b0[i - 1] <= caps[i - 1] && b0[i + 1] - Templates.us2f(q) <= caps[i] }).map(Templates::us2f)
        val used = ArrayList<IntArray>(); val starts = LongArray(part.size)
        val rnd = Random(seed * 31 + 7)
        for ((i, c) in part.withIndex()) {
            on(.05f + .9f * i / part.size, tr("Lavhalar tanlanmoqda ${i + 1}/${part.size}", "Выбираем сцены ${i + 1}/${part.size}"))
            if (c.isPhoto) continue
            val f = runCatching { Analyzer.analyze(tmp, c) }.getOrDefault(emptyList())
            val lo = if (multi && c.outUs - c.inUs < c.srcDurUs) c.inUs else 0L; val hi = if (lo > 0 || (multi && c.outUs < c.srcDurUs)) c.outUs else c.srcDurUs
            val slot = Templates.f2us(b[i + 1] - b[i]); val us = Analyzer.usable(c.srcDurUs); val l2 = max(lo, us.first); val h2 = min(hi, us.last); val (x0, x1) = if (h2 - l2 >= slot + 500_000) l2 to h2 else lo to hi; val cuts = Analyzer.meta(c.path).cuts
            val w = Analyzer.windows(f.filter { it.t in x0 until x1 }.map { x -> Analyzer.Frame(x.t - x0, x.luma, x.sharp, x.diff, x.sig, x.fx).also { it.score = x.score } }, x1 - x0, min(slot + 500_000, x1 - x0), used, cuts.map { it - x0 })
            var pick = if (seed == 0) w[0] else w[(seed + rnd.nextInt(2)) % min(w.size, 4)]
            // Oldingi lavha shu videodan bo‘lsa, yangisi boshqa sahna bo‘lishi shart
            val old = if (i > 0 && part[i - 1].path == c.path) Analyzer.sigAt(f, starts[i - 1] + Templates.f2us(b[i] - b[i - 1])) else null
            fun far(p: Pair<Long, Float>) = old == null || Analyzer.sigAt(f, x0 + p.first)?.let { Analyzer.distance(old, it) >= Analyzer.FAR } != false
            if (!far(pick)) pick = w.firstOrNull(::far) ?: pick
            starts[i] = x0 + pick.first; Analyzer.sigAt(f, starts[i] + slot / 2)?.let { used += it }
        }
        val laid = Templates.place(part, b, { i -> Templates.transition(r.transitions[i % r.transitions.size]).let { if (it == "none" && i < part.lastIndex && part[i + 1].path == part[i].path) "dissolve" else it }.let { it to Templates.transLen(it, 0) } }) { i, _ -> starts[i] }
            .mapIndexed { i, c -> c.copy(id = newId(), filter = Templates.color(r.colors[0]), motion = r.motions[i % r.motions.size], effect = if (r.effects.isEmpty()) "none" else r.effects[i % r.effects.size], fill = true, volume = if (music != null) .35f else 1f, keys = emptyList()) }
            .mapIndexed { i, c -> if (lockedSame && prev!!.clips[i].locked) prev.clips[i] else c }
        val tot = Templates.f2us(b.last())
        val au = if (music == null) emptyList() else listOf(music.copy(id = newId(), startUs = 0, outUs = min(music.srcDurUs, music.inUs + tot), fadeOutUs = min(1_200_000, tot / 5), beats = beats))
        on(1f, "")
        Project(id = pid, name = name, clips = laid, audios = (if (prev != null && s.music == null && lockedSame) prev.audios else au), layers = prev?.layers ?: emptyList(), duck = false, recipe = r.json.toString())
    }

    /** Bitta lavhani almashtirish: uyasi va umumiy vaqt o‘zgarmaydi. */
    fun replace(p: Project, i: Int, c: Clip): Project {
        val o = p.clips[i]; val need = (o.durUs * c.speed.toDouble()).roundToLong()
        if (!c.isPhoto && c.srcDurUs < need) throw FfError(tr("Bu video lavhadan qisqa: ${fmtTime(o.durUs, true)} kerak", "Видео короче сцены: нужно ${fmtTime(o.durUs, true)}"))
        val a = if (c.isPhoto) 0 else (c.srcDurUs - need) / 2
        val k = o.copy(path = c.path, name = c.name, isPhoto = c.isPhoto, srcDurUs = c.srcDurUs, hasAudio = c.hasAudio, width = c.width, height = c.height, hdr = c.hdr, inUs = a, outUs = a + need, speed = c.speed, rotate = 0,
            cropL = 0f, cropT = 0f, cropR = 1f, cropB = 1f, zoom = 1f, panX = 0f, panY = 0f, keys = emptyList(), origPath = "")
        return p.copy(clips = p.clips.toMutableList().also { it[i] = k })
    }
}
