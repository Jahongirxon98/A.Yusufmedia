package uz.ayusuf.media

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.ayusuf.media.core.*
import java.io.File
import java.io.FileOutputStream

/** Kompyuterdagi FFmpeg bilan ishlaydigan dvigatel: telefon bilan bir xil buyruqlar bajariladi. */
class HostFf(private val bin: String) : Ff.Engine {
    companion object { @Volatile var peak = 0L }
    override suspend fun run(args: List<String>, onTimeUs: (Long) -> Unit): Pair<Boolean, String> {
        val p = ProcessBuilder(listOf("$bin/ffmpeg", "-nostdin", "-loglevel", "info") + args).redirectErrorStream(true).start(); val m = Thread { while (p.isAlive) { runCatching { File("/proc/${Process::class.java.getMethod("pid").invoke(p)}/status").readLines().first { it.startsWith("VmRSS") }.filter { it.isDigit() }.toLong() }.onSuccess { peak = maxOf(peak, it / 1024) }; Thread.sleep(40) } }.apply { start() }; val s = p.inputStream.bufferedReader().readText()
        val ok = p.waitFor() == 0; if (!ok) File("/tmp/ff_xato.txt").writeText(args.joinToString(" ") + "\n" + s); return ok to s
    }
    override fun probe(path: String): JSONObject? = runCatching { JSONObject(ProcessBuilder("$bin/ffprobe", "-v", "error", "-print_format", "json", "-show_format", "-show_streams", path).start().inputStream.bufferedReader().readText()) }.getOrNull()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CoreTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val bin = System.getenv("FF_DIR") ?: "/home/claude/tools/ff/bin"; private val fx = File(System.getenv("FX") ?: "/tmp/fx"); private val out = File("/tmp/natija").apply { mkdirs() }
    private val tmp get() = File("/tmp/ish").apply { mkdirs() }

    @Before fun up() { Ff.engine = HostFf(bin); Render.init(ctx); Templates.load(ctx); Music.load(ctx) }

    private fun vid(n: String) = Store.clipOf(File(fx, n), n)
    private fun pic(n: String) = Store.photoClip(File(fx, n), n, 3 * US)
    private fun fake(d: Long, photo: Boolean = false) = Clip(path = "/x/${newId()}", srcDurUs = if (photo) PHOTO_MAX_US else d, isPhoto = photo)
    private fun export(p: Project, name: String, o: ExportOpts = ExportOpts(short = 540)): JSONObject {
        val f = File(out, "$name.${o.format}"); runBlocking { Exporter.export(p, o, tmp, f) {} }
        return JSONObject(ProcessBuilder("$bin/ffprobe", "-v", "error", "-count_frames", "-print_format", "json", "-show_streams", "-show_format", f.path).start().inputStream.bufferedReader().readText())
    }
    private fun st(j: JSONObject, t: String) = j.getJSONArray("streams").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("codec_type") == t } }
    private fun frame(name: String, t: Double, to: String = "${name}_$t") = ProcessBuilder("$bin/ffmpeg", "-y", "-v", "error", "-ss", "$t", "-i", "$out/$name.mp4", "-frames:v", "1", "$out/$to.png").start().waitFor()
    private fun px(name: String, t: Double, x: Float, y: Float): Int { frame(name, t, "px"); val b = android.graphics.BitmapFactory.decodeFile("$out/px.png"); return b.getPixel((x * b.width).toInt(), (y * b.height).toInt()) }

    @Test fun samarqandVaqti() {
        val r = Templates.find("ay-01")!!; val b = Templates.bounds(r.weights, 7, r.durUs)
        assertEquals("fayldagi ulushlar", listOf(2.0, 1.0, 1.0, 1.0, 1.0, 2.0, 2.0), r.weights)
        assertEquals(listOf(90, 45, 45, 45, 45, 90, 90), (0 until 7).map { b[it + 1] - b[it] })
        val p = Templates.build(null, "t", "t", List(7) { fake(20 * US) }, r)
        assertEquals(15 * US, p.totalUs); assertTrue(p.clips.dropLast(1).all { it.transition == "fade" && it.filter == "warm" && it.motion == "zoom_in" })
    }

    @Test fun barchaShablonlar() {
        assertEquals(48, Templates.base.size); assertEquals(8, Templates.base.map { it.category }.toSet().size)
        for (r in Templates.all) for (n in setOf(1, maxOf(1, r.assets / 2), r.assets, r.assets + 5)) {
            val src = List(n) { if (it % 3 == 2) fake(0, true) else fake(60 * US) }
            val p = Templates.build(null, "t", "t", src, r)
            assertEquals("${r.id} n=$n", r.durUs, p.totalUs); assertEquals(Math.round(r.durUs * 30 / 1e6).toInt(), Exporter(p, ExportOpts(), tmp).frames)
            assertTrue(p.clips.all { it.isPhoto || it.outUs <= it.srcDurUs }); assertTrue(r.title.uz.isNotBlank() && r.title.ru.isNotBlank())
            for (c in p.clips) { assertTrue(c.transition, Looks.transitions.any { it.id == c.transition }); assertTrue(c.filter, Looks.filters.any { it.id == c.filter }); assertTrue(Looks.motions.any { it.id == c.motion }); assertTrue(Looks.effects.any { it.id == c.effect }) }
            for ((m, _) in r.memes) assertEquals(m, Memes.find(m).id); if (r.music.isNotEmpty()) assertNotNull(r.music, Music.find(r.music)); if (r.cutSfx.isNotEmpty()) assertTrue(Music.effects.any { it.id == r.cutSfx })
        }
        for (m in Memes.list) assertTrue(m.sfx, Music.effects.any { it.id == m.sfx }); for (m in AutoMontage.moods) assertTrue(m.music.all { Music.find(it) != null })
    }

    @Test fun qisqaManba() {
        val b = Templates.redistribute(Templates.bounds(listOf(1.0), 3, 15 * US), listOf(60, 1000, 1000)); assertEquals(450, b.last()); assertEquals(60, b[1])
        try { Templates.build(null, "t", "t", List(3) { fake(2 * US) }, Templates.find("ay-01")!!); fail() } catch (e: ShortageException) { assertTrue(e.possibleUs in 5_500_000..6_000_000) }
        val p = Templates.build(null, "t", "t", List(3) { fake(2 * US) }, Templates.find("ay-01")!!, 5 * US); assertEquals(5 * US, p.totalUs)
    }

    @Test fun ritmgaSurish() {
        val b = listOf(0L, 2 * US, 5 * US, 15 * US); val r = Beats.snap(b, listOf(100_000, 2_200_000, 4_800_000, 14_900_000)); assertEquals(listOf(0L, 2_200_000, 4_800_000, 15 * US), r); assertEquals(b, Beats.snap(b, emptyList()))
        val q = runBlocking { Beats.detect(tmp, "$fx/ritm.wav") }; assertTrue("${q.size}", q.size in 30..42); assertTrue(q.zipWithNext().count { (x, y) -> y - x in 440_000..560_000 } > q.size * .8)
    }

    @Test fun avtomontajKino() {
        val src = listOf(vid("tik.mp4"), pic("foto1.jpg"), vid("yotiq.mov"), pic("foto2.png"), vid("vfr.mp4")); val m = AutoMontage.moods.first { it.id == "kino" }
        val p = runBlocking { AutoMontage.build(null, tmp, "t", "t", src, AutoMontage.Setup(15, m, noMusic = true)) }
        assertEquals(15 * US, p.totalUs); assertEquals(src.map { it.path }, p.clips.map { it.path }); assertEquals(listOf(2, 3, 4, 3, 3).map { it * US }, p.segs.map { (if (it.index < 4) p.segs[it.index + 1].startUs else it.endUs) - it.startUs })
        val j = export(p, "kino", ExportOpts()); val v = st(j, "video"); val a = st(j, "audio")
        assertEquals("450", v.getString("nb_read_frames")); assertEquals(1080, v.getInt("width")); assertEquals(1920, v.getInt("height")); assertEquals("h264", v.getString("codec_name")); assertEquals("aac", a.getString("codec_name"))
        assertEquals(v.getString("duration").toDouble(), a.getString("duration").toDouble(), 1 / 30.0); listOf(.5, 1.0, 1.9, 2.2, 7.0, 14.9).forEach { frame("kino", it) }
        // qulf va variant
        val q = p.copy(clips = p.clips.mapIndexed { i, c -> c.copy(locked = i == 2) }); val w = runBlocking { AutoMontage.build(null, tmp, "t", "t", src, AutoMontage.Setup(15, m, noMusic = true), 1, q) }
        assertEquals(q.clips[2], w.clips[2]); assertEquals(15 * US, w.totalUs); assertNotEquals(q.clips.map { it.inUs to it.transition }, w.clips.map { it.inUs to it.transition })
        assertEquals(15 * US, AutoMontage.replace(p, 0, vid("yotiq.mov")).totalUs)
    }

    /** Tahlil butun videoni ochmaydi: 4K 60 kadrli klip ham tez tugaydi. */
    @Test fun tahlilTez() { val f = File("/tmp/sp/k.mp4"); org.junit.Assume.assumeTrue(f.exists()); val t0 = System.nanoTime(); val r = runBlocking { Sampler.soft(tmp, f.path, 20 * US) }; val ms = (System.nanoTime() - t0) / 1_000_000; println("4K tahlil: $ms ms, ${r.size} nuqta"); assertTrue("$ms", ms < 9000 && r.size >= 3); assertTrue(r.all { it.b != null && it.t2 - it.t in 100_000..260_000 }) }
    @Test fun nuqtalar() { for (d in listOf(500_000L, 3 * US, 10 * US, 24 * US, 600 * US)) { val p = Sampler.points(d); assertEquals(p.size, p.toSet().size); assertTrue(p.all { it in 0 until d }); assertEquals((d / 1_500_000).toInt().coerceIn(3, 16), p.size) }; assertEquals(listOf(0L to 0f), Analyzer.windows(listOf(Analyzer.Frame(9 * US, 1f, 1f, 0f, IntArray(64))), US, US)) }
    @Test fun tahlilQorongi() { val c = vid("qorongi.mp4"); val f = runBlocking { Analyzer.analyze(tmp, c) }; val w = Analyzer.windows(f, c.srcDurUs, 2 * US); assertTrue("${w[0]}", w[0].first >= 1_700_000) }

    @Test fun pipVaqti() {
        val red = Layer(kind = LayerKind.VIDEO, path = "$fx/yashil.mp4", vw = 720, vh = 1280, srcDurUs = 6 * US, startUs = 2 * US, endUs = 8 * US, cx = .25f, cy = .3f, scale = .8f, border = .04f, mask = "circle")
        val pic = Layer(kind = LayerKind.IMAGE, path = "$fx/foto2.png", vw = 1000, vh = 1500, startUs = 5 * US, endUs = 10 * US, cx = .75f, cy = .3f, scale = .6f)
        val p = Project(name = "pip", bgBlur = false, clips = listOf(pic("foto1.jpg").copy(outUs = 15 * US, fill = true, filter = "mono")), layers = listOf(red, pic)); val j = export(p, "pip"); assertEquals("450", st(j, "video").getString("nb_read_frames"))
        fun sat(c: Int) = maxOf(c shr 16 and 255, c shr 8 and 255, c and 255) - minOf(c shr 16 and 255, c shr 8 and 255, c and 255)
        fun a(t: Double): Boolean { return sat(px("pip", t, .25f, .3f)) > 90 }
        fun b(t: Double): Boolean { return sat(px("pip", t, .88f, .3f)) > 90 }
        assertEquals("1s", false to false, a(1.0) to b(1.0)); assertEquals("6s", true to true, a(6.0) to b(6.0)); assertEquals("9s", false to true, a(9.0) to b(9.0)); assertEquals("11s", false to false, a(11.0) to b(11.0)); frame("pip", 6.0)
    }

    @Test fun uzunLoyiha() {
        val v = vid("yotiq.mov"); val tr = listOf("fade", "none", "circleopen", "slideleft", "none", "fadeblack")
        val cl = List(16) { i -> (if (i % 3 == 1) Store.photoClip(Sample.file(ctx, i % 8), "f", 2 * US) else v.copy(id = newId(), inUs = i * 200_000L, outUs = i * 200_000L + 2 * US)).copy(id = newId(), fill = i % 2 == 0, motion = Looks.motions[i % 6].id, transition = tr[i % 6], transUs = 500_000) }
        val p0 = Project(name = "u", clips = cl); val T = p0.totalUs
        val p = p0.copy(layers = listOf(Layer(kind = LayerKind.IMAGE, path = "$fx/foto1.jpg", vw = 1500, vh = 1000, pin = true, cx = .85f, cy = .06f, scale = .4f), Layer(kind = LayerKind.VIDEO, path = "$fx/yotiq.mov", vw = 1920, vh = 1080, srcDurUs = 12 * US, startUs = 2 * US, endUs = 13 * US, cx = .3f, cy = .85f, scale = .9f, hasAudio = true, volume = .3f),
            Layer(kind = LayerKind.TEXT, text = "Uzun matn harakati", startUs = US, endUs = T - US, keys = listOf(Key(0, .3f, .2f, .8f), Key(T / 2, .7f, .3f, 1.6f, 20f, .4f), Key(T - 2 * US, .3f, .2f, .8f)), animIn = "fade", animOut = "pop"), Memes.layer(Memes.list[3], T / 2)),
            audios = listOf(AudioTrack(path = "$fx/a.mp3", name = "m", srcDurUs = 10 * US)))
        val x = Exporter(p, ExportOpts(), tmp); val q = x.parts(); assertTrue(q.size >= 5); assertEquals(0, q[0].a); assertEquals(x.frames, q.last().b); assertTrue(q.zipWithNext().all { (a, b) -> a.b == b.a })
        HostFf.peak = 0; val t0 = System.currentTimeMillis(); val j = export(p, "uzun", ExportOpts()); println("UZUN xotira=${HostFf.peak} MB vaqt=${System.currentTimeMillis() - t0} ms video=${T / 1e6}")
        File(out, "uzun.txt").writeText("xotira ${HostFf.peak} MB, vaqt ${System.currentTimeMillis() - t0} ms, rolik ${T / 1e6} s")
        assertEquals(x.frames.toString(), st(j, "video").getString("nb_read_frames")); assertEquals(st(j, "video").getString("duration").toDouble(), st(j, "audio").getString("duration").toDouble(), 1 / 30.0)
        val pts = ProcessBuilder("$bin/ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "frame=pts_time", "-of", "csv=p=0", "$out/uzun.mp4").start().inputStream.bufferedReader().readLines().mapNotNull { it.trim(',').toDoubleOrNull() }; assertTrue("notekis vaqt", pts.zipWithNext().all { (a, b) -> Math.abs(b - a - 1 / 30.0) < .002 })
        for (k in q.dropLast(1)) { ProcessBuilder("$bin/ffmpeg", "-y", "-v", "error", "-i", "$out/uzun.mp4", "-vf", "select='between(n,${k.b - 2},${k.b + 1})',scale=200:-2,tile=4x1", "-frames:v", "1", "$out/ch_%03d.png".format(k.b)).start().waitFor() }
    }

    @Test fun kadrSoni() {
        val v = vid("yotiq.mov"); fun nf(p: Project) { val x = Exporter(p, ExportOpts(short = 144), tmp).frames; assertEquals(x.toString(), st(export(p, "kadr", ExportOpts(short = 144)), "video").getString("nb_read_frames")) }
        nf(Project(name = "a", bgBlur = false, clips = listOf(vid("hdr.mp4").copy(outUs = 300_000), vid("burilgan.mp4").copy(outUs = 300_000), v.copy(outUs = 700_000, rotate = 90), v.copy(outUs = 700_000, speed = 4f), v.copy(outUs = 200_000, speed = .25f), v.copy(outUs = 700_000, zoom = 1.7f)).map { it.copy(id = newId()) }))
        val k = Store.photoClip(Sample.file(ctx, 4), "b", 300_000); val l = Layer(kind = LayerKind.VIDEO, path = "$fx/yashil.mp4", vw = 720, vh = 1280, srcDurUs = 6 * US)
        nf(Project(name = "b", clips = List(9) { k.copy(id = newId()) }, layers = Looks.blends.mapIndexed { i, b -> l.copy(id = "$i", blend = b.id, startUs = i * 300_000L, endUs = (i + 1) * 300_000L) }))
    }

    /** «k_» effektlar faqat OpenGL’da chiziladi; bu yerda GPU yo‘q, ular SelfTest’da (emulyator) tekshiriladi. */
    private fun bor(id: String) = !id.startsWith("k_")

    @Test fun otishlar() {
        val a = pic("foto2.png").copy(outUs = 2 * US, fill = true); val b = Store.photoClip(Sample.file(ctx, 3), "b", 2 * US).copy(fill = true)
        for (t in Looks.transitions.filter { bor(it.id) }.drop(1)) { val p = Project(name = "x", clips = listOf(a.copy(transition = t.id, transUs = US), b)); val j = export(p, "ot_${t.id}", ExportOpts(short = 180)); assertEquals(t.id, "90", st(j, "video").getString("nb_read_frames")); frame("ot_${t.id}", 1.3, "ot_${t.id}") }
    }

    @Test fun effektlar() {
        val k = vid("yotiq.mov").copy(outUs = US)
        val cl = Looks.effects.filter { bor(it.id) }.map { k.copy(id = newId(), effect = it.id) } + Looks.motions.filter { bor(it.id) }.map { k.copy(id = newId(), motion = it.id, fill = true) } + Looks.filters.filter { bor(it.id) }.map { k.copy(id = newId(), filter = it.id, outUs = 400_000) } +
            listOf(k.copy(rotate = 90), k.copy(rotate = 180, flipH = true), k.copy(rotate = 270, flipV = true), k.copy(cropL = .2f, cropR = .7f, cropT = .1f, cropB = .9f), k.copy(zoom = 2.5f, panX = .3f), k.copy(zoom = .5f, panY = -.2f), k.copy(fill = true, zoom = 3f, panX = -.4f), k.copy(speed = .25f, outUs = 300_000), k.copy(speed = 4f, outUs = 4 * US),
                k.copy(adjust = Adjust(.1f, 1.2f, 1.3f, .5f, .8f, .7f)), k.copy(keys = listOf(Key(0, 0f, 0f, 1f), Key(500_000, .2f, -.1f, 2f), Key(900_000, 0f, 0f, 1f))), vid("burilgan.mp4").copy(outUs = US), vid("hdr.mp4").copy(outUs = US), vid("tovushsiz.mp4").copy(outUs = US)) +
            Looks.voiceFx.map { k.copy(id = newId(), audioFx = it.id, denoise = true) }
        val p = Project(name = "e", clips = cl.map { it.copy(id = newId()) }); val j = export(p, "effekt", ExportOpts(short = 360)); assertEquals(Math.round(p.totalUs * 30 / 1e6).toString(), st(j, "video").getString("nb_read_frames"))
        for (s in p.segs) frame("effekt", (s.startUs + s.clip.durUs / 2) / 1e6, "ef_%02d".format(s.index))
        assertTrue(vid("hdr.mp4").hdr); assertEquals(1080, vid("burilgan.mp4").width)
        val pr = Project(name = "b", bgBlur = false, ratio = Ratio.R16_9, bgColor = 0xFF3355AA.toInt(), clips = listOf(k.copy(zoom = .7f), k.copy(id = "z", keys = listOf(Key(0, 0f, 0f, .5f), Key(US, .3f, .1f, 1.4f))))); export(pr, "rangfon", ExportOpts(short = 360))
    }

    @Test fun qatlamlar() {
        val bg = Store.photoClip(Sample.file(ctx, 4), "b", 12 * US).copy(outUs = 12 * US, fill = true); val v = Layer(kind = LayerKind.VIDEO, path = "$fx/yashil.mp4", vw = 720, vh = 1280, srcDurUs = 6 * US, endUs = 5 * US)
        val t = Layer(kind = LayerKind.TEXT, text = "O‘g‘lim, g‘alaba!", cy = .2f, endUs = 4 * US)
        val ls = listOf(v.copy(id = newId(), chroma = true, cx = .3f, cy = .7f, rotation = 20f, opacity = .7f), t.copy(animIn = "pop", animOut = "pop"), t.copy(id = newId(), text = "С днём рождения!", cy = .3f, animIn = "slideup", animOut = "slidedown", bgOn = true),
            t.copy(id = newId(), textAnim = "typewriter", cy = .4f), t.copy(id = newId(), textAnim = "karaoke", cy = .5f, text = "Birinchi qator bu yerda\nikkinchisi"), t.copy(id = newId(), kind = LayerKind.EMOJI, text = "🔥", cx = .8f, cy = .8f, animIn = "slideright", animOut = "slideleft"),
            t.copy(id = newId(), text = "kalit", keys = listOf(Key(0, .2f, .6f, 1f, 0f, 1f), Key(2 * US, .8f, .7f, 2f, 90f, .2f), Key(3 * US, .5f, .5f, 1f, 360f, 1f)), startUs = 4 * US, endUs = 8 * US),
            v.copy(id = newId(), startUs = 6 * US, endUs = 9 * US, keys = listOf(Key(0, .2f, .3f, .5f, 0f, 1f), Key(2 * US, .8f, .7f, 1f, 45f, .3f)), animIn = "fade")) + Render.styles.mapIndexed { i, s -> Render.applyStyle(t.copy(id = newId(), startUs = 9 * US, endUs = 12 * US, cy = .06f + i * .063f, scale = .55f), s) }
        val j = export(Project(name = "q", clips = listOf(bg), layers = ls), "qatlam", ExportOpts()); assertEquals("360", st(j, "video").getString("nb_read_frames")); for (s in listOf(.2, 1.5, 3.8, 5.0, 6.5, 8.0, 10.0)) frame("qatlam", s)
        val im = Layer(kind = LayerKind.IMAGE, path = "$fx/foto1.jpg", vw = 1500, vh = 1000, endUs = US, scale = 1.6f, border = .03f)
        for (b in Looks.blends) { export(Project(name = "b", clips = listOf(bg.copy(outUs = US)), layers = listOf(im.copy(blend = b.id), v.copy(blend = b.id, mask = "heart", cy = .8f, endUs = US))), "bl_${b.id}", ExportOpts(short = 270)); frame("bl_${b.id}", .5, "bl_${b.id}") }
    }

    @Test fun memlar() {
        val W = 5; val s = 260; val g = Bitmap.createBitmap(W * s, 4 * s * 3 / 2, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(g); c.drawColor(0xFF4A6FA5.toInt())
        Memes.list.forEachIndexed { i, m -> val l = Memes.layer(m, 0); val b = Render.render(l, 400, 400, 1f, t = (m.durUs * .55).toLong())!!; val k = minOf(s * .95f / b.width, s * 1.4f / b.height); val x = (i % W) * s.toFloat(); val y = (i / W) * s * 1.5f; c.drawBitmap(b, null, android.graphics.RectF(x, y, x + b.width * k, y + b.height * k), null) }
        FileOutputStream(File(out, "memlar.png")).use { g.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val p = Templates.build(ctx, "memtest", "m", listOf(vid("tik.mp4"), pic("foto1.jpg"), vid("yotiq.mov")), Templates.find("pro-23")!!); val j = export(p, "mem"); assertEquals("270", st(j, "video").getString("nb_read_frames")); listOf(1.0, 6.2, 6.6).forEach { frame("mem", it) }
    }

    @Test fun ovoz() {
        val p = Project(name = "o", clips = listOf(pic("foto1.jpg").copy(outUs = 9 * US)), audios = listOf(AudioTrack(path = "$fx/a.mp3", name = "musiqa", srcDurUs = 9 * US, fadeInUs = 0), AudioTrack(path = "$fx/a.wav", name = "ovoz", srcDurUs = 3 * US, startUs = 3 * US, voice = true)))
        export(p, "duck", ExportOpts(short = 180)); fun lvl(a: Double, h: Int): Double { val s = ProcessBuilder("$bin/ffmpeg", "-hide_banner", "-ss", "$a", "-t", "1", "-i", "$out/duck.mp4", "-af", "bandpass=f=$h:w=30,volumedetect", "-f", "null", "-").redirectErrorStream(true).start().inputStream.bufferedReader().readText(); return Regex("mean_volume: (-?[0-9.]+)").find(s)!!.groupValues[1].toDouble() }
        val x = lvl(1.0, 330); val y = lvl(4.5, 330); val z = lvl(7.5, 330); assertTrue("$x $y $z", x - y > 6 && Math.abs(x - z) < 1)
        for (f in listOf("mp3", "gif")) export(p.copy(clips = p.clips.map { it.copy(outUs = 2 * US) }), "fmt", ExportOpts(format = f, fps = if (f == "gif") 15 else 30)); for (f in listOf("a.wav", "a.mp3", "a.m4a")) assertTrue(Ff.probe("$fx/$f")!!.hasAudio)
        assertEquals("Bo‘sh loyiha", 0L, Project(name = "").totalUs)
    }

    @Test fun ishlov() = runBlocking {
        val d = File("/tmp/ish/m").apply { mkdirs() }; val k = vid("vfr.mp4").copy(inUs = US, outUs = 4 * US); val on: OnP = { _, _ -> }
        assertEquals(3e6, Proc.reverse(tmp, d, k, on).srcDurUs.toDouble(), 1.5e5); assertTrue(Proc.freeze(d, k, 2 * US).isPhoto); Proc.speedCurve(d, k, Proc.curves[0], on); assertEquals(6e6, Proc.slow(d, k, .5f, false, on).srcDurUs.toDouble(), 4e5)
        val s = Proc.stabilize(tmp, d, k, 3, on); assertEquals(k.path, s.origPath); assertEquals(3e6, s.srcDurUs.toDouble(), 1.5e5)
        assertEquals(2, Proc.cutSilence(vid("qorongi.mp4"), -35, 400).size); val c = Proc.collage(d, Proc.layouts[3], listOf(k, pic("foto1.jpg"), vid("yotiq.mov").copy(outUs = 2 * US)), 540, 960, on); assertEquals(540, c.width)
        try { Proc.stabilize(tmp, d, k.copy(outUs = 70 * US), 3, on); fail() } catch (e: FfError) { }
    }

    @Test fun subtitr() {
        val s = "\uFEFF1\r\n00:00:01,000 --> 00:00:02,500\r\nO‘g‘lim, <b>g‘alaba!</b>\r\n\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\nС днём рождения!\r\n"; val c = Subs.parse(s.toByteArray()); assertEquals(2, c.size); assertEquals("O‘g‘lim, g‘alaba!", c[0].text); assertEquals(2_500_000, c[0].endUs)
        assertEquals(c, Subs.parse(Subs.toSrt(c))); assertEquals(c[1], Subs.parse("WEBVTT\n\nNOTE x\n\nid\n00:03.000 --> 00:04.000 align:start\nС днём рождения!\n")[0]); assertEquals("Привет", Subs.parse("1\n00:00:00,000 --> 00:00:01,000\nПривет\n".toByteArray(charset("windows-1251")))[0].text)
    }

    @Test fun saqlashVaTiklash() {
        val d = File("/tmp/ish/pr").apply { deleteRecursively(); mkdirs() }; val p = Templates.build(null, "abc", "Sinov", List(3) { fake(20 * US) }, Templates.find("pro-10")!!).let { it.copy(audios = listOf(AudioTrack(path = "/a", name = "n", srcDurUs = 5 * US, beats = listOf(1, 2, 3))), clips = it.clips.map { c -> c.copy(keys = listOf(Key(0, 0f, .1f, 1.5f, 3f, .5f))) }) }
        Store.saveTo(d, p); assertEquals(p, Store.loadFrom(d)); Store.saveTo(d, p.copy(name = "2")); File(d, "project.json").writeText("{buzilgan"); assertEquals("Sinov", Store.loadFrom(d)!!.name)
        val m = p.copy(clips = p.clips.take(1)); try { runBlocking { Exporter.export(m, ExportOpts(), tmp, File(out, "yoq.mp4")) {} }; fail() } catch (e: FfError) { assertTrue(e.message!!.contains("topilmadi")) }; assertFalse(File(out, "yoq.mp4").exists())
    }

    /** Kesmadan ko‘chirilgan shablonlar: hammasi yig‘iladi, kesimlar urishda turadi, sakratadigan harakat yo‘q. */
    @Test fun kesmaShablonlar() {
        fun v(i: Int, d: Long) = Kesma.Media(Clip(path = "/v$i.mp4", srcDurUs = d, width = 1920, height = 1080), List(12) { Analyzer.Frame(d * it / 12, 120f, 10f, 5f, IntArray(64) { q -> q * (it + 1) % 90 }, .3f).also { f -> f.score = (it % 5) / 5f } })
        assertEquals(121, Kesma.recipes.size); val sets = listOf(listOf(v(1, 20 * US)), listOf(v(1, 20 * US), v(2, 3 * US), v(3, 900_000)), List(7) { v(it, (4 + it) * US) })
        val ban = setOf("pulse", "punch", "strobe", "shake", "k_pulse", "k_punch", "k_strobe", "k_shake", "k_pop")
        for (r in Templates.all) for ((si, ms) in sets.withIndex()) for (seed in 0..1) {
            val p = Kesma.build(null, "t", "t", ms, Kesma.Pick(listOf(r.id), seed)); val b = Music.find(r.music)?.beatUs ?: 500_000.0
            assertTrue("${r.id} $si", p.clips.isNotEmpty() && p.gl || r.kesma.isEmpty()); var t = 0.0
            for (s in p.segs) { val c = s.clip; assertTrue("${r.id} manba ${c.inUs} ${c.outUs} ${c.srcDurUs}", c.inUs >= 0 && c.outUs <= c.srcDurUs + 2 && c.outUs > c.inUs); assertTrue(c.motion !in ban && c.effect !in ban)
                if (s.index > 0 && si < 2) { val cut = s.startUs + p.segs[s.index - 1].overlapUs / 2; val x = cut / b * 4; assertTrue("${r.id} kesim urishdan chetda: $cut ${x}", kotlin.math.abs(x - Math.round(x)) < .05) } }
            for (l in p.layers) assertTrue("${r.id} ${l.text}", l.startUs >= 0 && l.endUs <= p.totalUs + 1000 && l.endUs > l.startUs)
            val q = Project.of(JSONObject(p.toJson().toString())); assertEquals(p.clips, q.clips); assertEquals(p.layers, q.layers)
            if (r.kesma.isNotEmpty()) for (c in p.clips) { assertTrue(c.filter == "none" || Kesma.filters.containsKey(c.filter)); assertTrue(c.effect == "none" || Kesma.cfx.any { it.id == c.effect }); assertTrue(c.transition, c.transition == "none" || Kesma.tr.any { it.id == c.transition }); assertTrue(c.motion, c.motion == "none" || Kesma.kb.any { it.id == c.motion }) }
        }
        // Bir nechta shablon birga: har biri o‘z ulushida
        val many = Kesma.build(null, "t", "t", sets[2], Kesma.Pick(listOf("k_zarba", "k_vhs", Templates.base[0].id, "k_toy"))); assertEquals(setOf("k_zarba", "k_vhs", "", "k_toy"), many.clips.map { it.tpl }.toSet()); assertTrue(many.totalUs in 24 * US..32 * US)
        // Qo‘lda qo‘shilgan qatlam boshqa shablon tanlanganda ham qoladi
        val my = Layer(kind = LayerKind.TEXT, text = "o‘zim", endUs = US); val next = Kesma.build(null, "t", "t", sets[0], Kesma.Pick(listOf("k_neon")), keep = many.copy(layers = many.layers + my)); assertTrue(next.layers.contains(my)); assertTrue(next.layers.none { it.auto && it in many.layers })
        assertEquals(Kesma.Pick(listOf("a", "b"), 3, false).json(), Kesma.Pick.of(Kesma.Pick(listOf("a", "b"), 3, false).json())!!.json())
        for (i in 0..20) for (k in listOf("in", "out", "hero", "none")) { val x = i / 20.0; assertTrue(Scene.ramp(k, x) <= Scene.ramp(k, x + .05) + 1e-9) }; assertEquals(1.0, Scene.ramp("hero", 1.0), 1e-9)
    }
    /** Bitta sahnali videodan shablon yasalganda vaqt hech qayerda sakramasligi kerak. */
    @Test fun uzluksiz() {
        fun src(c: Clip, lt: Long) = c.inUs + ((c.outUs - c.inUs) * Scene.ramp(c.ramp, lt.toDouble() / c.durUs)).toLong()
        var cuts = 0
        val same = List(14) { Analyzer.Frame(3 * US * it, 120f, 10f, 5f, IntArray(64) { q -> q }, .3f).also { f -> f.score = (it % 5) / 5f } }
        for (d in listOf(9 * US, 42 * US)) for (fps in listOf(30f, 60f)) { val md = listOf(Kesma.Media(Clip(path = "/v.mp4", srcDurUs = d, width = 1920, height = 1080), same.filter { it.t < d }, Analyzer.Meta(fps = fps)))
            for (r in Templates.all) for (seed in 0..2) { val p = Kesma.build(null, "t", "t", md, Kesma.Pick(listOf(r.id), seed)); assertTrue("${r.id} uzun ${p.totalUs}", p.totalUs <= d + 500_000 || d < 10 * US && p.totalUs <= 12 * US)
                for (i in 1 until p.segs.size) { val a = p.segs[i - 1]; val b = p.segs[i]; val t = b.startUs + a.overlapUs / 2; val j = src(b.clip, t - b.startUs) - src(a.clip, t - a.startUs); cuts++; assertTrue("${r.id} $seed $i sakrash $j", kotlin.math.abs(j) < 20_000) }
                if (fps < 45) assertTrue(r.id, p.clips.all { it.speed in .6f..1.01f && it.ramp == "none" }) } }
        assertTrue("$cuts", cuts > 500)
        assertEquals(listOf(2_400_000L), Sampler.breaks(listOf(0L, 1 * US, 2 * US, 2_400_000L, 3_400_000L, 4_400_000L, 5_400_000L)))
        // Avtomontaj: o‘xshash joylardan kesilmaydi, boshqa sahnaga esa o‘tiladi
        assertEquals(1, Analyzer.scenes(same, emptyList(), 0, 42 * US, 6, 4 * US).size)
        val two = same.map { f -> if (f.t < 21 * US) f else Analyzer.Frame(f.t, 120f, 10f, 5f, IntArray(64) { q -> if (q % 2 == 0) 250 else 0 }, .5f) }; assertEquals(2, Analyzer.scenes(two, emptyList(), 0, 42 * US, 6, 4 * US).size)
    }
    @Test fun sahna() {
        val p = Kesma.build(null, "t", "t", listOf(Kesma.Media(Clip(path = "/v.mp4", srcDurUs = 20 * US, width = 1920, height = 1080), emptyList())), Kesma.Pick(listOf("k_neon"))); var two = 0
        for (t in 0..p.totalUs step 33_333) { val s = Scene.at(p, t, 270, 480)!!; if (s.b != null) two++; assertTrue(s.a.srcUs in 0..20 * US); assertTrue(s.frame.pr in 0f..1f) }; assertTrue(two > 10)
        // Kesish + burish xaritasi: chap yuqori burchak to‘g‘ri nuqtadan olinadi
        val c = Clip(path = "/v.mp4", srcDurUs = US, width = 1920, height = 1080, rotate = 90, cropL = .5f, fill = true); val l = Scene.at(Project(name = "", clips = listOf(c)), 0, 100, 100)!!.a.l; assertEquals(0f, l.o[0], 1e-4f); assertEquals(.5f, l.o[1], 1e-4f)
        // O‘z kliplariga bezak qo‘shilsa ham ko‘rinish saqlanadi
        val g = Project(name = "", clips = listOf(c.copy(filter = "warm", effect = "blur")), layers = listOf(Layer(kind = LayerKind.BEZAK, text = "snow"))); assertTrue(g.gl); val f = Scene.at(g, 0, 100, 100)!!.frame; assertEquals(1f, f.v("blur"), 0f); assertEquals(1.1f, f.cm[0], .01f)
    }
    @Test fun bezaklar() { val b = android.graphics.Bitmap.createBitmap(180, 320, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        for (o in Kesma.ov) { b.eraseColor(0); uz.ayusuf.media.gl.Bezak().on(c, 180f, 320f).over(o.id, 2.35, 6.0, .5); val px = IntArray(180 * 320); b.getPixels(px, 0, 180, 0, 0, 180, 320); assertTrue(o.id, px.count { it ushr 24 > 0 } > 30) }
        for (s in Kesma.styles) for (a in Kesma.anim) { b.eraseColor(0); uz.ayusuf.media.gl.Bezak().on(c, 180f, 320f).text(Kesma.txt(Layer(kind = LayerKind.TEXT, text = "Salom dunyo", kst = s.id, textAnim = a.id, endUs = 4 * US), 0, 4 * US), 2.0); val px = IntArray(180 * 320); b.getPixels(px, 0, 180, 0, 0, 180, 320); assertTrue("${s.id} ${a.id}", px.count { it ushr 24 > 0 } > 30) } }

    /** iOS bilan bir xillikni tekshirish uchun namunalar (fixtures/kesma_*.json) va yozuv almashtirish. */
    @Test fun kesmaNamunalari() {
        val md = List(3) { Kesma.Media(Clip(path = "/v$it.mp4", srcDurUs = (4 + it * 3L) * US, width = 1920, height = 1080), emptyList()) }; val dir = File("../../fixtures")
        for ((n, k) in mapOf("zarba" to Kesma.Pick(listOf("k_zarba")), "toy" to Kesma.Pick(listOf("k_toy"), 2), "aralash" to Kesma.Pick(listOf("k_vhs", "k_plyonka", "ay-01"), 1), "jahon" to Kesma.Pick(listOf("k_tezlik"), 1))) { val p = Kesma.build(null, "t", "t", md, k); if (dir.exists()) File(dir, "kesma_$n.json").writeText(p.toJson().toString()) }
        val p = Kesma.build(null, "t", "t", md, Kesma.Pick(listOf("k_zarba"))); val l = p.layers.first { Kesma.captionNo(it) == 0 }; val q = Kesma.caption(p, l.id, "MENING"); val k = Kesma.Pick.of(q.recipe)!!; assertEquals("MENING", k.own[0])
        val r = Kesma.build(null, "t", "t", md, Kesma.Pick(listOf("k_neon"), own = k.own), keep = q); assertEquals(listOf("MENING"), r.layers.filter { it.kind == LayerKind.TEXT }.map { it.text })
        val z = Kesma.caption(r, r.layers.first { it.kind == LayerKind.TEXT }.id, ""); assertTrue(z.layers.none { it.kind == LayerKind.TEXT }); assertTrue(Kesma.build(null, "t", "t", md, Kesma.Pick.of(z.recipe)!!).layers.none { it.kind == LayerKind.TEXT })
        assertTrue(Kesma.build(null, "t", "t", md, Kesma.Pick(listOf("k_neon"), captions = false)).layers.none { it.kind == LayerKind.TEXT }); assertEquals(listOf("ay-01"), Kesma.Pick.of(Templates.find("ay-01")!!.json.toString())!!.ids)
    }
}
