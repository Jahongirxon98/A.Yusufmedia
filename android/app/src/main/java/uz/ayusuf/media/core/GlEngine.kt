package uz.ayusuf.media.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import uz.ayusuf.media.gl.Dec
import uz.ayusuf.media.gl.Gl
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/** Shablonli loyihani jonli ko‘rsatadi. Chizish alohida oqimda, vaqtni [Preview] beradi. */
class GlEngine(ctx: Context) : TextureView.SurfaceTextureListener {
    val view: View = if (noTexture) View(ctx) else TextureView(ctx).apply { isOpaque = true; surfaceTextureListener = this@GlEngine }
    private val th = HandlerThread("gl", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }; private val h = Handler(th.looper); private val ui = Handler(Looper.getMainLooper()); private val work = Executors.newFixedThreadPool(2)
    private var gl: Gl? = null; private var pool: Dec.Pool? = null; private var win: EGLSurface? = null; private var last: Gl.Tex? = null; private var wanted = HashMap<String, Long>()
    @Volatile private var p: Project? = null; @Volatile private var t = 0L; @Volatile private var live = false; @Volatile private var closed = false
    private var thumb: Gl.Tex? = null; private var ptex: Gl.Tex? = null; private var pbmp: Bitmap? = null
    @Volatile var failed = false; private set

    private fun ready(): Gl? { if (gl == null && !failed && !closed) try { gl = Gl(); pool = Dec.Pool(gl, 720, 3) { Render.image(it, 1600) } } catch (e: Throwable) { Log.e("RamzFilm", "gl", e); failed = true }; return gl }
    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, hh: Int) { h.post { val g = ready() ?: return@post; try { win?.let { g.drop(it) }; win = g.window(Surface(s)); g.use(win, w, hh); draw(true) } catch (e: Exception) { Log.w("RamzFilm", "yuza", e); win = null } } }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, hh: Int) { h.post { val g = gl; val e = win; if (g != null && e != null) { g.W = w; g.H = hh; draw(true) } } }
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { val l = CountDownLatch(1); h.post { win?.let { gl?.drop(it) }; win = null; l.countDown() }; runCatching { l.await(2, TimeUnit.SECONDS) }; return true }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}

    private val job = Runnable { draw(!live) }
    fun show(pr: Project, at: Long, playing: Boolean) { if (closed) return; if (pr === p && at == t && playing == live) return; p = pr; t = at; live = playing; h.removeCallbacks(job); h.post(job) }

    private fun layer(i: Scene.Item, need: Set<String>, wait: Boolean): Gl.Tex? {
        val g = gl!!; val po = pool!!; val c = i.clip; val m = Scene.src(c, true); if (m.photo) return po.photo(m, i.mip) ?: last
        val us = i.srcUs; var d = po.find(c.id); val fresh = d == null
        if (d == null) { d = po.take(c.id, m, need) ?: return last; if (!wait) { prep(d, us); return last } }
        if (d.busy) { if (!wait) return if (d.shown >= 0) d.tex else last; var k = 0; while (d.busy && k++ < 400) SystemClock.sleep(5) }
        try {
            d.open()
            if (wait) { if (fresh || d.shown < 0 && d.held < 0 || d.shown > us + 1000 || us - d.shown > 600_000) d.seek(us); if (!d.to(us, 1500) && !po.soft && (d.shown < 0 || us - d.shown > 400_000)) { po.soft = true; d.reset(true); d.seek(us); d.to(us, 2500) } }
            else { if (d.shown >= 0 && (d.shown > us + 200_000 || us - d.shown > 1_500_000)) { prep(d, us); return d.tex }; d.to(us, 3) }
        } catch (e: Exception) { fail(d, e); return last }
        if (d.shown < 0) return last; if (i.mip || d.tex.mip) g.mip(d.tex, i.mip); last = d.tex; return d.tex
    }
    private fun fail(d: Dec, e: Exception) { Log.w("RamzFilm", "dekoder", e); val po = pool ?: return; po.all.remove(d); if (last === d.tex) last = null; runCatching { d.close() }; po.soft = true }
    private fun prep(d: Dec, us: Long) { d.busy = true; work.execute { try { d.open(); d.prime(us) } catch (e: Exception) { d.err = e }; d.busy = false } }

    private fun draw(wait: Boolean) {
        val g = gl ?: return; val po = pool ?: return; val q = p ?: return; if (win == null || closed) return
        try {
            for (d in ArrayList(po.all)) if (d.err != null && !d.busy) fail(d, d.err!!)
            val s = Scene.at(q, t, g.W, g.H) ?: return; val need = hashSetOf(s.a.clip.id); s.b?.let { need += it.clip.id }
            s.a.l.tex = layer(s.a, need, wait); s.b?.let { it.l.tex = layer(it, need, wait) }
            if (!wait) for (n in q.segs) if (n.startUs > t && n.startUs < t + 1_600_000 && need.size < 3) { val c = n.clip; val m = Scene.src(c, true); if (m.photo) { po.photo(m, !c.fill); continue }; if (po.find(c.id) == null) { val d = po.take(c.id, m, need) ?: break; prep(d, c.inUs) }; need += c.id }
            g.draw(s.frame, null, 0, g.W, g.H); g.swap()
        } catch (e: Exception) { Log.w("RamzFilm", "chizish", e) }
    }

    /** Shablonning kichik rasmi: odamning o‘z kadri shu shablon ko‘rinishida. */
    fun thumb(frame: Bitmap, c: Clip, tpl: Kesma.Tpl, w: Int, hh: Int, out: (Bitmap) -> Unit) { h.post { val g = ready() ?: return@post; if (closed) return@post; try {
        if (pbmp !== frame) { g.del(ptex); ptex = g.tex(); g.up(ptex, frame); pbmp = frame }; if (thumb == null || thumb!!.w != w || thumb!!.h != hh) { g.del(thumb); thumb = g.target(w, hh) }
        val b = one(g, ptex!!, c.copy(width = frame.width, height = frame.height, rotate = 0, flipH = false, flipV = false, cropL = 0f, cropT = 0f, cropR = 1f, cropB = 1f), tpl, thumb!!, 2_400_000); ui.post { out(b) } } catch (e: Exception) { Log.w("RamzFilm", "namuna", e) } } }

    fun release() { if (closed) return; closed = true; h.removeCallbacksAndMessages(null); h.post { runCatching { pool?.clear() }; runCatching { win?.let { gl?.drop(it) }; gl?.release() }; gl = null; pool = null; win = null; work.shutdown(); th.quitSafely() } }

    companion object {
        /** Kompyuterdagi ekran sinovlarida TextureView ishlamaydi. */
        var noTexture = false
        /** Shablon ko‘rinishidagi bitta kadr (rasm yoki tayyor tekstura ustida). */
        fun one(g: Gl, tex: Gl.Tex, c: Clip, tpl: Kesma.Tpl, to: Gl.Tex, t: Long): Bitmap {
            val fx = tpl.cfx.firstOrNull { it != "none" && it != "k_invert" && it != "k_blurin" } ?: "none"
            val k = c.copy(id = "x", isPhoto = true, srcDurUs = PHOTO_MAX_US, inUs = 0, outUs = 10 * US, speed = 1f, tpl = if (tpl.look) tpl.id else "", filter = tpl.filters.firstOrNull() ?: "none", filterAmount = 1f, effect = fx, motion = "none", ramp = "none", fill = true, keys = emptyList(), transition = "none")
            val tx = tpl.tx.take(1).map { Kesma.text(it, 0, 10 * US, .5f).copy(textAnim = "none") }; val p = Project(name = "", clips = listOf(k), layers = tpl.ov.map { Layer(kind = LayerKind.BEZAK, text = it, endUs = 10 * US) } + tx, ratio = if (to.w > to.h) Ratio.R16_9 else Ratio.R9_16)
            val s = Scene.at(p, t, to.w, to.h)!!; s.a.l.tex = tex; val ov = Overlay(p, p.layers, to.w, to.h); g.draw(s.frame, ov.draw(t), to.fb, to.w, to.h); ov.release()
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, to.fb); val b = g.grab(to.w, to.h); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            // FBO pastdan yuqoriga o‘qiladi
            return b
        }
    }
}
