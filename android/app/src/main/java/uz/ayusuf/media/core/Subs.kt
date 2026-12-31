package uz.ayusuf.media.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min

/** Subtitr: qo‘lda, SRT/VTT fayldan yoki nutqdan (oflayn model bilan). */
object Subs {
    data class Cue(val startUs: Long, val endUs: Long, val text: String)

    private val TIME = Regex("(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})\\s*-->\\s*(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})")

    /** SRT va VTT. UTF-8, UTF-16 va eski windows-1251 fayllar o‘qiladi. */
    fun parse(b: ByteArray): List<Cue> = parse(decode(b))
    fun decode(b: ByteArray): String {
        if (b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        val u = String(b, Charsets.UTF_8)
        return (if (u.contains('\uFFFD')) String(b, charset("windows-1251")) else u).removePrefix("\uFEFF")
    }

    fun parse(s: String): List<Cue> {
        val o = ArrayList<Cue>(); val l = s.replace("\r\n", "\n").replace('\r', '\n').split('\n'); var i = 0
        while (i < l.size) {
            val m = TIME.find(l[i]); if (m == null) { i++; continue }
            val g = m.groupValues; fun t(k: Int) = ((g[k].toLongOrNull() ?: 0) * 3600 + g[k + 1].toLong() * 60 + g[k + 2].toLong()) * US + g[k + 3].padEnd(3, '0').toLong() * 1000
            val tx = ArrayList<String>(); i++
            while (i < l.size && l[i].isNotBlank()) { if (TIME.containsMatchIn(l[i])) break; tx += l[i].replace(Regex("<[^>]*>|\\{\\\\[^}]*\\}"), "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").trim(); i++ }
            val a = t(1); val e = t(5); val x = tx.joinToString("\n").trim(); if (x.isNotEmpty() && e > a) o += Cue(a, e, x)
        }
        return o.sortedBy { it.startUs }
    }

    fun toSrt(c: List<Cue>): String {
        fun f(us: Long): String { val ms = us / 1000; return "%02d:%02d:%02d,%03d".format(java.util.Locale.US, ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000) }
        return c.sortedBy { it.startUs }.mapIndexed { i, q -> "${i + 1}\n${f(q.startUs)} --> ${f(q.endUs)}\n${q.text}\n" }.joinToString("\n")
    }

    fun layer(c: Cue, like: Layer? = null): Layer = (like ?: Layer(kind = LayerKind.TEXT, cy = .82f, scale = .8f, sub = true, bold = true)).copy(id = newId(), text = c.text, startUs = c.startUs, endUs = c.endUs, keys = emptyList(), sub = true)
    fun cues(p: Project) = p.layers.filter { it.sub }.map { Cue(it.startUs, it.endUs, it.text) }

    // ---------- Nutqdan ----------
    class Language(val id: String, uz: String, ru: String, val folder: String, val mb: Int) { val name = Tx(uz, ru); val url get() = "https://alphacephei.com/vosk/models/$folder.zip" }
    val languages = listOf(Language("uz", "O‘zbekcha", "Узбекский", "vosk-model-small-uz-0.22", 49), Language("ru", "Ruscha", "Русский", "vosk-model-small-ru-0.22", 45),
        Language("en", "Inglizcha", "Английский", "vosk-model-small-en-us-0.15", 40), Language("tr", "Turkcha", "Турецкий", "vosk-model-small-tr-0.3", 35))

    private fun root(c: Context) = File(c.filesDir, "vosk").apply { mkdirs() }
    private fun dir(c: Context, l: Language) = File(root(c), l.folder)
    fun ready(c: Context, l: Language) = File(dir(c, l), "conf").exists() || File(dir(c, l), "am").exists()

    suspend fun download(c: Context, l: Language, p: OnP) = withContext(Dispatchers.IO) {
        val z = File(root(c), l.folder + ".zip"); val t = File(root(c), l.folder + ".tmp"); t.deleteRecursively()
        try {
            val h = URL(l.url).openConnection() as HttpURLConnection; h.connectTimeout = 15000; h.readTimeout = 30000
            if (h.responseCode != 200) throw FfError(tr("Til modeli yuklanmadi (${h.responseCode}). Internetni tekshirib, qayta urining.", "Модель не загружена (${h.responseCode}). Проверьте интернет и повторите."))
            val tot = h.contentLengthLong
            h.inputStream.use { i -> FileOutputStream(z).use { o -> val b = ByteArray(65536); var g = 0L
                while (true) { coroutineContext.ensureActive(); val r = i.read(b); if (r < 0) break; o.write(b, 0, r); g += r; if (tot > 0) p(g.toFloat() / tot * .9f, tr("Til modeli yuklanmoqda: ${g / 1048576}/${tot / 1048576} MB", "Загрузка модели: ${g / 1048576}/${tot / 1048576} МБ")) } } }
            p(.92f, tr("Model ochilmoqda…", "Распаковка…"))
            ZipInputStream(z.inputStream().buffered()).use { s -> while (true) { val e = s.nextEntry ?: break; val f = File(t, e.name)
                if (!f.canonicalPath.startsWith(t.canonicalPath + File.separator) && f.canonicalPath != t.canonicalPath) continue // zip ichidagi yo‘l tashqariga chiqmasin
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); FileOutputStream(f).use { s.copyTo(it) } } } }
            val inner = t.listFiles()?.singleOrNull { it.isDirectory } ?: t; dir(c, l).deleteRecursively()
            if (!inner.renameTo(dir(c, l))) throw FfError(tr("Modelni saqlab bo‘lmadi", "Не удалось сохранить модель"))
        } catch (e: java.io.IOException) { throw FfError(tr("Internet uzildi. Ulanishni tekshirib, qayta urining.", "Нет связи. Проверьте интернет и повторите.")) }
        finally { z.delete(); t.deleteRecursively() }
    }

    private class Word(val s: Long, val e: Long, val t: String)

    suspend fun transcribe(c: Context, p: Project, l: Language, on: OnP): List<Layer> = withContext(Dispatchers.Default) {
        on(0f, tr("Model yuklanmoqda…", "Загрузка модели…"))
        class Job(val path: String, val inUs: Long, val len: Long, val speed: Float, val at: Long)
        val jobs = p.segs.filter { !it.clip.isPhoto && it.clip.hasAudio && !it.clip.muted }.map { Job(it.clip.path, it.clip.inUs, it.clip.outUs - it.clip.inUs, it.clip.speed, it.startUs) } +
            p.audios.filter { it.voice && !it.muted }.map { Job(it.path, it.inUs, it.durUs, 1f, it.startUs) }
        if (jobs.isEmpty()) throw FfError(tr("Loyihada gapiriladigan ovoz topilmadi", "В проекте нет речи"))
        val words = ArrayList<Word>(); val m = Model(dir(c, l).path)
        try {
            jobs.forEachIndexed { i, j ->
                val f = File(Store.tmp(c), "sub_${System.nanoTime()}.pcm")
                try {
                    val t = Ff.atempo(j.speed.toDouble())
                    Ff.run(listOf("-y", "-ss", sec(j.inUs), "-t", sec(j.len), "-i", j.path, "-vn", "-af", (if (t.isNotEmpty()) "$t," else "") + "aresample=16000", "-ac", "1", "-f", "s16le", f.path))
                    Recognizer(m, 16000f).use { r ->
                        r.setWords(true); val b = ByteArray(8000); var g = 0L
                        f.inputStream().buffered().use { s -> while (true) { coroutineContext.ensureActive(); val k = s.read(b); if (k <= 0) break; g += k; if (r.acceptWaveForm(b, k)) add(r.result, j.at, words)
                            on((i + g.toFloat() / max(1, f.length())) / jobs.size, tr("Gaplar aniqlanmoqda ${i + 1}/${jobs.size}", "Распознаём речь ${i + 1}/${jobs.size}")) } }
                        add(r.finalResult, j.at, words)
                    }
                } finally { f.delete() }
            }
        } finally { m.close() }
        val cues = group(words); if (cues.isEmpty()) throw FfError(tr("Gap aniqlanmadi. Boshqa tilni tanlab ko‘ring.", "Речь не распознана. Попробуйте другой язык."))
        cues.map { layer(it.copy(endUs = min(it.endUs, p.totalUs))) }
    }

    private fun add(j: String, at: Long, o: MutableList<Word>) { val a = JSONObject(j).optJSONArray("result") ?: return
        for (i in 0 until a.length()) { val w = a.getJSONObject(i); val t = w.optString("word"); if (t.isNotBlank() && t != "[unk]") o += Word(at + (w.optDouble("start") * 1e6).toLong(), at + (w.optDouble("end") * 1e6).toLong(), t) } }

    private fun group(w: List<Word>): List<Cue> {
        val o = ArrayList<MutableList<Word>>()
        for (x in w.sortedBy { it.s }) { val g = o.lastOrNull(); if (g == null || x.s - g.last().e > 700_000 || x.e - g[0].s > 2_800_000 || g.size >= 6 || g.sumOf { it.t.length + 1 } + x.t.length > 34) o += mutableListOf(x) else g += x }
        return o.mapIndexed { i, g -> Cue(g[0].s, min(o.getOrNull(i + 1)?.get(0)?.s ?: Long.MAX_VALUE, max(g.last().e + 150_000, g[0].s + 500_000)), g.joinToString(" ") { it.t }.replace('\'', '‘').replaceFirstChar { it.uppercase() }) }
    }
}
