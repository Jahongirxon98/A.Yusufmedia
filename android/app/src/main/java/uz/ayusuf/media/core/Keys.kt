package uz.ayusuf.media.core

import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.max

object Keys {
    fun ease(p: Float) = p * p * (3 - 2 * p)

    fun at(l: List<Key>, t: Long, def: Key): Key {
        if (l.isEmpty()) return def
        if (t <= l.first().t) return l.first()
        if (t >= l.last().t) return l.last()
        val i = l.indexOfLast { it.t <= t }
        val a = l[i]; val b = l[i + 1]
        val p = ease(((t - a.t).toFloat() / max(1L, b.t - a.t)).coerceIn(0f, 1f))
        fun m(x: Float, y: Float) = x + (y - x) * p
        return Key(t, m(a.x, b.x), m(a.y, b.y), m(a.s, b.s), m(a.r, b.r), m(a.o, b.o))
    }

    fun near(l: List<Key>, t: Long, tol: Long = 100_000) = l.firstOrNull { abs(it.t - t) <= tol }
    fun upsert(l: List<Key>, k: Key, tol: Long = 60_000) = (l.filter { abs(it.t - k.t) > tol } + k).sortedBy { it.t }
    fun varies(l: List<Key>, f: (Key) -> Float) = l.size > 1 && l.any { abs(f(it) - f(l[0])) > 5e-4f }

    /** FFmpeg ifodasi: [at] bilan bir xil egri chiziq. [off] — t o‘zgaruvchisidagi boshlanish (soniya). */
    fun expr(l: List<Key>, off: Double, v: String = "t", f: (Key) -> Float): String {
        if (l.isEmpty()) return "0"
        if (!varies(l, f)) return n(f(l[0]).toDouble())
        val sb = StringBuilder("if(lt($v,${n(l[0].t / 1e6 + off)}),${n(f(l[0]).toDouble())},")
        for (i in 0 until l.lastIndex) {
            val t0 = l[i].t / 1e6 + off; val t1 = l[i + 1].t / 1e6 + off
            val a = f(l[i]).toDouble(); val d = f(l[i + 1]) - a
            val p = "min(1,max(0,($v-${n(t0)})/${n(max(0.001, t1 - t0))}))"
            sb.append("if(lt($v,${n(t1)}),${n(a)}+(${n(d)})*($p*$p*(3-2*$p)),")
        }
        sb.append(n(f(l.last()).toDouble())).append(")".repeat(l.size))
        return sb.toString()
    }

    fun toJson(l: List<Key>) = JSONArray(l.map { JSONArray().put(it.t).put(it.x).put(it.y).put(it.s).put(it.r).put(it.o) })
    fun of(a: JSONArray?): List<Key> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        a.optJSONArray(i)?.let { k -> Key(k.optLong(0), k.d(1, 0f), k.d(2, 0f), k.d(3, 1f), k.d(4, 0f), k.d(5, 1f)) }
    }.sortedBy { it.t }

    private fun JSONArray.d(i: Int, v: Float) = optDouble(i, v.toDouble()).toFloat()
}

/** FFmpeg uchun son: har doim nuqta bilan. */
fun n(v: Double, digits: Int = 4): String {
    val s = String.format(java.util.Locale.US, "%.${digits}f", v)
    return if (s.contains('.')) s.trimEnd('0').trimEnd('.').ifEmpty { "0" }.let { if (it == "-0") "0" else it } else s
}
fun sec(us: Long) = n(us / 1e6, 6)
