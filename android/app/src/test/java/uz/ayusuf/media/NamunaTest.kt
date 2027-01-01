package uz.ayusuf.media

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.ayusuf.media.core.*
import uz.ayusuf.media.gl.Gl
import java.io.File
import java.io.FileOutputStream

/** Shablon namunalari uchun kadr tavsiflari (ANIM_DIR berilganda). tools/namuna_chiz.py ularni shaderlar bilan chizib webp qiladi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NamunaTest {
    private fun f(a: FloatArray) = JSONArray(a.map { it.toDouble() })
    private fun layer(l: Gl.L, us: Long) = JSONObject().put("t", us).put("x", f(l.x)).put("f", f(l.f)).put("s", f(l.s)).put("m", f(l.m)).put("o", f(l.o))

    @Test fun yoz() {
        val dir = System.getenv("ANIM_DIR")?.let(::File); assumeTrue(dir != null); val only = System.getenv("ANIM_ONLY")?.split(",") ?: emptyList()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Render.init(ctx); Ff.engine = HostFf("/home/claude/tools/ff/bin"); Templates.load(ctx); Music.load(ctx); val W = 270; val H = 480; val n = (System.getenv("ANIM_N") ?: "42").toInt(); val step = 100_000L
        val c0 = Clip(path = "/namuna.mp4", srcDurUs = 35 * US, width = 854, height = 480, hasAudio = false); val tmp = File("/tmp/ish").apply { mkdirs() }
        val fr = kotlinx.coroutines.runBlocking { Analyzer.analyze(tmp, c0.copy(path = File("../../shared/kesma/namuna.mp4").absolutePath)) }
        for ((no, r) in Templates.all.withIndex()) {
            // Har bir kartada boshqa sahna ko‘rinsin
            val off = if (r.kesma.isEmpty()) 0L else no * 5_300_000L % c0.srcDurUs; val md = listOf(Kesma.Media(c0, fr.mapIndexed { i, x -> Analyzer.Frame((x.t - off + c0.srcDurUs) % c0.srcDurUs, x.luma, x.sharp, x.diff, x.sig, x.fx).also { it.score = x.score * .3f + uz.ayusuf.media.gl.Bezak.rnd(no * 17.0 + i).toFloat() } }.sortedBy { it.t }))
            if (only.isNotEmpty() && r.id !in only) continue
            val p = if (r.kesma.isNotEmpty()) Kesma.build(null, "t", "t", md, Kesma.Pick(listOf(r.id))) else { val q = minOf(r.assets, 10); Templates.build(null, "t", "t", List(q) { i -> c0.copy(id = newId(), inUs = (c0.srcDurUs - 4 * US) * ((i * 3 + no) % q) / q) }, r) }
            val d = File(dir, r.id).apply { deleteRecursively(); mkdirs() }; val ov = Overlay(p, p.layers, W, H); val o = StringBuilder()
            for (i in 0 until n) { val t = i * step; val s = Scene.at(p, t, W, H, false)!!; val g = s.frame
                val j = JSONObject().put("a", layer(g.a, (s.a.srcUs + off) % c0.srcDurUs)).put("tr", g.tr).put("lay", g.lay).put("win", g.win).put("pr", g.pr.toDouble()).put("time", g.time.toDouble()).put("tilt", g.tilt.toDouble()).put("r", f(g.r)).put("bg", f(g.bg)).put("bgc", f(g.bgc)).put("toneS", f(g.toneS)).put("toneH", f(g.toneH)).put("cm", f(g.cm)).put("fx", JSONObject(g.fx.mapValues { it.value.toDouble() }))
                s.b?.let { j.put("b", layer(it.l, (it.srcUs + off) % c0.srcDurUs)) }; ov.draw(t)?.let { b -> FileOutputStream(File(d, "%02d.png".format(i))).use { b.compress(Bitmap.CompressFormat.PNG, 10, it) }; j.put("ov", "%02d.png".format(i)) }; o.append(j.toString()).append('\n') }
            ov.release(); File(d, "kadrlar.jsonl").writeText(o.toString())
        }
    }
}
