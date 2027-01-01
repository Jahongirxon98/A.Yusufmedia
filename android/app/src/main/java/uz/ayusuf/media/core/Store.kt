package uz.ayusuf.media.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max

class ImportError(message: String) : Exception(message)

/** Loyihalar telefon ichida saqlanadi: filesDir/projects/<id>/{project.json, media/}. Asl fayllar o‘zgartirilmaydi. */
object Store {
    const val FOLDER = "RamzFilmMedia"
    private val lock = Any()

    fun root(c: Context) = File(c.filesDir, "projects").apply { mkdirs() }
    fun dir(c: Context, id: String) = File(root(c), id).apply { mkdirs() }
    fun media(c: Context, id: String) = File(dir(c, id), "media").apply { mkdirs() }
    fun tmp(c: Context) = File(c.cacheDir, "ish").apply { mkdirs() }
    fun coverFile(c: Context, id: String) = File(File(root(c), id), "muqova.jpg")

    /** Avval vaqtinchalik faylga yoziladi va diskka tushiriladi, keyin eskisi almashtiriladi. Oldingi nusxa .bak bo‘lib qoladi. */
    fun save(c: Context, p: Project) = saveTo(dir(c, p.id), p)
    fun saveTo(d: File, p: Project) = synchronized(lock) {
        val f = File(d, "project.json"); val t = File(d, "project.json.tmp"); val b = File(d, "project.json.bak")
        FileOutputStream(t).use { it.write(p.toJson().toString().toByteArray()); it.fd.sync() }
        Project.of(JSONObject(t.readText())) // yozilgan nusxa o‘qilishini tekshirish
        if (f.exists()) f.copyTo(b, true)
        if (!t.renameTo(f)) { t.copyTo(f, true); t.delete() }
    }

    fun load(c: Context, id: String): Project? = loadFrom(File(root(c), id))
    fun loadFrom(d: File): Project? {
        for (n in listOf("project.json", "project.json.bak")) {
            val f = File(d, n); if (!f.exists()) continue
            runCatching { return Project.of(JSONObject(f.readText())) }
        }
        return null
    }

    fun list(c: Context): List<Project> = (root(c).listFiles() ?: emptyArray()).filter { it.isDirectory }.mapNotNull { loadFrom(it) }
        .filter { it.clips.isNotEmpty() || it.layers.isNotEmpty() || it.audios.isNotEmpty() }.sortedByDescending { it.updated }

    fun delete(c: Context, id: String) { File(root(c), id).deleteRecursively() }

    fun duplicate(c: Context, p: Project): Project {
        val id = newId(); val a = dir(c, p.id); val b = dir(c, id)
        a.copyRecursively(b, true)
        val fix = { s: String -> if (s.startsWith(a.path)) b.path + s.removePrefix(a.path) else s }
        val r = p.copy(id = id, name = p.name + tr(" (nusxa)", " (копия)"), created = System.currentTimeMillis(), updated = System.currentTimeMillis(),
            clips = p.clips.map { it.copy(path = fix(it.path), origPath = fix(it.origPath)) }, layers = p.layers.map { it.copy(path = fix(it.path)) }, audios = p.audios.map { it.copy(path = fix(it.path)) })
        save(c, r); return r
    }

    fun clean(c: Context) {
        runCatching { tmp(c).deleteRecursively() }
        // Hech qaysi loyihaga tegishli bo‘lmagan bo‘sh papkalar
        runCatching { root(c).listFiles()?.filter { it.isDirectory && !File(it, "project.json").exists() && System.currentTimeMillis() - it.lastModified() > 86_400_000 }?.forEach { it.deleteRecursively() } }
    }

    /** Loyihada ishlatilmayotgan nusxalarni o‘chiradi (bekor qilish tarixi yopilgandan keyin chaqiriladi). */
    fun prune(c: Context, p: Project) {
        val use = p.files(); media(c, p.id).listFiles()?.forEach { if (it.path !in use && !it.name.startsWith("kichik_")) it.delete() }
        media(c, p.id).listFiles()?.filter { it.name.startsWith("kichik_") }?.forEach { k -> if (use.none { proxyFor(it) == k }) k.delete() }
    }

    fun free(f: File): Long = runCatching { StatFs(f.path).availableBytes }.getOrDefault(Long.MAX_VALUE)

    fun nameOf(c: Context, u: Uri): String {
        if (u.scheme == "file") return u.lastPathSegment ?: "fayl"
        return runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: u.lastPathSegment ?: "fayl"
    }
    fun cleanName(s: String) = s.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_").trim().takeLast(60).ifEmpty { "fayl" }

    private fun copyIn(c: Context, u: Uri, d: File): File {
        val name = nameOf(c, u)
        val size = runCatching { c.contentResolver.openAssetFileDescriptor(u, "r")?.use { it.length } }.getOrNull() ?: 0L
        if (size > 0 && free(d) < size + 50_000_000) throw ImportError(tr("«$name»: telefonda bo‘sh joy yetmaydi", "«$name»: не хватает места на телефоне"))
        val f = File(d, "${System.nanoTime()}_${cleanName(name)}")
        try {
            val i = (if (u.scheme == "file") File(u.path!!).inputStream() else c.contentResolver.openInputStream(u)) ?: throw IOException()
            i.use { a -> FileOutputStream(f).use { a.copyTo(it, 512 * 1024) } }
        } catch (e: Exception) { f.delete(); throw ImportError(tr("«$name» faylini o‘qib bo‘lmadi. Boshqa fayl tanlang.", "Не удалось прочитать «$name». Выберите другой файл.")) }
        return f
    }

    private fun isImage(c: Context, u: Uri, name: String): Boolean {
        val m = runCatching { c.contentResolver.getType(u) }.getOrNull() ?: ""
        return m.startsWith("image/") || (!m.startsWith("video/") && name.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "heic", "heif", "webp", "bmp"))
    }

    /** Rasm to‘g‘ri burilgan JPEG/PNG nusxaga aylantiriladi. HEIC ham shu yerda o‘qiladi. */
    private fun photo(c: Context, u: Uri, d: File, alpha: Boolean, maxSide: Int): Triple<File, Int, Int> {
        val name = nameOf(c, u)
        try {
            val src = if (u.scheme == "file") ImageDecoder.createSource(File(u.path!!)) else ImageDecoder.createSource(c.contentResolver, u)
            var b = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val m = max(info.size.width, info.size.height); if (m > maxSide) { val k = maxSide.toFloat() / m; dec.setTargetSize(max(2, (info.size.width * k).toInt()), max(2, (info.size.height * k).toInt())) }
            }
            val w = max(2, b.width / 2 * 2); val h = max(2, b.height / 2 * 2)
            if (!alpha || w != b.width || h != b.height) {
                val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(o); if (!alpha) cv.drawColor(0xFF000000.toInt()); cv.drawBitmap(b, 0f, 0f, null); b.recycle(); b = o
            }
            val f = File(d, "${System.nanoTime()}_${cleanName(name).substringBeforeLast('.')}" + if (alpha) ".png" else ".jpg")
            FileOutputStream(f).use { b.compress(if (alpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 94, it) }
            b.recycle(); return Triple(f, w, h)
        } catch (e: Exception) { throw ImportError(tr("«$name» rasmini ochib bo‘lmadi. JPEG yoki PNG ko‘rinishida saqlab, qayta qo‘shing.", "Не удалось открыть «$name». Сохраните как JPEG или PNG и добавьте снова.")) }
    }

    suspend fun importVisual(c: Context, pid: String, u: Uri): Clip = withContext(Dispatchers.IO) {
        val d = media(c, pid); val name = nameOf(c, u)
        if (isImage(c, u, name)) { val (f, w, h) = photo(c, u, d, false, 2560); Clip(path = f.path, name = name, isPhoto = true, srcDurUs = PHOTO_MAX_US, outUs = 3 * US, hasAudio = false, width = w, height = h) }
        else { val f = copyIn(c, u, d); clipOf(f, name) }
    }

    fun clipOf(f: File, name: String): Clip {
        val i = Ff.probe(f.path)
        if (i == null || !i.hasVideo || i.durUs < 100_000 || i.width <= 0) {
            f.delete(); throw ImportError(tr("«$name» formati qo‘llanmaydi. MP4 yoki MOV video tanlang.", "Формат «$name» не поддерживается. Выберите видео MP4 или MOV."))
        }
        return Clip(path = f.path, name = name, srcDurUs = i.durUs, hasAudio = i.hasAudio, width = i.width, height = i.height, hdr = i.hdr)
    }

    fun photoClip(f: File, name: String, dur: Long): Clip {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        return Clip(path = f.path, name = name, isPhoto = true, srcDurUs = PHOTO_MAX_US, outUs = dur, hasAudio = false, width = o.outWidth, height = o.outHeight)
    }

    suspend fun importLayer(c: Context, pid: String, u: Uri): Layer = withContext(Dispatchers.IO) {
        val d = media(c, pid); val name = nameOf(c, u)
        if (isImage(c, u, name)) { val (f, w, h) = photo(c, u, d, true, 1600); Layer(kind = LayerKind.IMAGE, path = f.path, vw = w, vh = h, text = name) }
        else { val k = clipOf(copyIn(c, u, d), name); Layer(kind = LayerKind.VIDEO, path = k.path, vw = k.width, vh = k.height, srcDurUs = k.srcDurUs, hasAudio = k.hasAudio, text = name) }
    }

    suspend fun importAudio(c: Context, pid: String, u: Uri): AudioTrack = withContext(Dispatchers.IO) {
        val name = nameOf(c, u); val f = copyIn(c, u, media(c, pid)); val i = Ff.probe(f.path)
        if (i == null || !i.hasAudio || i.durUs < 50_000) { f.delete(); throw ImportError(tr("«$name» faylida ovoz topilmadi. MP3, M4A yoki WAV tanlang.", "В «$name» нет звука. Выберите MP3, M4A или WAV.")) }
        if (i.hasVideo) { // videodan faqat ovozini olamiz
            val o = File(media(c, pid), "${System.nanoTime()}_ovoz.m4a"); Ff.run(listOf("-y", "-i", f.path, "-vn", "-c:a", "aac", "-b:a", "192k", o.path)); f.delete()
            return@withContext AudioTrack(path = o.path, name = name, srcDurUs = i.durUs, fadeOutUs = 500_000)
        }
        AudioTrack(path = f.path, name = name, srcDurUs = i.durUs, fadeOutUs = 1_000_000)
    }

    fun assetAudio(c: Context, pid: String, asset: String, name: String, dur: Long): AudioTrack {
        val f = File(media(c, pid), "kutubxona_" + asset.replace('/', '_'))
        if (!f.exists()) { val t = File(f.path + ".t"); c.assets.open(asset).use { i -> FileOutputStream(t).use { i.copyTo(it) } }; t.renameTo(f) }
        return AudioTrack(path = f.path, name = name, srcDurUs = dur)
    }

    suspend fun extractAudio(c: Context, pid: String, k: Clip): AudioTrack = withContext(Dispatchers.IO) {
        val o = File(media(c, pid), "${System.nanoTime()}_ajratilgan.m4a"); val t = Ff.atempo(k.speed.toDouble())
        Ff.run(listOf("-y", "-ss", sec(k.inUs), "-t", sec(k.outUs - k.inUs), "-i", k.path, "-vn") + (if (t.isNotEmpty()) listOf("-af", t) else emptyList()) + listOf("-c:a", "aac", "-b:a", "192k", o.path))
        AudioTrack(path = o.path, name = tr("Ovoz: ", "Звук: ") + k.name, srcDurUs = k.durUs, voice = true)
    }

    // ---------- Kichik nusxa (tez ko‘rish uchun; eksport har doim aslidan) ----------
    fun proxyFor(path: String) = File(File(path).parentFile, "kichik_" + File(path).name + ".mp4")
    fun previewPath(path: String): String = proxyFor(path).let { if (it.exists()) it.path else path }
    fun needsProxy(w: Int, h: Int, hdr: Boolean) = minOf(w, h) > 1080 || hdr
    suspend fun makeProxy(path: String, hdr: Boolean) = withContext(Dispatchers.IO) {
        val f = proxyFor(path); if (f.exists()) return@withContext
        val t = File(f.path + ".tmp.mp4")
        try {
            Ff.run(listOf("-y", "-i", path, "-map", "0:v:0", "-map", "0:a:0?", "-vf", if (hdr) Exporter.hdr("'if(gt(iw,ih),-2,720)'", "'if(gt(iw,ih),720,-2)'") else "scale='if(gt(iw,ih),-2,720)':'if(gt(iw,ih),720,-2)',format=yuv420p",
                "-c:v", "libx264", "-preset", "ultrafast", "-crf", "24", "-g", "15", "-c:a", "aac", "-b:a", "128k", t.path)); t.renameTo(f)
        } catch (e: FfError) { /* asl fayl bilan ko‘riladi */ } finally { t.delete() }
    }

    // ---------- Galereya ----------
    private class Target(val uri: Uri, val dir: String, val mime: String)
    private fun target(fmt: String) = when (fmt) {
        "gif" -> Target(MediaStore.Images.Media.getContentUri("external_primary"), Environment.DIRECTORY_PICTURES, "image/gif")
        "mp3" -> Target(MediaStore.Audio.Media.getContentUri("external_primary"), Environment.DIRECTORY_MUSIC, "audio/mpeg")
        else -> Target(MediaStore.Video.Media.getContentUri("external_primary"), Environment.DIRECTORY_MOVIES, "video/mp4")
    }
    fun mime(fmt: String) = target(fmt).mime
    fun place(fmt: String) = target(fmt).dir + "/" + FOLDER

    /** Fayl to‘liq yozilmaguncha IS_PENDING turadi, shuning uchun chala video galereyada ko‘rinmaydi. */
    suspend fun toGallery(c: Context, f: File, name: String, fmt: String): Uri = withContext(Dispatchers.IO) {
        val t = target(fmt); val r = c.contentResolver
        val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.$fmt"); put(MediaStore.MediaColumns.MIME_TYPE, t.mime); put(MediaStore.MediaColumns.RELATIVE_PATH, "${t.dir}/$FOLDER"); put(MediaStore.MediaColumns.IS_PENDING, 1) }
        val u = r.insert(t.uri, v) ?: throw IOException(tr("Galereyaga yozib bo‘lmadi", "Не удалось записать в галерею"))
        try {
            (r.openOutputStream(u) ?: throw IOException("stream")).use { o -> f.inputStream().use { it.copyTo(o, 512 * 1024) } }
            r.update(u, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); u
        } catch (e: Throwable) { runCatching { r.delete(u, null, null) }; throw e }
    }

    fun writeCover(c: Context, p: Project) {
        val k = p.clips.firstOrNull() ?: return
        val b = if (k.isPhoto) Render.image(k.path, 480) else Thumbs.frame(k.path, if (p.coverUs >= 0 && p.coverUs < k.durUs) k.inUs + p.coverUs else k.inUs + 200_000, 480)
        if (b != null) runCatching { FileOutputStream(coverFile(c, p.id)).use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
    }
}
