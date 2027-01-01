package uz.ayusuf.media.core

import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Videodan tahlil uchun juft kadrlar. Butun video emas, bir necha nuqta ochiladi: 4K klip ham bir-ikki soniyada tugaydi.
 * Nuqtalar tarqoq tartibda olinadi, shuning uchun vaqt chegarasi tugasa ham butun video bo‘ylab ma’lumot bo‘ladi.
 */
object Sampler {
    /** a va b — orasi dt bo‘lgan ikki kichik kulrang kadr; b bo‘lmasligi mumkin. */
    class Pair2(val t: Long, val a: ByteArray, val t2: Long, val b: ByteArray?)
    const val GAP = 130_000L
    private const val W = Analyzer.W; private const val H = Analyzer.H

    /** Yarmidan boshlab oraliqlarni to‘ldirib boradi: 0, 8, 4, 12, 2, … */
    fun points(durUs: Long): List<Long> {
        val n = (durUs / 1_500_000).toInt().coerceIn(3, 16); val o = LinkedHashSet<Int>(); var st = 16
        while (st >= 1) { var i = 0; while (i < 16) { if (i < n) o += i; i += st }; st /= 2 }
        return o.map { max(0L, (durUs * (it + .5) / n).toLong() - GAP / 2) }
    }

    /**
     * Kadrlarni ochmasdan, faqat fayl jadvalidan: kadr tezligi va tayanch kadrlar oralig‘i.
     * Telefon tayanch kadrni teng oraliqda yozadi; oraliq birdan qisqarsa, o‘sha yerda yozuv to‘xtab davom etgan yoki sahna kesilgan.
     */
    fun meta(path: String): Analyzer.Meta {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(path); val k = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }; ex.selectTrack(k); val f = ex.getTrackFormat(k)
            var fps = runCatching { f.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrElse { runCatching { f.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(0f) }
            if (fps < 1f) { ex.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC); val t = ArrayList<Long>(); while (t.size < 40 && ex.sampleTime >= 0) { t += ex.sampleTime; if (!ex.advance()) break }; fps = if (t.size > 4) (t.size - 1) * 1e6f / max(1L, t.max() - t.min()) else 30f }
            val s = ArrayList<Long>(); val end = System.nanoTime() + 400_000_000; ex.seekTo(0, MediaExtractor.SEEK_TO_NEXT_SYNC)
            while (ex.sampleTime >= 0 && s.size < 600 && System.nanoTime() < end) { val t = ex.sampleTime; if (s.isNotEmpty() && t <= s.last()) break; s += t; ex.seekTo(t + 1000, MediaExtractor.SEEK_TO_NEXT_SYNC) }
            return Analyzer.Meta(breaks(s), fps)
        } finally { ex.release() }
    }
    fun breaks(s: List<Long>): List<Long> { if (s.size < 4) return emptyList(); val d = s.zipWithNext { a, b -> b - a }; val m = d.sorted()[d.size / 2]; return d.indices.filter { d[it] < m * .8 }.map { s[it + 1] } }

    /** Telefonning o‘z video dekoderi. Ishlamasa xato beradi, chaqiruvchi [soft] ga o‘tadi. */
    fun hard(path: String, durUs: Long, budgetMs: Long = 2500, codec: String? = null, waitMs: Long = 900): List<Pair2> {
        val ex = MediaExtractor(); var mc: MediaCodec? = null; val end = System.nanoTime() + budgetMs * 1_000_000
        try {
            ex.setDataSource(path)
            val k = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }; ex.selectTrack(k)
            val f = ex.getTrackFormat(k); f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val c = if (codec != null) MediaCodec.createByCodecName(codec) else MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); mc = c; c.configure(f, null, null, 0); c.start()
            val o = ArrayList<Pair2>(); val seen = HashSet<Long>(); val info = MediaCodec.BufferInfo(); var first = true
            for (p in points(durUs)) {
                if (System.nanoTime() > end && o.isNotEmpty()) break
                ex.seekTo(p, MediaExtractor.SEEK_TO_PREVIOUS_SYNC); val sync = ex.sampleTime; if (sync < 0) continue
                // Tayanch kadr yaqin bo‘lsa o‘shaning o‘zi yetadi, uzoq bo‘lsa kerakli joygacha ochiladi
                val from = if (p - sync <= 1_000_000) sync else p; if (!seen.add(from)) continue
                if (!first) c.flush(); first = false
                var a: ByteArray? = null; var b: ByteArray? = null; var ta = 0L; var tb = 0L; var eos = false; val stop = System.nanoTime() + waitMs * 1_000_000
                while (b == null && System.nanoTime() < stop) {
                    if (!eos) { val i = c.dequeueInputBuffer(5_000); if (i >= 0) { val n = ex.readSampleData(c.getInputBuffer(i)!!, 0); if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); eos = true } else { c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() } } }
                    val j = c.dequeueOutputBuffer(info, if (eos) 10_000 else 2_000)
                    if (j >= 0) {
                        val t = info.presentationTimeUs; val last = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        if (info.size > 0 && (if (a == null) t >= from else t >= ta + GAP)) {
                            val g = c.getOutputImage(j)?.let(::gray) ?: throw IllegalStateException("format")
                            if (a == null) { a = g; ta = t } else { b = g; tb = t }
                        }
                        c.releaseOutputBuffer(j, false); if (last) break
                    }
                }
                if (a != null) o += Pair2(ta, a, tb, b)
            }
            check(o.isNotEmpty()) { "kadr yo‘q" }
            // Ba’zi dekoderlar tasvir o‘rniga bir xil rang beradi: bunda zaxira yo‘lga o‘tiladi
            check(o.size < 2 || o.any { q -> q.a.maxOf { it.toInt() and 255 } - q.a.minOf { it.toInt() and 255 } > 6 }) { "bo‘sh kadr" }
            return o.sortedBy { it.t }
        } finally { runCatching { mc?.stop() }; runCatching { mc?.release() }; ex.release() }
    }

    /** Yorug‘lik qatlamini 48×48 ga tushiradi; 10 bitli (HDR) kadr ham o‘qiladi. */
    private fun gray(im: Image): ByteArray {
        val pl = im.planes[0]; val buf = pl.buffer; val rs = pl.rowStride; val ps = pl.pixelStride; val hi = if (ps >= 2) 1 else 0; val cr = im.cropRect; val w = cr.width(); val h = cr.height(); val o = ByteArray(W * H); val k = 6
        val row = ByteArray(min(rs, buf.capacity())); val sum = IntArray(W)
        for (y in 0 until H) {
            sum.fill(0)
            for (q in 0 until k) {
                val yy = cr.top + ((y + (q + .5f) / k) * h / H).toInt().coerceAtMost(h - 1); val at = yy * rs; val n = min(row.size, buf.capacity() - at); buf.position(at); buf.get(row, 0, n)
                for (x in 0 until W) for (r in 0 until k) sum[x] += row[min(n - 1, (cr.left + ((x + (r + .5f) / k) * w / W).toInt()) * ps + hi)].toInt() and 255
            }
            for (x in 0 until W) o[y * W + x] = ((sum[x].toFloat() / (k * k) - 16) * 255 / 219).toInt().coerceIn(0, 255).toByte()
        }
        return o
    }

    private val PTS = Regex("pts_time:([0-9.]+)")
    /** Zaxira yo‘l: FFmpeg faqat shu nuqtalardagi bir necha kadrni ochadi. */
    suspend fun soft(tmp: File, path: String, durUs: Long, budgetMs: Long = 6000): List<Pair2> {
        val end = System.nanoTime() + budgetMs * 1_000_000; val o = ArrayList<Pair2>(); val seen = HashSet<Long>()
        for (p in points(durUs)) {
            if (System.nanoTime() > end && o.isNotEmpty()) break
            val f = File(tmp, "nuqta_${System.nanoTime()}.gray")
            try {
                suspend fun go(exact: Boolean) = Ff.run((if (exact) listOf("-y") else listOf("-y", "-noaccurate_seek")) + listOf("-ss", sec(p), "-copyts", "-i", path, "-an", "-vf", "showinfo,scale=$W:$H:flags=area,format=gray", "-fps_mode", "passthrough", "-frames:v", "10", "-f", "rawvideo", f.path))
                var log = go(false)
                // Tayanch kadrlari siyrak videoda aynan kerakli joygacha ochiladi
                if ((PTS.find(log)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0) * 1e6 < p - 1_000_000) log = go(true)
                val b = f.readBytes(); val n = b.size / (W * H); if (n == 0) continue
                val ts = PTS.findAll(log).map { (it.groupValues[1].toDouble() * 1e6).toLong() }.toList(); val t = ts.getOrElse(0) { p }; if (!seen.add(t)) continue
                val j = (1 until n).firstOrNull { ts.getOrElse(it) { _ -> t + it * 33_333L } >= t + GAP } ?: (n - 1)
                fun cut(i: Int) = b.copyOfRange(i * W * H, (i + 1) * W * H)
                o += Pair2(t, cut(0), ts.getOrElse(j) { t + j * 33_333L }, if (j > 0) cut(j) else null)
            } catch (e: FfError) { } finally { f.delete() }
        }
        return o.sortedBy { it.t }
    }

    fun frames(l: List<Pair2>): List<Analyzer.Frame> = l.flatMap { p ->
        val b = p.b; val a = Analyzer.measure(p.a, 0, -1, p.t); if (b == null) return@flatMap listOf(a)
        val m = Analyzer.measure(p.a + b, W * H, 0, p.t2)
        // Farq 1/4 soniyaga keltiriladi: baholash chegaralari shunga moslangan
        val d = m.diff * (250_000f / max(33_000L, abs(p.t2 - p.t))).coerceIn(.5f, 2f)
        listOf(Analyzer.Frame(p.t, a.luma, a.sharp, d, a.sig, m.fx), Analyzer.Frame(p.t2, m.luma, m.sharp, d, m.sig, m.fx))
    }
}
