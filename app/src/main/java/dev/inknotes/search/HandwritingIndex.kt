package dev.inknotes.search

import dev.inknotes.data.tr
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.ink.strokes.StrokeInput
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import dev.inknotes.data.InkKind
import dev.inknotes.data.Notebook
import dev.inknotes.data.NotebookRepository
import dev.inknotes.data.PageContent
import dev.inknotes.data.PageStroke
import dev.inknotes.editor.PageEdits
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** One recognized line: best guess [text], other guesses [alternatives], where it is on the page. */
/** A recognised line; [strokes]: which of the strokes given it was read from (not kept in the index). */
class TextLine(val text: String, val alternatives: List<String>, val box: RectF, val strokes: List<Int> = emptyList())

/**
 * A search result: page [pageIndex] of [notebook]; [line] is null for a match in the title or in
 * what was said ([speech]: a phrase of a lecture transcript, on the page written meanwhile).
 */
class SearchHit(val notebook: Notebook, val pageIndex: Int, val line: TextLine?, val speech: SpeechHit? = null)

/** A phrase of recording [file], said [atMs] into it. */
class SpeechHit(val file: String, val atMs: Long, val text: String)

/**
 * Handwriting recognition (ML Kit Digital Ink, on device, Russian or English model downloaded once) and
 * the text index used for search. Recognized text is stored per notebook in `text.json`;
 * each page entry keeps a signature of the ink it was made from, so only changed pages are
 * recognized again. All index work runs on one background thread.
 */
class HandwritingIndex(
    private val repo: NotebookRepository,
    private val enabledPref: () -> Boolean,
    private val setEnabledPref: (Boolean) -> Unit,
    /** Read with the English model, else the Russian one: the handwriting language of the settings. */
    private val english: Boolean = dev.inknotes.data.Lang.english,
) {

    sealed interface State {
        data object Off : State
        data object Downloading : State
        data object Ready : State
        class Failed(val message: String) : State
    }

    var state by mutableStateOf<State>(State.Off)
        private set

    /** Pages waiting for recognition in the current pass (for a progress line). */
    var pendingPages by mutableIntStateOf(0)
        private set

    /** Bumped whenever stored text changes, so open search results can refresh. */
    var version by mutableIntStateOf(0)
        private set

    private val exec = Executors.newSingleThreadExecutor { r -> dev.inknotes.data.backgroundThread("handwriting", r) }
    private val main = Handler(Looper.getMainLooper())
    /** Handwriting is read in the handwriting language of the settings (by default the interface's). */
    private val model = DigitalInkRecognitionModel.builder(
        if (english) DigitalInkRecognitionModelIdentifier.EN_US else DigitalInkRecognitionModelIdentifier.RU,
    ).build()

    /**
     * Added to the file stamp of each page whose text was read in English: after the
     * handwriting language changes, every page is read again with the other model (Russian
     * keeps the old stamps). The interface language alone changes nothing here.
     */
    private val langMark = if (english) "#en" else ""
    private val scheduled = HashMap<String, Runnable>() // main thread

    // Index thread only.
    private var recognizer: DigitalInkRecognizer? = null
    private val cache = HashMap<String, MutableMap<String, PageText>>()

    /** [stamp]: size and time of the page file the text was read from (null: from memory). */
    private class PageText(val signature: String, val lines: List<TextLine>, val stamp: String? = null)

    init {
        if (enabledPref()) {
            if (Looper.myLooper() == Looper.getMainLooper()) enable() else main.post { enable() }
        }
    }

    /** Until when (uptime) the library is not read through: the start of the app. */
    @Volatile
    var quietUntil = 0L

    /** Downloads the recognition model if needed (user action), then indexes the library. */
    private var attempt = 0
    private var timeout: Runnable? = null

    fun enable() {
        if (state == State.Downloading || state == State.Ready) return
        state = State.Downloading
        val manager = RemoteModelManager.getInstance()
        // Each «Включить» is its own try: a late answer or the time limit of an earlier one
        // changes nothing in this one.
        val mine = ++attempt
        timeout?.let(main::removeCallbacks)
        val ready = {
            if (mine == attempt && state == State.Downloading) {
                timeout?.let(main::removeCallbacks)
                setEnabledPref(true)
                state = State.Ready
                // Right after the start the notebook being opened goes first: the library is
                // read through later (it shares the disk thread with the opening pages).
                val wait = quietUntil - android.os.SystemClock.uptimeMillis()
                if (wait > 0) main.postDelayed({ indexAll() }, wait) else indexAll()
            }
        }
        val failed = {
            if (mine == attempt && state == State.Downloading) {
                state = State.Failed(tr("Не удалось загрузить модель распознавания. Нужен интернет; без сервисов Google загрузка может не работать.", "Could not download the recognition model. An internet connection is needed; without Google services the download may not work."))
            }
        }
        // A repeated download request of a present model may never complete: ask first,
        // and give up after a while so «Включить» can be pressed again.
        timeout = Runnable { failed() }.also { main.postDelayed(it, DOWNLOAD_TIMEOUT_MS) }
        manager.isModelDownloaded(model)
            .addOnSuccessListener { present ->
                if (present) {
                    ready()
                } else {
                    manager.download(model, DownloadConditions.Builder().build())
                        .addOnSuccessListener { ready() }
                        .addOnFailureListener { failed() }
                }
            }
            .addOnFailureListener { failed() }
    }

    /**
     * Text of [strokes] (a lasso selection), line by line in reading order; null when
     * recognition is off or failed. [onResult] runs on the main thread.
     */
    fun recognizeText(strokes: List<PageStroke>, onResult: (String?) -> Unit) {
        if (state != State.Ready) return onResult(null)
        val ink = strokes.filter { it.kind.isInk }
        submit(onFailure = { main.post { onResult(null) } }) {
            val lines = runCatching { recognize(ink) }.getOrNull()
            main.post { onResult(lines?.joinToString("\n") { it.text }) }
        }
    }

    /**
     * Lines of [strokes] (a page), each with the strokes it was read from; null when
     * recognition is off or failed. [onResult] runs on the main thread.
     */
    fun recognizeLines(strokes: List<PageStroke>, onResult: (List<TextLine>?) -> Unit) {
        if (state != State.Ready) return onResult(null)
        submit(onFailure = { main.post { onResult(null) } }) {
            val lines = runCatching { recognize(strokes) }.getOrNull()
            main.post { onResult(lines) }
        }
    }

    /** Called after a page was saved; recognition waits a little for the writing to settle. */
    fun pageSaved(nb: Notebook, pageId: String, content: PageContent) {
        if (state != State.Ready) return
        val key = "${nb.id}/$pageId"
        scheduled.remove(key)?.let(main::removeCallbacks)
        val task = Runnable {
            scheduled.remove(key)
            submit { indexPage(nb.id, pageId, content) }
        }
        scheduled[key] = task
        // Right after the start or the opening of a notebook, later still: the pen first.
        main.postDelayed(task, maxOf(SETTLE_MS, quietUntil - android.os.SystemClock.uptimeMillis()))
    }

    /** Brings the text of every page in the library up to date (changed pages only). */
    fun indexAll() {
        if (state != State.Ready) return
        submit {
            val notebooks = repo.list()
            // A page whose file is as it was when its text was read is not opened at all.
            val todo = notebooks.associateWith { nb ->
                val text = load(nb.id)
                nb.pageIds.map { it to repo.pageStamp(nb, it) + langMark }.filter { (id, stamp) -> text[id]?.stamp != stamp }
            }.filterValues { it.isNotEmpty() }
            main.post { pendingPages = todo.values.sumOf { it.size } }
            for ((nb, pages) in todo) {
                var changed = false
                for ((pageId, stamp) in pages) {
                    // A page that could not be read this time keeps its old text (not emptied).
                    val content = repo.readPage(nb, pageId)
                    if (content != null) changed = indexPage(nb.id, pageId, content, stamp, save = false) || changed
                    main.post { pendingPages = (pendingPages - 1).coerceAtLeast(0) }
                }
                // Each notebook's text is written once, not once a page.
                if (changed) save(nb.id, load(nb.id))
            }
            for (nb in notebooks) prune(nb)
            main.post { pendingPages = 0 }
        }
    }

    /** Recognized lines of a page, top to bottom (empty if not recognized yet). */
    fun pageText(nb: Notebook, pageId: String, onResult: (List<TextLine>) -> Unit) =
        submit(onFailure = { main.post { onResult(emptyList()) } }) {
            val lines = runCatching { load(nb.id)[pageId]?.lines.orEmpty() }.getOrDefault(emptyList())
            main.post { onResult(lines) }
        }

    /**
     * Finds [query] in notebook titles and handwritten text, in [only] one notebook or the
     * whole library; results arrive on the main thread.
     */
    fun search(query: String, only: Notebook? = null, onResult: (List<SearchHit>) -> Unit) =
        submit(onFailure = { main.post { onResult(emptyList()) } }) {
            val hits = ArrayList<SearchHit>()
            runCatching {
                if (TextLines.normalize(query).isNotEmpty()) {
                    val notebooks = if (only != null) listOf(only) else repo.list()
                    for (nb in notebooks) {
                        if (only == null && TextLines.matches(query, listOf(nb.title))) hits += SearchHit(nb, 0, null)
                        val text = load(nb.id)
                        nb.pageIds.forEachIndexed { index, pageId ->
                            for (line in text[pageId]?.lines.orEmpty()) {
                                if (TextLines.matches(query, listOf(line.text) + line.alternatives)) hits += SearchHit(nb, index, line)
                            }
                        }
                        speechHits(nb, query, hits)
                    }
                }
            }
            main.post { onResult(hits) }
        }

    /** What was said in the notebook's lectures (transcripts), each on the page written then. */
    private fun speechHits(nb: Notebook, query: String, hits: MutableList<SearchHit>) {
        if (nb.recordings.isEmpty()) return
        val transcripts = dev.inknotes.speech.Speech.transcripts(repo, nb.id)
        if (transcripts.isEmpty()) return
        var n = 0
        for (rec in nb.recordings) {
            val t = transcripts[rec.file] ?: continue
            val marks = nb.audioMarks.filter { it.file == rec.file }.map { it.pageId to it.atMs }
            for (p in t.phrases) {
                if (!TextLines.matches(query, listOf(p.text))) continue
                val page = dev.inknotes.speech.Transcripts.pageAt(p.startMs, marks)?.let { nb.pageIds.indexOf(it) }?.takeIf { it >= 0 } ?: 0
                hits += SearchHit(nb, page, null, SpeechHit(rec.file, p.startMs, p.text))
                if (++n >= MAX_SPEECH_HITS) return
            }
        }
    }

    // ------------------------------------------------------------ index thread

    private fun submit(onFailure: (() -> Unit)? = null, block: () -> Unit) {
        // A failure must cost a page's text, never the app.
        runCatching { exec.execute { runCatching(block).onFailure { onFailure?.invoke() } } }
            .onFailure { onFailure?.invoke() }
    }

    /** Returns whether the notebook's text changed (and was saved, if [save]). */
    private fun indexPage(nbId: String, pageId: String, content: PageContent, stamp: String? = null, save: Boolean = true): Boolean {
        val pen = content.strokes.filter { it.kind.isInk }
        // Text read in the other language is read again, though the ink is the same.
        val signature = signature(pen) + langMark
        val text = load(nbId)
        val old = text[pageId]
        if (old?.signature == signature) {
            // Same writing: only the file's stamp is new (kept so the page is not opened again).
            if (stamp == null || old.stamp == stamp) return false
            text[pageId] = PageText(signature, old.lines, stamp)
            if (save) save(nbId, text)
            return true
        }
        val lines = recognize(pen) ?: return false
        text[pageId] = PageText(signature, lines, stamp)
        if (save) save(nbId, text)
        main.post { version++ }
        return true
    }

    /** Drops text of pages that no longer exist. */
    private fun prune(nb: Notebook) {
        val text = load(nb.id)
        if (text.keys.retainAll(nb.pageIds.toSet())) save(nb.id, text)
    }

    /** Null if recognition itself failed (the page is then retried on the next pass). */
    private fun recognize(pen: List<PageStroke>): List<TextLine>? {
        if (pen.isEmpty()) return emptyList()
        val r = recognizer ?: DigitalInkRecognition.getClient(
            DigitalInkRecognizerOptions.builder(model).setMaxResultCount(MAX_CANDIDATES).build(),
        ).also { recognizer = it }
        val boxes = pen.map { s -> PageEdits.bounds(s)?.let { TextLines.Box(it.left, it.top, it.right, it.bottom) } }
        val out = ArrayList<TextLine>()
        var before = ""
        val input = StrokeInput()
        // A page of real notes has a few dozen lines; a crafted one must not hold the thread for hours.
        for (group in TextLines.group(boxes).take(MAX_LINES_PER_PAGE)) {
            val ink = Ink.builder()
            var time = 0L
            val box = RectF()
            for (i in group) {
                val stroke = pen[i].stroke
                val inputs = stroke.inputs
                if (inputs.size == 0) continue
                val builder = Ink.Stroke.builder()
                for (k in 0 until inputs.size) {
                    inputs.populate(k, input)
                    builder.addPoint(Ink.Point.create(input.x, input.y, time + input.elapsedTimeMillis))
                }
                time += inputs.get(inputs.size - 1).elapsedTimeMillis + STROKE_PAUSE_MS
                ink.addStroke(builder.build())
                boxes[i]?.let { box.union(it.left, it.top, it.right, it.bottom) }
            }
            if (ink.isEmpty) continue
            val context = RecognitionContext.builder()
                .setPreContext(before.takeLast(PRE_CONTEXT))
                .setWritingArea(WritingArea(box.width().coerceAtLeast(1f), box.height().coerceAtLeast(1f)))
                .build()
            val result = runCatching { Tasks.await(r.recognize(ink.build(), context), RECOGNIZE_TIMEOUT_S, TimeUnit.SECONDS) }
                .getOrElse { return null }
            val texts = result.candidates.map { it.text.trim() }.filter { it.isNotEmpty() }
            if (texts.isEmpty()) continue
            out += TextLine(texts[0], texts.drop(1), box, group)
            before = texts[0]
        }
        return out
    }

    /** Cheap fingerprint of the ink: changes when strokes are added, erased or moved. */
    private fun signature(pen: List<PageStroke>): String {
        var h = 1125899906842597L
        val input = StrokeInput()
        for (s in pen) {
            val inputs = s.stroke.inputs
            h = 31 * h + inputs.size
            if (inputs.size == 0) continue
            for (k in intArrayOf(0, inputs.size / 2, inputs.size - 1)) {
                inputs.populate(k, input)
                h = 31 * h + (input.x * 10).toInt()
                h = 31 * h + (input.y * 10).toInt()
            }
        }
        return "${pen.size}:${java.lang.Long.toHexString(h)}"
    }

    private fun load(nbId: String): MutableMap<String, PageText> = cache.getOrPut(nbId) {
        val json = repo.loadTextIndex(nbId) ?: return@getOrPut HashMap()
        runCatching {
            val pages = JSONObject(json)
            pages.keys().asSequence().associateWithTo(HashMap()) { pageId ->
                val p = pages.getJSONObject(pageId)
                val lines = p.getJSONArray("lines")
                PageText(p.getString("sig"), lines = List(lines.length()) { i ->
                    val l = lines.getJSONObject(i)
                    val b = l.getJSONArray("b")
                    val alts = l.optJSONArray("a") ?: JSONArray()
                    TextLine(
                        l.getString("t"),
                        List(alts.length()) { alts.getString(it) },
                        RectF(b.getDouble(0).toFloat(), b.getDouble(1).toFloat(), b.getDouble(2).toFloat(), b.getDouble(3).toFloat()),
                    )
                }, stamp = p.optString("f").ifEmpty { null })
            }
        }.getOrDefault(HashMap())
    }

    private fun save(nbId: String, text: Map<String, PageText>) {
        val pages = JSONObject()
        for ((pageId, page) in text) {
            val lines = JSONArray()
            for (l in page.lines) {
                lines.put(
                    JSONObject()
                        .put("t", l.text)
                        .put("a", JSONArray(l.alternatives))
                        .put("b", JSONArray(listOf(l.box.left, l.box.top, l.box.right, l.box.bottom).map { it.toDouble() })),
                )
            }
            pages.put(pageId, JSONObject().put("sig", page.signature).put("lines", lines).apply { page.stamp?.let { put("f", it) } })
        }
        repo.saveTextIndexAsync(nbId, pages.toString())
    }

    private companion object {
        const val SETTLE_MS = 1500L
        /** Lecture phrases found in one notebook, at most. */
        const val MAX_SPEECH_HITS = 50
        const val MAX_CANDIDATES = 3
        const val PRE_CONTEXT = 20
        const val STROKE_PAUSE_MS = 150L
        const val RECOGNIZE_TIMEOUT_S = 20L
        const val MAX_LINES_PER_PAGE = 200
    }
}

/** Model download given up after this long (slow or blocked internet); «Включить» tries again. */
private const val DOWNLOAD_TIMEOUT_MS = 5 * 60_000L
