package uz.ayusuf.media.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uz.ayusuf.media.core.*
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class Sel { NONE, CLIP, LAYER, AUDIO }

/** Tahrirlar tarixi va barcha vaqt chizig‘i amallari. Asl fayllar o‘zgarmaydi, faqat [project] almashadi. */
class EditorState(p: Project, val time: () -> Long, val onProject: (Project) -> Unit) {
    var project by mutableStateOf(p); private set
    var sel by mutableStateOf(Sel.NONE); private set
    var selId by mutableStateOf(""); private set
    /** 1 soniya necha dp */
    var zoom by mutableFloatStateOf(56f)
    var version by mutableIntStateOf(0); private set
    private val past = ArrayDeque<Project>(); private val future = ArrayDeque<Project>(); private var base: Project? = null
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set

    companion object { const val HISTORY = 100 }

    private fun put(p: Project) { project = p; version++; canUndo = past.isNotEmpty() || base != null; canRedo = future.isNotEmpty(); onProject(p)
        if (sel == Sel.CLIP && clip == null || sel == Sel.LAYER && layer == null || sel == Sel.AUDIO && audio == null) select(Sel.NONE) }

    fun commit(p: Project) {
        val b = base ?: project; base = null; if (p == b) { put(p); return }
        past.addLast(b); while (past.size > HISTORY) past.removeFirst(); future.clear(); put(p.copy(updated = System.currentTimeMillis()))
    }
    /** Barmoq bilan surish paytida: ko‘rinadi, lekin tarixga bitta amal bo‘lib yoziladi. */
    fun live(p: Project) { if (base == null) base = project; put(p) }
    fun done() { if (base != null) commit(project) }
    fun revert() { base?.let { b -> base = null; put(b) } }
    fun undo() { if (base != null) { done() }; if (past.isEmpty()) return; future.addLast(project); val p = past.removeLast(); put(p) }
    fun redo() { done(); if (future.isEmpty()) return; past.addLast(project); val p = future.removeLast(); put(p) }

    fun select(k: Sel, id: String = "") { sel = k; selId = id }
    val clip get() = if (sel == Sel.CLIP) project.clips.firstOrNull { it.id == selId } else null
    val layer get() = if (sel == Sel.LAYER) project.layers.firstOrNull { it.id == selId } else null
    val audio get() = if (sel == Sel.AUDIO) project.audios.firstOrNull { it.id == selId } else null
    val clipIndex get() = project.clips.indexOfFirst { it.id == selId }

    private fun apply(p: Project, live: Boolean) = if (live) live(p) else commit(p)
    fun editClip(live: Boolean = false, id: String = selId, f: (Clip) -> Clip) = apply(project.copy(clips = project.clips.map { if (it.id == id) f(it) else it }), live)
    fun editLayer(live: Boolean = false, id: String = selId, f: (Layer) -> Layer) = apply(project.copy(layers = project.layers.map { if (it.id == id) f(it) else it }), live)
    fun editAudio(live: Boolean = false, id: String = selId, f: (AudioTrack) -> AudioTrack) = apply(project.copy(audios = project.audios.map { if (it.id == id) f(it) else it }), live)
    fun allClips(f: (Clip) -> Clip) = commit(project.copy(clips = project.clips.map(f)))

    fun addClips(l: List<Clip>) {
        if (l.isEmpty()) return; val i = if (project.clips.isEmpty()) 0 else insertAt()
        commit(project.copy(clips = project.clips.toMutableList().also { it.addAll(i, l) })); select(Sel.CLIP, l[0].id)
    }
    private fun insertAt(): Int { val t = time(); val s = project.segs.firstOrNull { t < it.endUs } ?: return project.clips.size; return if (t - s.startUs < s.clip.durUs / 2) s.index else s.index + 1 }
    fun addLayer(l: Layer) { commit(project.copy(layers = project.layers + l)); select(Sel.LAYER, l.id) }
    fun addLayers(l: List<Layer>) { if (l.isNotEmpty()) commit(project.copy(layers = project.layers + l)) }
    fun addAudio(a: AudioTrack) { commit(project.copy(audios = project.audios + a)); select(Sel.AUDIO, a.id) }
    fun span(d: Long = 3 * US): Pair<Long, Long> { val tot = project.totalUs; val a = time().coerceIn(0, max(0, tot - 500_000)); return a to min(max(tot, a + 500_000), a + d) }

    fun delete() { when (sel) {
        Sel.CLIP -> commit(project.copy(clips = project.clips.filter { it.id != selId })); Sel.LAYER -> commit(project.copy(layers = project.layers.filter { it.id != selId }))
        Sel.AUDIO -> commit(project.copy(audios = project.audios.filter { it.id != selId })); else -> {} }; select(Sel.NONE) }

    fun duplicate() { when (sel) {
        Sel.CLIP -> clip?.let { c -> val n = c.copy(id = newId()); commit(project.copy(clips = project.clips.flatMap { if (it.id == c.id) listOf(it, n) else listOf(it) })); select(Sel.CLIP, n.id) }
        Sel.LAYER -> layer?.let { l -> val n = l.copy(id = newId(), cx = min(.95f, l.cx + .06f), cy = min(.95f, l.cy + .04f)); commit(project.copy(layers = project.layers + n)); select(Sel.LAYER, n.id) }
        Sel.AUDIO -> audio?.let { a -> val n = a.copy(id = newId(), startUs = a.endUs); commit(project.copy(audios = project.audios + n)); select(Sel.AUDIO, n.id) }
        else -> {} } }

    /** Vaqt belgisi turgan joyda bo‘ladi. Klip bo‘linganda kadrlar ham, umumiy vaqt ham saqlanadi. */
    fun split(): Boolean {
        val t = time()
        when (sel) {
            Sel.LAYER -> { val l = layer ?: return false; if (l.pin || t <= l.startUs + 100_000 || t >= l.endUs - 100_000) return false; val d = t - l.startUs; val k = Keys.at(l.keys, d, l.base)
                val b = l.copy(id = newId(), startUs = t, inUs = l.inUs + (d * l.speed).toLong(), animIn = "none", keys = if (l.keys.isEmpty()) emptyList() else Keys.upsert(l.keys.filter { it.t >= d }.map { it.copy(t = it.t - d) }, k.copy(t = 0)))
                val a = l.copy(endUs = t, animOut = "none", keys = if (l.keys.isEmpty()) emptyList() else Keys.upsert(l.keys.filter { it.t <= d }, k.copy(t = d)))
                commit(project.copy(layers = project.layers.flatMap { if (it.id == l.id) listOf(a, b) else listOf(it) })); select(Sel.LAYER, b.id); return true }
            Sel.AUDIO -> { val a = audio ?: return false; if (t <= a.startUs + 100_000 || t >= a.endUs - 100_000) return false; val c = a.inUs + t - a.startUs
                val b = a.copy(id = newId(), startUs = t, inUs = c, fadeInUs = 0); commit(project.copy(audios = project.audios.flatMap { if (it.id == a.id) listOf(a.copy(outUs = c, fadeOutUs = 0), b) else listOf(it) })); select(Sel.AUDIO, b.id); return true }
            else -> { val s = project.segs.lastOrNull { t >= it.startUs && t < it.endUs && (sel != Sel.CLIP || it.clip.id == selId) } ?: project.segs.lastOrNull { t >= it.startUs && t < it.endUs } ?: return false
                val c = s.clip; val d = t - s.startUs; if (d < 100_000 || c.durUs - d < 100_000) return false; val m = c.inUs + (d * c.speed.toDouble()).roundToLong(); val k = Keys.at(c.keys, d, c.base)
                val a = c.copy(outUs = m, transition = "none", keys = if (c.keys.isEmpty()) emptyList() else Keys.upsert(c.keys.filter { it.t <= d }, k.copy(t = d))); val b = c.copy(id = newId(), inUs = m, keys = if (c.keys.isEmpty()) emptyList() else Keys.upsert(c.keys.filter { it.t >= d }.map { it.copy(t = it.t - d) }, k.copy(t = 0)))
                commit(project.copy(clips = project.clips.flatMap { if (it.id == c.id) listOf(a, b) else listOf(it) })); select(Sel.CLIP, b.id); return true }
        }
    }

    fun move(from: Int, to: Int) { if (from == to || from !in project.clips.indices) return; val l = project.clips.toMutableList(); val c = l.removeAt(from); l.add(to.coerceIn(0, l.size), c); commit(project.copy(clips = l)) }
    fun order(up: Boolean) { val i = project.layers.indexOfFirst { it.id == selId }; val j = if (up) i + 1 else i - 1; if (i < 0 || j !in project.layers.indices) return; val l = project.layers.toMutableList(); val x = l.removeAt(i); l.add(j, x); commit(project.copy(layers = l)) }

    fun trimClip(id: String, left: Boolean, dUs: Long) = editClip(true, id) { c ->
        val d = (dUs * c.speed.toDouble()).toLong(); val mn = (MIN_CLIP_US * 2 * c.speed).toLong()
        if (c.isPhoto) c.copy(inUs = 0, outUs = (c.outUs - c.inUs + if (left) -d else d).coerceIn(mn, PHOTO_MAX_US))
        else if (left) { val n = (c.inUs + d).coerceIn(0, c.outUs - mn); c.copy(inUs = n, keys = c.keys.map { it.copy(t = max(0, it.t - ((n - c.inUs) / c.speed).toLong())) }) } else c.copy(outUs = (c.outUs + d).coerceIn(c.inUs + mn, c.srcDurUs))
    }
    fun trimLayer(id: String, left: Boolean, d: Long) = editLayer(true, id) { l ->
        val mn = 200_000L; val v = l.kind == LayerKind.VIDEO
        if (left) { val lo = if (v) max(0, l.startUs - (l.inUs / l.speed).toLong()) else 0; val n = (l.startUs + d).coerceIn(lo, l.endUs - mn); l.copy(startUs = n, inUs = if (v) l.inUs + ((n - l.startUs) * l.speed).toLong() else l.inUs, keys = l.keys.map { it.copy(t = max(0, it.t - (n - l.startUs))) }) }
        else { val hi = if (v) l.startUs + ((l.srcDurUs - l.inUs) / l.speed).toLong() else Long.MAX_VALUE; l.copy(endUs = (l.endUs + d).coerceIn(l.startUs + mn, hi)) }
    }
    fun trimAudio(id: String, left: Boolean, d: Long) = editAudio(true, id) { a ->
        if (left) { val n = (a.inUs + d).coerceIn(max(0, a.inUs - a.startUs), a.outUs - 200_000); a.copy(startUs = a.startUs + n - a.inUs, inUs = n) } else a.copy(outUs = (a.outUs + d).coerceIn(a.inUs + 200_000, a.srcDurUs))
    }
    fun shiftLayer(id: String, d: Long) = editLayer(true, id) { l -> val n = max(0, l.startUs + d); l.copy(startUs = n, endUs = n + l.durUs) }
    fun shiftAudio(id: String, d: Long) = editAudio(true, id) { a -> a.copy(startUs = max(0, a.startUs + d)) }

    fun localTime(): Long = when (sel) { Sel.CLIP -> project.segs.firstOrNull { it.clip.id == selId }?.let { (time() - it.startUs).coerceIn(0, it.clip.durUs) } ?: 0; Sel.LAYER -> layer?.let { (time() - project.startOf(it)).coerceIn(0, project.endOf(it) - project.startOf(it)) } ?: 0; else -> 0 }

    /** Kalit kadr qo‘shadi yoki shu joydagisini o‘chiradi. true — qo‘shildi. */
    fun toggleKey(): Boolean {
        val t = localTime(); val l = layer; val c = clip; val ks = l?.keys ?: c?.keys ?: return false; val b = l?.base ?: c!!.base; val near = Keys.near(ks, t)
        val n = if (near != null) ks - near else Keys.upsert(ks, Keys.at(ks, t, b).copy(t = t))
        if (l != null) editLayer { it.copy(keys = n) } else editClip { it.copy(keys = n) }; return near == null
    }
    /** Joylashuvni o‘zgartirish: kalit kadrlar bo‘lsa, shu paytga yoziladi. */
    fun moveLayer(id: String, live: Boolean, f: (Key) -> Key) = editLayer(live, id) { l -> if (l.keys.isEmpty()) { val k = f(l.base); l.copy(cx = k.x, cy = k.y, scale = k.s, rotation = k.r, opacity = k.o) } else { val t = (time() - project.startOf(l)).coerceIn(0, l.durUs); l.copy(keys = Keys.upsert(l.keys, f(Keys.at(l.keys, t, l.base)).copy(t = t))) } }
    fun moveClip(id: String, live: Boolean, f: (Key) -> Key) { val s = project.segs.firstOrNull { it.clip.id == id } ?: return; val t = (time() - s.startUs).coerceIn(0, s.clip.durUs)
        editClip(live, id) { c -> if (c.keys.isEmpty()) { val k = f(c.base); c.copy(panX = k.x, panY = k.y, zoom = k.s) } else c.copy(keys = Keys.upsert(c.keys, f(Keys.at(c.keys, t, c.base)).copy(t = t))) } }

    /** Yo‘qolgan faylni qayta bog‘lash: shu manbadan olingan hamma klip va qatlam yangilanadi. */
    fun relink(old: String, c: Clip?, l: Layer?, a: AudioTrack?) = commit(project.copy(
        clips = project.clips.map { k -> if (k.path != old || c == null) k else { val sc = c.srcDurUs; val len = min(k.outUs - k.inUs, sc); val i = min(k.inUs, sc - len); k.copy(path = c.path, name = c.name, isPhoto = c.isPhoto, srcDurUs = sc, hasAudio = c.hasAudio, width = c.width, height = c.height, hdr = c.hdr, inUs = i, outUs = i + len) } },
        layers = project.layers.map { k -> if (k.path != old || l == null) k else k.copy(kind = l.kind, path = l.path, vw = l.vw, vh = l.vh, srcDurUs = l.srcDurUs, hasAudio = l.hasAudio, inUs = min(k.inUs, max(0, l.srcDurUs - 100_000))) },
        audios = project.audios.map { k -> if (k.path != old || a == null) k else k.copy(path = a.path, name = a.name, srcDurUs = a.srcDurUs, inUs = min(k.inUs, a.srcDurUs / 2), outUs = min(k.outUs, a.srcDurUs)) }))
}
