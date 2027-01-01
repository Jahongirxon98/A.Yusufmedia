package uz.ayusuf.media.core

import android.graphics.ColorMatrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class Named(val id: String, uz: String, ru: String) { private val t = Tx(uz, ru); val name get() = t.s }

class FilterPreset(val id: String, uz: String, ru: String, val mix: FloatArray = IDENT, val b: Float = 0f, val c: Float = 1f,
                   val s: Float = 1f, val swatch: Long) {
    private val t = Tx(uz, ru)
    val name get() = t.s
    companion object { val IDENT = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f) }
}

object Looks {
    private val MONO = floatArrayOf(.3f, .59f, .11f, .3f, .59f, .11f, .3f, .59f, .11f)
    private fun m(vararg f: Float) = f

    private val ownFilters = listOf(
        FilterPreset("none", "Asl", "Оригинал", swatch = 0xFF6B6F7A),
        FilterPreset("warm", "Iliq", "Тёплый", m(1.1f, 0f, 0f, 0f, 1.02f, 0f, 0f, 0f, .85f), s = 1.1f, swatch = 0xFFF5A60B),
        FilterPreset("cool", "Sovuq", "Холодный", m(.9f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1.12f), swatch = 0xFF38BDF8),
        FilterPreset("cine", "Kino", "Кино", m(1.08f, 0f, 0f, 0f, 1f, .02f, 0f, .04f, .98f), c = 1.15f, s = .88f, swatch = 0xFF134E66),
        FilterPreset("retro", "Retro", "Ретро", m(.75f, .25f, .05f, .15f, .8f, .05f, .1f, .2f, .6f), .03f, .92f, .85f, 0xFFD97706),
        FilterPreset("mono", "Qora-oq", "Ч/б", MONO, swatch = 0xFF9CA3AF),
        FilterPreset("vivid", "Yorqin", "Яркий", c = 1.1f, s = 1.4f, swatch = 0xFFF43F5E),
        FilterPreset("gold", "Oltin", "Золото", m(1.15f, 0f, 0f, 0f, 1.05f, 0f, 0f, 0f, .8f), s = 1.1f, swatch = 0xFFEAB308),
        FilterPreset("noir", "Nuar", "Нуар", MONO, -.03f, 1.4f, swatch = 0xFF27272A),
        FilterPreset("sepia", "Sepiya", "Сепия", m(.39f, .77f, .19f, .35f, .69f, .17f, .27f, .53f, .13f), swatch = 0xFFA16207),
        FilterPreset("fade", "So‘lg‘in", "Выцвет", b = .06f, c = .8f, s = .75f, swatch = 0xFFCBD5E1),
        FilterPreset("drama", "Drama", "Драма", b = -.03f, c = 1.35f, s = .75f, swatch = 0xFF7C2D12),
        FilterPreset("pink", "Pushti", "Розовый", m(1.08f, 0f, 0f, 0f, .95f, 0f, 0f, 0f, 1.05f), s = 1.05f, swatch = 0xFFEC4899),
        FilterPreset("forest", "Yashil", "Лес", m(.92f, 0f, 0f, 0f, 1.08f, 0f, 0f, 0f, .92f), s = 1.1f, swatch = 0xFF22C55E),
        FilterPreset("night", "Tun", "Ночь", m(.8f, 0f, 0f, 0f, .9f, 0f, 0f, 0f, 1.2f), -.05f, 1.1f, swatch = 0xFF1E3A8A),
        FilterPreset("pastel", "Pastel", "Пастель", b = .08f, c = .85f, s = .6f, swatch = 0xFFFBCFE8),
        FilterPreset("sunset", "Shafaq", "Закат", m(1.12f, .05f, 0f, 0f, .95f, 0f, .05f, 0f, .95f), c = 1.05f, s = 1.2f, swatch = 0xFFFB7185),
    )

    private val ownEffects = listOf(
        Named("none", "Yo‘q", "Нет"), Named("blur", "Xira", "Размытие"), Named("bars", "Kino polosa", "Кинополосы"),
        Named("grain", "Donador", "Зерно"), Named("vhs", "VHS", "VHS"), Named("negate", "Negativ", "Негатив"),
        Named("shake", "Silkinish", "Тряска"), Named("glow", "Porlash", "Свечение"), Named("mirror", "Oyna", "Зеркало"),
        Named("strobe", "Miltillash", "Мерцание"),
    )
    private val ownMotions = listOf(
        Named("none", "Yo‘q", "Нет"), Named("zoom_in", "Yaqinlashish", "Приближение"), Named("zoom_out", "Uzoqlashish", "Отдаление"),
        Named("pan", "Yonga siljish", "Панорама"), Named("pulse", "Puls", "Пульс"), Named("punch", "Zarb", "Удар"),
    )
    /** Birinchi 8 tasi — topshiriqdagi asosiy o‘tishlar, qolgani eski ilovadan. */
    private val ownTransitions = listOf(
        Named("none", "Oddiy kesim", "Склейка"), Named("fade", "Mayin", "Плавный"), Named("fadewhite", "Chaqnash", "Вспышка"),
        Named("fadeblack", "Qorong‘idan", "Из чёрного"), Named("vertopen", "Parda", "Занавес"), Named("circleopen", "Doira", "Круг"),
        Named("wipeup", "Pastdan", "Снизу"), Named("blinds", "Jalyuzi", "Жалюзи"),
        Named("dissolve", "Erish", "Растворение"), Named("slideleft", "Siljish ←", "Сдвиг ←"), Named("slideright", "Siljish →", "Сдвиг →"),
        Named("slideup", "Siljish ↑", "Сдвиг ↑"), Named("slidedown", "Siljish ↓", "Сдвиг ↓"), Named("wipeleft", "Surish ←", "Шторка ←"),
        Named("wiperight", "Surish →", "Шторка →"), Named("smoothleft", "Silliq ←", "Мягкий ←"), Named("smoothright", "Silliq →", "Мягкий →"),
        Named("circleclose", "Doira yopilish", "Круг внутрь"), Named("radial", "Radial", "Радиальный"), Named("zoomin", "Kattalashish", "Наезд"),
        Named("pixelize", "Piksel", "Пиксели"), Named("hblur", "Xira o‘tish", "Размытие"), Named("diagtl", "Diagonal", "Диагональ"),
        Named("squeezev", "Siqilish", "Сжатие"), Named("rectcrop", "To‘rtburchak", "Прямоугольник"),
    )
    private fun List<Kesma.Opt>.named() = map { Named(it.id, it.title.uz, it.title.ru) }
    val filters by lazy { ownFilters + Kesma.filterNames.map { FilterPreset(it.id, it.title.uz, it.title.ru, swatch = 0xFF6B6F7A) } }
    val effects by lazy { ownEffects + Kesma.cfx.named() }
    val motions by lazy { ownMotions + Kesma.kb.named() }
    val transitions by lazy { ownTransitions + Kesma.tr.named() }
    val textAnimsK by lazy { Kesma.anim.named() }
    fun xfade(id: String) = if (id == "blinds") "hlslice" else id
    fun transitionName(id: String) = (transitions.firstOrNull { it.id == id } ?: transitions[0]).name

    val voiceFx = listOf(
        Named("none", "Yo‘q", "Нет"), Named("robot", "Robot", "Робот"), Named("chipmunk", "Multfilm", "Мульт"), Named("deep", "Yo‘g‘on", "Низкий"),
        Named("monster", "Maxluq", "Монстр"), Named("echo", "Aks-sado", "Эхо"), Named("hall", "Zal", "Зал"), Named("phone", "Telefon", "Телефон"),
        Named("radio", "Radio", "Радио"), Named("megaphone", "Megafon", "Мегафон"), Named("underwater", "Suv ostida", "Под водой"),
    )
    val masks = listOf(Named("none", "Yo‘q", "Нет"), Named("circle", "Doira", "Круг"), Named("rounded", "Yumaloq", "Скруглённый"),
        Named("heart", "Yurak", "Сердце"), Named("star", "Yulduz", "Звезда"), Named("diamond", "Romb", "Ромб"))
    val blends = listOf(Named("normal", "Oddiy", "Обычный"), Named("screen", "Ekran", "Экран"), Named("multiply", "Ko‘paytirish", "Умножение"),
        Named("addition", "Qo‘shish", "Сложение"), Named("lighten", "Yoritish", "Светлее"), Named("darken", "Qoraytirish", "Темнее"),
        Named("overlay", "Ustma-ust", "Перекрытие"), Named("softlight", "Yumshoq nur", "Мягкий свет"), Named("difference", "Farq", "Разница"))
    val layerIn = listOf(Named("none", "Yo‘q", "Нет"), Named("fade", "Paydo bo‘lish", "Появление"), Named("pop", "Sakrab chiqish", "Прыжок"),
        Named("slideup", "Pastdan", "Снизу"), Named("slideright", "Chapdan", "Слева"))
    val layerOut = listOf(Named("none", "Yo‘q", "Нет"), Named("fade", "Yo‘qolish", "Исчезание"), Named("pop", "Kichrayib", "Сжатие"),
        Named("slidedown", "Pastga", "Вниз"), Named("slideleft", "Chapga", "Влево"))
    val textAnims = listOf(Named("none", "Yo‘q", "Нет"), Named("typewriter", "Yozuv mashinkasi", "Печать"), Named("karaoke", "Karaoke", "Караоке"))

    class Mix(val mix: FloatArray, val b: Float, val c: Float, val s: Float) {
        val plain get() = mix.indices.all { abs(mix[it] - FilterPreset.IDENT[it]) < 1e-3f }
    }

    fun filter(id: String) = filters.firstOrNull { it.id == id } ?: filters[0]

    fun combine(c: Clip): Mix {
        val f = filter(c.filter); val a = c.filterAmount.coerceIn(0f, 1f)
        val x = FloatArray(9) { FilterPreset.IDENT[it] + (f.mix[it] - FilterPreset.IDENT[it]) * a }
        val w = c.adjust.warmth * .12f
        if (w != 0f) for (i in 0..2) { x[i] *= 1 + w; x[i + 6] *= 1 - w }
        return Mix(x, c.adjust.brightness + f.b * a, c.adjust.contrast * (1 + (f.c - 1) * a), c.adjust.saturation * (1 + (f.s - 1) * a))
    }

    /** Oldindan ko‘rish uchun rang matritsasi, [ffColor] bilan bir xil hisob. */
    fun colorMatrix(c: Clip): ColorMatrix? {
        Kesma.filters[c.filter]?.let { return tone(it, c.filterAmount) }
        val k = combine(c)
        val neg = c.effect == "negate"; val vhs = c.effect == "vhs"; val glow = c.effect == "glow"
        if (k.plain && k.b == 0f && k.c == 1f && k.s == 1f && !neg && !vhs && !glow) return null
        val m = k.mix
        val r = ColorMatrix(floatArrayOf(m[0], m[1], m[2], 0f, 0f, m[3], m[4], m[5], 0f, 0f, m[6], m[7], m[8], 0f, 0f, 0f, 0f, 0f, 1f, 0f))
        val sat = k.s * (if (vhs) 1.3f else 1f) * (if (glow) 1.08f else 1f)
        r.postConcat(ColorMatrix().apply { setSaturation(sat) })
        val o = ((k.b + if (glow) .06f else 0f) + (1 - k.c) * .5f) * 255f
        r.postConcat(ColorMatrix(floatArrayOf(k.c, 0f, 0f, 0f, o, 0f, k.c, 0f, 0f, o, 0f, 0f, k.c, 0f, o, 0f, 0f, 0f, 1f, 0f)))
        if (neg) r.postConcat(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        return r
    }

    /** Shablon rangining ro‘yxatdagi kichik rasm uchun taxminiy matritsasi; aniq ko‘rinish shaderda. */
    private fun tone(f: Kesma.Filter, a: Float): ColorMatrix {
        fun g(n: String, d: Float) = d + ((f.v[n] ?: d) - d) * a
        val e = g("expo", 1f); val c = g("contr", 1f); val t = g("temp", 0f) * .12f; val i = g("tint", 0f) * .072f; val fd = g("fade", 0f); val am = g("toneAmt", 0f) * .7f
        val r = ColorMatrix(floatArrayOf(e, 0f, 0f, 0f, 0f, 0f, e, 0f, 0f, 0f, 0f, 0f, e, 0f, 0f, 0f, 0f, 0f, 1f, 0f)); val o = (1 - c) * 127f
        r.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, o + t * 255, 0f, c, 0f, 0f, o + i * 255, 0f, 0f, c, 0f, o - t * 255, 0f, 0f, 0f, 1f, 0f))); r.postConcat(ColorMatrix().apply { setSaturation(g("sat", 1f)) })
        if (am > 0) { fun row(k: Int): FloatArray { val d = (f.toneH[k] - f.toneS[k]) * am; return FloatArray(3) { j -> (if (j == k) 1 - am * .6f else 0f) + d * floatArrayOf(.3f, .59f, .11f)[j] } + floatArrayOf(0f, f.toneS[k] * am * 255) }; r.postConcat(ColorMatrix(row(0) + row(1) + row(2) + floatArrayOf(0f, 0f, 0f, 1f, 0f))) }
        if (fd > 0) { val m = 1 - fd * .22f; r.postConcat(ColorMatrix(floatArrayOf(m, 0f, 0f, 0f, fd * 33, 0f, m, 0f, 0f, fd * 33, 0f, 0f, m, 0f, fd * 33, 0f, 0f, 0f, 1f, 0f))) }
        return r
    }

    fun ffColor(c: Clip): List<String> {
        val k = combine(c); val o = ArrayList<String>()
        if (!k.plain) {
            val nm = listOf("rr", "rg", "rb", "gr", "gg", "gb", "br", "bg", "bb")
            o += "colorchannelmixer=" + nm.indices.joinToString(":") { "${nm[it]}=${n(k.mix[it].coerceIn(-2f, 2f).toDouble())}" }
        }
        if (k.b != 0f || k.c != 1f || k.s != 1f) o += "eq=brightness=${n(k.b.coerceIn(-1f, 1f).toDouble(), 3)}" +
            ":contrast=${n(k.c.coerceIn(.1f, 3f).toDouble(), 3)}:saturation=${n(k.s.coerceIn(0f, 3f).toDouble(), 3)}"
        if (c.adjust.sharpen > .01f) o += "unsharp=5:5:${n(c.adjust.sharpen * 1.5, 2)}:5:5:0"
        return o
    }

    fun ffEffect(c: Clip, w: Int, h: Int, fps: Int): List<String> {
        val o = ArrayList<String>()
        if (c.adjust.vignette > .01f) o += "vignette=angle=${n(c.adjust.vignette * .55 + .25, 3)}"
        val k = w / 1080.0
        when (c.effect) {
            "blur" -> o += "gblur=sigma=${n(12 * k + 1, 1)}"
            "bars" -> { o += "drawbox=x=0:y=0:w=iw:h=ih*0.11:color=black:t=fill"; o += "drawbox=x=0:y=ih*0.89:w=iw:h=ih*0.11+2:color=black:t=fill" }
            "grain" -> o += "noise=alls=18:allf=t+u"
            "vhs" -> { o += "rgbashift=rh=-${(5 * k).toInt() + 1}:bh=${(5 * k).toInt() + 1}"; o += "eq=saturation=1.3"; o += "noise=alls=10:allf=t" }
            "negate" -> o += "negate"
            "shake" -> { o += "crop=w=iw*0.92:h=ih*0.92:x='iw*0.04+iw*0.03*sin(t*23)':y='ih*0.04+ih*0.03*cos(t*29)'"; o += "scale=$w:$h" }
            "strobe" -> o += "eq=brightness='if(lt(mod(t,0.25),0.05),0.35,0)':eval=frame"
        }
        return o
    }

    /** Harakat: masshtab va gorizontal siljish (0..1), p — klipdagi ulush, t — soniya. FFmpeg ifodasi [ffMotion] bilan bir xil. */
    fun motionAt(id: String, p: Float, t: Float): Pair<Float, Float> = when (id) {
        "zoom_in" -> 1 + .2f * p to .5f
        "zoom_out" -> 1.2f - .2f * p to .5f
        "pan" -> 1.18f to p
        "pulse" -> 1.04f + .04f * sin(2 * PI * t).toFloat() to .5f
        "punch" -> 1 + .22f * (1 - (t / .28f).coerceIn(0f, 1f)).let { it * it } to .5f
        else -> 1f to .5f
    }

    fun ffMotion(id: String, frames: Int, w: Int, h: Int, fps: Int): String? {
        val p = "on/${maxOf(1, frames)}"; val t = "on/$fps"
        val z = when (id) {
            "zoom_in" -> "1+0.2*$p"; "zoom_out" -> "1.2-0.2*$p"; "pan" -> "1.18"
            "pulse" -> "1.04+0.04*sin(2*PI*$t)"; "punch" -> "1+0.22*pow(1-min(1,$t/0.28),2)"
            else -> return null
        }
        val x = if (id == "pan") "(iw-iw/zoom)*$p" else "iw/2-(iw/zoom/2)"
        return "zoompan=z='$z':x='$x':y='ih/2-(ih/zoom/2)':d=1:s=${w}x$h:fps=$fps"
    }

    val denoiseChain = listOf("highpass=f=80", "afftdn=nf=-25")
    fun ffAudioFx(id: String): List<String> = when (id) {
        "robot" -> listOf("afftfilt=real='hypot(re,im)*sin(0)':imag='hypot(re,im)*cos(0)':win_size=512:overlap=0.75", "volume=1.6")
        "chipmunk" -> listOf(Ff.pitch(1.5)); "deep" -> listOf(Ff.pitch(.75))
        "monster" -> listOf(Ff.pitch(.6), "aecho=0.8:0.7:40:0.3")
        "echo" -> listOf("aecho=0.8:0.88:280:0.4"); "hall" -> listOf("aecho=0.8:0.85:60|120|180|240:0.45|0.3|0.2|0.1")
        "phone" -> listOf("highpass=f=400", "lowpass=f=3200", "volume=1.5"); "radio" -> listOf("highpass=f=250", "lowpass=f=5000", "volume=1.3")
        "megaphone" -> listOf("highpass=f=700", "lowpass=f=3000", "volume=2.2"); "underwater" -> listOf("lowpass=f=450", "volume=1.4")
        else -> emptyList()
    }
    fun previewPitch(id: String) = when (id) { "chipmunk" -> 1.5f; "deep" -> .75f; "monster" -> .6f; else -> 1f }

    fun blendNeutral(id: String) = when (id) { "multiply", "darken" -> "white"; "overlay", "softlight" -> "0x808080"; else -> "black" }
}
