package uz.ayusuf.media.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Interfeys tili. Holat Compose tomonidan kuzatiladi, shuning uchun til almashganda loyiha va kursor joyida qoladi. */
object Lang {
    var ru by mutableStateOf(false)
        private set

    fun load(ctx: Context) {
        val p = prefs(ctx)
        ru = if (p.contains("ru")) p.getBoolean("ru", false)
        else ctx.resources.configuration.locales[0].language == "ru"
    }

    fun set(ctx: Context, russian: Boolean) {
        ru = russian
        prefs(ctx).edit().putBoolean("ru", russian).apply()
    }

    fun setForTest(russian: Boolean) { ru = russian }
    fun prefs(ctx: Context) = ctx.getSharedPreferences("sozlama", Context.MODE_PRIVATE)
}

/** Har bir matn ikki tilda yonma-yon yoziladi: tarjimasi yo‘q matn kompilyatsiya bo‘lmaydi. */
fun tr(uz: String, ru: String): String = if (Lang.ru) ru else uz

data class Tx(val uz: String, val ru: String) {
    val s: String get() = tr(uz, ru)
}
