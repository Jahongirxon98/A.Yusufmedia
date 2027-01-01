package uz.ayusuf.media.core

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.util.LruCache
import kotlin.math.*

/** Matn, stiker va rasm qatlamlarini chizadi. Ko‘rish oynasi ham, eksport ham shu koddan foydalanadi. */
object Render {
    val fontNames = listOf(Tx("Oddiy", "Обычный"), Tx("Qalin", "Жирный"), Tx("Tor", "Узкий"), Tx("Serif", "Serif"), Tx("Mono", "Mono"),
        Tx("Yozma", "Рукопись"), Tx("Yumaloq", "Круглый"), Tx("Ingichka", "Тонкий"), Tx("Lobster", "Lobster"), Tx("Sport", "Спорт"), Tx("Qo‘lyozma", "Каллиграфия"))
    private val files = arrayOf("", "black", "oswald", "playfair", "mono", "caveat", "comfortaa", "light", "lobster", "russo", "pacifico")
    private val faces = arrayOfNulls<Typeface>(files.size)

    val colors = longArrayOf(0xFFFFFFFF, 0xFF000000, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE, 0xFF30B0FF, 0xFF0A84FF,
        0xFF5E5CE6, 0xFFBF5AF2, 0xFFFF2D92, 0xFF8E5A33, 0xFFA2A2A7, 0xFFFFE4A0, 0xFFC8F7D4).map { it.toInt() }
    val emojis = ("😀 😂 🤣 😍 🥰 😎 🤩 😭 😡 🤯 🥳 😴 🤔 😱 😇 🤗 👍 👏 🙏 💪 👌 ✌️ 🤝 👋 ❤️ 🧡 💛 💚 💙 💜 🖤 💔 🔥 ⭐ ✨ 💯 🎉 🎊 🎁 🎈 🌹 🌸 🌙 ☀️ ⚡ ❄️ 🌈 💧 🇺🇿 " +
        "🏆 🥇 ⚽ 🎵 🎶 🎬 📸 🎤 🎧 🚗 ✈️ 🏠 🕌 📍 ⏰ 👉 👈 👆 👇 ⬆️ ➡️ ⬇️ ⬅️ ✅ ❌ ⚠️ ❓ ❗ 💬 💭 🔔 🍉 🍎 🍕 🍔 ☕ 🍰 🍿 🐱 🐶 🦁 🐻 🦋 🌍 💰 💎 👑 💀 🗿 🤡 👀 🫡 🤦 🤷 🚀 🥶 🥵 🤫 🙄 😏 😬 💅 🐸 🦖").split(" ")

    class Style(uz: String, ru: String, val color: Long, val bg: Long? = null, val outline: Long? = null, val shadow: Boolean = false,
                val font: Int = 0, val bold: Boolean = true, val italic: Boolean = false, val caps: Boolean = false) { val name = Tx(uz, ru) }
    val styles = listOf(
        Style("Klassik", "Классика", 0xFFFFFFFF, outline = 0xFF000000), Style("Soya", "Тень", 0xFFFFFFFF, shadow = true),
        Style("Sariq", "Жёлтый", 0xFFFFD60A, outline = 0xFF000000, shadow = true, font = 1, bold = false),
        Style("Qora quti", "Чёрный бокс", 0xFFFFFFFF, bg = 0xE6000000), Style("Oq quti", "Белый бокс", 0xFF111111, bg = 0xF2FFFFFF),
        Style("Qizil", "Красный", 0xFFFFFFFF, bg = 0xFFFF3B30, font = 1, bold = false), Style("Neon", "Неон", 0xFF00FFD0, outline = 0xFF5E00FF, shadow = true, font = 2),
        Style("Pushti", "Розовый", 0xFFFF2D92, outline = 0xFFFFFFFF, font = 1, bold = false), Style("Yozma", "Рукопись", 0xFFFFFFFF, shadow = true, font = 5),
        Style("Kino", "Кино", 0xFFFFE8A3, shadow = true, font = 3, italic = true, bold = false), Style("Ko‘k quti", "Синий бокс", 0xFFFFFFFF, bg = 0xFF0A84FF),
        Style("Yashil", "Зелёный", 0xFF34C759, outline = 0xFF000000, font = 1, bold = false), Style("Sport", "Спорт", 0xFFFFFFFF, outline = 0xFFFF3B30, font = 9, bold = false, caps = true),
        Style("Mem", "Мем", 0xFFFFFFFF, outline = 0xFF000000, font = 2, caps = true), Style("Nafis", "Изящный", 0xFFFFFFFF, shadow = true, font = 10, bold = false),
    )

    fun applyStyle(l: Layer, s: Style) = l.copy(color = s.color.toInt(), bgOn = s.bg != null, bgColor = (s.bg ?: 0xCC000000).toInt(),
        outline = s.outline != null, outlineColor = (s.outline ?: 0xFF000000).toInt(), shadow = s.shadow, font = s.font, bold = s.bold, italic = s.italic, caps = s.caps)

    /** Shablondagi titleStyle qiymatlari. */
    fun titleStyle(l: Layer, id: String): Layer = when (id) {
        "italic_serif" -> l.copy(font = 3, italic = true, bold = false, outline = false, shadow = true)
        "uppercase" -> l.copy(font = 2, caps = true, bold = true, outline = false, shadow = true)
        "box" -> l.copy(font = 0, bold = true, bgOn = true, bgColor = 0xF2FFFFFF.toInt(), color = 0xFF111111.toInt(), outline = false)
        else -> l.copy(font = 1, bold = false, outline = false, shadow = true)
    }

    fun init(ctx: Context) {
        for (i in 1 until files.size) if (faces[i] == null) faces[i] = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/${files[i]}.ttf") }.getOrNull()
    }

    fun typeface(i: Int, bold: Boolean, italic: Boolean): Typeface {
        val b = faces.getOrNull(i) ?: Typeface.SANS_SERIF
        val st = (if (bold) Typeface.BOLD else 0) or (if (italic) Typeface.ITALIC else 0)
        return if (st == 0) b else Typeface.create(b, st)
    }

    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }

    fun image(path: String, maxSide: Int = 1920): Bitmap? {
        val k = "$path@$maxSide"
        cache.get(k)?.let { return it }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
        val b = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        cache.put(k, b)
        return b
    }

    fun shape(id: String, w: Float, h: Float): Path? {
        val p = Path()
        when (id) {
            "circle" -> p.addOval(RectF(0f, 0f, w, h), Path.Direction.CW)
            "rounded" -> { val r = min(w, h) * .18f; p.addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) }
            "star" -> { for (i in 0 until 10) { val k = if (i % 2 == 0) .5f else .21f; val a = i * PI / 5 + PI / 2
                val x = w / 2 + (cos(a) * k * w).toFloat(); val y = h / 2 - (sin(a) * k * h).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close() }
            "heart" -> { p.moveTo(w / 2, h * .95f); p.cubicTo(w * -.25f, h * .45f, w * .12f, h * -.12f, w / 2, h * .25f)
                p.cubicTo(w * .88f, h * -.12f, w * 1.25f, h * .45f, w / 2, h * .95f); p.close() }
            "diamond" -> { p.moveTo(w / 2, 0f); p.lineTo(w, h / 2); p.lineTo(w / 2, h); p.lineTo(0f, h / 2); p.close() }
            else -> return null
        }
        return p
    }

    /** Oq/qora niqob: PiP video uchun. */
    fun maskBitmap(id: String, w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = shape(id, w.toFloat(), h.toFloat())
        c.drawColor(if (p == null) Color.WHITE else Color.BLACK)
        if (p != null) c.drawPath(p, Paint(1).apply { color = Color.WHITE })
    }

    fun drawBorder(c: Canvas, l: Layer, w: Float, h: Float) {
        if (l.border <= 0f) return
        val bw = l.border * min(w, h)
        val pt = Paint(1).apply { style = Paint.Style.STROKE; strokeWidth = bw * 2; color = l.borderColor }
        val sh = shape(l.mask, w, h) ?: Path().apply { addRect(0f, 0f, w, h, Path.Direction.CW) }
        c.save(); c.clipPath(sh); c.drawPath(sh, pt); c.restore()
    }

    /** Media qatlamning asosiy o‘lchami. */
    fun mediaSize(l: Layer, base: Int, s: Float): Pair<Float, Float> { val w = max(4f, base * .5f * s); return w to max(4f, w * l.ratioHW) }

    /** [base] — kadrning qisqa tomoni, [canvasW] — eni. [reveal] — ko‘ringan harflar, [kar] — karaoke ulushi, [t] — qatlam boshidan vaqt. */
    fun render(l: Layer, base: Int, canvasW: Int, s: Float = l.scale, reveal: Int = -1, kar: Float = -1f, t: Long = 0): Bitmap? = when (l.kind) {
        LayerKind.TEXT -> text((if (l.caps) l.text.uppercase() else l.text).ifEmpty { " " }, l, base * .065f * s, (canvasW * .92f * max(1f, s)), reveal, kar)
        LayerKind.EMOJI -> text(l.text.ifEmpty { "⭐" }, l.copy(outline = false, bgOn = false, shadow = false, font = 0, bold = false), base * .16f * s, canvasW * 4f, -1, -1f)
        LayerKind.IMAGE -> image(l, base, s)
        LayerKind.MEME -> Memes.render(l, max(8, (base * .5f * s).roundToInt()), t)
        LayerKind.VIDEO, LayerKind.BEZAK -> null
    }

    private fun image(l: Layer, base: Int, s: Float): Bitmap? {
        val src = image(l.path) ?: return null
        val (fw, fh) = mediaSize(l.copy(vw = src.width, vh = src.height), base, s)
        val w = fw.roundToInt(); val h = fh.roundToInt()
        val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(o)
        shape(l.mask, fw, fh)?.let { p -> c.drawPath(p, Paint(1).apply { color = -1 }) }
        val pt = Paint(Paint.FILTER_BITMAP_FLAG or 1)
        if (l.mask != "none") pt.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val sr = Rect((l.cropL * src.width).toInt(), (l.cropT * src.height).toInt(), max(1, (l.cropR * src.width).toInt()), max(1, (l.cropB * src.height).toInt()))
        c.drawBitmap(src, sr, RectF(0f, 0f, fw, fh), pt)
        drawBorder(c, l, fw, fh)
        return o
    }

    private fun layout(cs: CharSequence, w: Int, al: Int, p: TextPaint) = StaticLayout.Builder.obtain(cs, 0, cs.length, p, w)
        .setAlignment(when (al) { 0 -> Layout.Alignment.ALIGN_NORMAL; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_CENTER })
        .setIncludePad(true).build()

    fun text(str: String, l: Layer, size: Float, maxW: Float, reveal: Int, kar: Float): Bitmap {
        val sz = max(4f, size)
        val p = TextPaint(1).apply { textSize = sz; typeface = typeface(l.font, l.bold, l.italic); color = l.color }
        val natural = str.split('\n').maxOf { p.measureText(it) }
        val w = min(ceil(natural).toInt() + 4, max(8, maxW.toInt())).coerceAtLeast(1)
        val cs: CharSequence = if (reveal < 0 || reveal >= str.length) str else SpannableString(str).apply { setSpan(ForegroundColorSpan(0), reveal, str.length, 33) }
        val lay = layout(cs, w, l.align, p)
        // Kursiv harflar va kontur chetda kesilmasligi uchun zaxira joy.
        val px = sz * if (l.bgOn) .45f else .32f; val py = sz * if (l.bgOn) .22f else .2f
        val bw = max(2, (lay.width + px * 2).roundToInt()); val bh = max(2, (lay.height + py * 2).roundToInt())
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        if (l.bgOn) c.drawRoundRect(RectF(0f, 0f, bw.toFloat(), bh.toFloat()), sz * .28f, sz * .28f, Paint(1).apply { color = l.bgColor })
        c.save(); c.translate(px, py)
        if (l.outline) {
            val hidden = reveal in 0 until str.length
            val op = TextPaint(p).apply { style = Paint.Style.STROKE; strokeWidth = sz * .13f; strokeJoin = Paint.Join.ROUND; color = l.outlineColor
                if (l.shadow) setShadowLayer(sz * .12f, sz * .05f, sz * .06f, 0xAA000000.toInt()) }
            layout(if (hidden) cs else str, w, l.align, op).draw(c)
        } else if (l.shadow) p.setShadowLayer(sz * .12f, sz * .05f, sz * .06f, 0xCC000000.toInt())
        lay.draw(c); c.restore()
        if (kar > 0f) {
            val kp = TextPaint(p).apply { clearShadowLayer(); color = l.karaokeColor }
            val kl = layout(str, w, l.align, kp)
            // Ko‘p qatorli matnda qatorma-qator bo‘yaladi.
            val tot = (0 until kl.lineCount).sumOf { (kl.getLineRight(it) - kl.getLineLeft(it)).toDouble() }.toFloat()
            var left = tot * kar
            for (i in 0 until kl.lineCount) {
                val lw = kl.getLineRight(i) - kl.getLineLeft(i); val d = min(left, lw); if (d <= 0) break
                c.save(); c.clipRect(px + kl.getLineLeft(i) - if (d > 0) sz * .1f else 0f, py + kl.getLineTop(i), px + kl.getLineLeft(i) + d, py + kl.getLineBottom(i))
                c.translate(px, py); kl.draw(c); c.restore(); left -= d
            }
        }
        return b
    }

    fun revealAt(l: Layer, t: Long): Int {
        val k = l.text.length; val d = max(1.0, min(l.durUs * .8, 70_000.0 * k + 200_000))
        return ceil(t / d * k).toInt().coerceIn(0, k)
    }
    fun karaokeAt(l: Layer, t: Long) = (t.toFloat() / l.durUs).coerceIn(0f, 1f)

    /** Kirish/chiqish animatsiyasi: masshtab, shaffoflik, dx, dy (kadr ulushida). Eksport ifodalari shu formulalardan olingan. */
    class Anim(val s: Float, val o: Float, val dx: Float, val dy: Float)
    const val POP = .35f
    const val FADE = .4f
    fun popCurve(p: Float) = (1 - (1 - p).pow(3) * .5f + .12f * sin(p * PI).toFloat())
    fun anim(l: Layer, tUs: Long, durUs: Long): Anim {
        val t = tUs / 1e6f; val r = (durUs - tUs) / 1e6f
        val half = durUs / 2e6f; val f = min(FADE, half)
        var s = 1f; var o = 1f; var dx = 0f; var dy = 0f
        val a = (t / f).coerceIn(0f, 1f); val b = (r / f).coerceIn(0f, 1f)
        when (l.animIn) { "fade" -> o *= a; "pop" -> s *= popCurve((t / POP).coerceIn(0f, 1f)); "slideup" -> { dy += .12f * (1 - a); o *= a }; "slideright" -> { dx -= .2f * (1 - a); o *= a } }
        when (l.animOut) { "fade" -> o *= b; "pop" -> s *= popCurve((r / POP).coerceIn(0f, 1f)); "slidedown" -> { dy += .12f * (1 - b); o *= b }; "slideleft" -> { dx -= .2f * (1 - b); o *= b } }
        return Anim(s, o, dx, dy)
    }
}
