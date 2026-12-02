package dev.inknotes.math

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink as MlInk
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Experiment (not in the app): would the Russian ML Kit model, as a second voice on digits,
 * read the CROHME digits better with the English one than the English one alone? Reads every
 * digit of level0/symbols.tsv with both and writes level0/second-voice.txt: each alone, how
 * often they agree and how right then, and rules that combine them. Measures only.
 */
@RunWith(AndroidJUnit4::class)
class SecondVoiceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun digitsByTwoModels() {
        val dir = instrumentation.targetContext.getExternalFilesDir("level0")
        val file = dir?.let { File(it, "symbols.tsv") }
        assumeTrue("no level0/symbols.tsv on the device", file != null && file.isFile)
        checkNotNull(file)
        lateinit var math: MathNotes
        instrumentation.runOnMainSync { math = MathNotes({ true }, {}) }
        val deadline = System.currentTimeMillis() + 300_000
        while (math.state != MathNotes.State.Ready) {
            check(math.state !is MathNotes.State.Failed && System.currentTimeMillis() < deadline) { "model: ${math.state}" }
            Thread.sleep(200)
        }
        val ruModel = DigitalInkRecognitionModel.builder(DigitalInkRecognitionModelIdentifier.fromLanguageTag("ru")!!).build()
        Tasks.await(RemoteModelManager.getInstance().download(ruModel, DownloadConditions.Builder().build()), 300, TimeUnit.SECONDS)
        val ru = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(ruModel).setMaxResultCount(5).build())

        fun ruRead(run: List<Ink>, pre: String): List<String> {
            val input = ReadOptions.input(run, LINE_H)
            val ink = MlInk.builder()
            for (s in input.strokes) {
                val b = MlInk.Stroke.builder()
                for (k in s.xs.indices) b.addPoint(MlInk.Point.create(s.xs[k], s.ys[k], s.ts[k]))
                ink.addStroke(b.build())
            }
            val ctx = RecognitionContext.builder().setPreContext(pre).setWritingArea(WritingArea(input.width, input.height)).build()
            return runCatching { Tasks.await(ru.recognize(ink.build(), ctx), 10, TimeUnit.SECONDS) }.getOrNull()?.candidates.orEmpty().map { norm(it.text) }
        }

        val digits = "0123456789"
        var n = 0
        var en1 = 0
        var ruPlain1 = 0
        var ruMath1 = 0
        var agree = 0
        var agreeRight = 0
        var disagreeEnRight = 0
        var disagreeRuRight = 0
        var ruAsSecondRight = 0
        var ruWhenEnNotDigit = 0
        var ruInEnTop = 0
        val confusions = HashMap<String, Int>()
        val started = System.currentTimeMillis()
        for ((order, line) in file.readLines().withIndex()) {
            val parts = line.split('\t')
            if (parts.size < 5) continue
            val want = parts[3]
            if (want.length != 1 || want[0] !in digits) continue
            val strokes = parts[4].split(';').mapIndexed { i, s ->
                val pts = s.split(',').map { p -> p.trim().split(' ').map(String::toFloat) }
                Ink(FloatArray(pts.size) { pts[it][0] }, FloatArray(pts.size) { pts[it][1] }, order * 10 + i)
            }
            val en = runCatching { math.reader.read(strokes, LINE_H) }.getOrDefault(emptyList()).map(::norm)
            val rp = ruRead(strokes, "")
            val rm = ruRead(strokes, "12+3*4 = ")
            n++
            val e = en.firstOrNull()
            val r = rm.firstOrNull() ?: rp.firstOrNull()
            if (e == want) en1++
            if (rp.firstOrNull() == want) ruPlain1++
            if (rm.firstOrNull() == want) ruMath1++
            if (e != null && e == r) {
                agree++
                if (e == want) agreeRight++
            } else {
                if (e == want) disagreeEnRight++
                if (r == want) disagreeRuRight++
                confusions.merge("$want: EN ${e ?: "∅"} / RU ${r ?: "∅"}", 1, Int::plus)
            }
            // Rule A: EN's first is not a digit, RU's is: take RU's.
            val a = if (e != null && e.length == 1 && e[0] in digits) e else if (r != null && r.length == 1 && r[0] in digits) r else e
            if (a == want) ruWhenEnNotDigit++
            // Rule B: RU's first digit, if it is among EN's guesses, first.
            val b = if (r != null && r.length == 1 && r[0] in digits && r in en) r else e
            if (b == want) ruInEnTop++
            // Rule C (best case of a second voice): right when either first is right.
            if (e == want || r == want) ruAsSecondRight++
        }
        ru.close()
        fun pct(k: Int, d: Int) = if (d == 0) 0.0 else 100.0 * k / d
        val report = buildString {
            append("== второй голос: цифры CROHME, ${n} шт., %.0f с\n".format((System.currentTimeMillis() - started) / 1000.0))
            append("EN (как в приложении) первым верно: %.1f%%\n".format(pct(en1, n)))
            append("RU без контекста: %.1f%%, RU после арифметики: %.1f%%\n".format(pct(ruPlain1, n), pct(ruMath1, n)))
            append("согласны: %.1f%% случаев, из них верно %.1f%%\n".format(pct(agree, n), pct(agreeRight, agree)))
            append("не согласны: %d; верен EN %.1f%%, верен RU %.1f%%\n".format(n - agree, pct(disagreeEnRight, n - agree), pct(disagreeRuRight, n - agree)))
            append("правило A (RU, когда у EN первым не цифра): %.1f%%\n".format(pct(ruWhenEnNotDigit, n)))
            append("правило B (цифра RU первой, если она среди вариантов EN): %.1f%%\n".format(pct(ruInEnTop, n)))
            append("потолок (верен хотя бы один): %.1f%%\n".format(pct(ruAsSecondRight, n)))
            append("\nчастые расхождения:\n")
            for ((k, v) in confusions.entries.sortedByDescending { it.value }.take(25)) append("  %4d  %s\n".format(v, k))
        }
        File(dir, "second-voice.txt").writeText(report)
        Log.i("SecondVoiceTest", report)
    }

    private fun norm(s: String): String = MathText.normalize(s).trim()

    private companion object {
        const val LINE_H = 30f
    }
}
