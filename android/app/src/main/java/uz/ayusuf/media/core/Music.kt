package uz.ayusuf.media.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToLong

object Music {
    class Track(val id: String, val title: Tx, val mood: String, val bpm: Int, val bar: Int, val durUs: Long, val file: String, val author: String, val rights: String, val credit: String, val scope: String, val beatUs: Double = 60e6 / bpm, val offUs: Long = 0) {
        /** Asl kompozitsiyaning aniq urishlari: tempo ma’lum, shuning uchun tahlil kerak emas. */
        fun beats(): List<Long> { return generateSequence(0) { it + 1 }.map { offUs + (it * beatUs).roundToLong() }.takeWhile { it < durUs }.toList() }
    }
    class Sfx(val id: String, val title: Tx, val file: String, val durUs: Long)

    var tracks: List<Track> = emptyList(); private set
    var effects: List<Sfx> = emptyList(); private set
    val moods = listOf("travel" to Tx("Sayohat", "Поездки"), "wedding" to Tx("To‘y", "Той"), "energy" to Tx("Harakat", "Драйв"), "family" to Tx("Oila", "Семья"), "blog" to Tx("Blog", "Блог"),
        "food" to Tx("Taom", "Еда"), "business" to Tx("Biznes", "Бизнес"), "sport" to Tx("Sport", "Спорт"), "cinema" to Tx("Kino", "Кино"), "meme" to Tx("Kulgili", "Юмор"))

    fun load(c: Context) {
        if (tracks.isNotEmpty()) return
        fun tx(o: JSONObject) = o.getJSONObject("title").let { Tx(it.getString("uz"), it.getString("ru")) }
        tracks = JSONObject(c.assets.open("music/katalog.json").bufferedReader().readText()).getJSONArray("tracks").let { a -> List(a.length()) { a.getJSONObject(it).let { t ->
            Track(t.getString("id"), tx(t), t.getString("mood"), t.getInt("bpm"), t.getInt("beatsPerBar"), t.getLong("durationUs"), t.getString("file"), t.getString("author"), t.getString("rights"), t.optString("credit"), t.optString("scope")) } } }
        Kesma.load(c); tracks = tracks + Kesma.music
        effects = JSONObject(c.assets.open("sfx/katalog.json").bufferedReader().readText()).getJSONArray("sfx").let { a -> List(a.length()) { a.getJSONObject(it).let { t -> Sfx(t.getString("id"), tx(t), t.getString("file"), t.getLong("durationUs")) } } }
    }
    fun find(id: String) = tracks.firstOrNull { it.id == id }
    fun track(c: Context, pid: String, t: Track) = Store.assetAudio(c, pid, t.file, t.title.s, t.durUs).copy(fadeOutUs = US, beats = t.beats())
    fun sfx(c: Context, pid: String, id: String, at: Long) = effects.firstOrNull { it.id == id }?.let { Store.assetAudio(c, pid, it.file, it.title.s, it.durUs).copy(startUs = at, volume = .8f) }

    // ---------- Trendlar ----------
    class Hit(val name: String, val artist: String, val url: String)
    class Chart(val region: String, val updated: String, val loadedAt: Long, val stale: Boolean, val hits: List<Hit>)
    val regions = listOf("uz" to Tx("O‘zbekiston", "Узбекистан"), "world" to Tx("Jahon", "Мир"))

    /**
     * Apple Music ochiq RSS ro‘yxati: faqat nom, ijrochi va havola. Bu treklarni eksport qilish huquqi yo‘q,
     * shuning uchun ilovada faqat "Manbada ochish" chiqadi. Aloqa bo‘lmasa oxirgi saqlangan ro‘yxat ko‘rsatiladi.
     */
    suspend fun chart(c: Context, region: String): Chart? = withContext(Dispatchers.IO) {
        val f = File(c.filesDir, "trend_$region.json")
        try {
            val cc = if (region == "uz") "uz" else "us"
            val h = URL("https://rss.marketingtools.apple.com/api/v2/$cc/music/most-played/25/songs.json").openConnection() as HttpURLConnection
            h.connectTimeout = 8000; h.readTimeout = 8000
            val s = h.inputStream.bufferedReader().readText(); val r = parseChart(region, s, System.currentTimeMillis(), false)
            f.writeText(s); r
        } catch (e: Exception) { if (f.exists()) runCatching { parseChart(region, f.readText(), f.lastModified(), true) }.getOrNull() else null }
    }
    fun parseChart(region: String, s: String, at: Long, stale: Boolean): Chart {
        val j = JSONObject(s).getJSONObject("feed"); val a = j.getJSONArray("results")
        return Chart(region, j.optString("updated"), at, stale, List(a.length()) { a.getJSONObject(it).let { x -> Hit(x.getString("name"), x.getString("artistName"), x.optString("url")) } }.filter { it.url.startsWith("https://") })
    }
}
