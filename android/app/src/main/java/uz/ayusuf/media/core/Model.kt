package uz.ayusuf.media.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

const val SCHEMA_VERSION = 1
const val US = 1_000_000L
const val PHOTO_MAX_US = 60 * US
const val MIN_CLIP_US = 100_000L

fun newId(): String = UUID.randomUUID().toString().take(12)

/** Kalit kadr: t klip/qatlam boshidan mikrosoniyada; x,y kadr ulushida; s masshtab; r gradus; o shaffoflik. */
data class Key(val t: Long, val x: Float, val y: Float, val s: Float, val r: Float = 0f, val o: Float = 1f)

data class Adjust(
    val brightness: Float = 0f, val contrast: Float = 1f, val saturation: Float = 1f,
    val warmth: Float = 0f, val vignette: Float = 0f, val sharpen: Float = 0f,
) {
    fun toJson() = JSONObject().put("b", brightness).put("c", contrast).put("s", saturation)
        .put("w", warmth).put("v", vignette).put("sh", sharpen)

    companion object {
        fun of(j: JSONObject?) = if (j == null) Adjust() else Adjust(
            j.f("b", 0f), j.f("c", 1f), j.f("s", 1f), j.f("w", 0f), j.f("v", 0f), j.f("sh", 0f))
    }
}

private fun JSONObject.f(k: String, d: Float) = optDouble(k, d.toDouble()).toFloat()
private fun JSONObject.str(k: String, d: String = "") = optString(k, d)

data class Clip(
    val id: String = newId(),
    val path: String,
    val name: String = "",
    val isPhoto: Boolean = false,
    val srcDurUs: Long,
    val hasAudio: Boolean = true,
    val width: Int = 1080,
    val height: Int = 1920,
    val inUs: Long = 0,
    val outUs: Long = srcDurUs,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val filter: String = "none",
    val filterAmount: Float = 1f,
    val adjust: Adjust = Adjust(),
    val effect: String = "none",
    val motion: String = "none",
    /** true — kadrni to‘ldirish, false — sig‘dirish */
    val fill: Boolean = false,
    val rotate: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    /** Shu klipdan keyingi o‘tish */
    val transition: String = "none",
    val transUs: Long = 600_000,
    val cropL: Float = 0f, val cropT: Float = 0f, val cropR: Float = 1f, val cropB: Float = 1f,
    val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f,
    val keys: List<Key> = emptyList(),
    val audioFx: String = "none",
    val denoise: Boolean = false,
    val hdr: Boolean = false,
    /** Avtomontajda qulflangan lavha */
    val locked: Boolean = false,
    /** Titroqni kamaytirish/fon kabi ishlovdan oldingi fayl: solishtirish va qaytarish uchun */
    val origPath: String = "", val origIn: Long = 0, val origOut: Long = 0,
    /** Ko‘rinishi olingan shablon (ramka, donadorlik…) va tezlik egri chizig‘i */
    val tpl: String = "", val ramp: String = "none",
) {
    val durUs: Long get() = max(MIN_CLIP_US / 2, ((outUs - inUs) / speed.toDouble()).roundToLong())
    val rotated: Boolean get() = rotate % 180 != 0
    val cropW: Float get() = cropR - cropL
    val cropH: Float get() = cropB - cropT
    /** Kesish va burishdan keyingi nisbat */
    val aspect: Float
        get() {
            val w = max(1f, (if (rotated) height else width) * cropW)
            val h = max(1f, (if (rotated) width else height) * cropH)
            return w / h
        }
    val base: Key get() = Key(0, panX, panY, zoom)

    fun toJson(): JSONObject = JSONObject().put("id", id).put("sourceId", path.substringAfterLast('/')).put("path", path)
        .put("name", name).put("photo", isPhoto).put("srcUs", srcDurUs).put("aud", hasAudio).put("w", width).put("h", height)
        .put("inUs", inUs).put("outUs", outUs).put("speed", speed).put("vol", volume).put("mute", muted)
        .put("filter", filter).put("fa", filterAmount).put("adj", adjust.toJson()).put("fx", effect).put("motion", motion)
        .put("fill", fill).put("rot", rotate).put("fh", flipH).put("fv", flipV).put("tr", transition).put("trUs", transUs)
        .put("cl", cropL).put("ct", cropT).put("cr", cropR).put("cb", cropB).put("z", zoom).put("px", panX).put("py", panY)
        .put("keys", Keys.toJson(keys)).put("afx", audioFx).put("dn", denoise).put("hdr", hdr).put("lock", locked)
        .put("op", origPath).put("oi", origIn).put("oo", origOut).put("tpl", tpl).put("ramp", ramp)

    companion object {
        fun of(j: JSONObject): Clip {
            val src = j.optLong("srcUs", US)
            return Clip(
                j.str("id", newId()), j.str("path"), j.str("name"), j.optBoolean("photo"), src, j.optBoolean("aud", true),
                j.optInt("w", 1080), j.optInt("h", 1920), j.optLong("inUs"), j.optLong("outUs", src), j.f("speed", 1f),
                j.f("vol", 1f), j.optBoolean("mute"), j.str("filter", "none"), j.f("fa", 1f), Adjust.of(j.optJSONObject("adj")),
                j.str("fx", "none"), j.str("motion", "none"), j.optBoolean("fill"), j.optInt("rot"), j.optBoolean("fh"),
                j.optBoolean("fv"), j.str("tr", "none"), j.optLong("trUs", 600_000), j.f("cl", 0f), j.f("ct", 0f), j.f("cr", 1f),
                j.f("cb", 1f), j.f("z", 1f), j.f("px", 0f), j.f("py", 0f), Keys.of(j.optJSONArray("keys")), j.str("afx", "none"),
                j.optBoolean("dn"), j.optBoolean("hdr"), j.optBoolean("lock"), j.str("op"), j.optLong("oi"), j.optLong("oo"), j.str("tpl"), j.str("ramp", "none"))
        }
    }
}

enum class LayerKind { TEXT, EMOJI, IMAGE, VIDEO, MEME, BEZAK }

data class Layer(
    val id: String = newId(),
    val kind: LayerKind,
    val text: String = "",
    val path: String = "",
    val startUs: Long = 0,
    val endUs: Long = 3 * US,
    val cx: Float = 0.5f, val cy: Float = 0.5f,
    val scale: Float = 1f, val rotation: Float = 0f, val opacity: Float = 1f,
    val color: Int = -1, val font: Int = 0, val bold: Boolean = true, val italic: Boolean = false, val caps: Boolean = false,
    val bgOn: Boolean = false, val bgColor: Int = 0xCC000000.toInt(),
    val outline: Boolean = true, val outlineColor: Int = 0xFF000000.toInt(),
    val shadow: Boolean = false, val align: Int = 1,
    val animIn: String = "none", val animOut: String = "none", val textAnim: String = "none",
    val karaokeColor: Int = 0xFFFFD60A.toInt(),
    val srcDurUs: Long = 0, val inUs: Long = 0, val speed: Float = 1f,
    val vw: Int = 0, val vh: Int = 0, val volume: Float = 1f, val hasAudio: Boolean = false,
    val cropL: Float = 0f, val cropT: Float = 0f, val cropR: Float = 1f, val cropB: Float = 1f,
    val border: Float = 0f, val borderColor: Int = -1,
    val mask: String = "none", val blend: String = "normal",
    val chroma: Boolean = false, val chromaColor: Int = 0xFF00FF00.toInt(), val chromaSim: Float = 0.2f, val chromaBlend: Float = 0.1f,
    val keys: List<Key> = emptyList(),
    /** Butun video bo‘ylab turadi (logotip) */
    val pin: Boolean = false,
    /** Subtitr qatori */
    val sub: Boolean = false,
    /** Shablon yozuvining uslubi ([Kesma.styles]), bir urish soniyasi, shablon qo‘ygan qatlam belgisi */
    val kst: String = "", val beat: Float = .5f, val auto: Boolean = false,
) {
    val durUs get() = max(1L, endUs - startUs)
    val base: Key get() = Key(0, cx, cy, scale, rotation, opacity)
    val media get() = kind == LayerKind.IMAGE || kind == LayerKind.VIDEO
    /** Kesilgan tasvir nisbati: bo‘yi / eni */
    val ratioHW: Float
        get() {
            val w = if (vw > 0) vw else 16
            val h = if (vh > 0) vh else 9
            return (h * (cropB - cropT)) / max(0.01f, w * (cropR - cropL))
        }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("k", kind.name).put("t", text).put("path", path)
        .put("sUs", startUs).put("eUs", endUs).put("cx", cx).put("cy", cy).put("sc", scale).put("r", rotation).put("op", opacity)
        .put("col", color).put("font", font).put("b", bold).put("i", italic).put("caps", caps).put("bg", bgOn).put("bgc", bgColor)
        .put("ol", outline).put("olc", outlineColor).put("sh", shadow).put("al", align).put("ai", animIn).put("ao", animOut)
        .put("ta", textAnim).put("kc", karaokeColor).put("srcUs", srcDurUs).put("inUs", inUs).put("sp", speed).put("vw", vw).put("vh", vh)
        .put("vol", volume).put("aud", hasAudio).put("cl", cropL).put("ct", cropT).put("cr", cropR).put("cb", cropB)
        .put("bw", border).put("bwc", borderColor).put("mask", mask).put("blend", blend).put("ck", chroma).put("ckc", chromaColor)
        .put("cks", chromaSim).put("ckb", chromaBlend).put("keys", Keys.toJson(keys)).put("pin", pin).put("sub", sub).put("kst", kst).put("beat", beat).put("auto", auto)

    companion object {
        fun of(j: JSONObject) = Layer(
            j.str("id", newId()), runCatching { LayerKind.valueOf(j.str("k", "TEXT")) }.getOrDefault(LayerKind.TEXT),
            j.str("t"), j.str("path"), j.optLong("sUs"), j.optLong("eUs", 3 * US), j.f("cx", .5f), j.f("cy", .5f), j.f("sc", 1f),
            j.f("r", 0f), j.f("op", 1f), j.optInt("col", -1), j.optInt("font"), j.optBoolean("b", true), j.optBoolean("i"),
            j.optBoolean("caps"), j.optBoolean("bg"), j.optInt("bgc", 0xCC000000.toInt()), j.optBoolean("ol", true),
            j.optInt("olc", 0xFF000000.toInt()), j.optBoolean("sh"), j.optInt("al", 1), j.str("ai", "none"), j.str("ao", "none"),
            j.str("ta", "none"), j.optInt("kc", 0xFFFFD60A.toInt()), j.optLong("srcUs"), j.optLong("inUs"), j.f("sp", 1f), j.optInt("vw"),
            j.optInt("vh"), j.f("vol", 1f), j.optBoolean("aud"), j.f("cl", 0f), j.f("ct", 0f), j.f("cr", 1f), j.f("cb", 1f),
            j.f("bw", 0f), j.optInt("bwc", -1), j.str("mask", "none"), j.str("blend", "normal"), j.optBoolean("ck"),
            j.optInt("ckc", 0xFF00FF00.toInt()), j.f("cks", .2f), j.f("ckb", .1f), Keys.of(j.optJSONArray("keys")),
            j.optBoolean("pin"), j.optBoolean("sub"), j.str("kst"), j.f("beat", .5f), j.optBoolean("auto"))
    }
}

data class AudioTrack(
    val id: String = newId(), val path: String, val name: String, val srcDurUs: Long,
    val startUs: Long = 0, val inUs: Long = 0, val outUs: Long = srcDurUs, val volume: Float = 1f, val muted: Boolean = false,
    val fadeInUs: Long = 0, val fadeOutUs: Long = 0,
    /** Foydalanuvchi ovozi: musiqa shu paytda pasayadi */
    val voice: Boolean = false,
    val audioFx: String = "none", val denoise: Boolean = false, val beats: List<Long> = emptyList(), val auto: Boolean = false,
) {
    val durUs get() = max(1L, outUs - inUs)
    val endUs get() = startUs + durUs

    fun toJson(): JSONObject = JSONObject().put("id", id).put("path", path).put("name", name).put("srcUs", srcDurUs).put("sUs", startUs)
        .put("inUs", inUs).put("outUs", outUs).put("vol", volume).put("mute", muted).put("fi", fadeInUs).put("fo", fadeOutUs)
        .put("voice", voice).put("afx", audioFx).put("dn", denoise).put("beats", JSONArray(beats)).put("auto", auto)

    companion object {
        fun of(j: JSONObject): AudioTrack {
            val src = j.optLong("srcUs", US)
            val b = j.optJSONArray("beats")
            return AudioTrack(j.str("id", newId()), j.str("path"), j.str("name"), src, j.optLong("sUs"), j.optLong("inUs"),
                j.optLong("outUs", src), j.f("vol", 1f), j.optBoolean("mute"), j.optLong("fi"), j.optLong("fo"), j.optBoolean("voice"),
                j.str("afx", "none"), j.optBoolean("dn"), if (b == null) emptyList() else List(b.length()) { b.optLong(it) }, j.optBoolean("auto"))
        }
    }
}

enum class Ratio(val label: String, val w: Int, val h: Int) {
    R9_16("9:16", 9, 16), R16_9("16:9", 16, 9), R1_1("1:1", 1, 1), R4_5("4:5", 4, 5),
    R3_4("3:4", 3, 4), R4_3("4:3", 4, 3), R21_9("2.35:1", 47, 20), ORIGINAL("Asl", 0, 0);

    companion object { fun of(s: String) = entries.firstOrNull { it.name == s } ?: R9_16 }
}

/** Vaqt chizig‘idagi joylashgan klip. [overlapUs] — keyingi klip bilan o‘tish davomida ustma-ust turgan vaqt. */
data class Seg(val index: Int, val clip: Clip, val startUs: Long, val endUs: Long, val overlapUs: Long)

data class Project(
    val id: String = newId(), val name: String, val created: Long = System.currentTimeMillis(), val updated: Long = created,
    val ratio: Ratio = Ratio.R9_16, val bgBlur: Boolean = true, val bgColor: Int = 0xFF000000.toInt(),
    val clips: List<Clip> = emptyList(), val layers: List<Layer> = emptyList(), val audios: List<AudioTrack> = emptyList(),
    val duck: Boolean = true, val coverUs: Long = -1, val fps: Int = 30,
    /** Shablon retsepti nusxasi: katalog keyin o‘zgarsa ham qoralama buzilmaydi */
    val recipe: String = "", val export: ExportOpts = ExportOpts(),
) {
    val segs: List<Seg> by lazy {
        var t = 0L
        clips.mapIndexed { i, c ->
            val ov = if (i < clips.lastIndex) transAt(i) else 0L
            val s = Seg(i, c, t, t + c.durUs, ov)
            t += c.durUs - ov
            s
        }
    }

    /** O‘tish uzunligi qo‘shni kliplarning yarmidan oshmaydi. */
    fun transAt(i: Int): Long {
        if (i !in 0 until clips.lastIndex) return 0
        val c = clips[i]
        if (c.transition == "none") return 0
        val lim = min(c.durUs, clips[i + 1].durUs) / 2 + 2 // yaxlitlash uchun 2 µs
        val v = min(c.transUs, lim)
        return if (v < 66_000) 0 else v
    }

    val videoUs: Long get() = segs.lastOrNull()?.endUs ?: 0
    val totalUs: Long get() = videoUs
    /** Shablon ko‘rinishi bor: kadr OpenGL bilan chiziladi */
    val gl: Boolean by lazy { clips.any { it.tpl.isNotEmpty() || it.ramp != "none" || Kesma.isK(it.filter) || Kesma.isK(it.effect) || Kesma.isK(it.motion) || Kesma.isK(it.transition) } || layers.any { it.kind == LayerKind.BEZAK || it.kst.isNotEmpty() } }
    fun endOf(l: Layer) = if (l.pin) totalUs else l.endUs
    fun startOf(l: Layer) = if (l.pin) 0 else l.startUs

    /** Eksport o‘lchami: qisqa tomoni [short] ga teng, juft sonlar. */
    fun size(short: Int): Pair<Int, Int> {
        val a = aspect
        val e = { v: Float -> max(2, (v / 2).toInt() * 2) }
        return if (a >= 1) e(short * a) to e(short.toFloat()) else e(short.toFloat()) to e(short / a)
    }

    val aspect: Float
        get() = if (ratio != Ratio.ORIGINAL) ratio.w.toFloat() / ratio.h
        else clips.firstOrNull()?.aspect?.coerceIn(0.4f, 2.6f) ?: (9f / 16)

    fun files(): Set<String> = (clips.map { it.path } + clips.map { it.origPath } + layers.map { it.path } + audios.map { it.path })
        .filter { it.isNotEmpty() }.toSet()

    fun toJson(): JSONObject = JSONObject().put("schemaVersion", SCHEMA_VERSION).put("id", id).put("name", name)
        .put("created", created).put("updated", updated).put("format", ratio.name).put("fps", fps)
        .put("bgBlur", bgBlur).put("bgColor", bgColor).put("duck", duck).put("coverUs", coverUs)
        .put("sources", JSONArray(files().toList())).put("recipe", recipe).put("export", export.toJson())
        .put("clips", JSONArray(clips.map { it.toJson() })).put("layers", JSONArray(layers.map { it.toJson() }))
        .put("audios", JSONArray(audios.map { it.toJson() }))

    companion object {
        private fun <T> list(a: JSONArray?, f: (JSONObject) -> T): List<T> =
            if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(f) }

        fun of(j: JSONObject): Project {
            require(j.optInt("schemaVersion", 1) <= SCHEMA_VERSION) { "schemaVersion" }
            return Project(j.str("id", newId()), j.str("name"), j.optLong("created"), j.optLong("updated"), Ratio.of(j.str("format")),
                j.optBoolean("bgBlur", true), j.optInt("bgColor", 0xFF000000.toInt()), list(j.optJSONArray("clips"), Clip::of),
                list(j.optJSONArray("layers"), Layer::of), list(j.optJSONArray("audios"), AudioTrack::of), j.optBoolean("duck", true),
                j.optLong("coverUs", -1), j.optInt("fps", 30), j.str("recipe"), ExportOpts.of(j.optJSONObject("export")))
        }
    }
}

data class ExportOpts(val short: Int = 1080, val fps: Int = 30, val quality: Int = 1, val format: String = "mp4") {
    val crf get() = when (quality) { 0 -> 26; 1 -> 21; else -> 17 }
    fun toJson(): JSONObject = JSONObject().put("short", short).put("fps", fps).put("q", quality).put("format", format)

    companion object {
        fun of(j: JSONObject?) = if (j == null) ExportOpts() else
            ExportOpts(j.optInt("short", 1080), j.optInt("fps", 30), j.optInt("q", 1), j.optString("format", "mp4"))
    }
}

fun fmtTime(us: Long, tenths: Boolean = false): String {
    val t = max(0L, us) / 100_000
    val s = t / 10
    val base = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    return if (tenths) "$base.${t % 10}" else base
}
