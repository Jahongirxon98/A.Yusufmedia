package uz.ayusuf.media.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*
import uz.ayusuf.media.core.*
import java.io.File
import kotlin.math.*

private class Tool(val icon: ImageVector, val name: String, val on: Boolean = false, val enabled: Boolean = true, val red: Boolean = false, val go: () -> Unit)

/** Yagona soatni aylantiradi. */
@Composable
fun Ticker(pv: Preview) { LaunchedEffect(pv) { var last = 0L; while (true) withFrameNanos { n -> if (last != 0L) pv.tick((n - last) / 1000); last = n } }
    val v = LocalView.current; DisposableEffect(pv.playing) { v.keepScreenOn = pv.playing; onDispose { v.keepScreenOn = false } } }

val VISUAL = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)

@Composable
fun EditorScreen(start: Project, onBack: (Project) -> Unit, onExport: (Project) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val busy = remember { Busy(scope) }
    val pv = remember { Preview(ctx.applicationContext) }; val es = remember { EditorState(start, { pv.t }) { pv.set(it) } }
    var panel by remember { mutableStateOf(Panel.NONE) }; var sheet by remember { mutableStateOf("") }; var arg by remember { mutableStateOf("") }; var name by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<android.graphics.Bitmap?>(null) }; var compare by remember { mutableStateOf(false) }
    val rec = remember { Recorder(ctx.applicationContext) }; var recAt by remember { mutableLongStateOf(-1L) }; var recT by remember { mutableLongStateOf(0L) }; var perm by remember { mutableStateOf(false) }
    val p = es.project; val md = { Store.media(ctx, p.id) }

    DisposableEffect(Unit) { pv.set(es.project); onDispose { rec.stop(0); Listen.stop(); pv.release(); Thumbs.release() } }
    Ticker(pv)
    // Qoralama: tahrirdan 0.7 s keyin va ilova yashirilganda yoziladi.
    suspend fun save() = withContext(Dispatchers.IO + NonCancellable) { runCatching { Store.save(ctx, es.project) }.onFailure { busy.say(tr("Qoralamani saqlab bo‘lmadi: xotirani tekshiring", "Черновик не сохранён: проверьте память")) } }
    LaunchedEffect(es.version) { delay(700); save() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { pv.pause(); es.done(); scope.launch { save(); withContext(Dispatchers.IO) { Store.writeCover(ctx, es.project) } } }
    // Katta videolar uchun kichik ko‘rish nusxasi fonda tayyorlanadi.
    val heavy = p.clips.filter { !it.isPhoto && Store.needsProxy(it.width, it.height, it.hdr) }.map { it.path to it.hdr }.distinct()
    LaunchedEffect(heavy) { for ((f, h) in heavy) if (File(f).exists()) { Store.makeProxy(f, h) } }
    LaunchedEffect(p.clips.map { it.path }) { if (p.duck) for (k in p.clips.filter { it.hasAudio && !it.isPhoto && File(it.path).exists() }) Thumbs.wave(Store.tmp(ctx), k.path, k.srcDurUs) }

    suspend fun shot(f: String, photo: Boolean, t: Long) = withContext(Dispatchers.IO) { if (photo) Render.image(f, 1600) else Thumbs.frame(Store.previewPath(f), t, 1080, true) ?: Thumbs.frame(f, t, 1080) }
    fun open(x: Panel, a: String = "") { es.done(); arg = a; panel = x; Listen.stop() }
    fun close(ok: Boolean) { if (ok && !compare) es.done() else es.revert(); panel = Panel.NONE; compare = false; Listen.stop() }
    fun leave() { pv.pause(); es.done(); scope.launch { save(); withContext(Dispatchers.IO) { Store.writeCover(ctx, es.project); Store.prune(ctx, es.project) }; onBack(es.project) } }
    BackHandler(!busy.on) { if (sheet.isNotEmpty()) sheet = "" else if (panel != Panel.NONE) close(false) else if (es.sel != Sel.NONE) es.select(Sel.NONE) else leave() }

    // ---------- Fayl tanlash ----------
    var after by remember { mutableStateOf<(List<Uri>) -> Unit>({}) }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { if (it.isNotEmpty()) after(it) }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> after(listOf(u)) } }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) after(it) }
    fun pickMany(f: (List<Uri>) -> Unit) { pv.pause(); after = f; many.launch(VISUAL) }
    fun pickOne(f: (Uri) -> Unit) { pv.pause(); after = { f(it[0]) }; one.launch(VISUAL) }
    fun pickDocs(t: Array<String>, f: (Uri) -> Unit) { pv.pause(); after = { f(it[0]) }; docs.launch(t) }
    /** Bir fayl o‘qilmasa qolganlari qo‘shiladi, xato fayl nomi bilan ko‘rsatiladi. */
    fun importMany(u: List<Uri>, done: (List<Clip>) -> Unit) = busy.run(tr("Fayllar qo‘shilmoqda", "Добавляем файлы")) { on -> val ok = ArrayList<Clip>(); val bad = ArrayList<String>(); u.forEachIndexed { i, x -> on(i.toFloat() / u.size, tr("Fayl ${i + 1}/${u.size}", "Файл ${i + 1}/${u.size}")); try { ok += Store.importVisual(ctx, p.id, x) } catch (e: ImportError) { bad += e.message!! } }; if (ok.isNotEmpty()) done(ok); if (bad.isNotEmpty()) busy.error = bad.joinToString("\n") }
    fun addMedia() = pickMany { u -> importMany(u) { es.addClips(it) } }
    fun addLayerFile(t: (Layer) -> Layer) = pickOne { u -> busy.run(tr("Fayl qo‘shilmoqda", "Добавляем файл")) { val (a, b) = es.span(); val l = Store.importLayer(ctx, p.id, u); es.addLayer(t(l.copy(startUs = a, endUs = if (l.kind == LayerKind.VIDEO) min(max(p.totalUs, a + US), a + l.srcDurUs) else b))) } }
    fun phoneMusic() = pickDocs(arrayOf("audio/*", "video/*", "application/ogg")) { u -> sheet = ""; busy.run(tr("Audio qo‘shilmoqda", "Добавляем аудио")) { val a = Store.importAudio(ctx, p.id, u); es.addAudio(a.copy(startUs = 0, outUs = if (p.totalUs > 0) min(a.srcDurUs, p.totalUs) else a.srcDurUs)) } }
    fun relink(old: String) { val isA = p.audios.any { it.path == old }; val go: (Uri) -> Unit = { u -> busy.run(tr("Bog‘lanmoqda", "Привязываем")) { if (isA) es.relink(old, null, null, Store.importAudio(ctx, p.id, u)) else es.relink(old, if (p.clips.any { it.path == old }) Store.importVisual(ctx, p.id, u) else null, if (p.layers.any { it.path == old }) Store.importLayer(ctx, p.id, u) else null, null) } }; if (isA) pickDocs(arrayOf("audio/*", "video/*"), go) else pickOne(go) }

    // ---------- Og‘ir amallar ----------
    fun bake(t: String, f: suspend (Clip, OnP) -> Clip) { val k = es.clip ?: return; pv.pause(); es.done(); panel = Panel.NONE; busy.run(t) { on -> val r = f(k, on); es.editClip(false, k.id) { r.copy(transition = k.transition, transUs = k.transUs, keys = if (r.durUs == k.durUs) k.keys else emptyList()) }; es.select(Sel.CLIP, r.id); busy.say(tr("Tayyor. Yoqmasa «Bekor qilish»ni bosing", "Готово. Не понравилось — нажмите «Отменить»")) } }
    fun listen(clean: Boolean) { val id = if (clean) "new" else "old"; if (Listen.now == id) { Listen.stop(); return }; pv.pause(); val a = es.audio; val k = es.clip; val src = a?.path ?: k?.path ?: return
        val at = if (a != null) a.inUs + (pv.t - a.startUs).coerceIn(0, max(0, a.durUs - 6 * US)) else k!!.inUs + (es.localTime() * k.speed).toLong().coerceIn(0, max(0, k.outUs - k.inUs - 6 * US)); val fx = a?.audioFx ?: k!!.audioFx
        busy.run(tr("Tinglash uchun tayyorlanmoqda", "Готовим прослушивание")) { val f = File(Store.tmp(ctx), "tingla_$id.wav"); Ff.run(listOf("-y", "-ss", sec(at), "-t", "6", "-i", src, "-vn", "-af", (listOf("aresample=44100") + (if (clean) Looks.denoiseChain else emptyList()) + Looks.ffAudioFx(fx)).joinToString(","), f.path)); Listen.file(id, f) } }

    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) open(Panel.RECORD) else perm = true }
    fun record() { if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) open(Panel.RECORD) else mic.launch(Manifest.permission.RECORD_AUDIO) }
    fun stopRec() { val t = rec.stop(recAt); recAt = -1; pv.pause(); if (t != null) { es.addAudio(t); panel = Panel.NONE } else busy.say(tr("Yozuv juda qisqa", "Запись слишком короткая")) }
    LaunchedEffect(recAt) { while (recAt >= 0) { recT = rec.elapsedUs; delay(100) } }

    var srtOut by remember { mutableStateOf("") }
    val saveSrt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { u -> if (u != null) runCatching { ctx.contentResolver.openOutputStream(u)!!.use { it.write(srtOut.toByteArray()) } }.onSuccess { busy.say(tr("SRT saqlandi", "SRT сохранён")) }.onFailure { busy.error = tr("Bu joyga yozib bo‘lmadi. Boshqa papkani tanlang.", "Не удалось записать сюда. Выберите другую папку.") } }

    // ---------- Vositalar ----------
    fun needClip(f: () -> Unit) { if (p.clips.isEmpty()) busy.say(tr("Avval video yoki rasm qo‘shing", "Сначала добавьте видео или фото")) else f() }
    fun addText(sub: Boolean = false) = needClip { val (a, b) = es.span(); es.addLayer(if (sub) Subs.layer(Subs.Cue(a, b, tr("Subtitr", "Субтитр")), p.layers.lastOrNull { it.sub }) else Layer(kind = LayerKind.TEXT, text = tr("Matn", "Текст"), startUs = a, endUs = b, scale = 1.4f)); open(Panel.TEXT) }
    val tools: List<Tool> = when (es.sel) {
        Sel.NONE -> listOf(
            Tool(I.templates, tr("Shablon", "Шаблон"), Kesma.Pick.of(p.recipe) != null) { needClip { open(Panel.TEMPLATE) } }, Tool(I.add, tr("Media", "Медиа")) { addMedia() }, Tool(I.text, tr("Matn", "Текст")) { addText() }, Tool(I.music, tr("Musiqa", "Музыка")) { sheet = "music" }, Tool(I.mic, tr("Ovoz yozish", "Запись")) { needClip { record() } },
            Tool(I.pip, tr("PiP", "PiP")) { needClip { addLayerFile { it.copy(cx = .7f, cy = .28f, scale = .8f) } } }, Tool(I.sticker, tr("Stiker", "Стикер")) { needClip { open(Panel.STICKER) } }, Tool(I.meme, tr("Memlar", "Мемы")) { needClip { open(Panel.MEME) } }, Tool(I.auto, tr("Bezak", "Декор")) { needClip { open(Panel.BEZAK) } }, Tool(I.fx, tr("Tovushlar", "Звуки")) { needClip { sheet = "sfx" } },
            Tool(I.subtitle, tr("Subtitr", "Субтитры")) { needClip { open(Panel.SUBS) } }, Tool(I.style, tr("Uslublar", "Стили")) { needClip { open(Panel.QUICK) } }, Tool(I.ratio, tr("Format", "Формат")) { open(Panel.RATIO) }, Tool(I.bg, tr("Fon", "Фон")) { open(Panel.BG) },
            Tool(I.beat, tr("Ritm", "Ритм")) { needClip { open(Panel.BEAT) } }, Tool(I.collage, tr("Kollaj", "Коллаж")) { open(Panel.COLLAGE) }, Tool(I.logo, tr("Logotip", "Логотип")) { needClip { addLayerFile { it.copy(pin = true, cx = .84f, cy = .08f, scale = .35f, opacity = .85f) } } }, Tool(I.cover, tr("Muqova", "Обложка")) { needClip { open(Panel.COVER) } })
        Sel.CLIP -> { val k = es.clip; val i = es.clipIndex; if (k == null) emptyList() else { val v = !k.isPhoto; listOfNotNull(
            Tool(I.split, tr("Bo‘lish", "Разделить")) { if (!es.split()) busy.say(tr("Vaqt belgisini klip ichiga qo‘ying", "Поставьте метку внутрь клипа")) },
            if (v) Tool(I.speed, tr("Tezlik", "Скорость"), k.speed != 1f) { open(Panel.SPEED) } else Tool(I.timer, tr("Davomiylik", "Длительность")) { open(Panel.PHOTO) },
            if (v) Tool(if (k.muted) I.mute else I.volume, tr("Ovoz", "Звук")) { open(Panel.VOLUME) } else null,
            Tool(I.fit, tr("Joylash", "Кадр")) { open(Panel.FIT) }, Tool(I.crop, tr("Kesish", "Обрезка"), k.cropW < 1 || k.cropH < 1) { pv.pause(); scope.launch { crop = shot(k.path, k.isPhoto, k.inUs + (es.localTime() * k.speed).toLong()) } },
            Tool(I.key, if (Keys.near(k.keys, es.localTime()) != null) tr("Kalitni o‘chir", "Убрать ключ") else tr("Kalit kadr", "Ключ"), k.keys.isNotEmpty()) { if (es.toggleKey()) busy.say(tr("Kalit qo‘yildi. Boshqa vaqtga o‘tib, kadrni barmoq bilan suring", "Ключ поставлен. Перейдите к другому моменту и сдвиньте кадр")) },
            Tool(I.filter, tr("Rang", "Цвет"), k.filter != "none") { open(Panel.FILTER) }, Tool(I.adjust, tr("Sozlash", "Настройка"), k.adjust != Adjust()) { open(Panel.ADJUST) }, Tool(I.effect, tr("Effekt", "Эффект"), k.effect != "none") { open(Panel.EFFECT) }, Tool(I.motion, tr("Harakat", "Движение"), k.motion != "none") { open(Panel.MOTION) },
            Tool(I.transition, tr("O‘tish", "Переход"), k.transition != "none") { open(Panel.TRANSITION, k.id) }, Tool(I.replace, tr("Almashtirish", "Заменить")) { pickOne { u -> busy.run(tr("Almashtirilmoqda", "Заменяем")) { val c = Store.importVisual(ctx, p.id, u); val r = AutoMontage.replace(es.project, es.project.clips.indexOfFirst { it.id == k.id }, c); es.commit(r) } } },
            Tool(I.copy, tr("Nusxa", "Копия")) { es.duplicate() }, Tool(I.freeze, tr("Muzlatish", "Стоп-кадр")) { val s = p.segs[i]; val lt = es.localTime(); val at = k.inUs + (lt * k.speed).toLong(); pv.pause(); busy.run(tr("Kadr to‘xtatilmoqda", "Делаем стоп-кадр")) { val f = Proc.freeze(md(), k, at); pv.seek(s.startUs + lt); val ok = es.split(); val c = es.project.clips.toMutableList(); val j = if (ok) c.indexOfFirst { it.id == es.selId } else if (lt < k.durUs / 2) i else i + 1; c.add(j, f); es.commit(es.project.copy(clips = c)); es.select(Sel.CLIP, f.id) } },
            if (v) Tool(I.reverse, tr("Teskari", "Реверс")) { bake(tr("Teskari qilinmoqda", "Разворачиваем")) { c, on -> Proc.reverse(Store.tmp(ctx), md(), c, on) } } else null, if (v) Tool(I.curve, tr("Tezlashish", "Ускорение")) { open(Panel.CURVE) } else null, if (v) Tool(I.slow, tr("Silliq sekin", "Плавный слоу")) { open(Panel.SLOW) } else null,
            if (v) Tool(I.stable, tr("Titroqni olish", "Стабилизация"), k.origPath.isNotEmpty()) { open(Panel.STABLE) } else null, if (v) Tool(I.person, tr("Odam foni", "Фон человека")) { open(Panel.BGREMOVE) } else null, if (v) Tool(I.face, tr("Yuzni yashirish", "Скрыть лицо")) { open(Panel.FACE) } else null,
            if (v && k.hasAudio) Tool(I.fx, tr("Ovoz effekti", "Эффект голоса"), k.audioFx != "none") { open(Panel.VOICEFX) } else null, if (v && k.hasAudio) Tool(I.silence, tr("Jimlikni kesish", "Убрать паузы")) { open(Panel.SILENCE) } else null,
            if (v && k.hasAudio) Tool(I.extract, tr("Ovozni ajratish", "Отделить звук")) { val s = p.segs[i].startUs; busy.run(tr("Ovoz ajratilmoqda", "Отделяем звук")) { val a = Store.extractAudio(ctx, p.id, k); es.commit(es.project.copy(clips = es.project.clips.map { if (it.id == k.id) it.copy(muted = true) else it }, audios = es.project.audios + a.copy(startUs = s))); es.select(Sel.AUDIO, a.id) } } else null,
            Tool(I.left, tr("Chapga", "Влево"), enabled = i > 0) { es.move(i, i - 1) }, Tool(I.right, tr("O‘ngga", "Вправо"), enabled = i < p.clips.lastIndex) { es.move(i, i + 1) }, Tool(I.delete, tr("O‘chirish", "Удалить"), red = true) { es.delete() }) } }
        Sel.LAYER -> { val l = es.layer; if (l == null) emptyList() else { val tx = l.kind == LayerKind.TEXT; val vd = l.kind == LayerKind.VIDEO; if (l.kind == LayerKind.BEZAK) listOfNotNull(Tool(I.auto, tr("Boshqa bezak", "Другой декор")) { open(Panel.BEZAK, "edit") }, if (!l.pin) Tool(I.start, tr("Boshi shu yer", "Начать здесь")) { es.trimLayer(l.id, true, pv.t - l.startUs); es.done() } else null, if (!l.pin) Tool(I.end, tr("Oxiri shu yer", "Закончить здесь")) { es.trimLayer(l.id, false, pv.t - l.endUs); es.done() } else null, Tool(I.lock, tr("Butun video", "Всё видео"), l.pin) { es.editLayer { it.copy(pin = !it.pin) } }, Tool(I.delete, tr("O‘chirish", "Удалить"), red = true) { es.delete() }) else listOfNotNull(
            if (tx || l.kind == LayerKind.MEME) Tool(I.edit, tr("Yozuv", "Надпись")) { open(Panel.TEXT) } else null, if (l.kind == LayerKind.EMOJI) Tool(I.sticker, tr("Boshqa stiker", "Другой стикер")) { open(Panel.STICKER, "edit") } else null, if (tx) Tool(I.style, tr("Uslub", "Стиль")) { open(Panel.STYLE) } else null,
            Tool(I.move, tr("Joylashuv", "Положение")) { open(Panel.TRANSFORM) }, Tool(I.motion, tr("Animatsiya", "Анимация"), l.animIn != "none" || l.animOut != "none" || l.textAnim != "none") { open(Panel.ANIM) },
            if (l.media) Tool(I.crop, tr("Kesish", "Обрезка")) { pv.pause(); scope.launch { crop = shot(l.path, !vd, l.inUs + (es.localTime() * l.speed).toLong()) } } else null, if (l.media) Tool(I.frame, tr("Ramka va shakl", "Рамка и форма"), l.mask != "none" || l.border > 0) { open(Panel.FRAME) } else null, if (vd) Tool(I.chroma, tr("Fonni olish", "Хромакей"), l.chroma) { open(Panel.CHROMA) } else null,
            if (vd && l.hasAudio) Tool(I.volume, tr("Ovoz", "Звук")) { open(Panel.AVOL) } else null, if (vd) Tool(I.speed, tr("Tezlik", "Скорость"), l.speed != 1f) { open(Panel.LSPEED) } else null, if (l.media) Tool(I.mask, tr("Aralashtirish", "Смешивание"), l.blend != "normal") { open(Panel.BLEND) } else null,
            Tool(I.key, if (Keys.near(l.keys, es.localTime()) != null) tr("Kalitni o‘chir", "Убрать ключ") else tr("Kalit kadr", "Ключ"), l.keys.isNotEmpty()) { if (es.toggleKey()) busy.say(tr("Kalit qo‘yildi. Boshqa vaqtga o‘tib, qatlamni suring", "Ключ поставлен. Перейдите к другому моменту и сдвиньте слой")) },
            if (!l.pin) Tool(I.split, tr("Bo‘lish", "Разделить")) { if (!es.split()) busy.say(tr("Vaqt belgisini qatlam ichiga qo‘ying", "Поставьте метку внутрь слоя")) } else null, Tool(I.up, tr("Oldinga", "Вперёд"), enabled = p.layers.last().id != l.id) { es.order(true) }, Tool(I.down, tr("Orqaga", "Назад"), enabled = p.layers.first().id != l.id) { es.order(false) },
            if (!l.pin) Tool(I.start, tr("Boshi shu yer", "Начать здесь")) { es.trimLayer(l.id, true, pv.t - l.startUs); es.done() } else null, if (!l.pin) Tool(I.end, tr("Oxiri shu yer", "Закончить здесь")) { es.trimLayer(l.id, false, pv.t - l.endUs); es.done() } else null, if (!vd) Tool(I.lock, tr("Butun video", "Всё видео"), l.pin) { es.editLayer { it.copy(pin = !it.pin) } } else null,
            Tool(I.copy, tr("Nusxa", "Копия")) { es.duplicate() }, if (l.media) Tool(I.replace, tr("Almashtirish", "Заменить")) { pickOne { u -> busy.run(tr("Almashtirilmoqda", "Заменяем")) { val n = Store.importLayer(ctx, p.id, u); es.editLayer(false, l.id) { it.copy(kind = n.kind, path = n.path, text = n.text, vw = n.vw, vh = n.vh, srcDurUs = n.srcDurUs, hasAudio = n.hasAudio, inUs = 0, endUs = if (n.kind == LayerKind.VIDEO) min(it.endUs, it.startUs + (n.srcDurUs / it.speed).toLong()) else it.endUs, cropL = 0f, cropT = 0f, cropR = 1f, cropB = 1f) } } } } else null, Tool(I.delete, tr("O‘chirish", "Удалить"), red = true) { es.delete() }) } }
        Sel.AUDIO -> { val a = es.audio; if (a == null) emptyList() else listOf(Tool(I.volume, tr("Ovoz", "Звук")) { open(Panel.AVOL) }, Tool(I.split, tr("Bo‘lish", "Разделить")) { if (!es.split()) busy.say(tr("Vaqt belgisini yo‘lak ichiga qo‘ying", "Поставьте метку внутрь дорожки")) }, Tool(I.fx, tr("Effekt", "Эффект"), a.audioFx != "none") { open(Panel.AFX) }, Tool(I.beat, tr("Ritm", "Ритм"), a.beats.isNotEmpty()) { open(Panel.BEAT) },
            Tool(I.start, tr("Shu yerdan", "Отсюда")) { es.editAudio { it.copy(startUs = pv.t) } }, Tool(I.copy, tr("Nusxa", "Копия")) { es.duplicate() }, Tool(I.delete, tr("O‘chirish", "Удалить"), red = true) { es.delete() }) }
    }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(I.back, tr("Orqaga", "Назад")) { leave() }; Column(Modifier.weight(1f).clickable { name = true }) { T(p.name, 15, bold = true, max = 1) }
                IconBtn(I.undo, tr("Bekor qilish", "Отменить"), enabled = es.canUndo) { es.undo() }; IconBtn(I.redo, tr("Qaytarish", "Вернуть"), enabled = es.canRedo) { es.redo() }
                Box(Modifier.padding(start = 6.dp).height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (p.clips.isEmpty()) C.card2 else Color.White).clickable(p.clips.isNotEmpty()) { pv.pause(); es.done(); scope.launch { save(); onExport(es.project) } }.padding(horizontal = 16.dp), Alignment.Center) { T(tr("Eksport", "Экспорт"), 15, if (p.clips.isEmpty()) C.off else Color.Black, true, max = 1) }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                if (p.clips.isEmpty()) Column(horizontalAlignment = Alignment.CenterHorizontally) { T(tr("Loyiha bo‘sh", "Проект пуст"), 17, bold = true); Spacer(Modifier.height(4.dp)); T(tr("Video yoki rasm qo‘shib boshlang", "Начните с видео или фото"), 13, C.dim); Spacer(Modifier.height(14.dp)); Primary(tr("Media qo‘shish", "Добавить медиа"), icon = I.add) { addMedia() } }
                else PreviewBox(pv, Modifier.fillMaxSize().padding(horizontal = 6.dp), if (es.sel == Sel.LAYER || es.sel == Sel.CLIP) es.selId else "", object : Touch {
                    override fun tap(x: Float, y: Float, hit: String?) { if (hit != null && p.layers.any { it.id == hit }) es.select(Sel.LAYER, hit) else if (x >= 0) { if (es.sel != Sel.NONE && panel == Panel.NONE) es.select(Sel.NONE) else if (panel == Panel.NONE) pv.toggle() } }
                    override fun drag(id: String?, dx: Float, dy: Float, zoom: Float, rot: Float) { val l = es.layer; val k = es.clip; if (l != null) es.moveLayer(l.id, true) { q -> var nx = q.x + dx; var ny = q.y + dy; if (abs(nx - .5f) < .006f) nx = .5f; if (abs(ny - .5f) < .004f) ny = .5f; q.copy(x = nx.coerceIn(-.3f, 1.3f), y = ny.coerceIn(-.3f, 1.3f), s = (q.s * zoom).coerceIn(.05f, 8f), r = q.r + rot) } else if (k != null) es.moveClip(k.id, true) { q -> q.copy(x = (q.x + dx).coerceIn(-1.5f, 1.5f), y = (q.y + dy).coerceIn(-1.5f, 1.5f), s = (q.s * zoom).coerceIn(.2f, 6f)) } }
                    override fun end() { if (panel == Panel.NONE) es.done() }
                }) { relink(it) }
            }
            Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Clock(pv, Modifier.weight(1f)); Box(Modifier.size(50.dp).clip(CircleShape).clickable { pv.toggle() }, Alignment.Center) { Icon(if (pv.playing) I.pause else I.play, if (pv.playing) tr("Pauza", "Пауза") else tr("Ijro", "Играть"), Modifier.size(34.dp)) }
                Row(Modifier.weight(1f), Arrangement.End) { if (es.sel != Sel.NONE) { IconBtn(I.copy, tr("Nusxa", "Копия")) { es.duplicate() }; IconBtn(I.delete, tr("O‘chirish", "Удалить")) { es.delete() } } }
            }
            val big = panel != Panel.NONE
            Timeline(es, pv, Modifier.fillMaxWidth().height(if (big) 104.dp else 208.dp), { addMedia() }, { sheet = "music" }) { id -> es.select(Sel.CLIP, id); p.segs.firstOrNull { it.clip.id == id }?.let { pv.pause(); pv.seek(it.endUs - max(it.overlapUs, 200_000) - 300_000) }; open(Panel.TRANSITION, id) }
            if (!big) LazyRow(Modifier.fillMaxWidth().background(C.panel).navigationBarsPadding().padding(vertical = 4.dp), rememberLazyListState(), PaddingValues(horizontal = 6.dp)) { items(tools) { t -> ToolBtn(t.icon, t.name, t.on, t.enabled, if (t.red) C.bad else C.text, t.go) } }
            else PanelHost(panel, arg, es, pv, busy, rec, recAt, recT, compare, { compare = it }, ::close, ::open, ::listen, ::bake, ::pickOne, ::pickDocs, ::importMany, { pickMany(it) }, { addText(true) }, { addLayerFile { it.copy(cx = .5f, cy = .5f, scale = .8f) } }, {
                pickOne { u -> busy.run(tr("Mem qo‘shilmoqda", "Добавляем мем")) { val (a, _) = es.span(); val l = Store.importLayer(ctx, p.id, u); val c = if (l.kind == LayerKind.VIDEO) withContext(Dispatchers.IO) { Thumbs.frame(l.path, l.srcDurUs / 3, 120) }?.let { autoKey(it) } else null; es.addLayer(l.copy(startUs = a, endUs = if (l.kind == LayerKind.VIDEO) min(max(p.totalUs, a + US), a + l.srcDurUs) else a + 3 * US, scale = 1.4f, chroma = c != null, chromaColor = c ?: l.chromaColor)); panel = Panel.NONE; busy.say(if (c != null) tr("Fon rangi topildi va olib tashlandi", "Цвет фона найден и убран") else tr("Mem qo‘shildi", "Мем добавлен")) } } },
                { rec.start(md()); recAt = pv.t; pv.play() }, ::stopRec, { s -> srtOut = s; saveSrt.launch(p.name.replace(' ', '_') + ".srt") }, md)
        }
        if (sheet == "music" || sheet == "sfx") MusicSheet({ sheet = "" }, { phoneMusic() }, { t -> sheet = ""; val a = Music.track(ctx, p.id, t); es.addAudio(a.copy(outUs = if (p.totalUs > 0) min(a.srcDurUs, p.totalUs) else a.srcDurUs)) }, { s -> sheet = ""; Music.sfx(ctx, p.id, s.id, pv.t)?.let { es.addAudio(it) } }, if (sheet == "sfx") 3 else 0)
        crop?.let { b -> val k = es.clip; val l = es.layer; CropDialog(b, k?.cropL ?: l?.cropL ?: 0f, k?.cropT ?: l?.cropT ?: 0f, k?.cropR ?: l?.cropR ?: 1f, k?.cropB ?: l?.cropB ?: 1f, { crop = null }) { x0, y0, x1, y1 -> crop = null; if (k != null) es.editClip { it.copy(cropL = x0, cropT = y0, cropR = x1, cropB = y1) } else es.editLayer { it.copy(cropL = x0, cropT = y0, cropR = x1, cropB = y1) } } }
        if (name) { var v by remember { mutableStateOf(p.name) }; Ask(tr("Loyiha nomi", "Название проекта"), "", tr("Saqlash", "Сохранить"), onNo = { name = false }, extra = { Field(v, tr("Nom", "Название")) { v = it } }) { name = false; if (v.isNotBlank()) es.commit(es.project.copy(name = v.trim())) } }
        if (perm) Ask(tr("Mikrofon yopiq", "Микрофон закрыт"), tr("Ovozingizni vaqt belgisi turgan joyga yozish uchun mikrofon ruxsati kerak. Ruxsat bermasangiz, tayyor audio faylni qo‘shishingiz mumkin.", "Чтобы записать голос в точку метки, нужен доступ к микрофону. Без него можно добавить готовый аудиофайл."), tr("Sozlamani ochish", "Открыть настройки"), tr("Audio fayl tanlash", "Выбрать аудио"), onNo = { perm = false; phoneMusic() }) { perm = false; runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) } }
        BusyUi(busy)
    }
}

@Composable private fun Clock(pv: Preview, m: Modifier) = T(fmtTime(pv.t, true) + " / " + fmtTime(pv.project.totalUs, true), 13, C.dim, modifier = m.padding(start = 8.dp), max = 1)

/** Kadr chetlaridagi asosiy rang yashil yoki ko‘k bo‘lsa, shuni qaytaradi. */
fun autoKey(b: android.graphics.Bitmap): Int? {
    val h = FloatArray(3); val hit = ArrayList<Int>(); var n = 0
    for (x in 0 until b.width step 3) for (y in listOf(1, b.height / 6, b.height / 3)) { n++; val c = b.getPixel(x, y); android.graphics.Color.colorToHSV(c, h); if (h[1] > .45f && h[2] > .25f && h[0] in 75f..260f) hit += c }
    if (n == 0 || hit.size < n * .55f) return null
    return android.graphics.Color.rgb(hit.map { it shr 16 and 255 }.sorted()[hit.size / 2], hit.map { it shr 8 and 255 }.sorted()[hit.size / 2], hit.map { it and 255 }.sorted()[hit.size / 2])
}

@Composable
private fun PanelHost(x: Panel, arg: String, es: EditorState, pv: Preview, busy: Busy, rec: Recorder, recAt: Long, recT: Long, compare: Boolean, setCompare: (Boolean) -> Unit, close: (Boolean) -> Unit, open: (Panel, String) -> Unit, listen: (Boolean) -> Unit, bake: (String, suspend (Clip, OnP) -> Clip) -> Unit,
                      pickOne: ((Uri) -> Unit) -> Unit, pickDocs: (Array<String>, (Uri) -> Unit) -> Unit, importMany: (List<Uri>, (List<Clip>) -> Unit) -> Unit, pickMany: ((List<Uri>) -> Unit) -> Unit, addSub: () -> Unit, addSticker: () -> Unit, memeVideo: () -> Unit, startRec: () -> Unit, stopRec: () -> Unit, saveSrt: (String) -> Unit, md: () -> File) {
    val ctx = LocalContext.current; val p = es.project; val ok = { close(true) }; val no = { close(false) }; val tmp = { Store.tmp(ctx) }
    @Composable fun box(t: String, h: Int = 300, cancel: Boolean = true, c: @Composable ColumnScope.() -> Unit) = PanelBox(t, if (cancel) no else null, ok, h, c)
    @Composable fun go(label: String = tr("Qo‘llash", "Применить"), f: () -> Unit) = Box(Modifier.fillMaxWidth().padding(16.dp, 10.dp)) { Primary(label, Modifier.fillMaxWidth(), onClick = f) }
    when (x) {
        Panel.SPEED -> box(tr("Tezlik", "Скорость")) { SpeedPanel(es) }
        Panel.VOLUME -> box(tr("Klip ovozi", "Звук клипа")) { VolumePanel(es, listen) }
        Panel.FIT -> box(tr("Kadrga joylash", "Кадр")) { FitPanel(es) }
        Panel.FILTER -> box(tr("Rang rejimi", "Цветовой режим")) { FilterPanel(es) }
        Panel.ADJUST -> box(tr("Sozlash", "Настройка")) { AdjustPanel(es) }
        Panel.EFFECT -> box(tr("Effekt", "Эффект")) { NamedGrid(Looks.effects, es.clip?.effect ?: "") { v -> es.editClip(true) { it.copy(effect = v) } } }
        Panel.MOTION -> box(tr("Kadr harakati", "Движение кадра")) { NamedGrid(Looks.motions, es.clip?.motion ?: "") { v -> es.editClip(true) { it.copy(motion = v) } } }
        Panel.TRANSITION -> box(tr("O‘tish", "Переход")) { TransitionPanel(es, arg) }
        Panel.BG -> box(tr("Kadr foni", "Фон кадра")) { BgPanel(es) }
        Panel.RATIO -> box(tr("Kadr formati", "Формат кадра")) { RatioPanel(es) }
        Panel.PHOTO -> box(tr("Rasm davomiyligi", "Длительность фото")) { es.clip?.let { k -> Slide(tr("Davomiylik", "Длительность"), k.durUs / 1e6f, .3f..15f, { "${n(it.toDouble(), 1)} s" }) { v -> es.editClip(true) { it.copy(inUs = 0, outUs = (v * 10).roundToInt() * 100_000L) } }; Box(Modifier.padding(16.dp, 6.dp)) { Ghost(tr("Hamma rasmga", "Ко всем фото")) { es.allClips { if (it.isPhoto) it.copy(inUs = 0, outUs = k.durUs) else it } } } } }
        Panel.VOICEFX -> box(tr("Ovoz effekti", "Эффект голоса")) { NamedGrid(Looks.voiceFx, es.clip?.audioFx ?: "") { v -> es.editClip(true) { it.copy(audioFx = v) } }; Box(Modifier.padding(16.dp, 6.dp)) { Ghost(tr("Natijani tinglash", "Прослушать результат"), icon = I.play) { listen(false) } } }
        Panel.AFX -> box(tr("Ovoz effekti", "Эффект голоса")) { NamedGrid(Looks.voiceFx, es.audio?.audioFx ?: "") { v -> es.editAudio(true) { it.copy(audioFx = v) } }; Box(Modifier.padding(16.dp, 6.dp)) { Ghost(tr("Natijani tinglash", "Прослушать результат"), icon = I.play) { listen(false) } } }
        Panel.CURVE -> box(tr("Tezlik egri chizig‘i", "Кривая скорости"), cancel = false) { Label(tr("Klip ichida tezlik silliq o‘zgaradi", "Скорость плавно меняется внутри клипа")); FlowRow2 { Proc.curves.forEach { c -> Column(Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).background(C.card2).clickable { bake(tr("Tezlik o‘zgartirilmoqda", "Меняем скорость")) { k, on -> Proc.speedCurve(md(), k, c, on) } }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) { androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(40.dp)) { val q = androidx.compose.ui.graphics.Path(); c.v.forEachIndexed { i, v -> val a = size.width * i / (c.v.size - 1); val b = size.height * (1 - v / 3.2f); if (i == 0) q.moveTo(a, b) else q.lineTo(a, b) }; drawPath(q, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(4f)) }; T(c.name.s, 11, max = 2, align = androidx.compose.ui.text.style.TextAlign.Center) } } } }
        Panel.SLOW -> box(tr("Silliq sekinlashtirish", "Плавное замедление"), cancel = false) { var f by remember { mutableFloatStateOf(.5f) }; var q by remember { mutableStateOf(false) }; Label(tr("Kadrlar orasiga yangi kadrlar qo‘shiladi, sekin harakat silliq chiqadi", "Между кадрами добавляются новые, поэтому слоу-мо плавное")); Chips(listOf(.5f, .33f, .25f), { it == f }, { "${n(it.toDouble(), 2)}×" }) { f = it }; Toggle(tr("Yuqori sifat", "Высокое качество"), q, tr("Ancha uzoq ishlaydi", "Работает намного дольше")) { q = it }; go { bake(tr("Sekinlashtirilmoqda", "Замедляем")) { k, on -> Proc.slow(md(), k, f, q, on) } } }
        Panel.STABLE -> box(tr("Titroqni kamaytirish", "Стабилизация"), cancel = false) { val k = es.clip; var s by remember { mutableFloatStateOf(3f) }
            if (k != null && k.origPath.isNotEmpty()) { Label(tr("Natijani solishtiring:", "Сравните результат:")); FlowRow2 { Chip(tr("Oldin", "До"), compare) { setCompare(true); es.live(p.copy(clips = p.clips.map { if (it.id == k.id && File(k.origPath).exists()) it.copy(path = k.origPath, inUs = k.origIn, outUs = k.origOut) else it })) }; Chip(tr("Keyin", "После"), !compare) { setCompare(false); es.revert() } }
                Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Ghost(tr("Asl holiga qaytarish", "Вернуть исходник")) { es.revert(); setCompare(false); es.editClip { it.copy(path = k.origPath, inUs = k.origIn, outUs = k.origOut, srcDurUs = Ff.probe(k.origPath)?.durUs ?: k.origOut, origPath = "") } } } }
            else { Label(tr("Qo‘lda olingan titroq videoni tekislaydi, chetlari biroz kesiladi. 60 soniyagacha.", "Сглаживает дрожание рук, края немного обрежутся. До 60 секунд.")); Slide(tr("Kuchi", "Сила"), s, 1f..6f, { it.roundToInt().toString() }) { s = it }; go { bake(tr("Tahlil qilinmoqda", "Анализируем")) { c, on -> Proc.stabilize(tmp(), md(), c, s.roundToInt(), on) } } } }
        Panel.FACE -> box(tr("Yuzni yashirish", "Скрыть лицо"), cancel = false) { var m by remember { mutableStateOf(false) }; Label(tr("Videodagi hamma yuz topiladi va yopib boriladi. Internet kerak emas.", "Все лица находятся и скрываются. Интернет не нужен.")); FlowRow2 { Chip(tr("Xira", "Размытие"), !m) { m = false }; Chip(tr("Mozaika", "Мозаика"), m) { m = true } }; go { bake(tr("Yuzlar qidirilmoqda", "Ищем лица")) { k, on -> Vision.faceBlur(tmp(), md(), k, m, on) } } }
        Panel.BGREMOVE -> box(tr("Odam orqasidagi fon", "Фон за человеком"), cancel = false) { Label(tr("Odam ajratiladi, orqa fon almashadi. Internet kerak emas.", "Человек отделяется, фон заменяется. Интернет не нужен.")); FlowRow2 { Vision.backgrounds.forEach { b -> Column(Modifier.width(66.dp).clickable { if (b.id == "image") pickOne { u -> bake(tr("Rasm tayyorlanmoqda", "Готовим фото")) { k, on -> val l = Store.importLayer(ctx, p.id, u); if (l.kind != LayerKind.IMAGE) throw FfError(tr("Fon uchun rasm tanlang", "Для фона выберите фото")); Vision.background(tmp(), md(), k, b, l.path, on) } } else bake(tr("Odam ajratilmoqda", "Выделяем человека")) { k, on -> Vision.background(tmp(), md(), k, b, null, on) } }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(Color(b.color)), Alignment.Center) { if (b.id == "image") Icon(I.photo, null) }; T(b.name.s, 11) } } } }
        Panel.SILENCE -> box(tr("Jimlikni kesish", "Убрать паузы"), cancel = false) { var d by remember { mutableFloatStateOf(-35f) }; var m by remember { mutableFloatStateOf(.5f) }; Label(tr("Gap orasidagi jim joylar kesib tashlanadi", "Тихие паузы между фразами вырезаются")); Slide(tr("Jimlik chegarasi", "Порог тишины"), d, -55f..-20f, { "${it.toInt()} dB" }) { d = it }; Slide(tr("Eng qisqa jimlik", "Минимальная пауза"), m, .2f..2f, { "${n(it.toDouble(), 1)} s" }) { m = it }
            go { val k = es.clip ?: return@go; close(true); busy.run(tr("Jim joylar qidirilmoqda", "Ищем паузы")) { val r = Proc.cutSilence(k, d.toInt(), (m * 1000).toLong()); if (r.size == 1 && r[0].id == k.id) busy.say(tr("Jim joy topilmadi", "Пауз не найдено")) else { es.commit(es.project.copy(clips = es.project.clips.flatMap { if (it.id == k.id) r else listOf(it) })); busy.say(tr("${fmtTime(k.durUs - r.sumOf { it.durUs }, true)} jimlik kesildi", "Вырезано пауз: ${fmtTime(k.durUs - r.sumOf { it.durUs }, true)}")) } } } }
        Panel.TEXT -> box(if (es.layer?.kind == LayerKind.MEME) tr("Mem yozuvi", "Надпись мема") else tr("Matn", "Текст"), 220) { TextPanel(es) }
        Panel.STYLE -> box(tr("Uslub", "Стиль"), 290) { StylePanel(es) }
        Panel.ANIM -> box(tr("Animatsiya", "Анимация")) { AnimPanel(es) }
        Panel.TRANSFORM -> box(tr("Joylashuv", "Положение")) { TransformPanel(es) }
        Panel.FRAME -> box(tr("Ramka va shakl", "Рамка и форма")) { FramePanel(es) }
        Panel.BLEND -> box(tr("Aralashtirish", "Смешивание")) { NamedGrid(Looks.blends, es.layer?.blend ?: "") { v -> es.editLayer(true) { it.copy(blend = v) } } }
        Panel.CHROMA -> box(tr("Rangli fonni olish", "Хромакей")) { ChromaPanel(es) { val l = es.layer ?: return@ChromaPanel; val c = Thumbs.frame(l.path, l.inUs + (es.localTime() * l.speed).toLong(), 120)?.let(::autoKey); if (c != null) { es.editLayer(true) { it.copy(chroma = true, chromaColor = c) }; busy.say(tr("Fon rangi aniqlandi", "Цвет фона определён")) } else busy.say(tr("Bir xil yashil yoki ko‘k fon topilmadi", "Ровный зелёный или синий фон не найден")) } }
        Panel.AVOL -> box(tr("Ovoz", "Звук")) { val l = es.layer; if (l != null) Slide(tr("Balandlik", "Громкость"), l.volume, 0f..2f, { "${(it * 100).toInt()}%" }) { v -> es.editLayer(true) { it.copy(volume = v) } } else AudioPanel(es, listen) }
        Panel.LSPEED -> box(tr("Tezlik", "Скорость")) { es.layer?.let { l -> Slide(tr("Tezlik", "Скорость"), l.speed, .25f..4f, { "${n(it.toDouble(), 2)}×" }) { v -> val s = (v * 20).toInt() / 20f; es.editLayer(true) { it.copy(speed = s, endUs = min(it.endUs, it.startUs + ((it.srcDurUs - it.inUs) / s).toLong())) } } } }
        Panel.COVER -> box(tr("Muqova", "Обложка")) { Label(tr("Vaqt chizig‘ini kerakli kadrga suring va tugmani bosing. Rolikka ortiqcha kadr qo‘shilmaydi.", "Прокрутите к нужному кадру и нажмите кнопку. Лишний кадр в ролик не добавится.")); T(if (p.coverUs < 0) tr("Muqova tanlanmagan", "Обложка не выбрана") else tr("Muqova: ", "Обложка: ") + fmtTime(p.coverUs, true), 14, modifier = Modifier.padding(horizontal = 18.dp)); Row(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) { Primary(tr("Shu kadr", "Этот кадр")) { es.live(es.project.copy(coverUs = pv.t)) }; if (p.coverUs >= 0) Ghost(tr("Olib tashlash", "Убрать")) { es.live(es.project.copy(coverUs = -1)) } } }
        Panel.BEAT -> box(tr("Musiqa ritmi", "Ритм музыки"), cancel = false) { val a = es.audio ?: p.audios.filter { !it.voice }.maxByOrNull { it.durUs }; if (a == null) { Label(tr("Avval musiqa qo‘shing", "Сначала добавьте музыку")) } else { Label("♪ ${a.name}: " + if (a.beats.isEmpty()) tr("urishlar hali aniqlanmagan", "удары ещё не найдены") else tr("${a.beats.size} ta urish", "ударов: ${a.beats.size}"))
            Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Ghost(if (a.beats.isEmpty()) tr("Urishlarni aniqlash", "Найти удары") else tr("Qayta aniqlash", "Найти заново"), Modifier.weight(1f)) { busy.run(tr("Ritm aniqlanmoqda", "Определяем ритм")) { val b = Beats.detect(tmp(), a.path); if (b.isEmpty()) busy.say(tr("Aniq ritm topilmadi", "Чёткий ритм не найден")) else es.editAudio(false, a.id) { it.copy(beats = b) } } }; Primary(tr("Kliplarni moslash", "Подогнать клипы"), Modifier.weight(1f), enabled = a.beats.isNotEmpty()) { es.commit(Beats.fitClips(es.project, a)); close(true); busy.say(tr("Kliplar musiqa urishlariga moslandi", "Клипы подогнаны под удары")) } } } }
        Panel.SUBS -> box(tr("Subtitrlar", "Субтитры"), 320, false) { val s = p.layers.filter { it.sub }.sortedBy { it.startUs }
            FlowRow2 { Ghost(tr("Qo‘lda qo‘shish", "Добавить вручную"), icon = I.add) { addSub() }; Ghost(tr("Nutqdan avtomatik", "Из речи"), icon = I.auto) { open(Panel.SUBAUTO, "") }; Ghost(tr("SRT / VTT ochish", "Открыть SRT / VTT"), icon = I.folder) { pickDocs(arrayOf("*/*")) { u -> busy.run(tr("Subtitr o‘qilmoqda", "Читаем субтитры")) { val c = withContext(Dispatchers.IO) { Subs.parse(ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() }) }; if (c.isEmpty()) throw FfError(tr("Bu faylda subtitr topilmadi. SRT yoki VTT tanlang.", "В файле нет субтитров. Выберите SRT или VTT.")); es.addLayers(c.map { Subs.layer(it, s.lastOrNull()) }); busy.say(tr("${c.size} ta subtitr qo‘shildi", "Добавлено субтитров: ${c.size}")) } } }
                if (s.isNotEmpty()) Ghost(tr("SRT saqlash", "Сохранить SRT"), icon = I.save) { saveSrt(Subs.toSrt(Subs.cues(p))) }; if (s.isNotEmpty()) Ghost(tr("Hammasini o‘chirish", "Удалить все"), color = C.bad) { es.commit(p.copy(layers = p.layers.filter { !it.sub })) } }
            s.forEach { l -> Row(Modifier.fillMaxWidth().clickable { es.select(Sel.LAYER, l.id); pv.seek(l.startUs + 1000); open(Panel.TEXT, "") }.padding(18.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { T(fmtTime(l.startUs, true), 12, C.dim, modifier = Modifier.width(64.dp)); T(l.text.replace('\n', ' '), 14, max = 1, modifier = Modifier.weight(1f)); Icon(I.edit, tr("Tahrirlash", "Изменить"), Modifier.size(18.dp), C.dim) } } }
        Panel.SUBAUTO -> box(tr("Nutqdan subtitr", "Субтитры из речи"), cancel = false) { var g by remember { mutableStateOf(Subs.languages.first { it.id == if (Lang.ru) "ru" else "uz" }) }; Label(tr("Nutq telefonning o‘zida matnga aylanadi. Til modeli bir marta yuklab olinadi, keyin internetsiz ishlaydi.", "Речь распознаётся на телефоне. Модель языка скачивается один раз, дальше интернет не нужен.")); Chips(Subs.languages, { it === g }, { it.name.s }) { g = it }
            val rd = Subs.ready(ctx, g); go(if (rd) tr("Subtitr yaratish", "Создать субтитры") else tr("Yuklab olish (${g.mb} MB) va yaratish", "Скачать (${g.mb} МБ) и создать")) { close(true); busy.run(tr("Tayyorlanmoqda", "Подготовка")) { on -> if (!Subs.ready(ctx, g)) Subs.download(ctx, g, on); val l = Subs.transcribe(ctx, es.project, g, on); es.addLayers(l); busy.say(tr("${l.size} ta subtitr qo‘shildi. Matnni bosib tuzatishingiz mumkin", "Добавлено субтитров: ${l.size}. Текст можно исправить")) } } }
        Panel.QUICK -> box(tr("Tezkor uslublar", "Быстрые стили")) { Label(tr("Rang, effekt, o‘tish va sarlavha birdan qo‘yiladi", "Цвет, эффект, переходы и заголовок сразу")); FlowRow2 { Templates.quick.forEach { q -> Box(Modifier.size(104.dp, 64.dp).clip(RoundedCornerShape(12.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(q.c1), Color(q.c2)))).clickable { es.revert(); es.live(Templates.apply(es.project, q)); pv.seek(0); pv.play() }, Alignment.Center) { T(q.name.s, 14, if (q.id == "toy") Color.Black else Color.White, true) } } } }
        Panel.COLLAGE -> box(tr("Kollaj", "Коллаж"), cancel = false) { Label(tr("Turini tanlang, keyin videolar yoki rasmlarni belgilang", "Выберите сетку, затем отметьте видео или фото")); FlowRow2 { Proc.layouts.forEach { l -> Column(Modifier.width(84.dp).clickable { pickMany { u -> importMany(u) { c -> busy.run(tr("Kollaj yig‘ilmoqda", "Собираем коллаж")) { on -> val (w, h) = es.project.size(1080); es.addClips(listOf(Proc.collage(md(), l, c, w, h, on))); close(true) } } } }, horizontalAlignment = Alignment.CenterHorizontally) { androidx.compose.foundation.Canvas(Modifier.size(46.dp, 70.dp)) { l.cells.forEach { r -> drawRoundRect(C.silver, androidx.compose.ui.geometry.Offset(r.left * size.width + 2, r.top * size.height + 2), androidx.compose.ui.geometry.Size(r.width() * size.width - 4, r.height() * size.height - 4), androidx.compose.ui.geometry.CornerRadius(6f)) } }; T(l.name.s, 11, C.dim, max = 2, align = androidx.compose.ui.text.style.TextAlign.Center) } } } }
        Panel.STICKER -> box(tr("Stikerlar", "Стикеры"), 330, false) { StickerPanel({ e -> if (arg == "edit") es.editLayer { it.copy(text = e) } else { val (a, b) = es.span(); es.addLayer(Layer(kind = LayerKind.EMOJI, text = e, startUs = a, endUs = b, animIn = "pop")) }; close(true); pv.seek(pv.t + 400_000) }, addSticker) }
        Panel.MEME -> box(tr("Memlar", "Мемы"), 420, false) { MemePanel({ m -> val at = es.span().first; val l = Memes.layer(m, at); val a = Music.sfx(ctx, p.id, m.sfx, at); es.commit(es.project.copy(layers = es.project.layers + l, audios = es.project.audios + listOfNotNull(a))); es.select(Sel.LAYER, l.id); close(true); pv.seek(at); pv.play() }, memeVideo) }
        Panel.RECORD -> box(tr("Ovoz yozish", "Запись голоса"), cancel = false) { Label(tr("Ovoz vaqt belgisidan boshlab yoziladi, video birga ijro bo‘ladi. Aks-sado bo‘lmasligi uchun quloqchin taqing.", "Запись начнётся с метки, видео будет играть. Чтобы не было эха, наденьте наушники."))
            Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { val on = recAt >= 0; Box(Modifier.size(82.dp).clip(CircleShape).background(if (on) C.bad else Color.White).clickable { if (on) stopRec() else try { startRec() } catch (e: FfError) { busy.error = e.message } }, Alignment.Center) { Icon(if (on) I.stop else I.mic, if (on) tr("To‘xtatish", "Стоп") else tr("Yozish", "Запись"), Modifier.size(36.dp), if (on) Color.White else Color.Black) }; Spacer(Modifier.height(8.dp)); T(if (on) fmtTime(recT, true) else tr("Boshlash", "Начать"), 16, bold = true) } }
        Panel.TEMPLATE -> box(tr("Shablonlar", "Шаблоны"), 320, false) { TemplatePanel(es, pv, busy) { open(Panel.CAPTIONS, "") } }
        Panel.CAPTIONS -> box(tr("Yozuvlar", "Тексты"), 300) { CaptionsPanel(es, pv) { es.done(); val (a, b) = es.span(); es.addLayer(Layer(kind = LayerKind.TEXT, text = tr("Matn", "Текст"), startUs = a, endUs = b, scale = 1.7f, kst = "bold", textAnim = "k_pop", outline = false)); open(Panel.TEXT, "") } }
        Panel.BEZAK -> box(tr("Bezak", "Декор"), 330, false) { BezakPanel { o -> if (arg == "edit") es.editLayer { it.copy(text = o) } else { val (a, b) = es.span(5 * US); es.addLayer(Layer(kind = LayerKind.BEZAK, text = o, startUs = a, endUs = b)) }; close(true) } }
        Panel.NONE -> {}
    }
}
