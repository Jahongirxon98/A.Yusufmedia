package uz.ayusuf.media.core

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

class Recorder(private val ctx: Context) {
    private var r: MediaRecorder? = null; private var f: File? = null; private var t0 = 0L
    val active get() = r != null
    val elapsedUs get() = if (r == null) 0 else (SystemClock.elapsedRealtime() - t0) * 1000
    fun level() = runCatching { (r?.maxAmplitude ?: 0) / 32768f }.getOrDefault(0f)

    @SuppressLint("MissingPermission")
    fun start(d: File) {
        val o = File(d, "${System.nanoTime()}_yozuv.m4a")
        @Suppress("DEPRECATION") val m = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
        try {
            m.setAudioSource(MediaRecorder.AudioSource.MIC); m.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); m.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            m.setAudioEncodingBitRate(160_000); m.setAudioSamplingRate(44100); m.setOutputFile(o.path); m.prepare(); m.start()
        } catch (e: Exception) { m.release(); o.delete(); throw FfError(tr("Mikrofonni ishga tushirib bo‘lmadi. Boshqa ilova band qilgan bo‘lishi mumkin.", "Не удалось включить микрофон. Возможно, он занят другим приложением.")) }
        r = m; f = o; t0 = SystemClock.elapsedRealtime()
    }

    fun stop(at: Long): AudioTrack? {
        val m = r ?: return null; r = null; val o = f!!
        val ok = runCatching { m.stop() }.isSuccess; m.release()
        val i = if (ok) Ff.probe(o.path) else null
        if (i == null || i.durUs < 200_000) { o.delete(); return null }
        return AudioTrack(path = o.path, name = tr("Ovoz yozuvi", "Запись голоса"), srcDurUs = i.durUs, startUs = at, voice = true)
    }
}
