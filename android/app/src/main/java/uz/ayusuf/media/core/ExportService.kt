package uz.ayusuf.media.core

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.net.Uri
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import uz.ayusuf.media.MainActivity
import uz.ayusuf.media.R
import java.io.File

/** Eksport ilova fonga o‘tganda ham davom etishi uchun oddiy foreground xizmat. Ishning o‘zi [ExportJob] da. */
class ExportService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val m = getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("eksport", tr("Eksport", "Экспорт"), NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(this, "eksport").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(tr("Video tayyorlanmoqda", "Видео готовится"))
            .setOngoing(true).setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        runCatching { startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
        if (!ExportJob.running) stopSelf()
        return START_NOT_STICKY
    }
}

/** Eksport oqimi: tekshiruv → kodlash → galereyaga ko‘chirish. Xatoda loyiha o‘zgarmaydi, "Qayta urinish" ishlaydi. */
object ExportJob {
    sealed interface State {
        data object Idle : State
        data class Run(val p: Float, val leftSec: Int) : State
        data class Done(val uri: Uri?, val file: File, val name: String, val fmt: String, val bytes: Long, val tookMs: Long) : State
        data class SaveFailed(val file: File, val name: String, val fmt: String, val msg: String) : State
        data class Fail(val msg: String) : State
    }
    var state by mutableStateOf<State>(State.Idle); private set
    val running get() = state is State.Run
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default); private var job: Job? = null

    /** Rejim mos kelmasa sababini qaytaradi; sifat yashirincha tushirilmaydi. */
    fun problem(c: Context, p: Project, o: ExportOpts): String? {
        if (p.clips.isEmpty()) return tr("Loyihada video yoki rasm yo‘q", "В проекте нет видео или фото")
        val need = estimate(p, o) * 5 / 2 + 60_000_000; val have = Store.free(c.filesDir)
        if (have < need) return tr("Bo‘sh joy yetmaydi: ${need / 1048576} MB kerak, ${have / 1048576} MB bor", "Не хватает места: нужно ${need / 1048576} МБ, есть ${have / 1048576} МБ")
        if (o.format == "mp4" && o.short >= 1440) {
            val (w, h) = p.size(o.short); val f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply { setInteger(MediaFormat.KEY_FRAME_RATE, o.fps) }
            if (MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(f) == null) return tr("Bu telefon ${o.short}p ${o.fps} kadr/s videoni ocha olmaydi. Kichikroq o‘lcham yoki 30 kadr/s tanlang.", "Этот телефон не воспроизводит ${o.short}p ${o.fps} к/с. Выберите меньший размер или 30 к/с.")
            val am = c.getSystemService(ActivityManager::class.java); val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            if (o.short >= 2160 && mi.totalMem < 5_500_000_000L) return tr("2160p uchun kamida 6 GB operativ xotira kerak. 1080p tanlang.", "Для 2160p нужно минимум 6 ГБ памяти. Выберите 1080p.")
        }
        return null
    }

    fun estimate(p: Project, o: ExportOpts): Long {
        val (w, h) = p.size(o.short); val s = p.totalUs / 1e6
        return when (o.format) { "mp3" -> (s * 24_000).toLong(); "gif" -> (s * 1_400_000).toLong()
            else -> (s * (w.toDouble() * h * o.fps * when (o.quality) { 0 -> .055; 1 -> .1; else -> .18 } / 8 * (if (o.fps > 30) .7 else 1.0) + 24_000)).toLong() }
    }

    fun start(c: Context, p: Project, o: ExportOpts) {
        if (running) return; val app = c.applicationContext
        state = State.Run(0f, -1); runCatching { app.startForegroundService(Intent(app, ExportService::class.java)) }
        job = scope.launch {
            val t0 = System.currentTimeMillis(); val d = File(app.cacheDir, "tayyor").apply { deleteRecursively(); mkdirs() }
            val name = Store.cleanName(p.name.ifBlank { "RamzFilmMedia" }) + "_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
            val f = File(d, "$name.${o.format}")
            try {
                Exporter.export(p, if (o.format == "gif") o.copy(fps = 15) else o, Store.tmp(app), f) { q -> val el = (System.currentTimeMillis() - t0) / 1000f; if (isActive) state = State.Run(q, if (q > .03f && el > 2) (el / q * (1 - q)).toInt() else -1) }
                save(app, f, name, o.format, System.currentTimeMillis() - t0)
            } catch (e: CancellationException) { f.delete(); state = State.Idle }
            catch (e: Throwable) {
                f.delete(); val full = Store.free(app.filesDir) < 30_000_000 || (e.message ?: "").contains("No space")
                state = State.Fail(if (full) tr("Telefon xotirasi tugadi. Joy bo‘shatib, qayta urining. Loyihangiz saqlangan.", "Память телефона закончилась. Освободите место и повторите. Проект сохранён.") else (e.message ?: e.javaClass.simpleName))
            } finally { app.stopService(Intent(app, ExportService::class.java)) }
        }
    }

    private suspend fun save(c: Context, f: File, name: String, fmt: String, took: Long) {
        state = try { val u = Store.toGallery(c, f, name, fmt); State.Done(u, f, name, fmt, f.length(), took) }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { State.SaveFailed(f, name, fmt, e.message ?: "") }
    }
    fun retrySave(c: Context) { val s = state as? State.SaveFailed ?: return; scope.launch { save(c.applicationContext, s.file, s.name, s.fmt, 0) } }
    /** Galereyaga yozilmasa, foydalanuvchi tanlagan joyga. */
    fun saveTo(c: Context, u: Uri) { val s = state as? State.SaveFailed ?: return; scope.launch(Dispatchers.IO) {
        state = try { c.contentResolver.openOutputStream(u)!!.use { o -> s.file.inputStream().use { it.copyTo(o) } }; State.Done(u, s.file, s.name, s.fmt, s.file.length(), 0) } catch (e: Throwable) { s.copy(msg = e.message ?: "") } } }
    fun cancel() { job?.cancel(); job = null }
    fun reset() { if (!running) state = State.Idle }
}
