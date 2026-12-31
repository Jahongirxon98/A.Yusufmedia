package uz.ayusuf.media.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** Musiqadagi kuchli urishlarni topadi (manba vaqti bo‘yicha, µs). */
object Beats {
    suspend fun detect(tmp: File, path: String): List<Long> = withContext(Dispatchers.Default) {
        val f = File(tmp, "ritm_${System.nanoTime()}.pcm"); val sr = 11025; val hop = 256; val win = 512
        try {
            Ff.run(listOf("-y", "-i", path, "-t", "600", "-vn", "-ac", "1", "-ar", "$sr", "-f", "s16le", f.path)); val b = f.readBytes()
            val k = max(0, (b.size / 2 - win) / hop); if (k < 20) return@withContext emptyList()
            val e = FloatArray(k) { i -> var s = 0.0; for (j in 0 until win) { val q = (i * hop + j) * 2; val v = ((b[q + 1].toInt() shl 8) or (b[q].toInt() and 255)).toShort() / 32768.0; s += v * v }; ln(s / win + 1e-6).toFloat() }
            val d = FloatArray(k) { if (it == 0) 0f else max(0f, e[it] - e[it - 1]) }
            val s = FloatArray(k) { i -> var a = 0f; var c = 0; for (j in max(0, i - 1)..min(k - 1, i + 1)) { a += d[j]; c++ }; a / c }
            val mx = s.max(); if (mx < .05f) return@withContext emptyList()
            val r = sr / hop; val o = ArrayList<Long>(); var last = -US
            for (i in 1 until k - 1) {
                var a = 0f; var c = 0; for (j in max(0, i - r / 2) until min(k, i + r / 2)) { a += s[j]; c++ }
                if (s[i] <= a / c * 1.5f + mx * .08f) continue
                if ((max(0, i - 4)..min(k - 1, i + 4)).any { s[it] > s[i] }) continue
                val t = i.toLong() * hop * US / sr; if (t - last >= 280_000) { o += t; last = t }
            }
            if (o.size < 4) emptyList() else o
        } finally { f.delete() }
    }

    fun onTimeline(a: AudioTrack) = a.beats.filter { it in a.inUs..a.outUs }.map { it - a.inUs + a.startUs }

    /** Ichki chegaralarni yaqin urishga suradi; birinchi va oxirgisi o‘zgarmaydi. */
    fun snap(b: List<Long>, beats: List<Long>, tol: Long = 350_000, minLen: Long = 400_000, ok: (Int, Long) -> Boolean = { _, _ -> true }): List<Long> {
        if (beats.isEmpty() || b.size < 3) return b
        val r = b.toMutableList()
        for (i in 1 until b.lastIndex) {
            val q = beats.filter { abs(it - b[i]) <= tol && it - r[i - 1] >= minLen && b[i + 1] - it >= minLen }.minByOrNull { abs(it - b[i]) } ?: continue
            val old = r[i]; r[i] = q; if (!ok(i, q)) r[i] = old
        }
        return r
    }

    /** Qo‘lda montajda kliplar uzunligini zarbalarga moslaydi. */
    fun fitClips(p: Project, a: AudioTrack): Project {
        val bs = onTimeline(a); if (bs.isEmpty()) return p; var t = 0L
        return p.copy(clips = p.clips.map { c ->
            val cap = if (c.isPhoto) PHOTO_MAX_US else ((c.srcDurUs - c.inUs) / c.speed.toDouble()).toLong()
            val e = bs.filter { it - t in 400_000..cap }.minByOrNull { abs(it - (t + c.durUs)) }
            if (e == null) { t += c.durUs; c.copy(transition = "none") } else { val d = e - t; t = e; c.copy(transition = "none", outUs = min(c.srcDurUs, c.inUs + (d * c.speed.toDouble()).toLong())) }
        })
    }
}
