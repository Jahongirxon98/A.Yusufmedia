package uz.ayusuf.media.core

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

/**
 * Ilovaning o‘z mem effektlari: hammasi shu kodda chiziladi, begona film yoki blogger lavhasi yo‘q.
 * Qatlam matni "id|yozuv" ko‘rinishida; yozuvni foydalanuvchi o‘zgartira oladi.
 */
object Memes {
    class Meme(val id: String, uz: String, ru: String, val durUs: Long, val sfx: String, val scale: Float = 1.2f, val hw: Float = 1f, capUz: String = "", capRu: String = "") {
        val name = Tx(uz, ru); val caption = Tx(capUz, capRu)
    }

    val list = listOf(
        Meme("boom", "Portlash", "Взрыв", 1_500_000, "boom", 1.8f, 1f, "BOOM!", "БУМ!"),
        Meme("later", "Vaqt o‘tib…", "Спустя время…", 2_200_000, "suspense", 2f, .6f, "3 soat o‘tib…", "3 часа спустя…"),
        Meme("wrong", "Xato!", "Неверно!", 1_400_000, "buzzer", 1.3f, .6f, "XATO!", "НЕТ!"),
        Meme("right", "To‘g‘ri!", "Верно!", 1_600_000, "correct", 1.3f, .6f, "TO‘G‘RI!", "ВЕРНО!"),
        Meme("laugh", "Kulgi yomg‘iri", "Дождь смеха", 2_600_000, "boing", 2f, 1.6f, "😂", "😂"),
        Meme("money", "Pul yomg‘iri", "Дождь денег", 2_600_000, "cash", 2f, 1.6f, "💸", "💸"),
        Meme("love", "Yurakchalar", "Сердечки", 2_600_000, "ding", 2f, 1.6f, "❤️", "❤️"),
        Meme("confetti", "Konfetti", "Конфетти", 2_600_000, "tada", 2f, 1.6f),
        Meme("focus", "Shok chiziqlar", "Шок-линии", 1_500_000, "hit", 2.1f, 1.7777f),
        Meme("ring", "Mana bu!", "Смотри сюда!", 2_000_000, "pop", 1f, 1f, "Mana!", "Вот!"),
        Meme("load", "Yuklanmoqda…", "Загрузка…", 2_600_000, "typing", 1.3f, .55f, "Miya yuklanmoqda…", "Мозг загружается…"),
        Meme("chat", "Xabar", "Сообщение", 2_200_000, "message", 1.4f, .45f, "Nima?! 😳", "Что?! 😳"),
        Meme("count", "3-2-1", "3-2-1", 3_000_000, "count", 1.1f, 1f),
        Meme("pulse", "Yurak urishi", "Пульс", 2_400_000, "heart", 1.8f, .4f),
        Meme("quest", "Savollar", "Вопросы", 2_200_000, "boing", 1.6f, 1f, "❓", "❓"),
        Meme("cont", "Davomi bor…", "Продолжение…", 2_400_000, "scratch", 1.6f, .3f, "Davomi bor", "Продолжение следует"),
        Meme("sub", "Obuna bo‘ling", "Подпишись", 2_600_000, "ding", 1.3f, .32f, "Obuna bo‘ling", "Подпишись"),
        Meme("rec", "REC ramka", "Рамка REC", 4_000_000, "beep", 2f, 1.7777f),
        Meme("glitch", "Glitch matn", "Глитч-текст", 1_800_000, "glitch", 1.7f, .4f, "ERROR 404", "ОШИБКА 404"),
        Meme("skull", "Tamom", "Конец", 1_800_000, "sad", 1.2f, 1f, "💀", "💀"),
    )
    fun find(id: String) = list.firstOrNull { it.id == id } ?: list[0]
    fun idOf(l: Layer) = l.text.substringBefore('|')
    fun captionOf(l: Layer) = l.text.substringAfter('|', "")

    fun layer(m: Meme, at: Long): Layer = Layer(kind = LayerKind.MEME, text = "${m.id}|${m.caption.s}", startUs = at, endUs = at + m.durUs,
        scale = m.scale, outline = false, animOut = "fade", cy = when (m.id) { "cont" -> .8f; "sub" -> .78f; "chat" -> .3f; else -> .5f })

    private fun out(p: Float) = 1 - (1 - p).pow(3)
    private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

    private fun tp(sz: Float, col: Int, font: Int = 1) = Paint(1).apply { textSize = sz; color = col; typeface = Render.typeface(font, false, false); textAlign = Paint.Align.CENTER }
    private fun fit(p: Paint, s: String, w: Float) { val m = p.measureText(s); if (m > w) p.textSize *= w / m }
    private fun Canvas.txt(s: String, x: Float, y: Float, p: Paint, ol: Int? = null) {
        val yy = y - (p.ascent() + p.descent()) / 2
        if (ol != null) drawText(s, x, yy, Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = p.textSize * .16f; strokeJoin = Paint.Join.ROUND; color = ol })
        drawText(s, x, yy, p)
    }

    fun render(l: Layer, w: Int, tUs: Long): Bitmap {
        val m = find(idOf(l)); val cap = captionOf(l)
        val h = max(8, (w * m.hw).roundToInt())
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val W = w.toFloat(); val H = h.toFloat(); val t = tUs / 1e6f; val d = l.durUs / 1e6f
        val p = Paint(1)
        when (m.id) {
            "boom" -> {
                val k = out(seg(t, 0f, .25f)); val R = W * .48f * k * (1 + .04f * sin(t * 40))
                for ((i, col) in intArrayOf(0xFFFF3B00.toInt(), 0xFFFF9500.toInt(), 0xFFFFE14A.toInt()).withIndex()) {
                    val path = Path(); val r = R * (1 - i * .22f)
                    for (j in 0 until 28) { val a = j * PI / 14 + i * .1; val q = r * if (j % 2 == 0) 1f else .68f
                        val x = W / 2 + (cos(a) * q).toFloat(); val y = H / 2 + (sin(a) * q).toFloat(); if (j == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                    path.close(); p.color = col; c.drawPath(path, p)
                }
                val q = tp(W * .19f * max(.05f, k), -1); fit(q, cap, W * .7f); c.save(); c.rotate(-8f, W / 2, H / 2); c.txt(cap, W / 2, H / 2, q, 0xFF000000.toInt()); c.restore()
            }
            "later" -> {
                p.color = 0xF0101820.toInt(); c.drawRoundRect(RectF(0f, H * .12f, W, H * .88f), W * .03f, W * .03f, p)
                p.color = 0xFF2BB3A3.toInt(); for (i in 0 until 9) c.drawCircle(W * ((i * .137f + t * .05f) % 1f), H * (.2f + .6f * ((i * .37f) % 1f)), W * (.012f + .01f * (i % 3)), p.apply { alpha = 90 })
                val q = tp(W * .12f, 0xFFFFE45C.toInt(), 10); fit(q, cap, W * .86f); c.save(); c.rotate(-3f + sin(t * 2) * 1.2f, W / 2, H / 2); c.txt(cap, W / 2, H / 2, q, 0xFF6A2BC9.toInt()); c.restore()
            }
            "wrong", "right" -> {
                val ok = m.id == "right"; val col = if (ok) 0xFF1FBF5B.toInt() else 0xFFE5231B.toInt()
                val k = 1 + 1.2f * (1 - out(seg(t, 0f, .16f))); val sh = if (ok) 0f else sin(t * 60) * W * .012f * (1 - seg(t, .16f, .6f))
                c.save(); c.translate(sh, 0f); c.scale(k, k, W / 2, H / 2); c.rotate(-9f, W / 2, H / 2)
                val r = RectF(W * .08f, H * .2f, W * .92f, H * .8f)
                p.color = 0xEEFFFFFF.toInt(); c.drawRoundRect(r, W * .03f, W * .03f, p); p.color = col; p.style = Paint.Style.STROKE; p.strokeWidth = W * .022f; c.drawRoundRect(r, W * .03f, W * .03f, p)
                val q = tp(W * .17f, col, 9); fit(q, cap, W * .74f); c.txt(cap, W / 2, H / 2, q); c.restore()
            }
            "laugh", "money", "love", "quest" -> {
                val q = tp(W * .13f, -1, 0); val rnd = Random(7)
                for (i in 0 until 26) { val x = rnd.nextFloat(); val sp = .55f + rnd.nextFloat() * .7f; val o = rnd.nextFloat() * d * .55f; val sz = .07f + rnd.nextFloat() * .1f; val ph = rnd.nextFloat() * 6
                    val a = t - o; if (a < 0) continue
                    val y = if (m.id == "love") 1.1f - a * sp else -.1f + a * sp; if (y > 1.15f || y < -.15f) continue
                    q.textSize = W * sz; c.save(); c.translate(W * (x + .03f * sin(a * 4 + ph)), H * y); c.rotate(sin(a * 5 + ph) * 22); c.txt(cap.ifEmpty { "😂" }, 0f, 0f, q); c.restore() }
            }
            "confetti" -> {
                val rnd = Random(3); val cs = intArrayOf(0xFFFF3B30.toInt(), 0xFFFFCC00.toInt(), 0xFF34C759.toInt(), 0xFF0A84FF.toInt(), 0xFFBF5AF2.toInt(), -1)
                for (i in 0 until 90) { val side = if (i % 2 == 0) -1 else 1; val vx = -side * (.15f + rnd.nextFloat() * .75f); val vy = -(1f + rnd.nextFloat() * .9f); val ph = rnd.nextFloat() * 6; val dl = rnd.nextFloat() * .15f
                    val a = max(0f, t - dl); val x = (if (side < 0) 0f else 1f) + vx * (1 - exp(-2f * a)) * .9f; val y = .85f + vy * (1 - exp(-2.2f * a)) * .5f + .22f * a * a
                    p.color = cs[i % cs.size]; c.save(); c.translate(W * x, H * y); c.rotate((a * 300 + ph * 60)); c.scale(1f, cos(a * 9 + ph)); c.drawRect(-W * .014f, -W * .008f, W * .014f, W * .008f, p); c.restore() }
            }
            "focus" -> {
                val rnd = Random((t * 14).toInt()); val R = hypot(W, H) / 2; p.color = 0xEE000000.toInt()
                for (i in 0 until 70) { val a = i * 2 * PI / 70 + rnd.nextFloat() * .06; val r0 = R * (.56f + rnd.nextFloat() * .18f); val da = .012 + rnd.nextFloat() * .022
                    val q = Path(); q.moveTo(W / 2 + (cos(a) * r0).toFloat(), H / 2 + (sin(a) * r0).toFloat()); q.lineTo(W / 2 + (cos(a - da) * R * 1.1).toFloat(), H / 2 + (sin(a - da) * R * 1.1).toFloat())
                    q.lineTo(W / 2 + (cos(a + da) * R * 1.1).toFloat(), H / 2 + (sin(a + da) * R * 1.1).toFloat()); q.close(); c.drawPath(q, p) }
            }
            "ring" -> {
                p.color = 0xFFFF2020.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = W * .03f; p.strokeCap = Paint.Cap.ROUND
                c.drawArc(RectF(W * .1f, H * .1f, W * .66f, H * .66f), -60f, 370 * out(seg(t, 0f, .4f)), false, p)
                val k = out(seg(t, .4f, .65f)); if (k > 0) { val x0 = W * .92f; val y0 = H * .92f; val x1 = x0 + (W * .6f - x0) * k; val y1 = y0 + (H * .62f - y0) * k; val bob = sin(t * 9) * W * .012f
                    c.translate(bob, bob); c.drawLine(x0, y0, x1, y1, p); c.drawLine(x1, y1, x1 + W * .1f * k, y1 + W * .005f, p); c.drawLine(x1, y1, x1 + W * .005f, y1 + W * .1f * k, p)
                    val q = tp(W * .11f, -1); c.txt(cap, W * .62f, H * .93f, q, 0xFFFF2020.toInt()) }
            }
            "load" -> {
                p.color = 0xE6161719.toInt(); c.drawRoundRect(RectF(0f, 0f, W, H), W * .05f, W * .05f, p)
                val q = tp(W * .075f, -1, 0); fit(q, cap, W * .84f); c.txt(cap, W / 2, H * .3f, q)
                val g = min(.99f, seg(t, 0f, d * .75f).pow(.6f)); p.color = 0xFF3A3C42.toInt(); c.drawRoundRect(RectF(W * .1f, H * .52f, W * .9f, H * .64f), H, H, p)
                p.color = -1; c.drawRoundRect(RectF(W * .1f, H * .52f, W * (.1f + .8f * g), H * .64f), H, H, p); q.textSize = W * .06f; c.txt("${(g * 100).toInt()}%", W / 2, H * .82f, q)
            }
            "chat" -> {
                val k = Render.popCurve(seg(t, 0f, .3f)); c.scale(k, k, W * .1f, H)
                p.color = 0xFFF1F2F4.toInt(); c.drawRoundRect(RectF(W * .06f, H * .05f, W * .96f, H * .82f), H * .3f, H * .3f, p)
                c.drawPath(Path().apply { moveTo(W * .12f, H * .65f); lineTo(W * .03f, H * .98f); lineTo(W * .3f, H * .78f); close() }, p)
                if (t < .7f) { p.color = 0xFF8A8D93.toInt(); for (i in 0..2) c.drawCircle(W * (.4f + i * .1f), H * (.43f - .06f * max(0f, sin(t * 12 - i))), W * .025f, p) }
                else { val q = tp(H * .34f, 0xFF111111.toInt(), 0); fit(q, cap, W * .76f); c.txt(cap, W * .51f, H * .43f, q) }
            }
            "count" -> {
                val i = min(2, (t / (d / 3)).toInt()); val q = (t - i * d / 3) / (d / 3); p.color = 0xB3000000.toInt(); c.drawCircle(W / 2, H / 2, W * .44f, p)
                p.color = -1; p.style = Paint.Style.STROKE; p.strokeWidth = W * .035f; c.drawArc(RectF(W * .08f, H * .08f, W * .92f, H * .92f), -90f, 360 * (1 - q), false, p)
                c.txt("${3 - i}", W / 2, H / 2, tp(W * (.5f + .18f * (1 - out(min(1f, q * 3)))), -1, 9))
            }
            "pulse" -> {
                val q = Path(); val head = seg(t, 0f, d * .85f); var x = 0f
                while (x <= head) { val u = (x * 3) % 1f; val y = when { u in .4f..<.45f -> -.15f; u in .45f..<.5f -> .85f; u in .5f..<.56f -> -.55f; u in .56f..<.6f -> .1f; else -> 0f }
                    val X = W * x; val Y = H / 2 - y * H * .5f; if (x == 0f) q.moveTo(X, Y) else q.lineTo(X, Y); x += .004f }
                p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = W * .03f; p.color = 0x5534FF6A; c.drawPath(q, p); p.strokeWidth = W * .011f; p.color = 0xFF34FF6A.toInt(); c.drawPath(q, p)
            }
            "cont" -> {
                val k = out(seg(t, .1f, .5f)); c.translate(-W * (1 - k), 0f); p.color = 0xF2FFFFFF.toInt()
                c.drawPath(Path().apply { moveTo(0f, H * .12f); lineTo(W * .84f, H * .12f); lineTo(W, H / 2); lineTo(W * .84f, H * .88f); lineTo(0f, H * .88f); close() }, p)
                val q = tp(H * .42f, 0xFF111111.toInt(), 1); fit(q, cap, W * .74f); c.txt(cap, W * .43f, H / 2, q)
            }
            "sub" -> {
                val on = t > d * .5f; val k = Render.popCurve(seg(t, 0f, .35f)) * (1 - .1f * seg(t, d * .44f, d * .5f) * (1 - seg(t, d * .5f, d * .56f)))
                c.scale(k, k, W / 2, H / 2); p.color = if (on) 0xFF3A3C42.toInt() else 0xFFE5231B.toInt(); c.drawRoundRect(RectF(W * .02f, H * .08f, W * .98f, H * .92f), H * .4f, H * .4f, p)
                val q = tp(H * .36f, -1, 1); val s = if (on) "✓ $cap" else "🔔 $cap"; fit(q, s, W * .84f); c.txt(s, W / 2, H / 2, q)
            }
            "rec" -> {
                p.color = -1; p.style = Paint.Style.STROKE; p.strokeWidth = W * .008f; val e = W * .12f; val a = W * .05f
                for ((x, y, sx, sy) in listOf(listOf(a, a, 1f, 1f), listOf(W - a, a, -1f, 1f), listOf(a, H - a, 1f, -1f), listOf(W - a, H - a, -1f, -1f))) { c.drawLine(x, y, x + sx * e, y, p); c.drawLine(x, y, x, y + sy * e, p) }
                p.style = Paint.Style.FILL; if ((t * 2).toInt() % 2 == 0) { p.color = 0xFFFF2020.toInt(); c.drawCircle(W * .12f, W * .125f, W * .02f, p) }
                val q = tp(W * .05f, -1, 4); q.textAlign = Paint.Align.LEFT; c.txt("REC", W * .155f, W * .125f, q); q.textAlign = Paint.Align.RIGHT; c.txt("00:%02d:%02d".format(t.toInt(), (t * 30 % 30).toInt()), W * .92f, W * .125f, q)
            }
            "glitch" -> {
                val r = Random((t * 16).toInt()); val q = tp(W * .16f, -1, 4); fit(q, cap, W * .86f); val dx = (r.nextFloat() - .5f) * W * .05f
                q.color = 0xCC00F0FF.toInt(); c.txt(cap, W / 2 - W * .012f + dx, H / 2, q); q.color = 0xCCFF0050.toInt(); c.txt(cap, W / 2 + W * .012f - dx, H / 2, q); q.color = -1; c.txt(cap, W / 2, H / 2, q)
                for (i in 0..3) { val y = r.nextFloat() * H; p.color = if (i % 2 == 0) 0x9900F0FF.toInt() else 0x99FF0050.toInt(); c.drawRect(r.nextFloat() * W * .6f, y, W * (.4f + r.nextFloat() * .6f), y + H * .035f, p) }
            }
            else -> { val k = 1 + 2.2f * (1 - out(seg(t, 0f, .22f))); c.txt(cap.ifEmpty { "💀" }, W / 2, H / 2, tp(W * .62f * k, -1, 0).apply { alpha = (255 * seg(t, 0f, .12f)).toInt() }) }
        }
        return b
    }
}
