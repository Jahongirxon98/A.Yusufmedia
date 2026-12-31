package uz.ayusuf.media.core

import android.content.Context
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

typealias OnP = (Float, String) -> Unit

/** Klipni qayta ishlash. Har bir amal yangi fayl yaratadi, asl nusxa o‘zgarmaydi. */
object Proc {
    class Curve(val id: String, uz: String, ru: String, val v: FloatArray) { val name = Tx(uz, ru) }
    private fun c(vararg f: Float) = f
    val curves = listOf(
        Curve("up", "Asta tezlashish", "Плавное ускорение", c(.5f, .6f, .7f, .9f, 1.1f, 1.4f, 1.7f, 2f, 2.4f, 2.8f)),
        Curve("down", "Asta sekinlashish", "Плавное замедление", c(2.8f, 2.4f, 2f, 1.7f, 1.4f, 1.1f, .9f, .7f, .6f, .5f)),
        Curve("montage", "Montaj", "Монтаж", c(1.6f, 1.6f, 1.2f, .6f, .35f, .35f, .6f, 1.2f, 1.6f, 1.6f)),
        Curve("hero", "Qahramon", "Герой", c(1f, 1f, 1f, .45f, .25f, .25f, .45f, 1f, 1f, 1f)),
        Curve("bullet", "O‘q", "Пуля", c(2.5f, 2.5f, 1.5f, .3f, .25f, .25f, .3f, 1.5f, 2.5f, 2.5f)),
        Curve("jump", "Sakrash", "Прыжок", c(.5f, .6f, 1f, 2f, 3f, 3f, 2f, 1f, .6f, .5f)),
        Curve("flash", "Chaqmoq", "Молния", c(.4f, .4f, 3f, 3f, .4f, .4f, 3f, 3f, .4f, .4f)),
    )
    class Lay(val id: String, uz: String, ru: String, val cells: List<RectF>) { val name = Tx(uz, ru) }
    val layouts = listOf(
        Lay("2v", "2 yonma-yon", "2 рядом", listOf(RectF(0f, 0f, .5f, 1f), RectF(.5f, 0f, 1f, 1f))),
        Lay("2h", "2 ustma-ust", "2 друг над другом", listOf(RectF(0f, 0f, 1f, .5f), RectF(0f, .5f, 1f, 1f))),
        Lay("3h", "3 qator", "3 ряда", listOf(RectF(0f, 0f, 1f, 1 / 3f), RectF(0f, 1 / 3f, 1f, 2 / 3f), RectF(0f, 2 / 3f, 1f, 1f))),
        Lay("3m", "1 katta + 2", "1 большой + 2", listOf(RectF(0f, 0f, 1f, .6f), RectF(0f, .6f, .5f, 1f), RectF(.5f, .6f, 1f, 1f))),
        Lay("4", "4 katak", "4 ячейки", listOf(RectF(0f, 0f, .5f, .5f), RectF(.5f, 0f, 1f, .5f), RectF(0f, .5f, .5f, 1f), RectF(.5f, .5f, 1f, 1f))),
        Lay("6", "6 katak", "6 ячеек", (0..5).map { RectF((it % 2) * .5f, (it / 2) / 3f, (it % 2 + 1) * .5f, (it / 2 + 1) / 3f) }),
    )

    val enc = listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "17", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "192k", "-ar", "44100", "-movflags", "+faststart")
    private fun out(d: File, tag: String) = File(d, "${System.nanoTime()}_$tag.mp4")

    private suspend fun go(a: List<String>, us: Long, err: String, p: (Float) -> Unit) = try { Ff.run(a, us, p) }
    catch (e: FfError) { throw FfError(err + "\n" + Ff.tail(e.log, 2), e.log) }

    private fun result(k: Clip, f: File, keepSpeed: Boolean, keepOrig: Boolean = false): Clip {
        val i = Ff.probe(f.path) ?: throw FfError(tr("Natija o‘qilmadi", "Результат не читается"))
        return k.copy(id = newId(), path = f.path, isPhoto = false, srcDurUs = i.durUs, hasAudio = i.hasAudio, width = i.width, height = i.height, inUs = 0, outUs = i.durUs,
            speed = if (keepSpeed) k.speed else 1f, hdr = false, origPath = if (keepOrig) k.path else "", origIn = if (keepOrig) k.inUs else 0, origOut = if (keepOrig) k.outUs else 0)
    }

    private fun needVideo(k: Clip) { if (k.isPhoto) throw FfError(tr("Bu amal faqat video uchun", "Это действие только для видео")) }
    private fun hdr(k: Clip) = if (k.hdr) Exporter.HDR + "," else ""
    private fun src(k: Clip) = listOf("-ss", sec(k.inUs), "-t", sec(k.outUs - k.inUs), "-i", k.path)

    suspend fun reverse(tmp: File, d: File, k: Clip, p: OnP): Clip = withContext(Dispatchers.IO) {
        needVideo(k); val w = File(tmp, "teskari_${System.nanoTime()}").apply { mkdirs() }
        try {
            // Butun videoni xotiraga yuklamaslik uchun 2 soniyalik bo‘laklab aylantiriladi.
            val len = k.outUs - k.inUs; val step = 2 * US; val cnt = ((len + step - 1) / step).toInt(); val parts = ArrayList<File>()
            for (i in 0 until cnt) {
                val a = k.inUs + i * step; val l = min(step, k.outUs - a); if (l < 20_000) continue
                val f = File(w, "q$i.mp4"); parts += f
                go(listOf("-y", "-ss", sec(a), "-t", sec(l), "-i", k.path, "-map", "0:v:0", "-vf", hdr(k) + "scale=trunc(iw/2)*2:trunc(ih/2)*2,reverse,setpts=PTS-STARTPTS") + enc + listOf("-an", f.path), l, tr("Teskari qilib bo‘lmadi", "Не удалось развернуть")) { q -> p((i + q) / cnt * .85f, tr("Teskari qilinmoqda ${i + 1}/$cnt", "Разворот ${i + 1}/$cnt")) }
            }
            val l = File(w, "list.txt").apply { writeText(parts.reversed().joinToString("\n") { "file '${it.path}'" }) }; val o = out(d, "teskari")
            go(listOf("-y", "-f", "concat", "-safe", "0", "-i", l.path) + (if (k.hasAudio) src(k) + listOf("-filter_complex", "[1:a]areverse[a]", "-map", "0:v", "-map", "[a]", "-c:v", "copy", "-c:a", "aac", "-b:a", "192k") else listOf("-map", "0:v", "-c", "copy")) + listOf("-movflags", "+faststart", o.path), len, tr("Bo‘laklarni ulab bo‘lmadi", "Не удалось соединить части")) { p(.85f + it * .15f, tr("Yig‘ilmoqda", "Сборка")) }
            result(k, o, true)
        } finally { w.deleteRecursively() }
    }

    suspend fun freeze(d: File, k: Clip, srcUs: Long): Clip = withContext(Dispatchers.IO) {
        val f = File(d, "${System.nanoTime()}_kadr.jpg")
        if (k.isPhoto) File(k.path).copyTo(f, true)
        else go(listOf("-y", "-ss", sec(srcUs.coerceIn(0, max(0, k.srcDurUs - 80_000))), "-i", k.path) + (if (k.hdr) listOf("-vf", Exporter.HDR) else emptyList()) + listOf("-frames:v", "1", "-q:v", "2", f.path), 0, tr("Kadrni olib bo‘lmadi", "Не удалось взять кадр")) {}
        Store.photoClip(f, tr("Muzlatilgan kadr", "Стоп-кадр"), 2 * US).copy(filter = k.filter, filterAmount = k.filterAmount, adjust = k.adjust, fill = k.fill, rotate = k.rotate, flipH = k.flipH, flipV = k.flipV,
            cropL = k.cropL, cropT = k.cropT, cropR = k.cropR, cropB = k.cropB, zoom = k.zoom, panX = k.panX, panY = k.panY)
    }

    suspend fun speedCurve(d: File, k: Clip, cv: Curve, p: OnP): Clip = withContext(Dispatchers.IO) {
        needVideo(k); val len = (k.outUs - k.inUs) / 1e6; val m = 30; val g = ArrayList<String>(); val a = k.hasAudio; val sb = StringBuilder()
        // Silliq bo‘lishi uchun egri chiziq 30 bo‘lakka bo‘linadi.
        fun at(x: Double): Double { val q = x * (cv.v.size - 1); val i = q.toInt().coerceIn(0, cv.v.size - 2); return cv.v[i] + (cv.v[i + 1] - cv.v[i]) * (q - i) }
        g += "[0:v]${hdr(k)}setpts=PTS-STARTPTS,split=$m" + (0 until m).joinToString("") { "[s$it]" }
        if (a) g += "[0:a]asetpts=PTS-STARTPTS,asplit=$m" + (0 until m).joinToString("") { "[r$it]" }
        var tot = 0.0
        for (i in 0 until m) {
            val x0 = len * i / m; val x1 = len * (i + 1) / m; val v = at((i + .5) / m); tot += (x1 - x0) / v
            g += "[s$i]trim=start=${n(x0)}:end=${n(x1)},setpts=(PTS-STARTPTS)/${n(v)}[v$i]"
            if (a) g += "[r$i]atrim=start=${n(x0)}:end=${n(x1)},asetpts=PTS-STARTPTS,${Ff.atempo(v).ifEmpty { "anull" }}[a$i]"
            sb.append("[v$i]"); if (a) sb.append("[a$i]")
        }
        g += "${sb}concat=n=$m:v=1:a=${if (a) 1 else 0}${if (a) "[v0x][a]" else "[v0x]"}"; g += "[v0x]fps=30[v]"
        val o = out(d, "egri")
        go(listOf("-y") + src(k) + listOf("-filter_complex", g.joinToString(";"), "-map", "[v]") + (if (a) listOf("-map", "[a]") else emptyList()) + enc + o.path, (tot * 1e6).toLong(), tr("Tezlikni o‘zgartirib bo‘lmadi", "Не удалось изменить скорость")) { p(it, tr("Tezlik o‘zgartirilmoqda", "Меняем скорость")) }
        result(k, o, false)
    }

    suspend fun slow(d: File, k: Clip, f: Float, best: Boolean, p: OnP): Clip = withContext(Dispatchers.IO) {
        needVideo(k); val vf = ArrayList<String>(); if (k.hdr) vf += Exporter.HDR
        if (max(k.width, k.height) > 1280) vf += "scale=1280:1280:force_original_aspect_ratio=decrease,scale=trunc(iw/2)*2:trunc(ih/2)*2"
        vf += "setpts=(PTS-STARTPTS)/${n(f.toDouble())}"; vf += if (best) "minterpolate=fps=30:mi_mode=mci:mc_mode=aobmc:me_mode=bidir:vsbmc=1" else "minterpolate=fps=30:mi_mode=blend"
        val o = out(d, "sekin"); val t = Ff.atempo(f.toDouble())
        go(listOf("-y") + src(k) + listOf("-vf", vf.joinToString(",")) + (if (k.hasAudio && t.isNotEmpty()) listOf("-af", t) else emptyList()) + enc + o.path, ((k.outUs - k.inUs) / f).toLong(), tr("Sekinlashtirib bo‘lmadi", "Не удалось замедлить")) { p(it, if (best) tr("Kadrlar yaratilmoqda (sekin jarayon)", "Создаём кадры (долго)") else tr("Kadrlar aralashtirilmoqda", "Смешиваем кадры")) }
        result(k, o, false)
    }

    suspend fun stabilize(tmp: File, d: File, k: Clip, s: Int, p: OnP): Clip = withContext(Dispatchers.IO) {
        needVideo(k); val len = k.outUs - k.inUs
        if (len > 60 * US + 100_000) throw FfError(tr("Klip 60 soniyadan uzun. Avval qisqartiring yoki bo‘ling.", "Клип длиннее 60 секунд. Сначала обрежьте или разделите."))
        val t = File(tmp, "trf_${System.nanoTime()}.trf")
        try {
            go(listOf("-y") + src(k) + listOf("-vf", "vidstabdetect=shakiness=${(s + 4).coerceIn(1, 10)}:accuracy=12:fileformat=ascii:result=${t.path}", "-f", "null", "-"), len, tr("Videoni tahlil qilib bo‘lmadi", "Не удалось проанализировать видео")) { p(it * .45f, tr("Harakat tahlil qilinmoqda", "Анализ движения")) }
            val o = out(d, "barqaror")
            go(listOf("-y") + src(k) + listOf("-vf", "vidstabtransform=input=${t.path}:smoothing=${s * 6 + 10}:zoom=3:optzoom=1,unsharp=5:5:0.6:3:3:0.3" + if (k.hdr) "," + Exporter.HDR else "") + enc + o.path, len, tr("Videoni tekislab bo‘lmadi", "Не удалось стабилизировать")) { p(.45f + it * .55f, tr("Video tekislanmoqda", "Стабилизация")) }
            result(k, o, true, keepOrig = true)
        } finally { t.delete() }
    }

    /** Jim joylarni kesib, klipni bir nechta bo‘lakka ajratadi. */
    suspend fun cutSilence(k: Clip, db: Int, minMs: Long): List<Clip> = withContext(Dispatchers.IO) {
        if (!k.hasAudio) throw FfError(tr("Bu bo‘lakda ovoz yo‘q", "В этом клипе нет звука"))
        val len = (k.outUs - k.inUs) / 1e6
        val log = Ff.run(listOf("-hide_banner") + src(k) + listOf("-vn", "-af", "silencedetect=noise=${db}dB:d=${n(minMs / 1000.0, 2)}", "-f", "null", "-"))
        val cut = ArrayList<Pair<Double, Double>>(); var st = -1.0
        for (m in Regex("silence_(start|end): ?(-?[0-9.]+)").findAll(log)) { val v = m.groupValues[2].toDouble(); if (m.groupValues[1] == "start") st = max(0.0, v) else if (st >= 0) { cut += st to min(len, v); st = -1.0 } }
        if (st >= 0) cut += st to len
        val keep = ArrayList<Pair<Double, Double>>(); var at = 0.0; val pad = .08
        for ((a, b) in cut) { if (a + pad - at > .15) keep += at to min(len, a + pad); at = max(at, b - pad) }
        if (len - at > .15) keep += at to len
        if (cut.isEmpty()) return@withContext listOf(k)
        if (keep.isEmpty()) throw FfError(tr("Butun bo‘lak jim — kesadigan joy qolmadi", "Весь клип тихий — нечего оставить"))
        keep.mapIndexed { i, (a, b) -> k.copy(id = newId(), inUs = k.inUs + (a * 1e6).toLong(), outUs = k.inUs + (b * 1e6).toLong(), keys = emptyList(), transition = if (i == keep.lastIndex) k.transition else "none") }
    }

    suspend fun collage(d: File, lay: Lay, src: List<Clip>, W: Int, H: Int, p: OnP): Clip = withContext(Dispatchers.IO) {
        val u = src.take(lay.cells.size); if (u.size < 2) throw FfError(tr("Kamida 2 ta fayl tanlang", "Выберите минимум 2 файла"))
        val vids = u.filter { !it.isPhoto }; val len = if (vids.isEmpty()) 5 * US else min(60 * US, vids.maxOf { it.durUs })
        val a = arrayListOf("-y"); val g = ArrayList<String>(); val e = { v: Float -> max(2, (v / 2).toInt() * 2) }
        u.forEach { if (it.isPhoto) a += listOf("-loop", "1", "-framerate", "30", "-t", sec(len), "-i", it.path) else a += listOf("-ss", sec(it.inUs), "-t", sec(min(len, it.outUs - it.inUs)), "-i", it.path) }
        g += "color=c=black:s=${W}x$H:r=30:d=${sec(len)}[b0]"; val gap = max(2, W / 180)
        u.forEachIndexed { i, k ->
            val r = lay.cells[i]; val x = e(r.left * W) + if (r.left > 0) gap else 0; val y = e(r.top * H) + if (r.top > 0) gap else 0
            val w = e(r.right * W - x); val h = e(r.bottom * H - y)
            g += "[$i:v]${hdr(k)}setpts=PTS-STARTPTS,fps=30,scale=$w:$h:force_original_aspect_ratio=increase,crop=$w:$h,setsar=1,format=yuv420p,tpad=stop_mode=clone:stop_duration=${sec(len)}[c$i]"
            g += "[b$i][c$i]overlay=x=$x:y=$y:eof_action=repeat[b${i + 1}]"
        }
        g += "[b${u.size}]format=yuv420p,trim=duration=${sec(len)}[v]"
        val au = u.indices.filter { u[it].hasAudio && !u[it].isPhoto }
        if (au.isNotEmpty()) g += au.joinToString("") { "[$it:a]" } + (if (au.size == 1) "anull" else "amix=inputs=${au.size}:duration=longest:normalize=0,alimiter=limit=0.95") + "[a]"
        val o = out(d, "kollaj")
        go(a + listOf("-filter_complex", g.joinToString(";"), "-map", "[v]") + (if (au.isNotEmpty()) listOf("-map", "[a]") else emptyList()) + enc + listOf("-t", sec(len), o.path), len, tr("Kollaj yasab bo‘lmadi", "Не удалось собрать коллаж")) { p(it, tr("Kollaj yig‘ilmoqda", "Собираем коллаж")) }
        val i = Ff.probe(o.path) ?: throw FfError("probe"); Clip(path = o.path, name = tr("Kollaj", "Коллаж"), srcDurUs = i.durUs, hasAudio = i.hasAudio, width = i.width, height = i.height)
    }

    suspend fun bakeKeepingLook(k: Clip, f: File) = result(k, f, true, keepOrig = true)
}
