package uz.ayusuf.media.core

import android.content.Context
import android.graphics.*
import java.io.File
import java.io.FileOutputStream
import kotlin.math.*
import kotlin.random.Random

/** Namuna suratlari: hammasi shu yerda chiziladi, shuning uchun huquqiy cheklov yo‘q. */
object Sample {
    val count = 8
    fun file(c: Context, i: Int): File {
        val d = File(c.filesDir, "namuna").apply { mkdirs() }; val f = File(d, "s${i}_1.jpg")
        if (!f.exists()) { val b = draw(i, 1080, 1920); FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle() }
        return f
    }
    fun file2(c: Context, i: Int) = File(File(c.filesDir, "namuna"), "s${i}_1.jpg")
    fun clips(c: Context, n: Int, seed: Int = 0) = List(n) { i -> Store.photoClip(file(c, (i + seed) % count), "namuna ${i + 1}", 3 * US) }

    fun project(c: Context): Project {
        val id = newId(); val d = Store.media(c, id)
        val cl = clips(c, 5).mapIndexed { i, k -> val t = File(d, "namuna_$i.jpg"); File(k.path).copyTo(t, true); k.copy(path = t.path) }
        return Templates.build(c, id, tr("Namuna loyiha", "Пример проекта"), cl, Templates.find("ay-01") ?: Templates.base[0]).copy(recipe = "")
    }

    private fun mix(a: Int, b: Int, t: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

    fun draw(i: Int, w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); val W = w.toFloat(); val H = h.toFloat(); val p = Paint(1); val r = Random(i * 77 + 5)
        fun sky(vararg cs: Long) { p.shader = LinearGradient(0f, 0f, 0f, H, cs.map { it.toInt() }.toIntArray(), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, p); p.shader = null }
        fun ridge(y: Float, amp: Float, col: Int, rough: Float = 1f) { val q = Path(); q.moveTo(0f, H); var x = 0f; val a = r.nextFloat() * 9; while (x <= W + 8) { val u = x / W; q.lineTo(x, H * y - H * amp * (.5f * sin(u * 5 + a) + .3f * sin(u * 13 * rough + a * 2) + .2f * sin(u * 31 * rough + a))); x += 8 }; q.lineTo(W, H); q.close(); p.color = col; c.drawPath(q, p) }
        fun glow(x: Float, y: Float, rad: Float, col: Int) { p.shader = RadialGradient(x, y, rad, col, col and 0xFFFFFF, Shader.TileMode.CLAMP); c.drawCircle(x, y, rad, p); p.shader = null }
        when (i % count) {
            0 -> { // gumbazlar
                sky(0xFF2B3A67, 0xFFE0876A, 0xFFF6C177); glow(W * .7f, H * .42f, W * .5f, 0xCCFFE3A8.toInt())
                for ((x, s, k) in listOf(Triple(.24f, .8f, 0), Triple(.78f, .7f, 0), Triple(.5f, 1.15f, 1))) { val dw = W * .3f * s; val y = H * .72f; val x0 = W * x
                    p.color = 0xFFB98A5E.toInt(); c.drawRect(x0 - dw * .55f, y - dw * .7f, x0 + dw * .55f, H * .92f, p)
                    val q = Path(); q.moveTo(x0 - dw * .5f, y - dw * .7f); q.cubicTo(x0 - dw * .66f, y - dw * 1.3f, x0 - dw * .2f, y - dw * 1.5f, x0, y - dw * 1.75f); q.cubicTo(x0 + dw * .2f, y - dw * 1.5f, x0 + dw * .66f, y - dw * 1.3f, x0 + dw * .5f, y - dw * .7f); q.close()
                    p.color = if (k == 1) 0xFF1E8FA6.toInt() else 0xFF2A76A8.toInt(); c.drawPath(q, p); p.style = Paint.Style.STROKE; p.strokeWidth = dw * .02f; p.color = 0x55FFFFFF; for (j in -3..3) c.drawLine(x0 + j * dw * .14f, y - dw * .72f, x0 + j * dw * .05f, y - dw * 1.5f, p); p.style = Paint.Style.FILL
                    p.color = 0xFF16495C.toInt(); c.drawArc(RectF(x0 - dw * .28f, y - dw * .5f, x0 + dw * .28f, y + dw * .3f), 180f, 180f, true, p); c.drawRect(x0 - dw * .28f, y - dw * .1f, x0 + dw * .28f, H * .92f, p) }
                p.color = 0xFF5A4636.toInt(); c.drawRect(0f, H * .9f, W, H, p) }
            1 -> { sky(0xFF0B4F8A, 0xFF5CC3E8, 0xFFFDE6C4); glow(W * .3f, H * .3f, W * .4f, 0xEEFFF6D8.toInt()); for (k in 0 until 7) { val y = .5f + k * .055f; ridge(y, .008f, mix(0xFF2AA5C9.toInt(), 0xFF064C74.toInt(), k / 6f), 2f) }; ridge(.93f, .02f, 0xFFF2D7A2.toInt()) }
            2 -> { sky(0xFF20305A, 0xFF7F9CCB, 0xFFF7D9C4); for (k in 0 until 5) ridge(.42f + k * .12f, .11f - k * .012f, mix(0xFF9AB3D5.toInt(), 0xFF142136.toInt(), k / 4f)) }
            3 -> { sky(0xFF070B1E, 0xFF1C1B4B, 0xFF52306E); for (k in 0 until 80) { p.color = 0x99FFFFFF.toInt(); c.drawCircle(r.nextFloat() * W, r.nextFloat() * H * .4f, 1f + r.nextFloat() * 3, p) }
                for (k in 0 until 14) { val x = W * k / 14f - 10; val bw = W * (.07f + r.nextFloat() * .05f); val top = H * (.35f + r.nextFloat() * .35f); p.color = mix(0xFF0C1026.toInt(), 0xFF26234F.toInt(), r.nextFloat()); c.drawRect(x, top, x + bw, H, p)
                    var y = top + 24; while (y < H * .92f) { var xx = x + 12; while (xx < x + bw - 16) { if (r.nextFloat() < .45f) { p.color = listOf(0xFFFFD27A, 0xFF7AE2FF, 0xFFFF7AC6)[r.nextInt(3)].toInt(); c.drawRect(xx, y, xx + 12, y + 18, p) }; xx += 26 }; y += 40 } }
                glow(W * .5f, H, W * .8f, 0x88FF4FA3.toInt()) }
            4 -> { sky(0xFFFF7E5F, 0xFFFEB47B, 0xFFFFE1A8); glow(W * .5f, H * .5f, W * .34f, 0xFFFFF3C9.toInt()); ridge(.62f, .02f, 0xFFB5533C.toInt()); ridge(.74f, .03f, 0xFF7A3430.toInt()); ridge(.87f, .02f, 0xFF3E1B22.toInt()) }
            5 -> { sky(0xFF3A1C12, 0xFF6B3420); p.color = 0xFFEFE6D8.toInt(); c.drawCircle(W / 2, H * .5f, W * .44f, p); p.color = 0xFF2D6FA3.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = W * .025f; c.drawCircle(W / 2, H * .5f, W * .4f, p); p.style = Paint.Style.FILL
                p.color = 0xFFE9B44C.toInt(); c.drawCircle(W / 2, H * .5f, W * .33f, p); for (k in 0 until 900) { val a = r.nextFloat() * 2 * PI; val d = sqrt(r.nextFloat()) * W * .32f; p.color = listOf(0xFFF6CE72, 0xFFE09A2E, 0xFFFFF0C2, 0xFFE8702A)[r.nextInt(4)].toInt(); c.save(); c.translate(W / 2 + (cos(a) * d).toFloat(), H * .5f + (sin(a) * d).toFloat()); c.rotate(r.nextFloat() * 180); c.drawOval(-15f, -5f, 15f, 5f, p); c.restore() }
                for (k in 0 until 9) { p.color = 0xFF7A3B1E.toInt(); val a = r.nextFloat() * 6.28f; val d = r.nextFloat() * W * .18f; c.drawRoundRect(RectF(W / 2 + cos(a) * d - 40, H * .5f + sin(a) * d - 28, W / 2 + cos(a) * d + 40, H * .5f + sin(a) * d + 28), 14f, 14f, p) } }
            6 -> { sky(0xFF0F5132, 0xFF1F8A4C, 0xFF34B566); p.color = 0x22FFFFFF; for (k in 0 until 10 step 2) c.drawRect(0f, H * k / 10, W, H * (k + 1) / 10, p); p.color = 0xEEFFFFFF.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 10f; c.drawCircle(W / 2, H * .5f, W * .28f, p); c.drawLine(0f, H * .5f, W, H * .5f, p); p.style = Paint.Style.FILL
                p.color = -1; c.drawCircle(W * .56f, H * .56f, W * .12f, p); p.color = 0xFF111111.toInt(); for (k in 0 until 5) { val a = k * 2 * PI / 5; c.drawCircle(W * .56f + (cos(a) * W * .075).toFloat(), H * .56f + (sin(a) * W * .075).toFloat(), W * .022f, p) }; c.drawCircle(W * .56f, H * .56f, W * .03f, p) }
            else -> { sky(0xFFF8D7E3, 0xFFF3A9C2, 0xFFD9779F); for (k in 0 until 26) { val x = r.nextFloat() * W; val y = r.nextFloat() * H; val s = W * (.06f + r.nextFloat() * .1f); p.color = mix(0xFFFFFFFF.toInt(), 0xFFE0447C.toInt(), r.nextFloat()); p.alpha = 210; for (a in 0 until 5) { c.save(); c.translate(x, y); c.rotate(a * 72f + k * 13); c.drawOval(-s * .28f, -s, s * .28f, 0f, p); c.restore() }; p.color = 0xFFFFD66B.toInt(); c.drawCircle(x, y, s * .2f, p) } }
        }
        return b
    }
}
