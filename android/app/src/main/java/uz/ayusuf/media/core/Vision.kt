package uz.ayusuf.media.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Qurilmadagi sun’iy intellekt: odam fonini ajratish va yuzni xiralash. Internet kerak emas. */
object Vision {
    class Bg(val id: String, uz: String, ru: String, val color: Int) { val name = Tx(uz, ru) }
    val backgrounds = listOf(Bg("blur", "Xira", "Размытый", 0xFF64748B.toInt()), Bg("black", "Qora", "Чёрный", 0xFF000000.toInt()), Bg("white", "Oq", "Белый", -1),
        Bg("green", "Yashil", "Зелёный", 0xFF00FF00.toInt()), Bg("blue", "Ko‘k", "Синий", 0xFF0000FF.toInt()), Bg("image", "Rasm", "Фото", 0xFF8B5CF6.toInt()))

    private suspend fun frames(k: Clip, d: File, w: Int, h: Int, fps: Int, len: Long, p: (Float) -> Unit): List<File> {
        val need = len / 1_000_000 * fps * 20_000 + 60_000_000
        if (Store.free(d) < need) throw FfError(tr("Telefonda joy yetarli emas: ${need / 1048576} MB kerak", "Недостаточно места: нужно ${need / 1048576} МБ"))
        Ff.run(listOf("-y", "-ss", sec(k.inUs), "-t", sec(len), "-i", k.path, "-vf", "fps=$fps,scale=$w:$h", "-q:v", "4", File(d, "f_%05d.jpg").path), len, p)
        return d.listFiles { f -> f.name.startsWith("f_") }!!.sortedBy { it.name }
    }

    suspend fun background(tmp: File, out: File, k: Clip, bg: Bg, image: String?, p: OnP): Clip = withContext(Dispatchers.IO) {
        if (k.isPhoto) throw FfError(tr("Bu amal faqat video uchun", "Это действие только для видео"))
        val d = File(tmp, "fon_${System.nanoTime()}").apply { mkdirs() }
        val seg = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.STREAM_MODE).build())
        try {
            val len = k.outUs - k.inUs; val fps = 15; val mw = 256; val mh = max(2, (mw.toFloat() * k.height / k.width / 2).roundToInt() * 2)
            val fs = frames(k, d, mw, mh, fps, len) { p(it * .15f, tr("Kadrlar olinmoqda", "Извлекаем кадры")) }
            val raw = File(d, "niqob.gray"); var prev: ByteArray? = null
            BufferedOutputStream(FileOutputStream(raw), 1 shl 20).use { o ->
                fs.forEachIndexed { i, f ->
                    coroutineContext.ensureActive()
                    val b = BitmapFactory.decodeFile(f.path); val m = Tasks.await(seg.process(InputImage.fromBitmap(b, 0)), 30, TimeUnit.SECONDS)
                    val w = m.width; val h = m.height; val fb = m.buffer.apply { rewind() }.asFloatBuffer(); val a = ByteArray(mw * mh)
                    for (y in 0 until mh) for (x in 0 until mw) {
                        var v = ((fb.get((y * h / mh) * w + x * w / mw) - .3f) / .4f).coerceIn(0f, 1f) * 255f
                        prev?.let { q -> v = v * .7f + (q[y * mw + x].toInt() and 255) * .3f } // titramaslik uchun oldingi kadr bilan silliqlash
                        a[y * mw + x] = v.roundToInt().toByte()
                    }
                    b.recycle(); o.write(a); prev = a; f.delete()
                    if (i % 5 == 0) p(.15f + .55f * i / fs.size, tr("Odam ajratilmoqda ${i + 1}/${fs.size}", "Выделяем человека ${i + 1}/${fs.size}"))
                }
            }
            val W = k.width / 2 * 2; val H = k.height / 2 * 2; val a = arrayListOf("-y", "-ss", sec(k.inUs), "-t", sec(len), "-i", k.path, "-f", "rawvideo", "-pix_fmt", "gray", "-video_size", "${mw}x$mh", "-framerate", "$fps", "-i", raw.path)
            val v = "[0:v]${if (k.hdr) Exporter.HDR + "," else ""}fps=30,scale=$W:$H,setsar=1"; val g = ArrayList<String>()
            when {
                bg.id == "blur" -> { g += "$v,split[s0][s1]"; g += "[s1]scale=${W / 8 * 2}:${H / 8 * 2},boxblur=10:2,scale=$W:$H,setsar=1[bg]" }
                bg.id == "image" && image != null -> { a += listOf("-loop", "1", "-framerate", "30", "-i", image); g += "$v[s0]"; g += "[2:v]scale=$W:$H:force_original_aspect_ratio=increase,crop=$W:$H,setsar=1[bg]" }
                else -> { g += "$v[s0]"; g += "color=c=${Exporter.hex(bg.color)}:s=${W}x$H:r=30:d=${sec(len)}[bg]" }
            }
            g += "[1:v]fps=30,scale=$W:$H:flags=bicubic,format=gray,gblur=sigma=2,tpad=stop_mode=clone:stop_duration=1[m]"; g += "[s0]format=rgba[s2]"; g += "[s2][m]alphamerge[fg]"; g += "[bg][fg]overlay=shortest=1:format=auto,format=yuv420p[v]"
            val o = File(out, "${System.nanoTime()}_fonsiz.mp4")
            Ff.run(a + listOf("-filter_complex", g.joinToString(";"), "-map", "[v]", "-map", "0:a?") + Proc.enc + listOf("-t", sec(len), o.path), len) { p(.7f + it * .3f, tr("Video yig‘ilmoqda", "Собираем видео")) }
            Proc.bakeKeepingLook(k, o)
        } finally { seg.close(); d.deleteRecursively() }
    }

    suspend fun faceBlur(tmp: File, out: File, k: Clip, mosaic: Boolean, p: OnP): Clip = withContext(Dispatchers.IO) {
        if (k.isPhoto) throw FfError(tr("Bu amal faqat video uchun", "Это действие только для видео"))
        val d = File(tmp, "yuz_${System.nanoTime()}").apply { mkdirs() }
        val det = FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setMinFaceSize(.06f).build())
        try {
            val len = k.outUs - k.inUs; val fps = 10; val w = 480; val h = max(2, (w.toFloat() * k.height / k.width / 2).roundToInt() * 2)
            val fs = frames(k, d, w, h, fps, len) { p(it * .15f, tr("Kadrlar olinmoqda", "Извлекаем кадры")) }
            val boxes = fs.mapIndexed { i, f ->
                coroutineContext.ensureActive(); if (i % 5 == 0) p(.15f + .5f * i / fs.size, tr("Yuzlar qidirilmoqda ${i + 1}/${fs.size}", "Ищем лица ${i + 1}/${fs.size}"))
                val b = BitmapFactory.decodeFile(f.path); val r = Tasks.await(det.process(InputImage.fromBitmap(b, 0)), 30, TimeUnit.SECONDS).map { RectF(it.boundingBox) }; b.recycle(); f.delete(); r
            }
            if (boxes.all { it.isEmpty() }) throw FfError(tr("Videoda yuz topilmadi", "Лица не найдены"))
            val raw = File(d, "niqob.gray"); val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bm); val pt = Paint(1).apply { color = -1 }; val px = IntArray(w * h)
            BufferedOutputStream(FileOutputStream(raw), 1 shl 20).use { o ->
                for (i in boxes.indices) {
                    c.drawColor(0xFF000000.toInt())
                    // Yuz bir-ikki kadrda topilmasa ham ochilib qolmasligi uchun qo‘shni kadrlar ham yopiladi.
                    for (j in max(0, i - 3)..minOf(boxes.lastIndex, i + 3)) for (r in boxes[j]) { val q = RectF(r); q.inset(-r.width() * .18f, -r.height() * .22f); c.drawOval(q, pt) }
                    bm.getPixels(px, 0, w, 0, 0, w, h); o.write(ByteArray(px.size) { (px[it] and 255).toByte() })
                }
            }
            val W = k.width / 2 * 2; val H = k.height / 2 * 2
            val blur = if (mosaic) "scale=trunc(iw/28/2)*2:trunc(ih/28/2)*2,scale=$W:$H:flags=neighbor" else "scale=${W / 8 * 2}:${H / 8 * 2},boxblur=9:3,scale=$W:$H"
            val g = listOf("[0:v]${if (k.hdr) Exporter.HDR + "," else ""}fps=30,scale=$W:$H,setsar=1,split[a][b]", "[b]$blur,setsar=1,format=rgba[bl]", "[1:v]fps=30,scale=$W:$H,format=gray,gblur=sigma=4,tpad=stop_mode=clone:stop_duration=1[m]", "[bl][m]alphamerge[blm]", "[a][blm]overlay=shortest=1,format=yuv420p[v]")
            val o = File(out, "${System.nanoTime()}_yuzsiz.mp4")
            Ff.run(listOf("-y", "-ss", sec(k.inUs), "-t", sec(len), "-i", k.path, "-f", "rawvideo", "-pix_fmt", "gray", "-video_size", "${w}x$h", "-framerate", "$fps", "-i", raw.path, "-filter_complex", g.joinToString(";"), "-map", "[v]", "-map", "0:a?") + Proc.enc + listOf("-t", sec(len), o.path), len) { p(.65f + it * .35f, tr("Video yig‘ilmoqda", "Собираем видео")) }
            Proc.bakeKeepingLook(k, o)
        } finally { det.close(); d.deleteRecursively() }
    }
}
