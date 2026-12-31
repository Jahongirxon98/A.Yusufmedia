package uz.ayusuf.media.core

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/** Vaqt chizig‘idagi kadr rasmlari va ovoz to‘lqinlari. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(40 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    private val peaks = LruCache<String, FloatArray>(60)
    private val m = Mutex(); private val pm = Mutex()
    private var openPath = ""; private var open: MediaMetadataRetriever? = null
    private fun key(p: String, t: Long, h: Int) = "$p@${t / 250_000}@$h"

    fun peek(path: String, photo: Boolean, t: Long, h: Int = 160): Bitmap? = cache.get(key(path, if (photo) 0 else t, h))

    suspend fun get(path: String, photo: Boolean, t: Long, h: Int = 160): Bitmap? {
        val k = key(path, if (photo) 0 else t, h); cache.get(k)?.let { return it }
        return withContext(Dispatchers.IO) { m.withLock {
            cache.get(k) ?: (if (photo) Render.image(path, 480) else runCatching { shot(Store.previewPath(path), t, h) }.getOrNull())?.also { cache.put(k, it) }
        } }
    }

    private fun shot(path: String, t: Long, h: Int): Bitmap? {
        if (openPath != path) { runCatching { open?.release() }; open = MediaMetadataRetriever().apply { setDataSource(path) }; openPath = path }
        return scaled(open!!, t, h)
    }

    private fun scaled(r: MediaMetadataRetriever, t: Long, h: Int, exact: Boolean = false): Bitmap? {
        var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 16; var hh = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 9
        if ((r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0) % 180 != 0) { val x = w; w = hh; hh = x }
        val op = if (exact) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        return r.getScaledFrameAtTime(t, op, max(2, w * h / max(1, hh)), max(2, h)) ?: r.getFrameAtTime(t, op)
    }

    fun frame(path: String, t: Long, h: Int, exact: Boolean = false): Bitmap? = runCatching {
        val r = MediaMetadataRetriever(); try { r.setDataSource(path); scaled(r, t, h, exact) } finally { r.release() }
    }.getOrNull()

    /** 1 soniyaga 20 ustun. */
    suspend fun wave(tmp: java.io.File, path: String, durUs: Long): FloatArray {
        peaks.get(path)?.let { return it }
        return pm.withLock { peaks.get(path) ?: Ff.peaks(tmp, path, durUs, min(12000, max(20, (durUs / 50_000).toInt()))).also { peaks.put(path, it) } }
    }
    fun peekWave(path: String): FloatArray? = peaks.get(path)

    fun release() { runCatching { open?.release() }; open = null; openPath = "" }
}
