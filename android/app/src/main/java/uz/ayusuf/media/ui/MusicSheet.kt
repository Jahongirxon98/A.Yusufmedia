package uz.ayusuf.media.ui

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uz.ayusuf.media.core.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Bitta tinglash pleyeri: yangi tovush eskisini to‘xtatadi. */
object Listen {
    var now by mutableStateOf(""); private set
    private var p: MediaPlayer? = null
    fun asset(c: Context, id: String, a: String) { if (now == id) { stop(); return }; go(id) { m -> c.assets.openFd(a).use { m.setDataSource(it.fileDescriptor, it.startOffset, it.length) } } }
    fun file(id: String, f: File) { if (now == id) { stop(); return }; go(id) { it.setDataSource(f.path) } }
    private fun go(id: String, s: (MediaPlayer) -> Unit) { stop(); runCatching { val m = MediaPlayer(); s(m); m.setOnCompletionListener { stop() }; m.prepare(); m.start(); p = m; now = id } }
    fun stop() { p?.let { runCatching { it.stop() }; it.release() }; p = null; now = "" }
}

fun openUrl(c: Context, u: String): Boolean = runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

@Composable
fun MusicSheet(onClose: () -> Unit, onPhone: () -> Unit, onTrack: (Music.Track) -> Unit, onSfx: ((Music.Sfx) -> Unit)? = null, start: Int = 0) {
    var tab by remember { mutableIntStateOf(start) }; val c = LocalContext.current; DisposableEffect(Unit) { onDispose { Listen.stop() } }
    Sheet(tr("Musiqa va tovush", "Музыка и звуки"), onClose, full = true) {
        val tabs = listOfNotNull(0 to tr("Tayyor musiqa", "Готовая музыка"), if (onSfx != null) 3 to tr("Tovushlar", "Звуки") else null, 1 to tr("Trendlar", "Тренды"), 2 to tr("Telefonimdan", "С телефона"))
        Chips(tabs, { it.first == tab }, { it.second }) { if (it.first == 2) onPhone() else { tab = it.first; Listen.stop() } }; Spacer(Modifier.height(10.dp))
        when (tab) {
            0 -> { var mood by remember { mutableStateOf("") }; Chips(listOf("" to Tx("Hammasi", "Все")) + Music.moods, { it.first == mood }, { it.second.s }) { mood = it.first }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Music.tracks.filter { mood.isEmpty() || it.mood == mood }, { it.id }) { t -> Item(t.id, t.title.s, "${fmtTime(t.durUs)} · ${t.bpm} BPM · " + (Music.moods.firstOrNull { it.first == t.mood }?.second?.s ?: ""), { Listen.asset(c, t.id, t.file) }) { Listen.stop(); onTrack(t) } }
                    item { T(tr("Bu yerda ilova uchun yozilgan original kompozitsiyalar va mualliflari ochiq mulk (CC0) deb bergan treklar bor. Rolikda, reklamada va ijtimoiy tarmoqda bepul ishlatsa bo‘ladi. Mualliflar ro‘yxati: Yordam → Litsenziyalar.", "Здесь оригинальные композиции, написанные для приложения, и треки, которые авторы отдали в общественное достояние (CC0). Их можно бесплатно использовать в роликах, рекламе и соцсетях. Список авторов: Помощь → Лицензии."), 12, C.off, modifier = Modifier.padding(vertical = 8.dp)) }
                } }
            3 -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(Music.effects, { it.id }) { s -> Item("s" + s.id, s.title.s, fmtTime(s.durUs, true), { Listen.asset(c, "s" + s.id, s.file) }) { Listen.stop(); onSfx!!(s) } } }
            1 -> Trends(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Item(id: String, name: String, sub: String, play: () -> Unit, add: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(if (Listen.now == id) Color.White else C.card2).clickable(onClick = play), Alignment.Center) { Icon(if (Listen.now == id) I.pause else I.play, tr("Tinglash", "Слушать"), tint = if (Listen.now == id) Color.Black else C.text) }
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { T(name, 15, bold = true, max = 1); T(sub, 12, C.dim, max = 1) }; Chip(tr("Qo‘shish", "Добавить"), false, onClick = add)
}

@Composable
private fun Trends(m: Modifier) {
    val c = LocalContext.current; var reg by remember { mutableStateOf("uz") }; var n by remember { mutableIntStateOf(0) }; var load by remember { mutableStateOf(true) }; var ch by remember { mutableStateOf<Music.Chart?>(null) }
    LaunchedEffect(reg, n) { load = true; ch = null; ch = Music.chart(c, reg); load = false }
    Column(m) {
        Chips(Music.regions, { it.first == reg }, { it.second.s }) { reg = it.first }
        val k = ch
        if (load) Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Color.White) }
        else if (k == null || k.hits.isEmpty()) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) { Icon(I.warn, null, Modifier.size(34.dp), C.dim); Spacer(Modifier.height(10.dp)); T(tr("Ro‘yxat ochilmadi", "Список не открылся"), 16, bold = true); T(tr("Internetni tekshiring. Tayyor musiqa va telefoningizdagi audio internetsiz ham ishlaydi.", "Проверьте интернет. Готовая музыка и аудио с телефона работают и без сети."), 13, C.dim, align = androidx.compose.ui.text.style.TextAlign.Center); Spacer(Modifier.height(14.dp)); Primary(tr("Qayta urinish", "Повторить")) { n++ } }
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { T((if (k.stale) tr("Internet yo‘q. Oxirgi saqlangan ro‘yxat: ", "Нет сети. Последний сохранённый список: ") else tr("Manba: Apple Music · yangilangan: ", "Источник: Apple Music · обновлено: ")) + SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(Date(k.loadedAt)), 12, C.dim)
                T(tr("Bu qo‘shiqlar mualliflik huquqi bilan himoyalangan: faqat manbada tinglanadi, rolikka qo‘shilmaydi.", "Эти песни защищены авторским правом: их можно слушать в источнике, но нельзя добавить в ролик."), 12, C.off) }
            items(k.hits.withIndex().toList()) { (i, h) -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { T("${i + 1}", 14, C.off, true, Modifier.width(28.dp)); Column(Modifier.weight(1f)) { T(h.name, 15, bold = true, max = 1); T(h.artist, 12, C.dim, max = 1) }; Chip(tr("Manbada ochish", "Открыть"), false) { openUrl(c, h.url) } } }
        }
    }
}
