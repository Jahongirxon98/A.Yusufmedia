package uz.ayusuf.media.ui

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.ayusuf.media.core.*

@Composable
fun ExportScreen(p0: Project, onBack: (Project) -> Unit, onHome: () -> Unit) {
    val ctx = LocalContext.current; var p by remember { mutableStateOf(p0) }; val o = p.export; val st = ExportJob.state; val view = LocalView.current; var why by remember { mutableStateOf<String?>(null) }
    fun set(x: ExportOpts) { p = p.copy(export = x) }; DisposableEffect(st) { view.keepScreenOn = st is ExportJob.State.Run; onDispose { view.keepScreenOn = false } }
    fun back() { if (st is ExportJob.State.Run) return; ExportJob.reset(); onBack(p) }; BackHandler { back() }
    val cover by produceState<android.graphics.Bitmap?>(null, p.id) { value = withContext(Dispatchers.IO) { Store.writeCover(ctx, p); android.graphics.BitmapFactory.decodeFile(Store.coverFile(ctx, p.id).path) } }
    val note = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ExportJob.start(ctx, p, p.export) }
    fun go() { why = ExportJob.problem(ctx, p, o); if (why != null) return; if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) note.launch(Manifest.permission.POST_NOTIFICATIONS) else ExportJob.start(ctx, p, o) }
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Store.mime(o.format))) { it?.let { u -> ExportJob.saveTo(ctx, u) } }
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) { if (st !is ExportJob.State.Run) IconBtn(I.back, tr("Orqaga", "Назад")) { back() } else Spacer(Modifier.width(16.dp)); T(tr("Eksport", "Экспорт"), 17, bold = true) }
        when (st) {
            ExportJob.State.Idle -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Row(Modifier.padding(18.dp, 4.dp, 18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(78.dp, 104.dp).clip(RoundedCornerShape(12.dp)).background(C.card2)) { cover?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }; Spacer(Modifier.width(16.dp)); val (w, h) = p.size(if (o.format == "gif") minOf(480, o.short) else o.short)
                        Column { T(p.name, 16, bold = true, max = 2); T(fmtTime(p.totalUs, true) + if (o.format == "mp3") "" else " · $w × $h", 13, C.dim); T("≈ ${maxOf(1, ExportJob.estimate(p, o) / 1048576)} MB", 13, C.dim) } }
                    Label(tr("Format", "Формат")); Chips(listOf("mp4" to tr("Video (MP4)", "Видео (MP4)"), "gif" to "GIF", "mp3" to tr("Faqat ovoz (MP3)", "Только звук (MP3)")), { it.first == o.format }, { it.second }) { why = null; set(o.copy(format = it.first)) }
                    if (o.format == "mp4") {
                        Spacer(Modifier.height(12.dp)); Label(tr("O‘lcham", "Размер")); Chips(listOf(480 to "480p", 720 to "720p", 1080 to "1080p", 1440 to "2K", 2160 to "4K (2160p)"), { it.first == o.short }, { it.second }) { why = null; set(o.copy(short = it.first)); why = ExportJob.problem(ctx, p, p.export) }
                        Spacer(Modifier.height(12.dp)); Label(tr("Kadr/soniya", "Кадров в секунду")); Chips(listOf(24, 25, 30, 60), { it == o.fps }, { "$it" }) { set(o.copy(fps = it)); why = ExportJob.problem(ctx, p, p.export) }
                        Spacer(Modifier.height(12.dp)); Label(tr("Sifat", "Качество")); Chips(listOf(0 to tr("Yengil fayl", "Лёгкий файл"), 1 to tr("Yaxshi", "Хорошее"), 2 to tr("Eng yuqori", "Максимум")), { it.first == o.quality }, { it.second }) { set(o.copy(quality = it.first)) }
                        T(tr("Reels, TikTok va Shorts uchun 1080p, 30 kadr/s mos. Video toza chiqadi: suv belgisi va reklama yo‘q.", "Для Reels, TikTok и Shorts подходит 1080p, 30 к/с. Без водяных знаков и рекламы."), 12, C.off, modifier = Modifier.padding(18.dp, 12.dp)) }
                    why?.let { Row(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF331A18)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(I.warn, null, tint = C.bad); Spacer(Modifier.width(10.dp)); T(it, 14, C.bad) } }
                }
                Primary(tr("Saqlash", "Сохранить"), Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 14.dp), I.export) { go() }
            }
            is ExportJob.State.Run -> Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) { CircularProgressIndicator({ st.p }, Modifier.size(170.dp), Color.White, 8.dp, C.card2); Column(horizontalAlignment = Alignment.CenterHorizontally) { T("${(st.p * 100).toInt()}%", 34, bold = true); if (st.leftSec >= 0) T(tr("≈ ${fmtTime(st.leftSec * US)} qoldi", "осталось ≈ ${fmtTime(st.leftSec * US)}"), 12, C.dim) } }
                Spacer(Modifier.height(24.dp)); T(tr("Video tayyorlanmoqda", "Видео готовится"), 18, bold = true); T(tr("Ilovani yopmang. Boshqa ilovaga o‘tsangiz ham davom etadi.", "Не закрывайте приложение. В фоне экспорт продолжится."), 13, C.dim, align = TextAlign.Center); Spacer(Modifier.height(26.dp)); Ghost(tr("Bekor qilish", "Отменить")) { ExportJob.cancel() } }
            is ExportJob.State.Done -> { fun uri(): Uri = st.uri ?: FileProvider.getUriForFile(ctx, uz.ayusuf.media.BuildConfig.APPLICATION_ID + ".files", st.file)
                Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) { Box(Modifier.size(150.dp, 200.dp).clip(RoundedCornerShape(18.dp)).background(C.card2), Alignment.Center) { cover?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }; Box(Modifier.size(58.dp).clip(CircleShape).background(Color.White), Alignment.Center) { Icon(I.check, null, Modifier.size(34.dp), Color.Black) } }
                    Spacer(Modifier.height(18.dp)); T(tr("Tayyor!", "Готово!"), 24, bold = true); T(tr("Telefonga saqlandi: ", "Сохранено на телефон: ") + Store.place(st.fmt), 14, C.dim, align = TextAlign.Center); T("${"%.1f".format(st.bytes / 1048576.0)} MB" + if (st.tookMs > 0) tr(" · ${st.tookMs / 1000} soniyada", " · за ${st.tookMs / 1000} с") else "", 12, C.off); if (p0.gl && GlExport.note.isNotEmpty()) T(GlExport.note, 12, C.dim, align = TextAlign.Center) }
                Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Ochish", "Открыть"), Modifier.weight(1f), I.open) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri(), Store.mime(st.fmt)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    Primary(tr("Ulashish", "Поделиться"), Modifier.weight(1f), I.share) { val u = uri(); val i = Intent(Intent.ACTION_SEND).setType(Store.mime(st.fmt)).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.clipData = ClipData.newRawUri("", u); ctx.startActivity(Intent.createChooser(i, tr("Ulashish", "Поделиться"))) } }
                Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 14.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Tahrirga qaytish", "К монтажу"), Modifier.weight(1f)) { back() }; Ghost(tr("Bosh sahifa", "Главная"), Modifier.weight(1f)) { ExportJob.reset(); onHome() } } }
            is ExportJob.State.SaveFailed -> Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) { Icon(I.warn, null, Modifier.size(44.dp), C.bad); Spacer(Modifier.height(12.dp)); T(tr("Video tayyor, lekin galereyaga yozilmadi", "Видео готово, но не записалось в галерею"), 18, bold = true, align = TextAlign.Center); T(st.msg, 13, C.dim, align = TextAlign.Center); Spacer(Modifier.height(20.dp)); Primary(tr("Boshqa joyga saqlash", "Сохранить в другое место"), Modifier.fillMaxWidth(), I.folder) { place.launch(st.name + "." + st.fmt) }; Spacer(Modifier.height(8.dp)); Ghost(tr("Qayta urinish", "Повторить"), Modifier.fillMaxWidth()) { ExportJob.retrySave(ctx) } }
            is ExportJob.State.Fail -> Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp).verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) { Icon(I.warn, null, Modifier.size(44.dp), C.bad); Spacer(Modifier.height(12.dp)); T(tr("Eksport tugamadi", "Экспорт не завершён"), 20, bold = true); Spacer(Modifier.height(6.dp)); T(st.msg, 13, C.dim, max = 14, align = TextAlign.Center); T(tr("Loyihangiz saqlangan.", "Проект сохранён."), 13, C.dim); Spacer(Modifier.height(20.dp)); Primary(tr("Qayta urinish", "Повторить"), Modifier.fillMaxWidth()) { ExportJob.reset(); go() }; Spacer(Modifier.height(8.dp)); Ghost(tr("Sozlamani o‘zgartirish", "Изменить настройки"), Modifier.fillMaxWidth()) { ExportJob.reset() } }
        }
    }
}
