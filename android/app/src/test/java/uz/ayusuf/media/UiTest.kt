package uz.ayusuf.media

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import uz.ayusuf.media.core.*
import uz.ayusuf.media.ui.*
import java.io.File
import java.io.FileOutputStream

/** Ekranlarni yurib chiqadi va rasmga oladi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = App::class, qualifiers = "w384dp-h832dp-xhdpi")
@OptIn(ExperimentalTestApi::class)
class UiTest {
    @get:Rule val r = createAndroidComposeRule<ComponentActivity>()
    private val d = File("/tmp/ekran").apply { mkdirs() }
    @Before fun up() { Ff.engine = HostFf(System.getenv("FF_DIR") ?: "/home/claude/tools/ff/bin"); r.mainClock.autoAdvance = false; Lang.setForTest(false)
        org.robolectric.Shadows.shadowOf(r.activity.application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowStatFs.registerStats(r.activity.filesDir.path, 20_000_000, 15_000_000, 15_000_000) }

    private fun go(ms: Long = 700) { repeat((ms / 100).toInt().coerceAtLeast(1)) { r.mainClock.advanceTimeBy(100); ShadowLooper.idleMainLooper(); Thread.sleep(35) } }
    private fun shot(n: String) { go(400); val v = r.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); r.runOnUiThread { v.draw(android.graphics.Canvas(b)) }; FileOutputStream(File(d, "$n.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun text(s: String) = r.onAllNodes(hasText(s, substring = false)).onFirst()
    private fun tap(s: String) { text(s).performClick(); go() }
    private fun tapD(s: String) { r.onAllNodes(hasContentDescription(s)).onFirst().performClick(); go() }
    private fun tool(s: String) {
        val rows = r.onAllNodes(hasScrollToNodeAction()); val bar = rows[rows.fetchSemanticsNodes().size - 1]; bar.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex) { it(0) }; go(200)
        repeat(12) { val n = r.onAllNodes(hasText(s)).fetchSemanticsNodes().firstOrNull { it.boundsInRoot.left >= 0 && it.boundsInRoot.width > 20 && it.boundsInRoot.right <= 768 }; if (n != null) { r.onAllNodes(hasText(s)).fetchSemanticsNodes().indexOfFirst { it.id == n.id }.let { r.onAllNodes(hasText(s))[it].performClick() }; go(); return }
            bar.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(380f, 0f) }; go(500) }
        shot("TOPILMADI"); fail("vosita: $s")
    }
    private fun wait(what: String, f: () -> Boolean) { repeat(120) { if (f()) return; go(300) }; shot("KUTDI"); fail(what) }
    private fun has(s: String) = r.onAllNodes(hasText(s, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private val nav = 96; private val top = 60
    /** Haqiqiy telefondagidek holat paneli va 3 tugmali navigatsiya qo‘yamiz. */
    private fun bars() { val v = r.activity.window.decorView; r.runOnUiThread { androidx.core.view.ViewCompat.dispatchApplyWindowInsets(v, androidx.core.view.WindowInsetsCompat.Builder().setInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars(), androidx.core.graphics.Insets.of(0, top, 0, 0)).setInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars(), androidx.core.graphics.Insets.of(0, 0, 0, nav)).build()) }; go(400) }
    private fun clear(n: String) { bars(); val h = r.activity.window.decorView.height; val bad = r.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { val b = it.boundsInRoot; b.width in 1f..700f && b.height in 1f..400f && (b.bottom > h - nav + 1 || b.top < top - 1) }
        shot("bar_$n"); assertTrue("$n: ${bad.size} tugma tizim paneli ostida " + bad.map { it.boundsInRoot }, bad.isEmpty()) }

    @Test fun tizimPaneli() {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(r.activity.window, false)
        r.setContent { AppTheme { Root() } }; go(1000); clear("bosh"); tap("Shablonlar"); go(800); clear("shablonlar"); tap("Bosh sahifa"); tapD("Yordam"); clear("yordam"); tapD("Yopish")
        tap("Namuna"); wait("namuna") { has("Eksport") }; go(1200); clear("montaj")
        r.onAllNodes(hasContentDescription("Klip 1", substring = true)).onFirst().performClick(); go(); tool("Kesish"); wait("kesish") { has("Kesib olish") }; clear("kesish"); tap("1:1"); clear("kesish_1x1"); tapD("Tayyor"); go(); assertFalse(has("Kesib olish"))
        for (x in listOf("Rang", "Sozlash", "Joylash", "O‘tish")) { tool(x); clear("panel_$x"); tapD("Tasdiqlash") }
        r.activity.runOnUiThread { r.activity.onBackPressedDispatcher.onBackPressed() }; go(); tool("Musiqa"); clear("musiqa"); tapD("Yopish"); tool("Memlar"); clear("memlar"); tapD("Tasdiqlash"); tap("Eksport"); go(800); clear("eksport")
    }

    @Test fun yurish() {
        r.setContent { AppTheme { Root() } }; go(1500); shot("01_bosh")
        tap("RU"); shot("02_bosh_ru"); assertTrue(has("Автомонтаж")); tap("UZ")
        tap("Shablonlar"); go(2500); shot("03_shablonlar"); tap("Bosh sahifa")
        tapD("Yordam"); shot("04_yordam"); tapD("Yopish")
        tap("Namuna"); wait("namuna") { has("Eksport") }; go(2500); shot("05_montaj")
        r.onAllNodes(hasContentDescription("Klip 1", substring = true)).onFirst().performClick(); go(); shot("06_klip"); assertTrue(has("Bo‘lish"))
        tool("Rang"); shot("07_rang"); tap("Sovuq"); tapD("Tasdiqlash"); tool("O‘tish"); shot("08_otish"); tap("Doira"); tapD("Tasdiqlash"); tool("Sozlash"); shot("09_sozlash"); tapD("O‘zgarishni qaytarish"); tool("Joylash"); shot("10_joylash"); tapD("Tasdiqlash")
        tool("Kalit kadr"); shot("11_kalit"); tool("Bo‘lish"); go()
        // bo‘sh joyga bosib tanlovni olamiz
        r.onAllNodes(hasContentDescription("Klip", substring = true)).onFirst(); r.activity.runOnUiThread { r.activity.onBackPressedDispatcher.onBackPressed() }; go()
        tool("Matn"); shot("12_matn"); r.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("O‘g‘lim, g‘alaba!"); go(); shot("13_matn_yozildi"); tapD("Tasdiqlash"); tool("Uslub"); shot("14_uslub"); tapD("Tasdiqlash"); tool("Animatsiya"); shot("15_animatsiya"); tapD("Tasdiqlash"); tool("Joylashuv"); shot("16_joylashuv"); tapD("Tasdiqlash")
        r.activity.runOnUiThread { r.activity.onBackPressedDispatcher.onBackPressed() }; go()
        tool("Memlar"); go(1500); shot("17_memlar"); tap("Portlash"); go(); shot("18_mem_qoshildi"); r.activity.runOnUiThread { r.activity.onBackPressedDispatcher.onBackPressed() }; go()
        tool("Stiker"); shot("19_stiker"); tapD("Tasdiqlash"); tool("Subtitr"); shot("20_subtitr"); tapD("Tasdiqlash"); tool("Uslublar"); shot("21_uslublar"); tapD("O‘zgarishni qaytarish"); tool("Format"); shot("22_format"); tapD("O‘zgarishni qaytarish"); tool("Kollaj"); shot("23_kollaj"); tapD("Tasdiqlash"); tool("Ritm"); shot("24_ritm"); tapD("Tasdiqlash")
        tool("Musiqa"); go(1000); shot("25_musiqa"); tap("Tovushlar"); shot("26_tovushlar"); tapD("Yopish")
        repeat(3) { tapD("Bekor qilish") }; shot("27_bekor"); tapD("Qaytarish")
        Lang.setForTest(true); go(); shot("28_montaj_ru"); Lang.setForTest(false); go()
        tap("Eksport"); go(1500); shot("29_eksport"); tap("4K (2160p)"); shot("30_4k"); tap("720p"); tap("Saqlash"); go(900); shot("31_jarayon")
        wait("eksport") { has("Tayyor!") || has("Eksport tugamadi") || has("galereyaga yozilmadi") }; shot("32_natija"); assertFalse(has("Eksport tugamadi"))
    }

    /** Yangi shablon menyusi: bir nechta tanlash, tahrirda almashtirish, yozuvni o‘zgartirish va o‘chirish. */
    @Test fun shablon() {
        GlEngine.noTexture = true
        val c = r.activity; val pid = newId(); val clips = List(3) { i -> Store.photoClip(Sample.file(c, i), "foto$i", 3 * US) }; var pr: Project? = null
        r.setContent { AppTheme { var rs by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<Recipe>?>(null) }; var p by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Project?>(null) }; var l by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(clips) }
            val x = p; val q = rs; if (x != null) EditorScreen(x, {}, { pr = it }) else if (q != null) TrayScreen(Mode.Tpl(q), pid, l, { l = it }, {}, { p = it }, {}) else TemplatesTab { rs = it } } }
        go(3000); shot("50_shablonlar"); assertFalse(has("PRO")); assertFalse(has("Ishlatish")); tap("Bir nechta tanlash"); tap("Zarba"); tap("Glitch"); shot("51_bir_nechta"); assertTrue(has("2 ta shablon tanlandi")); tap("Davom etish"); go(800); shot("52_tanlash"); assertTrue(has("2 ta shablon"))
        tap("Yig‘ish"); wait("tahrir") { has("Eksport") }; go(1500); shot("53_tahrir"); tool("Shablon"); go(1500); shot("54_panel"); assertTrue(has("Yozuv yoniq"))
        tap("Bir nechta"); wait("bitta") { !has("Shablon qo‘yilmoqda") && !has("Eng yaxshi") }; go(800); tap("Yozuvni almashtirish"); go(); shot("55_yozuvlar")
        r.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("MENING ROLIGIM"); go(); tapD("Tasdiqlash"); tool("Shablon"); go(800); tap("Glitch"); wait("glitch") { !has("Shablon qo‘yilmoqda") }; go(1000); shot("56_glitch"); tapD("Tasdiqlash")
        tap("Eksport"); go(500); assertEquals(listOf("MENING ROLIGIM"), pr!!.layers.filter { it.kind == LayerKind.TEXT }.map { it.text }); assertEquals(listOf("k_glitch"), Kesma.Pick.of(pr!!.recipe)!!.ids)
        tool("Shablon"); tap("Yozuv yoniq"); wait("ochdi") { has("Yozuv o‘chiq") && !has("Shablon qo‘yilmoqda") }; go(500); tapD("Tasdiqlash"); tap("Eksport"); go(300); assertTrue(pr!!.layers.none { it.kind == LayerKind.TEXT })
        tool("Bezak"); shot("57_bezak"); tap("Qor"); go(); shot("58_qor"); tap("Eksport"); go(300); assertTrue(pr!!.layers.any { it.kind == LayerKind.BEZAK && it.text == "snow" && !it.auto })
    }

    @Test fun avto() {
        val c = r.activity; val pid = newId()
        val clips = List(5) { i -> Store.photoClip(Sample.file(c, i), "foto$i", 3 * US) }
        r.setContent { AppTheme { var l by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(clips) }; var a by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            if (!a) TrayScreen(Mode.Auto, pid, l, { l = it }, {}, {}, { a = true }) else AutoScreen(pid, l, {}, {}, {}, {}) } }
        go(1500); shot("40_tanlash"); tap("Davom etish"); shot("41_avto"); tap("Yig‘ish"); wait("avto") { has("Boshqa variant") && !has("Rolik yig") && !has("Lavhalar") }; go(1500); shot("42_avto_natija"); assertTrue(has("00:15.0"))
        tapD("Qulflash"); tap("Boshqa variant"); wait("variant") { !has("Lavhalar") }; go(1000); shot("43_variant"); assertTrue(has("00:15.0")); tap("Oldingi"); shot("44_oldingi")
    }

    @Test fun tarix() {
        var t = 0L; val e = EditorState(Project(name = "t", clips = List(3) { Clip(path = "/x$it", srcDurUs = 10 * US) }), { t }) {}; val p0 = e.project
        for (i in 0 until 70) { e.select(Sel.CLIP, e.project.clips[i % 3].id); e.editClip { it.copy(volume = (i + 1) / 100f) } }; val last = e.project; repeat(70) { e.undo() }; assertEquals(p0.clips, e.project.clips); repeat(70) { e.redo() }; assertEquals(last.clips, e.project.clips)
        val tot = e.project.totalUs; t = 14 * US; e.select(Sel.NONE); assertTrue(e.split()); assertEquals(4, e.project.clips.size); assertEquals(tot, e.project.totalUs); val x = e.project.clips; assertEquals(x[1].outUs, x[2].inUs)
        e.select(Sel.CLIP, x[0].id); e.trimClip(x[0].id, false, -4 * US); e.trimClip(x[0].id, false, US); e.done(); assertEquals(7 * US, e.project.clips[0].outUs); e.undo(); assertEquals(10 * US, e.project.clips[0].outUs); e.move(0, 2); assertEquals(x[0].id, e.project.clips[2].id)
        e.relink("/x1", Clip(path = "/yangi", srcDurUs = 3 * US), null, null); assertTrue(e.project.clips.none { it.path == "/x1" }); assertTrue(e.project.clips.all { it.outUs <= it.srcDurUs })
    }
}
