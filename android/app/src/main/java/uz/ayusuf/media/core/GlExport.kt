package uz.ayusuf.media.core

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import uz.ayusuf.media.gl.Dec
import uz.ayusuf.media.gl.Gl
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext
import kotlin.math.min

/** Shablonli loyihaning tasvirini telefonning video chipi bilan yozadi. Har kadr aniq bir marta chiziladi. */
object GlExport {
    /** Telefon tanlangan sifatni yoza olmasa, qaysi sifatda saqlangani. */
    @Volatile var note = ""

    /** [layers] bilan birga faqat tasvir yoziladi, ovoz alohida qo‘shiladi. */
    suspend fun video(p: Project, o: ExportOpts, layers: List<Layer>, frames: Int, out: File, onP: (Float) -> Unit) {
        note = ""; val ex = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        try { withContext(ex) {
            val q = when (o.quality) { 0 -> .10f; 1 -> .17f; else -> .28f }; val s = if (o.format == "gif") min(480, o.short) else o.short
            // Chip rad etsa: avval past oqim, keyin kichikroq o‘lcham, oxirida dasturiy dekoder
            val tries = listOfNotNull(Triple(s, q, false), Triple(s, q * .6f, false), if (s > 1080) Triple(1080, q, false) else null, if (s > 720) Triple(720, q, false) else null, Triple(min(s, 720), q * .8f, true)); var why: Throwable? = null
            for ((short, rate, soft) in tries) try { once(p, p.size(short), o.fps, rate, soft, layers, frames, out, onP); if (short != s) note = tr("Bu telefon ${s}p sifatda yoza olmadi, ${short}p saqlandi.", "Телефон не смог записать ${s}p, сохранено в ${short}p."); return@withContext }
            catch (e: CancellationException) { throw e } catch (e: Throwable) { coroutineContext.ensureActive(); Log.w("RamzFilm", "eksport ${short}p $rate $soft", e); why = e; out.delete() }
            throw FfError(tr("Telefonning video chipi yozishni bajara olmadi. Boshqa ilovalarni yopib, qayta urinib ko‘ring.", "Видеочип телефона не смог выполнить запись. Закройте другие приложения и попробуйте снова."), why?.stackTraceToString() ?: "")
        } } finally { ex.close() }
    }

    private suspend fun once(p: Project, size: Pair<Int, Int>, fps: Int, rate: Float, soft: Boolean, layers: List<Layer>, n: Int, out: File, onP: (Float) -> Unit) {
        val (W, H) = size; var enc: MediaCodec? = null; var mx: MediaMuxer? = null; var gl: Gl? = null; var inp: Surface? = null; var es: EGLSurface? = null; var pool: Dec.Pool? = null; var track = -1; var started = false; val ov = if (layers.isEmpty()) null else Overlay(p, layers, W, H)
        try {
            val f = MediaFormat.createVideoFormat("video/avc", W, H).apply { setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface); setInteger(MediaFormat.KEY_BIT_RATE, (W.toLong() * H * 30 * rate * if (fps > 30) 1.5 else 1.0).toInt()); setInteger(MediaFormat.KEY_FRAME_RATE, fps); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709); setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED); setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO) }
            val ve = MediaCodec.createEncoderByType("video/avc"); enc = ve; ve.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); val su = ve.createInputSurface(); inp = su; ve.start(); val mu = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); mx = mu; val info = MediaCodec.BufferInfo(); var wrote = 0
            fun drain(wait: Long): Boolean { while (true) { val i = ve.dequeueOutputBuffer(info, wait); if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mu.addTrack(ve.outputFormat); mu.start(); started = true; continue }; if (i < 0) return false
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0; if (info.size > 0) { mu.writeSampleData(track, ve.getOutputBuffer(i)!!, info); wrote++ }; ve.releaseOutputBuffer(i, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true } }
            val g = Gl(); gl = g; val sf = g.window(su); es = sf; g.use(sf, W, H); val po = Dec.Pool(g, (min(W, H) * 1.15).toInt(), 2) { Render.image(it, 2160) }; pool = po; po.soft = soft
            for (i in 0 until n) {
                coroutineContext.ensureActive(); val t = i * 1_000_000L / fps; val s = Scene.at(p, t, W, H)!!; val items = listOfNotNull(s.a, s.b); val need = items.map { it.clip.id }.toSet()
                for (l in items) { val m = Scene.src(l.clip, false); if (m.photo) { l.l.tex = po.photo(m, l.mip) ?: error("rasm"); continue }; val us = l.srcUs; var d = po.find(l.clip.id)
                    if (d == null) { d = po.take(l.clip.id, m, need) ?: error("dekoder yetmadi"); d.open(); if (d.shown < 0 || d.shown > us || us - d.shown > 1_200_000) d.seek(us) }
                    // Dekoder jim qolsa (kadr bermasa yoki orqada qolsa) qaytadan ochiladi: qotib qolgan tasvir yozilmaydi
                    if (!d.to(us, 2500) && (d.shown < 0 || us - d.shown > 200_000)) { Log.w("RamzFilm", "dekoder jim: kadr $i kerak=$us ${d.state()}"); var ok = false; for (k in 0..1) { if (ok) break; d.reset(k == 1); d.seek(us); ok = d.to(us, 6000) && d.shown >= 0; if (ok && k == 1) po.soft = true }; if (!ok) error("kadr o‘qilmadi") }
                    if (l.mip || d.tex.mip) g.mip(d.tex, l.mip); l.l.tex = d.tex }
                g.draw(s.frame, ov?.draw(t), 0, W, H); EGLExt.eglPresentationTimeANDROID(g.dpy, sf, i * 1_000_000_000L / fps); drain(0); if (!g.swap()) error("swap")
                if (i % 5 == 0) onP((i + 1f) / n)
            }
            ve.signalEndOfInputStream(); var end = SystemClock.uptimeMillis() + 15_000; var seen = wrote; while (!drain(10_000)) { if (wrote != seen) { seen = wrote; end = SystemClock.uptimeMillis() + 15_000 }; if (SystemClock.uptimeMillis() > end) error("kodlovchi javob bermadi") }
            check(wrote >= n - 1) { "kadr kam: $wrote/$n" }; mu.stop(); started = false; onP(1f)
        } finally {
            ov?.release(); runCatching { pool?.clear() }; runCatching { es?.let { gl?.drop(it) }; gl?.release() }; runCatching { enc?.stop() }; runCatching { enc?.release() }; runCatching { inp?.release() }; if (started) runCatching { mx?.stop() }; runCatching { mx?.release() }
        }
    }
}
