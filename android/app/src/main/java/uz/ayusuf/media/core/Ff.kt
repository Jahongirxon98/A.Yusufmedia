package uz.ayusuf.media.core

import com.antonkarpenko.ffmpegkit.FFmpegKit
import com.antonkarpenko.ffmpegkit.FFprobeKit
import com.antonkarpenko.ffmpegkit.ReturnCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class FfError(message: String, val log: String = "") : Exception(message)

data class MediaInfo(
    val durUs: Long, val width: Int, val height: Int, val hasVideo: Boolean, val hasAudio: Boolean,
    val hdr: Boolean, val codec: String, val fps: Double,
)

/** FFmpeg qobig‘i. [engine] sinovlarda kompyuterdagi ffmpeg bilan almashtiriladi. */
object Ff {
    interface Engine {
        /** Muvaffaqiyatda null, xatoda jurnal qaytaradi. */
        suspend fun run(args: List<String>, onTimeUs: (Long) -> Unit): Pair<Boolean, String>
        fun probe(path: String): JSONObject?
        /** Burilish burchagi; null — ffprobe javobidan olinadi. */
        fun rotation(path: String): Int? = null
    }

    var engine: Engine = Kit

    object Kit : Engine {
        override suspend fun run(args: List<String>, onTimeUs: (Long) -> Unit): Pair<Boolean, String> =
            suspendCancellableCoroutine { c ->
                val s = FFmpegKit.executeWithArgumentsAsync(args.toTypedArray(), { ss ->
                    val ok = ReturnCode.isSuccess(ss.returnCode)
                    val log = ss.allLogsAsString ?: ""
                    if (c.isActive) c.resume(ok to log)
                }, null, { st -> onTimeUs((st.time * 1000).toLong()) })
                c.invokeOnCancellation { runCatching { FFmpegKit.cancel(s.sessionId) } }
            }

        /** FFprobeKit burilish ma’lumotini bermaydi, tik olingan telefon videolari uchun tizimdan so‘raymiz. */
        override fun rotation(path: String): Int? = runCatching {
            val r = android.media.MediaMetadataRetriever()
            try { r.setDataSource(path); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() } finally { r.release() }
        }.getOrNull()

        override fun probe(path: String): JSONObject? = runCatching { FFprobeKit.getMediaInformation(path).mediaInformation?.allProperties }.getOrNull()
    }

    suspend fun run(args: List<String>, totalUs: Long = 0, onP: (Float) -> Unit = {}): String {
        val (ok, log) = engine.run(args) { if (totalUs > 0) onP((it.toFloat() / totalUs).coerceIn(0f, 1f)) }
        kotlinx.coroutines.currentCoroutineContext().let { if (it[kotlinx.coroutines.Job]?.isActive == false) throw CancellationException() }
        if (!ok) throw FfError(tail(log), log)
        return log
    }

    fun tail(log: String, k: Int = 6) = log.lines().filter { it.isNotBlank() }.takeLast(k).joinToString("\n")

    fun probe(path: String): MediaInfo? {
        val j = engine.probe(path) ?: return null
        val fmt = j.optJSONObject("format")
        val st = j.optJSONArray("streams") ?: return null
        var w = 0; var h = 0; var v = false; var a = false; var hdr = false; var codec = ""; var fps = 0.0
        var dur = ((fmt?.optString("duration")?.toDoubleOrNull() ?: 0.0) * 1e6).toLong()
        for (i in 0 until st.length()) {
            val s = st.optJSONObject(i) ?: continue
            when (s.optString("codec_type")) {
                "audio" -> a = true
                "video" -> if (!v && s.optJSONObject("disposition")?.optInt("attached_pic") != 1) {
                    v = true; w = s.optInt("width"); h = s.optInt("height"); codec = s.optString("codec_name")
                    hdr = s.optString("color_transfer") in setOf("smpte2084", "arib-std-b67")
                    fps = s.optString("avg_frame_rate").split("/").let { p -> (p.getOrNull(0)?.toDoubleOrNull() ?: 0.0) / max(1.0, p.getOrNull(1)?.toDoubleOrNull() ?: 1.0) }
                    var rot = s.optJSONObject("tags")?.optString("rotate")?.toDoubleOrNull() ?: 0.0
                    s.optJSONArray("side_data_list")?.let { l -> for (k in 0 until l.length()) l.optJSONObject(k)?.let { if (it.has("rotation")) rot = it.optDouble("rotation") } }
                    engine.rotation(path)?.let { rot = it.toDouble() }
                    if ((abs(rot).roundToInt() % 180) == 90) { val t = w; w = h; h = t }
                    val vd = s.optString("duration").toDoubleOrNull()
                    if (vd != null && vd > 0) dur = if (dur <= 0) (vd * 1e6).toLong() else minOf(dur, (vd * 1e6).toLong())
                }
            }
        }
        return MediaInfo(dur, w, h, v, a, hdr, codec, fps)
    }

    fun atempo(v: Double): String {
        var s = v; val o = ArrayList<String>()
        while (s > 2.0) { o += "atempo=2.0"; s /= 2 }
        while (s < .5) { o += "atempo=0.5"; s /= .5 }
        if (abs(s - 1) > 1e-4) o += "atempo=${n(s, 5)}"
        return o.joinToString(",")
    }

    fun pitch(p: Double) = "asetrate=${(44100 * p).roundToInt()},aresample=44100," + atempo(1 / p)

    /** Ovoz to‘lqini: [n] ta ustun, 0..1. */
    suspend fun peaks(tmp: File, path: String, durUs: Long, n: Int): FloatArray {
        val out = File(tmp, "peaks_${System.nanoTime()}.pcm")
        try {
            val rate = if (durUs <= 0) 4000 else (4_000_000_000_000L / durUs).coerceIn(200, 8000).toInt()
            run(listOf("-y", "-i", path, "-vn", "-ac", "1", "-ar", "8000", "-af", "aresample=$rate", "-f", "s16le", out.path))
            return bins(out.readBytes(), n)
        } catch (e: FfError) { return FloatArray(n) } finally { out.delete() }
    }

    fun bins(b: ByteArray, n: Int): FloatArray {
        val r = FloatArray(n); val c = b.size / 2
        if (c == 0) return r
        for (i in 0 until c) {
            val v = abs(((b[i * 2 + 1].toInt() shl 8) or (b[i * 2].toInt() and 255)).toShort().toInt()) / 32768f
            val k = ((i.toLong() * n) / c).toInt().coerceIn(0, n - 1)
            if (v > r[k]) r[k] = v
        }
        val m = max(1e-4f, r.max())
        for (i in r.indices) r[i] /= m
        return r
    }
}
