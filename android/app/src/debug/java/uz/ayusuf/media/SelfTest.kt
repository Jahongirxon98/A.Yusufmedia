package uz.ayusuf.media

import android.app.Activity
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.*
import uz.ayusuf.media.core.*
import java.io.File

/**
 * Qurilmaning o‘zidagi tekshiruv (faqat debug yig‘ilmada):
 * adb shell am start -n uz.ramzfilm.media/uz.ayusuf.media.SelfTest ; natija logcat'da "SINOV" yorlig‘i bilan.
 */
class SelfTest : Activity() {
    private val scope = CoroutineScope(Dispatchers.Default)
    override fun onCreate(b: Bundle?) { super.onCreate(b); window.addFlags(128); scope.launch { all() } }
    private val skip by lazy { (intent.getStringExtra("skip") ?: "").split(",").filter { it.isNotEmpty() } }
    private suspend fun t(n: String, f: suspend () -> String) { if (skip.any { n.contains(it) }) return; val t0 = System.currentTimeMillis()
        try { val r = f(); Log.i("SINOV", "ok   $n  $r  ${System.currentTimeMillis() - t0} ms") } catch (e: Throwable) { Log.e("SINOV", "XATO $n  ${e.javaClass.simpleName}: ${e.message?.take(300)}"); (e as? FfError)?.log?.lines()?.filter { Regex("rror|nvalid|nknown|nrecognized|No such").containsMatchIn(it) }?.take(4)?.forEach { Log.e("SINOV", "     " + it.take(250)) } } }

    private suspend fun all() {
        val fx = getExternalFilesDir(null)!!; val tmp = Store.tmp(this); val out = File(filesDir, "sinov").apply { mkdirs() }; val on: OnP = { _, _ -> }
        fun f(n: String) = File(out, n).also { if (!it.exists()) File(fx, n).copyTo(it) }.path
        fun v(n: String, a: Long = 0, l: Long = 700_000) = Store.clipOf(File(f(n)), n).copy(inUs = a, outUs = a + l)
        val s = { i: Int, l: Long -> Store.photoClip(Sample.file(this, i), "s", l).copy(fill = true) }
        suspend fun ex(p: Project, o: ExportOpts = ExportOpts(short = 144, fps = 30, quality = 0)): String { val r = File(out, "n.${o.format}"); Exporter.export(p, if (o.format == "gif") o.copy(fps = 15) else o, tmp, r) {}; val i = Ff.probe(r.path)!!; if (o.format == "mp4") { val a = Ff.engine.probe(r.path)!!.getJSONArray("streams"); val nf = (0 until a.length()).map { a.getJSONObject(it) }.first { it.optString("codec_type") == "video" }.optInt("nb_frames"); val w = Exporter(p, o, tmp).frames; if (nf != w) throw Exception("kadr $nf, kerak $w") }; return "${i.width}x${i.height} ${i.durUs / 1000}ms (kutilgan ${p.totalUs / 1000}) ${r.length() / 1024}KB" }
        t("probe") { listOf("tik.mp4", "yotiq.mov", "vfr.mp4", "burilgan.mp4", "hdr.mp4", "tovushsiz.mp4").joinToString { val i = Ff.probe(f(it))!!; "$it ${i.width}x${i.height} ${i.durUs / 1000} a=${i.hasAudio} hdr=${i.hdr}" } }
        t("burilgan video") { val k = v("burilgan.mp4"); check(k.width == 1080 && k.height == 1920) { "${k.width}x${k.height}" }; ex(Project(name = "a", clips = listOf(k))); val b = Thumbs.frame(File(out, "n.mp4").path, 100_000, 256)!!; fun c(x: Float, y: Float) = b.getPixel((b.width * x).toInt(), (b.height * y).toInt())
            fun d(a: Int, e: Int) = listOf(16, 8, 0).sumOf { Math.abs((a shr it and 255) - (e shr it and 255)) }
            val gor = d(c(.2f, .3f), c(.7f, .3f)); val ver = d(c(.4f, .1f), c(.4f, .9f)); check(gor < 60 && ver > 150) { "yo‘nalish gor=$gor ver=$ver" }; "gor=$gor ver=$ver" }
        t("titroq") { "${Proc.stabilize(tmp, out, v("vfr.mp4", l = 500_000), 3, on).srcDurUs}" }
        t("oddiy eksport") { ex(Project(name = "a", clips = listOf(v("tik.mp4"), s(1, US), v("yotiq.mov"))).let { it.copy(audios = listOf(Music.track(this, "t", Music.tracks[0]).copy(outUs = it.totalUs), Music.sfx(this, "t", "boom", 0)!!)) }) }
        t("o‘tishlar") { ex(Project(name = "a", clips = Looks.transitions.mapIndexed { i, x -> s(i % 8, 500_000).copy(transition = x.id, transUs = 200_000) })) }
        t("effektlar") { ex(Project(name = "a", clips = Looks.effects.map { v("yotiq.mov", l = 200_000).copy(id = newId(), effect = it.id) } + Looks.motions.map { s(1, 300_000).copy(motion = it.id) } + Looks.filters.map { s(2, 150_000).copy(filter = it.id, adjust = Adjust(.1f, 1.1f, 1.1f, .3f, .5f, .5f)) })) }
        t("geometriya, HDR, tezlik") { ex(Project(name = "a", bgBlur = false, clips = listOf(v("hdr.mp4", l = 300_000), v("burilgan.mp4", l = 300_000), v("yotiq.mov").copy(rotate = 90, flipV = true), v("yotiq.mov").copy(speed = 4f), v("yotiq.mov", l = 200_000).copy(speed = .25f), v("yotiq.mov").copy(cropL = .2f, cropR = .8f, zoom = 1.7f, panX = .2f), v("yotiq.mov").copy(keys = listOf(Key(0, 0f, 0f, 1f), Key(500_000, .2f, .1f, 2f))), s(3, US).copy(keys = listOf(Key(0, 0f, 0f, 1f), Key(900_000, .2f, .1f, 2f)))))) }
        val tx = Layer(kind = LayerKind.TEXT, text = "O‘g‘lim, g‘alaba!\nС днём рождения!", endUs = US); val vd = Layer(kind = LayerKind.VIDEO, path = f("yashil.mp4"), vw = 720, vh = 1280, srcDurUs = 6 * US, endUs = US)
        t("qatlamlar") { ex(Project(name = "a", clips = listOf(s(4, US), s(5, US)), layers = listOf(tx.copy(animIn = "pop", animOut = "slidedown"), tx.copy(id = "1", textAnim = "typewriter", cy = .3f), tx.copy(id = "2", textAnim = "karaoke", cy = .7f), tx.copy(id = "3", keys = listOf(Key(0, .2f, .6f, 1f, 0f, 1f), Key(800_000, .8f, .7f, 2f, 90f, .2f)), startUs = 200_000, endUs = 1_800_000), vd.copy(chroma = true, rotation = 20f, opacity = .6f), vd.copy(id = "4", mask = "heart", border = .05f, startUs = 500_000, endUs = 1_600_000, animIn = "fade"), Layer(id = "5", kind = LayerKind.EMOJI, text = "🔥", animIn = "slideright", animOut = "slideleft")))) }
        t("aralashtirish") { ex(Project(name = "a", clips = Looks.blends.map { s(4, 300_000) }, layers = Looks.blends.mapIndexed { i, b -> vd.copy(id = "$i", blend = b.id, startUs = i * 300_000L, endUs = (i + 1) * 300_000L) })) }
        t("memlar") { ex(Project(name = "a", clips = Memes.list.map { s(1, 200_000) }, layers = Memes.list.mapIndexed { i, m -> Memes.layer(m, i * 200_000L).copy(endUs = (i + 1) * 200_000L) })) }
        t("ovoz effektlari") { ex(Project(name = "a", clips = Looks.voiceFx.map { v("yotiq.mov", l = 300_000).copy(id = newId(), audioFx = it.id, denoise = true) }, audios = listOf(AudioTrack(path = f("a.wav"), name = "v", srcDurUs = 2 * US, voice = true), AudioTrack(path = f("a.mp3"), name = "m", srcDurUs = 3 * US, fadeInUs = US, fadeOutUs = US)))) }
        t("muqova") { ex(Project(name = "a", clips = listOf(s(0, US)), coverUs = 300_000)) }; t("gif") { ex(Project(name = "a", clips = listOf(s(0, US))), ExportOpts(short = 144, format = "gif")) }; t("mp3") { ex(Project(name = "a", clips = listOf(v("tik.mp4"))), ExportOpts(format = "mp3")) }
        val k = v("yotiq.mov", l = 1_200_000)
        t("teskari") { "${Proc.reverse(tmp, out, k, on).srcDurUs}" }; t("muzlatish") { "${Proc.freeze(out, k, 500_000).width}" }; t("egri tezlik") { "${Proc.speedCurve(out, k, Proc.curves[0], on).srcDurUs}" }; t("silliq sekin") { "${Proc.slow(out, k.copy(outUs = 400_000), .5f, false, on).srcDurUs}" }
        t("jimlik") { "${Proc.cutSilence(Store.clipOf(File(f("qorongi.mp4")), "q"), -35, 400).size}" }; t("kollaj") { "${Proc.collage(out, Proc.layouts[0], listOf(k.copy(outUs = 400_000), s(1, US)), 144, 256, on).srcDurUs}" }
        t("kichik nusxa") { val x = f("hdr.mp4"); Store.makeProxy(x, true); "${Store.proxyFor(x).length() / 1024}KB" }; t("ritm") { "${Beats.detect(tmp, f("ritm.wav")).size}" }; t("to‘lqin") { "${Ff.peaks(tmp, f("a.wav"), 10 * US, 50).max()}" }; t("tahlil") { "${Analyzer.analyze(tmp, v("tik.mp4", l = 8 * US)).size}" }; t("kadr rasmi") { "${Thumbs.frame(f("tik.mp4"), US, 100)!!.width}" }
        t("odam foni") { "${Vision.background(tmp, out, k.copy(outUs = 300_000), Vision.backgrounds[0], null, on).srcDurUs}" }; t("yuz topish") { val p = File(out, "yuz.mp4"); if (!p.exists()) "fayl yo‘q" else "${Vision.faceBlur(tmp, out, Store.clipOf(p, "y"), false, on).srcDurUs}" }; t("yuz qidirish") { try { Vision.faceBlur(tmp, out, k.copy(outUs = 300_000), false, on); "?" } catch (e: FfError) { if (e.message!!.contains("topilmadi") || e.message!!.contains("не найдены")) "yuz yo‘q (kutilgan)" else throw e } }
        t("vosk") { org.vosk.LibVosk.setLogLevel(org.vosk.LogLevel.WARNINGS); "yuklandi" }
        t("subtitr nutqdan") { val m = File(out, "model"); if (!m.exists()) "model yo‘q" else { val l = Subs.languages[0]; val to = File(File(filesDir, "vosk").apply { mkdirs() }, l.folder); if (!to.exists()) m.copyRecursively(to); val a = AudioTrack(path = f("nutq.wav"), name = "n", srcDurUs = 4 * US, voice = true); Subs.transcribe(this, Project(name = "a", clips = listOf(s(1, 5 * US)), audios = listOf(a)), l, on).joinToString("|") { it.text } } }
        val only = intent.getStringExtra("only") ?: ""
        // HDR rang zanjiri: turli belgili videolar va kichraytirish
        t("hdr zanjir") { val b = StringBuilder(); val old = "zscale=t=linear:npl=203,format=gbrpf32le,zscale=p=bt709,tonemap=tonemap=mobius:desat=0,zscale=t=bt709:m=bt709:r=tv,format=yuv420p"
            for (x in listOf("hdr", "h_hlg", "h_nomat", "h_cl", "h_rot")) for ((nm, vf) in listOf("old0" to old, "oldS" to "scale=360:640,$old", "new0" to Exporter.hdr(), "newS" to Exporter.hdr(360, 640))) { val t0 = System.currentTimeMillis()
                val r = runCatching { Ff.run(listOf("-y", "-i", f("$x.mp4"), "-frames:v", "6", "-filter_complex", "[0:v]$vf[v]", "-map", "[v]", "-pix_fmt", "yuvj420p", File(out, "hz_${x}_${nm}_%d.jpg").path)) }; android.util.Log.i("SINOV", "hz $x $nm ${if (r.isSuccess) "ok" else "XATO " + r.exceptionOrNull()?.message?.take(160)?.replace('\n', ' ')} ${System.currentTimeMillis() - t0}ms") }; "tugadi" }
        t("kesma eksport") { val src = Kesma.media(tmp, listOf(Store.clipOf(File(f("kichkina.mp4")), "t"), s(1, 3 * US))); val o = StringBuilder()
            for (id in only.split(",").ifEmpty { listOf("") }.map { it.ifEmpty { "zarba" } }) { val p = Kesma.build(this, "t", "t", src, Kesma.Pick(id.split("+").map { "k_$it" })); val r = File(out, "k_${id.replace('+', '_')}.mp4"); val t0 = System.nanoTime(); Exporter.export(p, ExportOpts(short = 180, fps = 5), tmp, r) { q -> Log.i("SINOV", "eksport ${(q * 100).toInt()}%") }; val i = Ff.probe(r.path)!!; o.append("$id ${i.width}x${i.height} ${i.durUs / 1000}/${p.totalUs / 1000} a=${i.hasAudio} ${(System.nanoTime() - t0) / 1000000}ms ${GlExport.note}; ") }; o.toString() }
        // Shablon kartalari uchun harakatli namuna kadrlari: haqiqiy ko‘rinish dvigatelining o‘zi bilan chiziladi
        t("animlar") { val nv = File(out, "namuna.mp4"); if (!nv.exists()) assets.open("kesma/namuna.mp4").use { i -> nv.outputStream().use { i.copyTo(it) } }; val c0 = Store.clipOf(nv, "n"); val md = Kesma.media(tmp, listOf(c0)); val dir = File(out, "anim").apply { mkdirs() }; val n = 42; val W = 270; val H = 480
            val ex = java.util.concurrent.Executors.newSingleThreadExecutor(); ex.submit<String> { val g = uz.ayusuf.media.gl.Gl(); val to = g.target(W, H); var k = 0
                for (r in Templates.all) { if (only.isNotEmpty() && r.id !in only.split(",")) continue; val d = File(dir, r.id); if (File(d, "tayyor").exists()) continue; d.mkdirs()
                    val p = if (r.kesma.isNotEmpty()) Kesma.build(null, "t", "t", md, Kesma.Pick(listOf(r.id))) else { val q = minOf(r.assets, 10); Templates.build(null, "t", "t", List(q) { i -> c0.copy(id = newId(), inUs = maxOf(0, (c0.srcDurUs - 4 * US) * i / q)) }, r) }
                    val po = uz.ayusuf.media.gl.Dec.Pool(g, 480, 2) { Render.image(it, 800) }; val ov = Overlay(p, p.layers, W, H)
                    for (i in 0 until n) { val t = i * 100_000L; val sc = Scene.at(p, t, W, H, false)!!; val it2 = listOfNotNull(sc.a, sc.b); val need = it2.map { it.clip.id }.toSet()
                        for (l in it2) { var de = po.find(l.clip.id); if (de == null) { de = po.take(l.clip.id, Scene.src(l.clip, false), need)!!; de.open(); if (de.shown < 0 || de.shown > l.srcUs || l.srcUs - de.shown > 1_200_000) de.seek(l.srcUs) }; de.to(l.srcUs, 20_000); l.l.tex = de.tex }
                        g.draw(sc.frame, ov.draw(t), to.fb, W, H); android.opengl.GLES30.glBindFramebuffer(android.opengl.GLES30.GL_FRAMEBUFFER, to.fb); val b = g.grab(W, H); android.opengl.GLES30.glBindFramebuffer(android.opengl.GLES30.GL_FRAMEBUFFER, 0)
                        File(d, "%02d.jpg".format(i)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 93, it) }; b.recycle() }
                    ov.release(); po.clear(); File(d, "tayyor").writeText("1"); k++; Log.i("SINOV", "anim $k ${r.id}") }
                g.release(); "$k" }.get() }
        t("kesma namunalar") { val dir = File(out, "nam").apply { mkdirs() }; val ex = java.util.concurrent.Executors.newSingleThreadExecutor(); ex.submit<String> {
            val g = uz.ayusuf.media.gl.Gl(); val b = Render.image(Sample.file(this, 1).path, 800)!!; val tx = g.tex(); g.up(tx, b); val to = g.target(168, 272); var n = 0
            for (r in Templates.all) { val k = Kesma.find(r.id)!!; GlEngine.one(g, tx, Clip(path = "", srcDurUs = US, width = b.width, height = b.height), k, to, 2_400_000).let { z -> File(dir, "${r.id}.png").outputStream().use { z.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } }; n++ }; g.release(); "$n" }.get() }
        for (n in listOf("vfr.mp4", "hdr.mp4", "tik.mp4", "yotiq.mov", "burilgan.mp4")) t("tez tahlil $n") { val d = Ff.probe(f(n))!!.durUs; val t0 = System.nanoTime(); val h = Sampler.hard(f(n), d, 90_000, android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS).codecInfos.first { !it.isEncoder && (it.name.startsWith("OMX.google") || it.name.startsWith("c2.android")) && (if (n.startsWith("hdr")) "video/hevc" else "video/avc") in it.supportedTypes }.name, 60_000); val t1 = System.nanoTime(); val w = Sampler.soft(tmp, f(n), d, 60_000); val t2 = System.nanoTime()
            fun l(x: List<Sampler.Pair2>) = Sampler.frames(x).map { it.luma }.average()
            check(h.isNotEmpty() && h.any { it.b != null }) { "juft yo‘q" }; if (!n.startsWith("hdr")) check(Math.abs(l(h) - 128) < 3) { "yorug‘lik ${l(h)} ${l(w)}" }
            "nuqta=${h.size}/${w.size} yorug‘lik=${l(h).toInt()}/${l(w).toInt()} ${(t1 - t0) / 1000000}/${(t2 - t1) / 1000000} ms" }
        t("avtomontaj") { val p = AutoMontage.build(this, tmp, "t", "t", listOf(v("tik.mp4", l = 8 * US), s(0, US), v("yotiq.mov", l = 12 * US)), AutoMontage.Setup(7, AutoMontage.moods[0])); "${p.totalUs} ${p.clips.size}" }
        t("galereya") { val r = File(out, "g.mp4"); File(out, "n.mp4").copyTo(r, true); "${Store.toGallery(this, r, "sinov", "mp4")}" }
        Log.i("SINOV", "TUGADI")
    }
}
