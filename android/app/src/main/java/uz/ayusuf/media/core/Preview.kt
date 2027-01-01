package uz.ayusuf.media.core

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Oldindan ko‘rish: bitta umumiy soat, unga bo‘ysunadigan pleyerlar. Asosiy yo‘lda ikkita pleyer navbat bilan ishlaydi,
 * shuning uchun keyingi klip oldindan tayyor turadi va o‘tishda ikkala tasvir birga ko‘rinadi.
 */
@OptIn(UnstableApi::class)
class Preview(private val ctx: Context) {
    inner class Slot(video: Boolean) {
        val player: ExoPlayer = ExoPlayer.Builder(ctx).setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(1500, 4000, 100, 200).build()).build().apply { repeatMode = Player.REPEAT_MODE_OFF }
        val view: TextureView? = if (video) TextureView(ctx).apply { isOpaque = false } else null
        var key = ""; var path = ""
        var shown by mutableStateOf(false)
        var failed by mutableStateOf(false)
        private var lastSeek = 0L; private var sp = 1f; private var pi = 1f; private var vo = -1f
        val stuck get() = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE

        init {
            if (view != null) player.setVideoTextureView(view)
            player.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { shown = true }
                override fun onPlayerError(e: PlaybackException) { failed = true }
            })
        }

        fun sync(k: String, file: String, posUs: Long, play: Boolean, speed: Float = 1f, volume: Float = 1f, pitch: Float = 1f) {
            val now = SystemClock.elapsedRealtime(); val pos = max(0L, posUs / 1000)
            val real = if (view != null) Store.previewPath(file) else file
            if (path != real) {
                path = real; shown = false; failed = false; player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(real))), pos); player.prepare(); lastSeek = now
            } else if (key != k) { player.seekTo(pos); lastSeek = now }
            key = k
            if (speed != sp || pitch != pi) { player.playbackParameters = PlaybackParameters(speed, pitch); sp = speed; pi = pitch }
            val v = volume.coerceIn(0f, 1f); if (abs(v - vo) > .01f || (v == 0f && vo != 0f)) { player.volume = v; vo = v }
            val d = abs(player.currentPosition - pos)
            if (play) {
                if (!player.playWhenReady) { if (d > 60) { player.seekTo(pos); lastSeek = now }; player.play() }
                else if (d > 180 && now - lastSeek > 700 && player.playbackState == Player.STATE_READY) { player.seekTo(pos); lastSeek = now }
            } else {
                if (player.playWhenReady) player.pause()
                if (d > 12 && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_ENDED || now - lastSeek > 250) && now - lastSeek > 60) { player.seekTo(pos); lastSeek = now }
            }
        }
        fun soundOnly() { player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, true).build() }
        fun rest() { if (player.playWhenReady) player.pause() }
        fun release() { player.release() }
    }

    var t by mutableLongStateOf(0L); private set
    var playing by mutableStateOf(false); private set
    var project by mutableStateOf(Project(name = "")); private set
    private val main = arrayOf(Slot(true), Slot(true))
    private val pips = LinkedHashMap<String, Slot>()
    private val audio = LinkedHashMap<String, Slot>()
    private var holdSince = 0L
    /** Shablonli loyihalar tasviri; kerak bo‘lgandagina ochiladi. */
    var gl: GlEngine? = null; private set
    fun engine(): GlEngine = gl ?: GlEngine(ctx).also { gl = it }
    private val clipSound = arrayOfNulls<Slot>(2)

    fun slotFor(s: Seg) = main[s.index % 2]
    fun pip(id: String) = pips[id]

    fun set(p: Project) {
        project = p; if (t > p.totalUs) t = p.totalUs
        val v = p.layers.filter { it.kind == LayerKind.VIDEO }.map { it.id }.toSet(); val a = p.audios.map { it.id }.toSet()
        pips.keys.filter { it !in v }.forEach { pips.remove(it)?.release() }; audio.keys.filter { it !in a }.forEach { audio.remove(it)?.release() }
    }

    fun seek(us: Long) { t = us.coerceIn(0, max(0, project.totalUs)); sync() }
    fun play() { if (project.clips.isEmpty()) return; if (t >= project.totalUs - 60_000) t = 0; playing = true; holdSince = 0 }
    fun pause() { playing = false; sync() }
    fun toggle() = if (playing) pause() else play()

    fun activeSegs(at: Long = t): List<Seg> {
        val s = project.segs; if (s.isEmpty()) return emptyList()
        return s.filter { at >= it.startUs && at < it.endUs }.ifEmpty { listOf(if (at <= 0) s.first() else s.last()) }
    }

    /** Har kadrda chaqiriladi. */
    fun tick(dtUs: Long) {
        if (playing) {
            val wait = !project.gl && activeSegs().any { !it.clip.isPhoto && slotFor(it).let { s -> s.key == it.clip.id && s.stuck && !s.failed } }
            val now = SystemClock.elapsedRealtime()
            if (wait) { if (holdSince == 0L) holdSince = now } else holdSince = 0
            if (!wait || now - holdSince > 2500) t = min(project.totalUs, t + min(dtUs, 100_000))
            if (t >= project.totalUs) { playing = false }
        }
        sync()
    }

    private fun near(a: Long, b: Long) = t >= a - 1_500_000 && t < b

    private fun sync() {
        val p = project; val used = BooleanArray(2); val act = activeSegs()
        val next = p.segs.getOrNull((act.lastOrNull()?.index ?: -1) + 1)
        if (p.gl) {
            engine().show(p, t, playing); main.forEach { it.rest() }
            for (s in act + listOfNotNull(next)) { val c = s.clip; val i = s.index % 2; if (used[i] || c.isPhoto || c.muted || !c.hasAudio || c.volume <= 0f || !File(c.path).exists()) continue
                used[i] = true; val on = s in act; val lt = (t - s.startUs).coerceIn(0, c.durUs); val sl = clipSound[i] ?: Slot(false).also { clipSound[i] = it; it.soundOnly() }
                sl.sync(c.id, c.path, min(c.inUs + (lt * c.speed.toDouble()).toLong(), max(c.inUs, c.outUs - 20_000)), playing && on, c.speed, if (on) clipVol(s, lt) else 0f, Looks.previewPitch(c.audioFx)) }
            for (i in 0..1) if (!used[i]) clipSound[i]?.rest()
        } else {
        clipSound.forEach { it?.rest() }
        for (s in act + listOfNotNull(next)) {
            val c = s.clip; val i = s.index % 2; if (used[i] || c.isPhoto || !File(c.path).exists()) continue
            used[i] = true; val on = s in act; val lt = (t - s.startUs).coerceIn(0, c.durUs)
            main[i].sync(c.id, c.path, min(c.inUs + (lt * c.speed.toDouble()).toLong(), max(c.inUs, c.outUs - 20_000)), playing && on, c.speed, if (on) clipVol(s, lt) else 0f, Looks.previewPitch(c.audioFx))
        }
        for (i in 0..1) if (!used[i]) main[i].rest()
        }
        for (l in p.layers) if (l.kind == LayerKind.VIDEO) {
            val a = p.startOf(l); val b = p.endOf(l)
            if (near(a, b) && File(l.path).exists()) {
                val s = pips.getOrPut(l.id) { Slot(true) }; val on = t >= a
                s.sync(l.id, l.path, min(l.inUs + (max(0, t - a) * l.speed.toDouble()).toLong(), max(0, l.srcDurUs - 20_000)), playing && on, l.speed, if (l.hasAudio) l.volume else 0f)
            } else pips[l.id]?.rest()
        }
        val voice = p.duck && speaking()
        for (a in p.audios) {
            if (near(a.startUs, a.endUs) && !a.muted && File(a.path).exists()) {
                val s = audio.getOrPut(a.id) { Slot(false) }; val lt = max(0, t - a.startUs); var v = a.volume
                if (a.fadeInUs > 0) v *= (lt.toFloat() / a.fadeInUs).coerceIn(0f, 1f); if (a.fadeOutUs > 0) v *= ((a.durUs - lt).toFloat() / a.fadeOutUs).coerceIn(0f, 1f)
                if (voice && !a.voice) v *= .25f
                s.sync(a.id, a.path, a.inUs + lt, playing && t >= a.startUs, 1f, v, Looks.previewPitch(a.audioFx))
            } else audio[a.id]?.let { it.rest(); if (t > a.endUs + 5 * US || t < a.startUs - 5 * US) { it.release(); audio.remove(a.id) } }
        }
    }

    private fun clipVol(s: Seg, lt: Long): Float {
        val c = s.clip; if (c.muted || !c.hasAudio) return 0f; var v = c.volume
        val b = project.segs.getOrNull(s.index - 1)?.overlapUs ?: 0
        if (b > 0) v *= (lt.toFloat() / b).coerceIn(0f, 1f); if (s.overlapUs > 0) v *= ((c.durUs - lt).toFloat() / s.overlapUs).coerceIn(0f, 1f)
        return v
    }

    /** Hozir nutq bormi: yozilgan ovoz to‘lqini yoki klip tovushi yetarlicha baland. */
    private fun speaking(): Boolean {
        fun loud(path: String, at: Long): Boolean { val w = Thumbs.peekWave(path) ?: return true; val i = (at / 50_000).toInt(); return (max(0, i - 4)..min(w.size - 1, i + 2)).any { w[it] > .16f } }
        return project.audios.any { it.voice && !it.muted && t in it.startUs..it.endUs && loud(it.path, it.inUs + t - it.startUs) } ||
            activeSegs().any { val c = it.clip; c.hasAudio && !c.muted && !c.isPhoto && c.volume > .3f && loud(c.path, c.inUs + ((t - it.startUs) * c.speed).toLong()) }
    }

    fun release() { playing = false; gl?.release(); gl = null; clipSound.forEach { it?.release() }; main.forEach { it.release() }; pips.values.forEach { it.release() }; audio.values.forEach { it.release() }; pips.clear(); audio.clear() }
}
