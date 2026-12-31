package com.magdytawfik.ghiras

import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Walks the whole app on a real emulator: every section, the bundled content,
 * the counter, search, back navigation, RTL and asset errors. Screenshots are
 * written to files/shots and pulled by ci/emulator.sh.
 */
@RunWith(AndroidJUnit4::class)
class AppWalkthroughTest {

    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val outDir = File(ctx.filesDir, "shots").apply { mkdirs() }
    private val log = StringBuilder()
    private var failures = 0

    private val views = listOf(
        "home" to "01-home",
        "quran" to "02-quran",
        "azkar" to "03-azkar",
        "duas" to "04-duas",
        "library" to "05-library",
        "search" to "06-search",
        "ency" to "07-hadith-encyclopedia",
        "khatma" to "08-khatma",
        "qibla" to "09-qibla",
        "stats" to "10-stats",
        "prayer" to "11-prayer-times",
        "stories" to "12-stories",
        "daily" to "13-hadith-of-day",
        "names" to "14-names-of-allah",
        "habits" to "15-habits",
        "quiz" to "16-quiz",
        "hijri" to "17-hijri-months",
        "garden" to "18-garden"
    )

    private fun note(s: String) {
        log.append(s).append('\n')
    }

    private fun check(name: String, ok: Boolean, detail: String = "") {
        if (!ok) failures++
        note((if (ok) "PASS " else "FAIL ") + name + (if (detail.isEmpty()) "" else " :: " + detail))
    }

    private fun eval(scenario: ActivityScenario<MainActivity>, js: String, waitMs: Long = 20_000): String {
        var out = ""
        val latch = CountDownLatch(1)
        scenario.onActivity { a -> a.evalJs(js) { r -> out = r ?: ""; latch.countDown() } }
        latch.await(waitMs, TimeUnit.MILLISECONDS)
        return out.trim().removeSurrounding("\"")
    }

    private fun shot(name: String) {
        val bmp: Bitmap = inst.uiAutomation.takeScreenshot()
        FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    private fun waitReady(scenario: ActivityScenario<MainActivity>) {
        var ready = false
        for (i in 0 until 180) {
            val v = eval(
                scenario,
                "(function(){try{return (typeof window.QD!=='undefined' && typeof window.switchView==='function')?'yes':'no'}catch(e){return 'no'}})()",
                10_000
            )
            if (v == "yes") { ready = true; break }
            Thread.sleep(500)
        }
        check("app data loaded (data.js parsed)", ready)
        Thread.sleep(1200)
    }

    private fun step(msg: String) {
        note("STEP $msg")
        android.util.Log.i("GhirasTest", msg)
    }

    @Test(timeout = 600_000)
    fun walkthrough() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        waitReady(scenario)

        check("document direction is RTL", eval(scenario, "getComputedStyle(document.body).direction") == "rtl")
        check("document language is Arabic", eval(scenario, "document.documentElement.lang") == "ar")
        check(
            "Arabic web fonts loaded",
            eval(scenario, "document.fonts.status") == "loaded",
            eval(scenario, "document.fonts.status")
        )
        check(
            "home shows the real dhikr card",
            (eval(scenario, "document.getElementById('dhikr').textContent.length").toIntOrNull() ?: 0) > 3,
            eval(scenario, "document.getElementById('dhikr').textContent")
        )
        shot("01-home")

        // counter works and is stored
        val before = eval(scenario, "localStorage.getItem('girasTotal') ? localStorage.getItem('girasTotal') : '0'").toIntOrNull() ?: 0
        eval(scenario, "document.getElementById('tap').click(); 'ok'")
        Thread.sleep(400)
        eval(scenario, "document.getElementById('tap').click(); 'ok'")
        Thread.sleep(400)
        val after = eval(scenario, "localStorage.getItem('girasTotal') ? localStorage.getItem('girasTotal') : '0'").toIntOrNull() ?: 0
        val shown = eval(scenario, "document.getElementById('count').textContent")
        check("counter increments", after > before, "before=$before after=$after shown=$shown")
        check("counter shows the number on screen", shown.toIntOrNull() != null && shown.toIntOrNull()!! > 0, "shown=$shown")

        // every section
        for ((id, file) in views) {
            // click the real section button so the site's own handler runs, like a user tap
            eval(
                scenario,
                "(function(){var b=document.querySelector('[data-view=\"$id\"]');if(b){b.click();return 'clicked'}switchView('$id');return 'fallback'})()"
            )
            Thread.sleep(if (id == "quran" || id == "ency") 2200 else 1000)
            val textLen = eval(scenario, "(document.querySelector('.view.active') ? document.querySelector('.view.active').innerText.length : 0)").toIntOrNull() ?: 0
            step("section $id chars=$textLen")
            if (id == "search") {
                val hasInput = eval(scenario, "!!document.getElementById('q')") == "true"
                check("section 'search' shows its search field", hasInput)
            } else {
                check("section '$id' renders content", textLen > 40, "chars=$textLen")
            }
            shot(file)
        }

        // Quran: mushaf page renders from bundled data
        eval(scenario, "switchView('quran'); 'ok'")
        Thread.sleep(1500)
        val surahCount = eval(scenario, "document.getElementById('surah').options.length").toIntOrNull() ?: 0
        val pageLen = eval(scenario, "(document.getElementById('page') ? document.getElementById('page').innerText.length : 0)").toIntOrNull() ?: 0
        check("Quran has 114 surahs in the picker", surahCount == 114, "options=$surahCount")
        check("Quran page text is rendered", pageLen > 200, "chars=$pageLen")
        eval(scenario, "document.getElementById('surah').selectedIndex = 2; document.getElementById('surah').dispatchEvent(new Event('change')); 'ok'")
        Thread.sleep(1500)
        shot("19-quran-surah")

        // Azkar cards + bead counter
        eval(scenario, "switchView('azkar'); showCategory('الصباح'); 'ok'")
        Thread.sleep(1200)
        val cards = eval(scenario, "document.querySelectorAll('#azkarList .zk').length").toIntOrNull() ?: 0
        check("morning adhkar cards render", cards > 5, "cards=$cards")
        eval(scenario, "document.querySelector('#azkarList .bead').click(); 'ok'")
        Thread.sleep(500)
        val bead = eval(scenario, "document.querySelector('#azkarList .zk b').textContent")
        val beadDone = eval(scenario, "document.querySelector('#azkarList .zk').classList.contains('done')") == "true"
        check("adhkar bead counter works", bead.contains("1") || beadDone, "counter=$bead done=$beadDone")
        shot("20-azkar-morning")

        // Search across bundled content
        eval(scenario, "switchView('search'); 'ok'")
        Thread.sleep(800)
        eval(
            scenario,
            "(function(){var q=document.getElementById('q');q.value='الرحمن الرحيم';q.dispatchEvent(new Event('input',{bubbles:true}));return 'ok'})()"
        )
        Thread.sleep(3000)
        val results = eval(scenario, "document.querySelectorAll('#res > *').length").toIntOrNull() ?: 0
        check("search returns results", results > 0, "results=$results")
        shot("21-search-results")

        // Hadith encyclopedia: loads a bundled book file and returns a hadith by number
        eval(scenario, "switchView('ency'); 'ok'")
        Thread.sleep(2500)
        val books = eval(scenario, "document.getElementById('hbook').options.length").toIntOrNull() ?: 0
        check("hadith books listed", books >= 7, "books=$books")
        step("hadith books=$books")
        eval(
            scenario,
            "(function(){var s=document.getElementById('hbook');s.value='malik';s.dispatchEvent(new Event('change'));var m=document.getElementById('hmode');m.value='n';m.dispatchEvent(new Event('change'));document.getElementById('hq').value='1';document.getElementById('hgo').click();return 'ok'})()"
        )
        Thread.sleep(9000)
        val hits = eval(scenario, "document.querySelectorAll('#hres > *').length").toIntOrNull() ?: 0
        val hres = eval(scenario, "(document.getElementById('hres').innerText || '').length").toIntOrNull() ?: 0
        val bookLoaded = eval(scenario, "(window.HB && window.HB.malik) ? window.HB.malik.length : 0").toIntOrNull() ?: 0
        step("hadith items=$hits chars=$hres bookChapters=$bookLoaded")
        check("hadith book file loaded from the app", bookLoaded > 10, "chapters=$bookLoaded")
        check("hadith lookup returns a result", hits > 0 && hres > 20, "items=$hits chars=$hres")
        shot("22-hadith-search")

        // Library: book list renders (book texts are not published upstream)
        eval(scenario, "switchView('library'); 'ok'")
        Thread.sleep(1200)
        val libCards = eval(scenario, "document.querySelectorAll('#lib .card').length").toIntOrNull() ?: 0
        check("library book list renders", libCards > 5, "cards=$libCards")
        val readerMsg = eval(
            scenario,
            "(function(){openBook('nawawi');return document.getElementById('rbody').textContent})()",
            30_000
        )
        note("library reader message: $readerMsg")
        Thread.sleep(800)
        shot("23-library-reader")

        // Back navigation walks back through the in-app screens and lands on home
        eval(scenario, "switchView('prayer'); 'ok'")
        Thread.sleep(600)
        var active = ""
        var presses = 0
        for (i in 1..40) {
            presses = i
            try {
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            } catch (e: Exception) {
                break
            }
            Thread.sleep(450)
            active = try {
                eval(scenario, "document.querySelector('.view.active').id")
            } catch (e: Exception) {
                ""
            }
            if (active == "home") break
        }
        check("back navigation returns to home", active == "home", "active=$active after $presses presses")

        // No failed asset or network requests, no JS errors
        val reqErrors = MainActivity.requestErrors.toList()
        val jsErrors = MainActivity.jsErrors.toList().filter {
            // Chromium's own notice: vibrate() needs a real tap; the test taps from JS
            !it.contains("navigator.vibrate")
        }
        val pageErrors = eval(scenario, "(window.__ghirasErrors||[]).join(' | ')")
        check("no failed main-frame requests", reqErrors.isEmpty(), reqErrors.joinToString(" ; "))
        check("no console errors", jsErrors.isEmpty(), jsErrors.take(5).joinToString(" ; "))
        check("no uncaught page errors", pageErrors.isEmpty(), pageErrors.take(400))
        check("app reported ready", MainActivity.appReady)

        // Second launch keeps stored progress
        scenario.close()
        val again = ActivityScenario.launch(MainActivity::class.java)
        waitReady(again)
        val kept = eval(again, "localStorage.getItem('girasTotal') ? localStorage.getItem('girasTotal') : '0'").toIntOrNull() ?: 0
        check("progress survives app restart", kept >= after, "kept=$kept")
        shot("24-relaunch")
        again.close()

        File(outDir, "report.txt").writeText(log.toString())
        assertTrue("walkthrough failures:\n$log", failures == 0)
    }
}
