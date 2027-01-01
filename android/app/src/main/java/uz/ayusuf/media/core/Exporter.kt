package uz.ayusuf.media.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.*

/**
 * Loyihani bitta FFmpeg buyrug‘iga aylantiradi. Barcha chegaralar yig‘ilib boruvchi vaqtdan kadrga yaxlitlanadi,
 * shuning uchun 15 s × 30 kadr/s doim aniq 450 kadr beradi.
 */
class Exporter(private val p: Project, private val o: ExportOpts, private val dir: File) {
    /** Bo‘lak: [a, b) kadrlar. Uzun loyiha bo‘laklab kodlanadi, shunda xotirada bir paytda 3-4 klip turadi. */
    class Part(val a: Int, val b: Int)
    private var A = 0; private var B = 0
    private val fps = o.fps
    private val inputs = ArrayList<List<String>>()
    private val vf = ArrayList<String>()
    private val af = ArrayList<String>()
    private val gif = o.format == "gif"
    private val audioOnly = o.format == "mp3"
    private val size = p.size(if (gif) min(480, o.short) else o.short)
    private val W = size.first; private val H = size.second; private val base = min(W, H)
    val frames = fr(p.totalUs)
    val totalSec get() = frames.toDouble() / fps

    private fun fr(us: Long) = (us * fps / 1e6).roundToInt()
    /** Aniq [k] kadr. fps filtri oqim oxirida bitta kadrni yo‘qotishi mumkin, shuning uchun zaxira qo‘shib, keyin aniq kesiladi. */
    private fun exact(k: Int) = "setpts=PTS-STARTPTS,fps=$fps,tpad=stop_mode=clone:stop=4,trim=end_frame=$k"
    private fun input(vararg a: String): Int { inputs += a.toList(); return inputs.lastIndex }
    private fun even(v: Double) = max(2, (v / 2).roundToInt() * 2)
    private val fSec get() = 1.0 / fps

    /** Chegaralar o‘tish tugagan kadrda: hech qaysi o‘tish ikki bo‘lakka bo‘linmaydi. */
    fun parts(k: Int = if (o.short > 1080) 2 else 3): List<Part> {
        val r = ArrayList<Part>(); var a = 0; var n = 0
        for (s in p.segs) { n++; val e = fr(s.endUs); if ((n >= k || s.index == p.segs.lastIndex) && e > a) { r += Part(a, if (s.index == p.segs.lastIndex) frames else e); a = e; n = 0 } }
        return r
    }

    private fun args(maps: List<String>, enc: List<String>, graph: List<String>): List<String> {
        val a = arrayListOf("-y", "-hide_banner"); inputs.forEach { a += it }
        // FFmpegKit "-/filter_complex fayl" shaklini tanimaydi, shuning uchun graf bevosita beriladi
        return a + listOf("-filter_complex", graph.joinToString(";")) + maps + enc
    }
    private fun reset() { inputs.clear(); vf.clear(); af.clear(); clipIn.fill(-1); pipIn.clear() }

    suspend fun video(q: Part, out: File, idx: Int): List<String> {
        if (p.clips.isEmpty()) throw FfError(tr("Loyihada video yo‘q", "В проекте нет видео"))
        reset(); A = q.a; B = q.b; tag = "b$idx"; dir.mkdirs(); clips(); join(); layers()
        return args(listOf("-map", "[vout]", "-frames:v", "${B - A}"), listOf("-an", "-c:v", "libx264", "-preset", if (o.short > 1080 || gif) "ultrafast" else "veryfast", "-crf", if (gif) "12" else "${o.crf}", "-profile:v", "high", "-pix_fmt", "yuv420p", "-fps_mode", "passthrough", "-g", "${fps * 2}",
            "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-video_track_timescale", "${fps * 512}", out.path), vf)
    }
    fun sound(out: File): List<String> { reset(); A = 0; B = frames; dir.mkdirs(); audio(); return args(listOf("-map", "[aout]"), listOf("-vn") + (if (audioOnly) listOf("-c:a", "libmp3lame", "-q:a", "2") else listOf("-c:a", "aac", "-b:a", "192k", "-ar", "44100", "-ac", "2")) + out.path, af) }
    private var tag = ""

    // ---------- Asosiy yo‘l ----------
    private val clipIn = IntArray(p.clips.size) { -1 }

    private fun clips() {
        for (s in p.segs) {
            val c = s.clip; val i = s.index
            val fs = fr(s.startUs); val fe = fr(s.endUs); if (fe <= A || fs >= B) continue
            val nf = max(1, fe - fs); val u0 = max(0, A - fs); val u1 = min(nf, B - fs)
            val idx = if (c.isPhoto) input("-i", c.path) else input("-ss", sec(c.inUs), "-t", sec(min(c.outUs - c.inUs, ((u1 + 3) * 1e6 / fps * c.speed).toLong())), "-an", "-i", c.path)
            clipIn[i] = idx
            val pre = ArrayList<String>()
            if (c.hdr) {
                // HDR hisobi og‘ir: avval kerakli o‘lchamgacha kichraytiramiz
                val z = max(1f, if (c.keys.isEmpty()) c.zoom else c.keys.maxOf { it.s }) / min(c.cropW, c.cropH); val q = base * z * 1.2 / min(c.width, c.height)
                pre += if (q < .95) hdr(even(c.width * q), even(c.height * q)) else HDR
            }
            // Rasm bir marta tayyorlanadi, keyin xotiradagi kadr takrorlanadi: har kadrda qayta ochilmaydi
            val rep = "loop=loop=-1:size=1:start=0,setpts=N/($fps*TB),fps=$fps,trim=end_frame=$u1"; val moving = c.keys.size > 1
            if (!c.isPhoto) { pre += "setpts=(PTS-STARTPTS)/${n(c.speed.toDouble(), 5)}"; pre += "fps=$fps" } else pre += "format=yuv420p"
            when (((c.rotate % 360) + 360) % 360) { 90 -> pre += "transpose=1"; 180 -> { pre += "hflip"; pre += "vflip" }; 270 -> pre += "transpose=2" }
            if (c.flipH) pre += "hflip"
            if (c.flipV) pre += "vflip"
            if (c.cropW < .999f || c.cropH < .999f) pre += "crop=w=trunc(iw*${n(c.cropW.toDouble())}/2)*2:h=trunc(ih*${n(c.cropH.toDouble())}/2)*2:x=iw*${n(c.cropL.toDouble())}:y=ih*${n(c.cropT.toDouble())}"
            val color = Looks.ffColor(c)
            val a = c.aspect.toDouble(); val ca = W.toDouble() / H
            val wide = a > ca
            // "contain" yoki "cover" o‘lchami
            val cw = if (wide != c.fill) W.toDouble() else H * a
            val ch = cw / a
            val src = "[$idx:v]${pre.joinToString(",")}"
            val k0 = if (c.keys.isEmpty()) c.base else c.keys[0]
            val full = c.fill && !moving && k0.s >= .999f && covers(cw * k0.s, ch * k0.s, k0)
            val near = !moving && abs(cw * k0.s - W) < 3 && abs(ch * k0.s - H) < 3 && abs(k0.x) < .002f && abs(k0.y) < .002f
            when {
                near -> vf += "$src,scale=$W:$H:flags=bicubic,setsar=1${tail(color)}[q$i]"
                full -> {
                    val r = visible(cw * k0.s, ch * k0.s, k0)
                    vf += "$src,crop=w=iw*${n(r[2])}:h=ih*${n(r[3])}:x=iw*${n(r[0])}:y=ih*${n(r[1])},scale=$W:$H:flags=bicubic,setsar=1${tail(color)}[q$i]"
                }
                else -> {
                    val bg: String
                    if (p.bgBlur) {
                        val sw = even(W / 6.0); val sh = even(H / 6.0); val br = min(8, min(sw, sh) / 5)
                        vf += "$src${tail(color)}${if (c.isPhoto && moving) ",$rep" else ""},split[f$i][g$i]"
                        vf += "[g$i]scale=$sw:$sh:force_original_aspect_ratio=increase,crop=$sw:$sh,boxblur=$br:2:${br / 2}:2,scale=$W:$H,setsar=1,eq=brightness=-0.08,format=yuv420p[gb$i]"
                        bg = "[f$i]"
                    } else {
                        vf += "color=c=${hex(p.bgColor)}:s=${W}x$H:r=$fps:d=${if (c.isPhoto && !moving) n(fSec, 6) else n((nf + 2) * fSec)},format=yuv420p,setsar=1[gb$i]"
                        bg = "$src${tail(color)}${if (c.isPhoto && moving) ",$rep" else ""},"
                    }
                    val head = bg
                    if (!moving) {
                        val fw = cw * k0.s; val fh = ch * k0.s
                        val r = visible(fw, fh, k0)
                        val vw = even(fw * r[2]); val vh = even(fh * r[3])
                        val x = ((W - fw) / 2 + k0.x * W + r[0] * fw).roundToInt(); val y = ((H - fh) / 2 + k0.y * H + r[1] * fh).roundToInt()
                        val cr = if (r[2] < .999 || r[3] < .999) "crop=w=iw*${n(r[2])}:h=ih*${n(r[3])}:x=iw*${n(r[0])}:y=ih*${n(r[1])}," else ""
                        vf += "$head${cr}scale=$vw:$vh:flags=bicubic,setsar=1[ff$i]"
                        vf += "[gb$i][ff$i]overlay=x=$x:y=$y:shortest=1[q$i]"
                    } else {
                        val sx = Keys.expr(c.keys, 0.0) { it.s }; val x = Keys.expr(c.keys, 0.0) { it.x }; val y = Keys.expr(c.keys, 0.0) { it.y }
                        vf += "${head}scale=w='max(2,trunc(${n(cw)}*($sx)/2)*2)':h='max(2,trunc(${n(ch)}*($sx)/2)*2)':eval=frame:flags=bilinear,setsar=1[ff$i]"
                        vf += "[gb$i][ff$i]overlay=x='(W-w)/2+($x)*W':y='(H-h)/2+($y)*H':eval=frame:shortest=1[q$i]"
                    }
                }
            }
            var lab = "[q$i]"
            val big = c.isPhoto && !moving && c.motion != "none" && base <= 1080 // harakat silliq bo‘lishi uchun ikki barobar kattaroq asos
            if (c.isPhoto && !moving) { vf += "[q$i]${if (big && c.effect == "none") "scale=${W * 2}:${H * 2}:flags=bicubic," else ""}$rep[qq$i]"; lab = "[qq$i]" }
            when (c.effect) {
                "glow" -> { vf += "${lab}format=gbrp,split[gla$i][glb$i]"; vf += "[glb$i]gblur=sigma=${n(16.0 * W / 1080)}[glc$i]"; vf += "[gla$i][glc$i]blend=all_mode=screen:all_opacity=0.45,format=yuv420p[gl$i]"; lab = "[gl$i]" }
                "mirror" -> { vf += "${lab}crop=w=trunc(iw/4)*2:h=ih:x=0:y=0,split[ma$i][mb$i]"; vf += "[mb$i]hflip[mc$i]"; vf += "[ma$i][mc$i]hstack,scale=$W:$H[mm$i]"; lab = "[mm$i]" }
            }
            val e = ArrayList(Looks.ffEffect(c, W, H, fps))
            if (o.format != "gif" || c.motion != "none") Looks.ffMotion(c.motion, nf, W, H, fps)?.let { e += it }
            if (!c.isPhoto) e += "tpad=stop_mode=clone:stop_duration=${n(nf * fSec + .5)}"; e += "trim=start_frame=$u0:end_frame=$u1"; e += exact(u1 - u0); e += "setsar=1"; e += "format=yuv420p"
            vf += "$lab${e.joinToString(",")}[v$i]"
        }
    }

    private fun tail(l: List<String>) = if (l.isEmpty()) "" else "," + l.joinToString(",")
    private fun covers(w: Double, h: Double, k: Key): Boolean {
        val l = (W - w) / 2 + k.x * W; val t = (H - h) / 2 + k.y * H
        return l <= 1 && t <= 1 && l + w >= W - 1 && t + h >= H - 1
    }
    /** Kontentning kadrga tushadigan qismi: x, y, w, h (ulushda). */
    private fun visible(w: Double, h: Double, k: Key): DoubleArray {
        val l = (W - w) / 2 + k.x * W; val t = (H - h) / 2 + k.y * H
        val x0 = max(0.0, -l) / w; val y0 = max(0.0, -t) / h
        val x1 = min(w, W - l) / w; val y1 = min(h, H - t) / h
        return doubleArrayOf(x0.coerceIn(0.0, .98), y0.coerceIn(0.0, .98), (x1 - x0).coerceIn(.02, 1.0), (y1 - y0).coerceIn(.02, 1.0))
    }

    private fun join() {
        // Kesim bilan ulangan ketma-ketliklar concat, ular orasi xfade.
        val sg = p.segs.filter { fr(it.endUs) > A && fr(it.startUs) < B }; var cur = ""; var i = 0; var g = 0
        while (i < sg.size) {
            var j = i; while (j < sg.lastIndex && sg[j].overlapUs == 0L) j++
            val run = if (j == i) "[v${sg[i].index}]" else { vf += (i..j).joinToString("") { "[v${sg[it].index}]" } + "concat=n=${j - i + 1}:v=1:a=0,${exact(min(B, fr(sg[j].endUs)) - max(A, fr(sg[i].startUs)))}[r$g]"; "[r$g]" }
            cur = if (g == 0) run else {
                val a = sg[i - 1]; val off = fr(sg[i].startUs); val d = max(1, fr(a.endUs) - off)
                vf += "$cur${run}xfade=transition=${Looks.xfade(a.clip.transition)}:duration=${n(d * fSec, 6)}:offset=${n((off - A) * fSec, 6)},${exact(min(B, fr(sg[j].endUs)) - A)}[x$g]"; "[x$g]"
            }
            g++; i = j + 1
        }
        vf += "${cur}format=yuv420p,setpts=PTS-STARTPTS+${n(A * fSec, 6)}/TB[base]"
    }

    // ---------- Qatlamlar ----------
    private suspend fun layers() {
        var cur = "[base]"
        for ((i, l) in p.layers.withIndex()) {
            coroutineContext.ensureActive()
            val s = p.startOf(l); val e = min(p.endOf(l), p.totalUs)
            val f0 = fr(s); val f1 = fr(e)
            if (f1 <= f0 || f1 <= A || f0 >= B || l.opacity <= 0f && l.keys.isEmpty()) continue
            cur = layer(cur, i, l, f0, f1, s, e) ?: cur
        }
        vf += "${cur}${exact(B - A)},format=yuv420p,setparams=range=tv:color_primaries=bt709:color_trc=bt709:colorspace=bt709[vout]"
    }

    private suspend fun layer(base0: String, i: Int, l: Layer, f0: Int, f1: Int, sUs: Long, eUs: Long): String? {
        val t0 = f0 * fSec; val t1 = f1 * fSec; val dur = t1 - t0
        val keyed = l.keys.size > 1
        val k0 = if (l.keys.isEmpty()) l.base else l.keys[0]
        val vs = Keys.varies(l.keys) { it.s }; val vr = Keys.varies(l.keys) { it.r }; val vo = Keys.varies(l.keys) { it.o }
        val pop = l.animIn == "pop" || l.animOut == "pop"
        val sref = if (vs) l.keys.maxOf { it.s } else k0.s
        val fade = min(Render.FADE.toDouble(), dur / 2)
        val seq = l.kind == LayerKind.MEME || (l.kind == LayerKind.TEXT && l.textAnim != "none")
        // Bo‘lakka tushadigan qismi: g0..g1, qolgani o‘qilmaydi
        val g0 = max(f0, A); val g1 = min(f1, B); val skip = g0 - f0; val len = g1 - g0; var from = g0 * fSec; val loop = "loop=loop=-1:size=1:start=0,setpts=N/($fps*TB),fps=$fps,trim=end_frame=$len"
        val ch = ArrayList<String>(); val idx: Int
        var rotated = false; var single = false
        var bmpW = 0; var bmpH = 0

        if (l.kind == LayerKind.VIDEO) {
            val at = min(l.inUs + (skip * 1e6 / fps * l.speed).toLong(), max(0, l.srcDurUs - 60_000)); idx = input("-ss", sec(at), "-t", n(min(len * fSec * l.speed + .1, max(.05, (l.srcDurUs - at) / 1e6))), "-an", "-i", l.path)
            pipIn[i] = idx
            val (fw, fh) = Render.mediaSize(l, base, sref); val w = even(fw.toDouble()); val h = even(fh.toDouble()); bmpW = w; bmpH = h
            ch += "setpts=(PTS-STARTPTS)/${n(l.speed.toDouble(), 5)}"; ch += "fps=$fps"
            if (l.cropR - l.cropL < .999f || l.cropB - l.cropT < .999f) ch += "crop=w=iw*${n((l.cropR - l.cropL).toDouble())}:h=ih*${n((l.cropB - l.cropT).toDouble())}:x=iw*${n(l.cropL.toDouble())}:y=ih*${n(l.cropT.toDouble())}"
            ch += "scale=$w:$h"; ch += "setsar=1"
            if (l.chroma) { ch += "format=yuv444p"; ch += "chromakey=color=${hex(l.chromaColor)}:similarity=${n(l.chromaSim.coerceIn(.01f, 1f).toDouble(), 3)}:blend=${n(l.chromaBlend.coerceIn(0f, 1f).toDouble(), 3)}" }
            ch += "format=rgba"
            ch += "tpad=stop_mode=clone:stop_duration=${n(len * fSec + .5)}"; ch += "trim=end_frame=$len"
            var lab = "[$idx:v]"
            if (l.mask != "none") {
                val m = save(Render.maskBitmap(l.mask, w, h), "niqob_${tag}_$i"); val mi = input("-i", m)
                vf += "$lab${ch.joinToString(",")},split[pc$i][pa$i]"; vf += "[pa$i]alphaextract[al$i]"; vf += "[$mi:v]format=gray,scale=$w:$h,$loop[mk$i]"
                vf += "[al$i][mk$i]blend=all_mode=multiply:shortest=1[am$i]"; vf += "[pc$i][am$i]alphamerge[pm$i]"; lab = "[pm$i]"; ch.clear()
            }
            if (l.border > 0f) {
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Render.drawBorder(Canvas(b), l, w.toFloat(), h.toFloat())
                val bi = input("-i", save(b, "ramka_${tag}_$i"))
                vf += "$lab${ch.ifEmpty { listOf("null") }.joinToString(",")}[pb$i]"; vf += "[pb$i][$bi:v]overlay=0:0:eof_action=repeat:format=auto,format=rgba[pr$i]"; lab = "[pr$i]"; ch.clear()
            }
            srcLab = lab
        } else if (seq) {
            val sd = File(dir, "seq_${tag}_$i").apply { mkdirs() }
            val sf = min(fps, if (l.kind == LayerKind.MEME) 24 else 15)
            val cnt = max(1, ceil(dur * sf).toInt()); val lay = l.copy(startUs = sUs, endUs = eUs)
            val k0i = (skip.toDouble() / fps * sf).toInt(); val k1 = min(cnt, ceil((g1 - f0).toDouble() / fps * sf).toInt() + 1); from = f0 * fSec + k0i.toDouble() / sf
            for (k in k0i until k1) {
                coroutineContext.ensureActive()
                val t = (k * 1e6 / sf).toLong()
                val b = Render.render(lay, base, W, sref, if (l.textAnim == "typewriter") Render.revealAt(lay, t) else -1, if (l.textAnim == "karaoke") Render.karaokeAt(lay, t) else -1f, t) ?: return null
                bmpW = max(bmpW, b.width); bmpH = max(bmpH, b.height); FileOutputStream(File(sd, "s_%05d.png".format(k))).use { b.compress(Bitmap.CompressFormat.PNG, 60, it) }; b.recycle()
            }
            idx = input("-framerate", "$sf", "-start_number", "$k0i", "-i", File(sd, "s_%05d.png").path)
            ch += "fps=$fps"; ch += "format=rgba"; ch += "tpad=stop_mode=clone:stop_duration=1"; srcLab = "[$idx:v]"
        } else {
            var b = Render.render(l, base, W, sref) ?: return null
            if (!vr && k0.r != 0f) { b = rotate(b, k0.r); rotated = true }
            if (!vo && k0.o < .999f) b = fadeBitmap(b, k0.o)
            bmpW = b.width; bmpH = b.height
            val f = save(b, "q_${tag}_$i"); b.recycle()
            single = !vs && !vr && !vo && !pop && l.animIn == "none" && l.animOut == "none"
            idx = input("-i", f)
            ch += "format=rgba"; if (single) from = g0 * fSec else ch += loop; srcLab = "[$idx:v]"
        }
        val pre = !(l.kind == LayerKind.VIDEO || seq)
        ch += "setpts=PTS-STARTPTS+${n(from, 6)}/TB"
        // Shaffoflik
        if (vo) {
            val cmd = File(dir, "op_${tag}_$i.txt"); val sb = StringBuilder()
            for (f in g0 until g1) sb.append("${n(f * fSec, 5)} colorchannelmixer@o$i aa ${n(Keys.at(l.keys, ((f - f0) * 1e6 / fps).toLong(), k0).o.toDouble(), 3)};\n")
            cmd.writeText(sb.toString()); ch += "sendcmd=f=${cmd.path}"; ch += "colorchannelmixer@o$i=aa=${n(k0.o.toDouble(), 3)}"
        } else if (!pre && k0.o < .999f) ch += "colorchannelmixer=aa=${n(k0.o.toDouble(), 3)}"
        if (l.animIn in FADES) ch += "fade=t=in:st=${n(t0)}:d=${n(fade)}:alpha=1"
        if (l.animOut in FADES) ch += "fade=t=out:st=${n(t1 - fade)}:d=${n(fade)}:alpha=1"
        // Avval burilish (o‘lcham doimiy), keyin masshtab: rotate filtri o‘zgaruvchan o‘lchamni qabul qilmaydi
        if (vr) {
            val d = even(ceil(hypot(bmpW.toDouble(), bmpH.toDouble())))
            ch += "rotate=a='(${Keys.expr(l.keys, t0) { it.r }})*PI/180':c=black@0:ow=$d:oh=$d"; bmpW = d; bmpH = d
        } else if (!rotated && k0.r != 0f) {
            val rad = k0.r * PI / 180; val rw = even(abs(bmpW * cos(rad)) + abs(bmpH * sin(rad)) + 1); val rh = even(abs(bmpW * sin(rad)) + abs(bmpH * cos(rad)) + 1)
            ch += "rotate=a=${n(rad, 5)}:c=black@0:ow=$rw:oh=$rh"; bmpW = rw; bmpH = rh
        }
        if (vs || pop) {
            val e = (if (vs) "(${Keys.expr(l.keys, t0) { it.s }})/${n(sref.toDouble())}" else "1") + popExpr(l, t0, t1)
            ch += "scale=w='max(2,trunc($bmpW*($e)/2)*2)':h='max(2,trunc($bmpH*($e)/2)*2)':eval=frame"
        }
        vf += "$srcLab${ch.ifEmpty { listOf("null") }.joinToString(",")}[ol$i]"
        // Joylashuv
        var x = if (Keys.varies(l.keys) { it.x }) "(${Keys.expr(l.keys, t0) { it.x }})*$W-overlay_w/2" else "${n(k0.x.toDouble() * W, 1)}-overlay_w/2"
        var y = if (Keys.varies(l.keys) { it.y }) "(${Keys.expr(l.keys, t0) { it.y }})*$H-overlay_h/2" else "${n(k0.y.toDouble() * H, 1)}-overlay_h/2"
        val inP = "(1-min(1,max(0,(t-${n(t0)})/${n(fade)})))"; val outP = "(1-min(1,max(0,(${n(t1)}-t)/${n(fade)})))"
        when (l.animIn) { "slideup" -> y += "+${n(H * .12)}*$inP"; "slideright" -> x += "-${n(W * .2)}*$inP" }
        when (l.animOut) { "slidedown" -> y += "+${n(H * .12)}*$outP"; "slideleft" -> x += "-${n(W * .2)}*$outP" }
        val en = "enable='between(t,${n(t0 - fSec / 2)},${n(t1 - fSec / 2)})'"
        val eof = if (single) "repeat" else "pass"
        if (l.blend == "normal" || !l.media) {
            vf += "$base0[ol$i]overlay=x='$x':y='$y':eval=${if (single) "init" else "frame"}:eof_action=$eof:format=auto:$en[l$i]"
        } else {
            vf += "color=c=${Looks.blendNeutral(l.blend)}:s=${W}x$H:r=$fps:d=${n((B - A) * fSec + .1)},setpts=PTS+${n(A * fSec, 6)}/TB,format=rgba[nc$i]"
            vf += "[nc$i][ol$i]overlay=x='$x':y='$y':eval=frame:eof_action=$eof:format=rgb:$en,format=gbrp[ob$i]"
            vf += "${base0}format=gbrp[bb$i]"
            vf += "[bb$i][ob$i]blend=all_mode=${l.blend}:shortest=1:$en,format=yuv420p[l$i]"
        }
        return "[l$i]"
    }
    private var srcLab = ""
    private val pipIn = HashMap<Int, Int>()

    private fun popExpr(l: Layer, a: Double, b: Double): String {
        fun q(u: String) = "*(1-pow(1-$u,3)*0.5+0.12*sin($u*PI))"
        var r = ""
        if (l.animIn == "pop") r += q("min(1,max(0,(t-${n(a)})/${Render.POP}))")
        if (l.animOut == "pop") r += q("min(1,max(0,(${n(b)}-t)/${Render.POP}))")
        return r
    }

    private fun save(b: Bitmap, name: String): String = File(dir, "$name.png").also { f -> FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path
    private fun rotate(b: Bitmap, r: Float): Bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(r) }, true).also { if (it !== b) b.recycle() }
    private fun fadeBitmap(b: Bitmap, a: Float): Bitmap {
        val r = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(r).drawBitmap(b, 0f, 0f, Paint().apply { alpha = (a * 255).roundToInt() }); b.recycle(); return r
    }

    // ---------- Ovoz ----------
    private fun audio() {
        val main = ArrayList<String>(); val music = ArrayList<String>()
        val fmt = "aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo"
        fun smp(us: Long) = (us * 44100 / 1e6).roundToLong()
        fun place(us: Long) = "adelay=delays=${smp(us)}S:all=1"
        for (s in p.segs) {
            val c = s.clip; if (c.isPhoto || !c.hasAudio || c.muted || c.volume <= 0f) continue
            val i = if (clipIn[s.index] >= 0) clipIn[s.index] else input("-ss", sec(c.inUs), "-t", sec(c.outUs - c.inUs), "-vn", "-i", c.path)
            val d = c.durUs / 1e6; val ch = arrayListOf("asetpts=PTS-STARTPTS", fmt)
            if (c.denoise) ch += Looks.denoiseChain
            Ff.atempo(c.speed.toDouble()).let { if (it.isNotEmpty()) ch += it }
            ch += Looks.ffAudioFx(c.audioFx)
            if (c.volume != 1f) ch += "volume=${n(c.volume.toDouble(), 3)}"
            ch += "atrim=end=${n(d, 5)}"
            val before = p.segs.getOrNull(s.index - 1)?.overlapUs ?: 0
            // Qisqa silliqlash kesim joyidagi "chiq" etgan tovushni yo‘qotadi.
            ch += "afade=t=in:st=0:d=${n(max(.008, before / 1e6))}:curve=tri"
            val fo = max(.008, s.overlapUs / 1e6); ch += "afade=t=out:st=${n(max(0.0, d - fo))}:d=${n(fo)}:curve=tri"
            ch += place(s.startUs); af += "[$i:a]${ch.joinToString(",")}[ca${s.index}]"; main += "[ca${s.index}]"
        }
        for ((k, l) in p.layers.withIndex()) {
            if (l.kind != LayerKind.VIDEO || !l.hasAudio || l.volume <= 0f) continue
            val st = p.startOf(l); val en = min(p.endOf(l), p.totalUs); if (en <= st) continue
            val i = pipIn[k] ?: input("-ss", sec(l.inUs), "-t", sec(((en - st) * l.speed).toLong()), "-vn", "-i", l.path)
            val ch = arrayListOf("asetpts=PTS-STARTPTS", fmt); Ff.atempo(l.speed.toDouble()).let { if (it.isNotEmpty()) ch += it }
            if (l.volume != 1f) ch += "volume=${n(l.volume.toDouble(), 3)}"
            ch += "atrim=end=${sec(en - st)}"; ch += place(st); af += "[$i:a]${ch.joinToString(",")}[lp$k]"; main += "[lp$k]"
        }
        for ((k, a) in p.audios.withIndex()) {
            if (a.muted || a.volume <= 0f || a.startUs >= p.totalUs) continue
            val d = min(a.durUs, p.totalUs - a.startUs)
            val i = input("-ss", sec(a.inUs), "-t", sec(d), "-vn", "-i", a.path); val ch = arrayListOf("asetpts=PTS-STARTPTS", fmt)
            if (a.denoise) ch += Looks.denoiseChain
            ch += Looks.ffAudioFx(a.audioFx)
            if (a.volume != 1f) ch += "volume=${n(a.volume.toDouble(), 3)}"
            ch += "atrim=end=${sec(d)}"
            ch += "afade=t=in:st=0:d=${n(max(.008, min(a.fadeInUs, d / 2) / 1e6))}"
            // Trek video tugashi bilan uzilsa ham, chiqish keskin bo‘lmaydi.
            val fo = max(.02, min(a.fadeOutUs, d / 2) / 1e6); ch += "afade=t=out:st=${n(d / 1e6 - fo)}:d=${n(fo)}"
            ch += place(a.startUs); af += "[$i:a]${ch.joinToString(",")}[mu$k]"; (if (a.voice) main else music) += "[mu$k]"
        }
        val T = n(totalSec, 6)
        fun mix(l: List<String>, out: String) { af += l.joinToString("") + (if (l.size > 1) "amix=inputs=${l.size}:duration=longest:dropout_transition=0:normalize=0," else "") + "apad,atrim=end=$T[$out]" }
        val end = "alimiter=limit=0.97:level=0,aresample=44100,asetpts=N/SR/TB[aout]"
        if (main.isEmpty() && music.isEmpty()) { af += "anullsrc=r=44100:cl=stereo,atrim=end=$T[aout]"; return }
        if (main.isNotEmpty()) mix(main, "mainx"); if (music.isNotEmpty()) mix(music, "musx")
        when {
            music.isEmpty() -> af += "[mainx]$end"
            main.isEmpty() -> af += "[musx]$end"
            p.duck -> {
                af += "[mainx]asplit=2[m1][sc]"
                af += "[musx][sc]sidechaincompress=threshold=0.02:ratio=12:attack=20:release=400:makeup=1[musd]"
                af += "[m1][musd]amix=inputs=2:duration=first:dropout_transition=0:normalize=0,$end"
            }
            else -> af += "[mainx][musx]amix=inputs=2:duration=first:dropout_transition=0:normalize=0,$end"
        }
    }

    companion object {
        private val FADES = setOf("fade", "slideup", "slideright", "slidedown", "slideleft")
/** HDR ranglarni oddiy ekranga moslaydi. Rang matritsasi ochiq beriladi: kichraytirish filtri uni yo‘qotib qo‘yadi, ba’zi videolarda esa umuman yozilmagan. */
        const val HDR = "setparams=color_primaries=bt2020:colorspace=bt2020nc,zscale=t=linear:npl=203:min=bt2020nc:pin=bt2020,format=gbrpf32le,zscale=p=bt709,tonemap=tonemap=mobius:desat=0,zscale=t=bt709:m=bt709:r=tv,format=yuv420p"
        /** [w] berilsa, avval kichraytiriladi: HDR hisobi og‘ir. */
        fun hdr(w: Any = 0, h: Any = 0) = if (w == 0) HDR else "setparams=color_primaries=bt2020:colorspace=bt2020nc,scale=$w:$h:out_color_matrix=bt2020,$HDR"
        fun hex(c: Int) = "0x%06X".format(c and 0xFFFFFF)

        /** To‘liq eksport: natija [out] fayliga yoziladi, bekor qilinsa chala fayl o‘chiriladi. */
        suspend fun export(p: Project, o: ExportOpts, tmp: File, out: File, onP: (Float) -> Unit) = try { once(p, o, tmp, out, onP) } catch (e: FfError) {
            // Rang moslash biror videoga to‘g‘ri kelmasa, eksport to‘xtab qolmaydi: o‘sha videolar moslashsiz yoziladi
            if (p.clips.none { it.hdr } || !listOf("zscale", "tonemap", "colorspace").any { it in e.log }) throw e
            out.delete(); once(p.copy(clips = p.clips.map { it.copy(hdr = false) }), o, tmp, out, onP)
        }

        private suspend fun once(p: Project, o: ExportOpts, tmp: File, out: File, onP: (Float) -> Unit) {
            val miss = p.files().filter { !File(it).exists() }.toSet()
            val bad = (p.clips.filter { it.path in miss }.map { it.name } + p.layers.filter { it.path in miss }.map { it.path.substringAfterLast('/') } + p.audios.filter { it.path in miss }.map { it.name })
            if (bad.isNotEmpty()) throw FfError(tr("Fayl topilmadi: ", "Файл не найден: ") + bad.joinToString(", ") + tr(". Uni qayta bog‘lang.", ". Привяжите его заново."))
            val dir = File(tmp, "eksport_${System.nanoTime()}")
            var ok = false
            try {
                val x = Exporter(p, o, dir)
                dir.mkdirs(); if (p.clips.isEmpty()) throw FfError(tr("Loyihada video yo‘q", "В проекте нет видео"))
                if (o.format == "mp3") Ff.run(x.sound(out), (x.totalSec * 1e6).toLong()) { onP(it * .98f) }
                else if (p.gl) {
                    // Tasvir OpenGL bilan chiziladi; murakkab qatlamlar (PiP, aralashtirish) qolsa, ularni FFmpeg ustiga qo‘shadi
                    val (own, rest) = Scene.split(p); val v = File(dir, "gl.mp4"); val part = if (rest.isEmpty()) .92f else .55f
                    GlExport.video(p, if (rest.isEmpty()) o else o.copy(quality = 2), own, x.frames, v) { onP(it * part) }; var src = v
                    if (rest.isNotEmpty()) { val i = Ff.probe(v.path)!!; val us = x.frames * US / o.fps; src = File(dir, "gl2.mp4")
                        val q = p.copy(clips = listOf(Clip(path = v.path, srcDurUs = i.durUs, outUs = min(us, i.durUs), hasAudio = false, width = i.width, height = i.height, fill = true)), layers = rest, audios = emptyList(), coverUs = -1)
                        export(q, o.copy(format = "mp4"), tmp, src) { onP(part + it * (.92f - part)) } }
                    if (o.format == "gif") Ff.run(listOf("-y", "-i", src.path, "-filter_complex", "[0:v]fps=${min(15, o.fps)},split[ga][gb];[ga]palettegen=stats_mode=diff[pal];[gb][pal]paletteuse=dither=bayer:bayer_scale=4", "-loop", "0", out.path), (x.totalSec * 1e6).toLong()) { onP(.92f + it * .06f) }
                    else { val snd = File(dir, "ovoz.m4a"); Ff.run(x.sound(snd), (x.totalSec * 1e6).toLong()) { onP(.92f + it * .05f) }; Ff.run(listOf("-y", "-i", src.path, "-i", snd.path, "-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-movflags", "+faststart", out.path)) }
                }
                else {
                    val qs = x.parts(); val list = StringBuilder("ffconcat version 1.0\n"); val tot = x.frames.toFloat()
                    for ((i, q) in qs.withIndex()) {
                        coroutineContext.ensureActive(); val f = File(dir, "b_$i.mp4")
                        Ff.run(x.video(q, f, i), ((q.b - q.a) * 1e6 / o.fps).toLong()) { onP((q.a + (q.b - q.a) * it) / tot * .92f) }
                        list.append("file '${f.path}'\nduration ${n((q.b - q.a).toDouble() / o.fps, 6)}\n")
                        dir.listFiles()?.filter { it.name.startsWith("seq_b${i}_") }?.forEach { it.deleteRecursively() }
                    }
                    val lf = File(dir, "royxat.txt").apply { writeText(list.toString()) }; val src = listOf("-y", "-f", "concat", "-safe", "0", "-i", lf.path)
                    if (o.format == "gif") Ff.run(src + listOf("-filter_complex", "[0:v]split[ga][gb];[ga]palettegen=stats_mode=diff[pal];[gb][pal]paletteuse=dither=bayer:bayer_scale=4", "-loop", "0", out.path), (x.totalSec * 1e6).toLong()) { onP(.92f + it * .06f) }
                    else {
                        val snd = File(dir, "ovoz.m4a"); Ff.run(x.sound(snd), (x.totalSec * 1e6).toLong()) { onP(.92f + it * .05f) }
                        Ff.run(src + listOf("-i", snd.path, "-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-movflags", "+faststart", out.path))
                    }
                }
                if (o.format == "mp4" && p.coverUs >= 0) cover(p, out, dir)
                ok = out.length() > 0
                if (!ok) throw FfError(tr("Video yaratilmadi", "Видео не создано"))
                onP(1f)
            } finally {
                dir.deleteRecursively(); if (!ok) out.delete()
            }
        }

        /** Muqova: rolikka kadr qo‘shmaydi, faqat fayl rasmi sifatida yoziladi. */
        private suspend fun cover(p: Project, out: File, dir: File) {
            val jpg = File(dir, "muqova.jpg"); val r = File(dir, "muqovali.mp4")
            runCatching {
                Ff.run(listOf("-y", "-ss", sec(min(p.coverUs, p.totalUs - 50_000)), "-i", out.path, "-frames:v", "1", "-q:v", "3", jpg.path))
                Ff.run(listOf("-y", "-i", out.path, "-i", jpg.path, "-map", "0", "-map", "1", "-c", "copy", "-c:v:1", "mjpeg", "-disposition:v:1", "attached_pic", "-movflags", "+faststart", r.path))
                if (r.length() > out.length() / 2) r.copyTo(out, true)
            }
        }
    }
}
