package dev.inknotes.ui

import dev.inknotes.data.tr
import kotlin.math.abs
import android.content.ContentResolver
import dev.inknotes.data.PdfGeometry
import dev.inknotes.data.PdfPageRef
import dev.inknotes.data.PdfText
import dev.inknotes.data.PdfWord
import dev.inknotes.data.PdfWords
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import dev.inknotes.data.InkKind
import dev.inknotes.data.DashStyle
import dev.inknotes.data.FillPattern
import dev.inknotes.data.HatchStyle
import dev.inknotes.data.Notebook
import dev.inknotes.data.NotebookRepository
import dev.inknotes.data.PageBackground
import dev.inknotes.data.PageSize
import dev.inknotes.data.PageImage
import dev.inknotes.data.PageStroke
import dev.inknotes.data.PageContent
import dev.inknotes.data.PaperKind
import dev.inknotes.data.PdfExporter
import dev.inknotes.data.PdfPages
import dev.inknotes.editor.EraserMode
import dev.inknotes.editor.PageDocument
import dev.inknotes.editor.PageEditorView
import dev.inknotes.editor.PdfRegion
import dev.inknotes.editor.PageRenderer
import dev.inknotes.editor.PageEdits
import dev.inknotes.editor.PenButtonBinding
import dev.inknotes.editor.Stamps
import dev.inknotes.editor.Tool
import dev.inknotes.search.HandwritingIndex
import dev.inknotes.search.SearchHit
import dev.inknotes.math.MathNotes
import dev.inknotes.math.PageAnswer
import dev.inknotes.math.Correct
import dev.inknotes.math.FixStore
import dev.inknotes.math.Printer
import dev.inknotes.search.TextLine
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * State of an open notebook: tool settings, the pages shown by [PageEditorView], one undo
 * history across all pages, page thumbnails, autosave, PDF export and `.inknote` sharing.
 */
class EditorController(
    private val repo: NotebookRepository,
    notebook: Notebook,
    val penButton: PenButtonBinding,
    private val prefs: AppPrefs,
    dark: Boolean,
    val handwriting: HandwritingIndex,
    val math: MathNotes,
) : PageEditorView.Listener, PageEditorView.PageSource {

    var dark by mutableStateOf(dark)
        private set

    /**
     * The paper is dark (theme or chosen colour): the palette of dark paper is offered. Colours
     * are never changed for the paper — each paper has its own palette instead.
     */
    val paperDark get() = notebook.background(dark).color?.let(dev.inknotes.editor.PaperStyle::isDark) ?: dark

    // The writer's own colours, one list for light paper and one for dark, in the order added.
    private var lightColors by mutableStateOf(prefs.colors(false))
    private var darkColors by mutableStateOf(prefs.colors(true))

    /** The custom colours of the palette in use. */
    val recentColors: List<Int> get() = if (paperDark) darkColors else lightColors

    private fun setRecentColors(value: List<Int>) {
        if (paperDark) darkColors = value else lightColors = value
        prefs.setColors(paperDark, value)
    }

    var importingPhoto by mutableStateOf(false)
        private set

    /** Short-lived message about export/share progress (shown in the toolbar). */
    var status by mutableStateOf<String?>(null)
        private set

    var notebook by mutableStateOf(notebook)
        private set

    /** Page in the middle of the screen. */
    var pageIndex by mutableIntStateOf(0)
        private set
    var tool by mutableStateOf(Tool.PEN)
        private set
    /** The paper whose palette the tools' colours are from (to follow a change of theme). */
    private var paletteDark = paperDark

    var penColor by mutableIntStateOf(penColors(paperDark)[0])
        private set
    var penSize by mutableFloatStateOf(prefs.toolSize("pen", PEN_RANGE.default).coerceIn(PEN_RANGE.min, PEN_RANGE.max))
        private set
    var fountainColor by mutableIntStateOf(penColors(paperDark)[0])
        private set
    var fountainSize by mutableFloatStateOf(prefs.toolSize("fountain", FOUNTAIN_RANGE.default).coerceIn(FOUNTAIN_RANGE.min, FOUNTAIN_RANGE.max))
        private set
    var neonColor by mutableIntStateOf(NEON_COLORS[0])
        private set
    var neonSize by mutableFloatStateOf(prefs.toolSize("neon", NEON_RANGE.default).coerceIn(NEON_RANGE.min, NEON_RANGE.max))
        private set
    var highlighterColor by mutableIntStateOf(HIGHLIGHTER_COLORS[0])
        private set
    var spoilerColor by mutableIntStateOf(SPOILER_COLORS[0])
        private set
    var spoilerSize by mutableFloatStateOf(prefs.toolSize("spoiler", SPOILER_RANGE.default).coerceIn(SPOILER_RANGE.min, SPOILER_RANGE.max))
        private set

    /** The pen line follows the pressure; off, it is one width all along. */
    var penPressure by mutableStateOf(prefs.penPressure)
        private set

    fun togglePenPressure() {
        penPressure = !penPressure
        prefs.penPressure = penPressure
        syncView()
        showStatus(if (penPressure) tr("Ручка чувствует нажим", "The pen responds to pressure") else tr("Ручка без нажима: линия одной толщины", "Pen without pressure: lines of one width"))
    }

    /** The zoom window is open at the bottom of the page. */
    var zoomPadOpen by mutableStateOf(false)
        private set

    fun toggleZoomPad() {
        val v = view ?: return
        if (v.zoomPadOpen) v.closeZoomPad() else v.openZoomPad()
    }

    override fun onZoomPadChanged(open: Boolean) {
        zoomPadOpen = open
        if (open && tool != Tool.PEN && tool != Tool.FOUNTAIN && tool != Tool.HIGHLIGHTER && tool != Tool.NEON && tool != Tool.SPOILER) selectTool(Tool.PEN)
    }

    /** A zigzag over writing erases it. */
    var scribbleErase by mutableStateOf(prefs.scribbleErase)
        private set

    fun toggleScribbleErase() {
        scribbleErase = !scribbleErase
        prefs.scribbleErase = scribbleErase
        syncView()
    }

    /** The ruler is lying on the page. */
    /** Where the buttons are; read again on attach, as another tab may have changed it. */
    var toolbar by mutableStateOf(dev.inknotes.data.ToolbarLayout.decode(prefs.toolbarLayout))
        private set

    fun changeToolbar(layout: dev.inknotes.data.ToolbarLayout) {
        toolbar = layout
        prefs.toolbarLayout = layout.encode()
    }

    /** The choice of a ready-made layout, offered the first time a notebook is opened. */
    var toolbarIntro by mutableStateOf(!prefs.toolbarIntroShown)
        private set

    /** Tablet-ergonomic side rails (left tools, right actions, floating selection bar). */
    var sideBars by mutableStateOf(prefs.sideBars)
        private set

    fun toggleSideBars(on: Boolean) {
        sideBars = on
        prefs.sideBars = on
    }

    /** Inline "+" button on the canvas for quick WYSIWYM semantic blocks. */
    var inlineBlocks by mutableStateOf(prefs.inlineBlocks)
        private set

    fun toggleInlineBlocks(on: Boolean) {
        inlineBlocks = on
        prefs.inlineBlocks = on
    }

    /** Re-reads layout toggles from prefs (after returning from library settings). */
    fun syncLayoutPrefs() {
        sideBars = prefs.sideBars
        inlineBlocks = prefs.inlineBlocks
    }

    /** Selection rectangle in view pixels (for the floating context bar in side-bars mode). */
    var selectionViewBox by mutableStateOf<android.graphics.RectF?>(null)
        private set

    fun closeToolbarIntro() {
        toolbarIntro = false
        prefs.toolbarIntroShown = true
    }

    var rulerShown by mutableStateOf(false)
        private set

    fun toggleRuler() {
        rulerShown = view?.toggleRuler(protractor = false) ?: false
    }

    /** The protractor is lying on the page (the ruler may lie there too). */
    var protractorShown by mutableStateOf(false)
        private set

    fun toggleProtractor() {
        protractorShown = view?.toggleRuler(protractor = true) ?: false
        if (protractorShown) showStatus(tr("Транспортир: пальцами двигать и поворачивать, пером — линия по низу или дуга по краю, наведите перо — угол", "Protractor: move and turn it with fingers; with the pen draw a line along the base or an arc along the edge; hover the pen to see the angle"))
    }

    /** The pen draws circles with the compass. */
    var compassOn by mutableStateOf(false)
        private set

    fun toggleCompass() {
        compassOn = !compassOn
        view?.compassOn = compassOn
        if (compassOn) showStatus(tr("Циркуль: перо в центр, тяните до радиуса и отпустите — окружность; обведите часть круга — дуга", "Compass: pen at the centre, drag out to the radius and let go for a circle; trace part of it for an arc"))
    }

    /** A request to the screen from a key (open search, export, print, the timer); the screen clears it. */
    var uiRequest by mutableStateOf<String?>(null)

    private var clip: dev.inknotes.editor.PageEditorView.Clip? = null
    private var clipPage = -1

    fun copySelection(cut: Boolean = false) {
        val v = view ?: return
        val c = v.copySelection() ?: return
        clip = c
        clipPage = v.selectionPageIndex
        if (cut) v.deleteSelection()
        showStatus(if (cut) tr("Вырезано", "Cut") else tr("Скопировано", "Copied"))
    }

    fun pasteClip() {
        val c = clip ?: return showStatus(tr("Сначала скопируйте выделенное (Ctrl+C)", "Copy a selection first (Ctrl+C)"))
        val v = view ?: return
        selectTool(Tool.LASSO)
        v.paste(pageIndex, c, samePlace = pageIndex == clipPage)
    }

    /** A tool chosen by holding its key: back to the one before when the key is let go. */
    private var heldKey = -1
    private var heldSince = 0L
    private var toolBeforeKey: Tool? = null

    /**
     * Keyboard shortcuts, for keys nothing else on the screen took (a text field gets its letters).
     * Ctrl+Z / Ctrl+Shift+Z / Ctrl+Y, Ctrl+C / X / V / D, Delete, Ctrl+F, Ctrl+P, Ctrl+E,
     * PageUp / PageDown; P, H, E, L, N without Ctrl choose a tool (held: only while held).
     */
    fun handleShortcut(e: KeyEvent): Boolean {
        val ctrl = e.isCtrlPressed || e.isMetaPressed
        val toolKeys = mapOf(
            KeyEvent.KEYCODE_P to Tool.PEN,
            KeyEvent.KEYCODE_H to Tool.HIGHLIGHTER,
            KeyEvent.KEYCODE_E to Tool.ERASER,
            KeyEvent.KEYCODE_L to Tool.LASSO,
            KeyEvent.KEYCODE_N to Tool.NEON,
        )
        if (!ctrl && !e.isAltPressed && e.keyCode in toolKeys) {
            val t = toolKeys.getValue(e.keyCode)
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) {
                heldKey = e.keyCode
                heldSince = e.eventTime
                toolBeforeKey = tool
                selectTool(t)
            } else if (e.action == KeyEvent.ACTION_UP && heldKey == e.keyCode) {
                // Held longer than a tap: the tool was for that moment only.
                if (e.eventTime - heldSince > HOLD_KEY_MS) toolBeforeKey?.let(::selectTool)
                heldKey = -1
            }
            return true
        }
        if (e.action != KeyEvent.ACTION_DOWN) return false
        when {
            ctrl && e.keyCode == KeyEvent.KEYCODE_Z && e.isShiftPressed -> redo()
            ctrl && e.keyCode == KeyEvent.KEYCODE_Z -> undo()
            ctrl && e.keyCode == KeyEvent.KEYCODE_Y -> redo()
            ctrl && e.keyCode == KeyEvent.KEYCODE_C -> copySelection()
            ctrl && e.keyCode == KeyEvent.KEYCODE_X -> copySelection(cut = true)
            ctrl && e.keyCode == KeyEvent.KEYCODE_V -> pasteClip()
            ctrl && e.keyCode == KeyEvent.KEYCODE_D -> duplicateSelection()
            ctrl && e.keyCode == KeyEvent.KEYCODE_F -> uiRequest = "search"
            ctrl && e.keyCode == KeyEvent.KEYCODE_P -> uiRequest = "print"
            ctrl && e.keyCode == KeyEvent.KEYCODE_E -> uiRequest = "export"
            ctrl && e.keyCode == KeyEvent.KEYCODE_T -> uiRequest = "timer"
            !ctrl && (e.keyCode == KeyEvent.KEYCODE_DEL || e.keyCode == KeyEvent.KEYCODE_FORWARD_DEL) && selectionCount > 0 -> deleteSelection()
            e.keyCode == KeyEvent.KEYCODE_PAGE_DOWN -> goToPage(pageIndex + 1)
            e.keyCode == KeyEvent.KEYCODE_PAGE_UP -> goToPage(pageIndex - 1)
            else -> return false
        }
        return true
    }

    fun flipSelection(horizontal: Boolean) = view?.flipSelection(horizontal)

    /** The selected lines follow the shapes they touch (or stop following): mixed or off → on. */
    fun toggleBinding() {
        val on = selectionBound != true
        view?.bindSelection(on)
        showStatus(
            if (on) tr("Линии привязаны: концы следуют за фигурами, которых касаются", "Lines bound: their ends follow the shapes they touch")
            else tr("Линии отвязаны", "Lines unbound"),
        )
    }

    /** «Выровнять почерк»: the selected handwriting straightened; undo brings it back. */
    fun tidySelection() {
        if (view?.tidySelection() != true) showStatus(tr("Почерк уже ровный", "The handwriting is already straight"))
    }

    fun addToTable(row: Boolean) = view?.addToTable(row)

    /**
     * Sums and averages of the selected table, written as text beside it: under each column
     * and to the right of each row with at least two numbers. The text is the table's colour.
     */
    fun tableTotals() {
        val v = view ?: return
        val (grid, ink, page) = v.selectedTable() ?: return
        when (math.state) {
            MathNotes.State.Ready -> Unit
            MathNotes.State.Downloading -> return showStatus(tr("Скачивается распознавание, подождите немного", "Recognition is downloading, wait a little"))
            // Turning recognition on also turns on answers on every page: the user's choice,
            // not a side effect of one button.
            else -> return showStatus(tr("Итогам нужно распознавание: включите «Ответы после „=“» и нажмите «Итоги» снова", "Totals need recognition: turn on “Answers after =” and press “Totals” again"))
        }
        val color = v.selectedInk().groupingBy { it.stroke.brush.colorIntArgb }.eachCount().maxByOrNull { it.value }?.key ?: penColor
        status = tr("Читаю таблицу…", "Reading the table…")
        // By id: pages added or deleted while it reads move the table's number.
        val pageId = notebook.pageIds.getOrNull(page) ?: return
        math.tableSums(grid.rows, grid.cols, ink) { result ->
            status = null
            val at = notebook.pageIds.indexOf(pageId)
            if (at < 0) return@tableSums showStatus(tr("Страница с таблицей удалена", "The page with the table was deleted"))
            if (result == null || (result.rows.all { it == null } && result.cols.all { it == null })) {
                return@tableSums showStatus(tr("Не нашлось чисел: нужно хотя бы два в строке или столбце", "No numbers found: at least two in a row or column are needed"))
            }
            val rowH = grid.rows.zipWithNext { a, b -> b - a }.sorted().let { it[it.size / 2] }
            val size = (rowH * 0.32f).coerceIn(10f, 60f)
            val pad = size * 0.4f
            fun text(t: dev.inknotes.math.TableSums.Total): String = runCatching {
                "Σ " + dev.inknotes.math.Printer.number(t.sum) + "\n" + tr("ср. ", "avg ") + dev.inknotes.math.Printer.number(t.mean)
            }.getOrDefault("?")
            val boxes = ArrayList<PageImage>()
            for ((c, t) in result.cols.withIndex()) {
                if (t == null) continue
                val w = (grid.cols[c + 1] - grid.cols[c] - pad).coerceAtLeast(size * 3)
                boxes += dev.inknotes.editor.TextBoxes.box(dev.inknotes.data.PageText(text(t), size, color), grid.cols[c] + pad / 2, grid.bottom + pad, w)
            }
            for ((r, t) in result.rows.withIndex()) {
                if (t == null) continue
                boxes += dev.inknotes.editor.TextBoxes.box(dev.inknotes.data.PageText(text(t), size, color), grid.right + pad, grid.rows[r] + pad / 2, size * 8)
            }
            (view ?: return@tableSums).insert(at, images = boxes)
            showStatus(tr("Итоги: чисел в таблице ${result.numbers}. Отменить — кнопкой «Отменить»", "Totals: ${result.numbers} numbers in the table. Undo removes them"))
        }
    }

    fun removeFromTable(row: Boolean) {
        if (view?.removeFromTable(row) == false) showStatus(if (row) tr("В таблице одна строка", "The table has one row") else tr("В таблице один столбец", "The table has one column"))
    }

    /** The eyedropper is waiting for a touch on the page. */
    var pickingColor by mutableStateOf(false)
        private set
    var highlighterSize by mutableFloatStateOf(prefs.toolSize("highlighter", HIGHLIGHTER_RANGE.default).coerceIn(HIGHLIGHTER_RANGE.min, HIGHLIGHTER_RANGE.max))
        private set
    /** Highlighter passes over text are made level and fitted behind the letters. */
    var straightHighlighter by mutableStateOf(prefs.straightHighlighter)
        private set

    fun toggleStraightHighlighter() {
        straightHighlighter = !straightHighlighter
        prefs.straightHighlighter = straightHighlighter
        view?.straightHighlighter = straightHighlighter
    }

    var eraserSize by mutableFloatStateOf(prefs.toolSize("eraser", ERASER_RANGE.default).coerceIn(ERASER_RANGE.min, ERASER_RANGE.max))
        private set
    var eraserMode by mutableStateOf(EraserMode.WHOLE)
        private set

    /** What the eraser takes (everything, only the marker…); back to everything when the notebook is opened. */
    var eraserTarget by mutableStateOf(dev.inknotes.editor.EraserTarget.ALL)
        private set

    fun selectEraserTarget(t: dev.inknotes.editor.EraserTarget) {
        eraserTarget = t
        syncView()
    }
    var fillPattern by mutableStateOf(prefs.hatchPattern)
        private set
    var fillStyle by mutableStateOf(prefs.hatchStyle)
        private set

    /** Fills among the lasso selection (they can be restyled). */
    var selectedFills by mutableIntStateOf(0)
        private set

    /** The selection is a table: rows and columns can be added. */
    var selectionIsTable by mutableStateOf(false)
        private set

    /** Kinds of line among the selection that its line type can be changed from; empty: none. */
    var selectionLineKinds by mutableStateOf<Set<InkKind>>(emptySet())
        private set

    /** Straight or dashed lines are selected: whether they follow shapes (null: mixed or none). */
    var selectionCanBind by mutableStateOf(false)
        private set
    var selectionBound by mutableStateOf<Boolean?>(null)
        private set
    var fillColor by mutableIntStateOf(fillColors(paperDark)[0])
        private set
    var selectionCount by mutableIntStateOf(0)
        private set
    var hasPendingArea by mutableStateOf(false)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var learningPenButton by mutableStateOf(false)
    var penButtonLabel by mutableStateOf(penButton.describe())
        private set

    /** Page thumbnails by page id; filled lazily by [requestThumbnail]. */
    val thumbnails = mutableStateMapOf<String, ImageBitmap>()

    /** Bumped when page contents changed, so visible thumbnails ask for a refresh. */
    var thumbnailTick by mutableIntStateOf(0)
        private set

    private var lastInkTool = Tool.PEN
    private var lastPenButtonPress = 0L
    private var view: PageEditorView? = null
    private val docs = HashMap<String, PageDocument>()
    private val savedRevision = HashMap<String, Int>()
    private val handler = Handler(Looper.getMainLooper())
    private val saveRunnable = Runnable { flush() }
    private val thumbnailRunnable = Runnable { thumbnailTick++ }

    // Answers after "=" by page id, and the page revision they were computed from.
    private val mathAnswers = HashMap<String, List<PageAnswer>>()
    private val mathKnobs = HashMap<String, List<dev.inknotes.math.Knob>>()
    private val mathRevision = HashMap<String, Int>()
    private val mathRunnable = Runnable { requestMath() }
    private var mathQuietUntil = 0L

    // One history for the whole notebook: which page to undo/redo next.
    private class HiddenAnswer(val pageId: String, val hideKey: String, val answer: PageAnswer)
    private class HistoryStep(
        val pages: List<String>,
        val hidden: List<HiddenAnswer> = emptyList(),
        val beforeSelection: PageEditorView.SelectionSnapshot? = null,
        var afterSelection: PageEditorView.SelectionSnapshot? = null,
    ) {
        val isEmpty get() = pages.isEmpty() && hidden.isEmpty()
    }

    /** History steps: pages edited and/or answers erased (more than one page when a selection moved between pages). */
    private val undoPages = ArrayDeque<HistoryStep>()
    private val redoPages = ArrayDeque<HistoryStep>()

    /** Pages edited inside [editsTogether], recorded as one step at its end. */
    private var group: MutableList<String>? = null
    private var groupBeforeSelection: PageEditorView.SelectionSnapshot? = null
    /** The step just recorded, waiting for [onDocumentChanged] (after reselect/clearSelection) to capture its post-edit selection. */
    private var pendingSelectionStep: HistoryStep? = null

    private val photoCache = HashMap<String, Bitmap?>()
    private val pdfPages = PdfPages(repo)
    private val pdfBitmaps = HashMap<String, Bitmap>()
    private val pdfPending = HashSet<String>()

    private val thumbExec = dev.inknotes.data.idleExecutor("thumbnails", background = true)
    private val loader = dev.inknotes.data.idleExecutor("page-load")
    private val loading = HashSet<String>()

    /** Reads under way (see [loadedDocument]): a pen touch can wait for one ([awaitDocument]). */
    private val loads = HashMap<String, java.util.concurrent.Future<dev.inknotes.data.PageContent?>>()

    @Volatile
    private var visiblePage = 0

    private val savingRevision = HashMap<String, Int>()
    private var closed = false
    var closeAfterRecording = false
    private val onMathReady: () -> Unit = { if (!closed) requestMath() }

    // Pictures placed on pages, decoded off the main thread; LruCache is thread-safe, the
    // thumbnail thread reads it too.
    private val imageCache = object : LruCache<String, Bitmap>(IMAGE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val imagePending = HashSet<String>()
    private val imageExec = dev.inknotes.data.idleExecutor("page-images")
    var importingImage by mutableStateOf(false)
        private set
    private val thumbRevision = HashMap<String, Int>()

    /** Search hit to show once the view is attached (notebook opened from library search). */
    var pendingHit: SearchHit? = null

    /** Page to show when the editor first appears (a quick note: the empty page at the end). */
    /** New elements go onto this notebook's active layer (see [dev.inknotes.data.Layers.active]). */
    fun activateLayer() {
        dev.inknotes.data.Layers.active = notebook.activeLayer
    }

    /** Two notebooks side by side: this one's tool bar is hidden for room (the pen keeps its tool). */
    var toolsHidden by mutableStateOf(false)

    var openAtPage: Int? = null

    fun attach(v: PageEditorView) {
        view = v
        // Just opened: the pen first, then reading the formulas and indexing (they took the
        // cores in the first seconds, and writing stuttered).
        val now = android.os.SystemClock.uptimeMillis()
        mathQuietUntil = now + OPEN_QUIET_MS
        handwriting.quietUntil = maxOf(handwriting.quietUntil, now + OPEN_QUIET_MS)
        toolbar = dev.inknotes.data.ToolbarLayout.decode(prefs.toolbarLayout)
        toolbarIntro = !prefs.toolbarIntroShown
        dev.inknotes.data.Layers.active = notebook.activeLayer
        rulerShown = false
        protractorShown = false
        v.listener = this
        v.dark = dark
        syncView()
        applyBackground()
        v.source = this
        updateUndo()
        pendingHit?.let(::showHit)
        val start = openAtPage
        if (start != null) handler.post { view?.scrollToPage(start, 0f) }
        else if (pendingHit == null) returnPlace?.let { (page, place) -> handler.post { view?.restorePagePlace(page, place) } }
        pendingHit = null
        openAtPage = null
        math.addOnReady(onMathReady)
        handler.post(mathRunnable)
    }

    /**
     * The editor screen went away (another tab, or the library): the notebook stays open.
     * [from]: the view that screen showed. A newer view may already be attached (two panes
     * changing places make the new view before the old one is gone): then it is left alone.
     */
    fun detach(from: PageEditorView? = null) {
        flush()
        if (from != null && view !== from) return
        // Where it was, to come back to in this tab.
        view?.let { v -> returnPlace = pageIndex to (v.pagePlace(pageIndex) ?: 0f) }
        math.removeOnReady(onMathReady)
        handler.removeCallbacks(mathRunnable)
        handler.removeCallbacks(growRunnable)
        view?.listener = null
        view = null
        zoomPadOpen = false
        sleep()
    }

    /**
     * The tab is out of sight: it keeps only the page it was left on (and pages with an undo
     * history, which lives in the page) — everything else is read again when it is shown. Its
     * threads end by themselves when idle ([dev.inknotes.data.idleExecutor]).
     */
    private fun sleep() {
        val here = notebook.pageIds.getOrNull(pageIndex)
        val drop = docs.filter { (id, doc) -> id != here && savedRevision[id] == doc.revision && !doc.canUndo && !doc.canRedo }.keys
        for (id in drop) {
            docs.remove(id)
            mathAnswers.remove(id)
            mathRaw.remove(id)
            mathRevision.remove(id)
        }
        // Pages still being read: cancel only those not yet started, so running reads never duplicate.
        val itLoads = loads.entries.iterator()
        while (itLoads.hasNext()) {
            val (id, f) = itLoads.next()
            if (f.cancel(false)) {
                itLoads.remove()
                loading.remove(id)
            }
        }
        thumbnails.clear()
        thumbRevision.clear()
        photoCache.clear()
        pdfBitmaps.clear()
        pdfPending.clear()
        imageCache.evictAll()
        imagePending.clear()
        pdfPages.trim()
        pdfTextPages.clear()
        pdfWordCache.clear()
        pdfTextPending.clear()
        pdfText?.close()
        pdfText = null
    }

    /** The notebook's tab is closed: nothing of it runs any more. */
    fun close() {
        if (closed) return
        stopRecording()
        stopPlaying()
        detach()
        closed = true
        handler.removeCallbacksAndMessages(null)
        pdfPages.close()
        pdfText?.close()
        thumbExec.shutdown()
        loader.shutdown()
        imageExec.shutdown()
        cardExec.shutdown()
    }

    /** Page and its place on screen when the tab was left. */
    private var returnPlace: Pair<Int, Float>? = null

    // ------------------------------------------------------------ page source

    override val pageCount get() = notebook.pageIds.size

    override fun pageHeight(index: Int): Float = notebook.pageHeightUnits(notebook.pageIds[index])

    /** Millimetres of paper per page unit on page [index]. */
    fun mmPerUnit(index: Int = pageIndex): Float {
        val id = notebook.pageIds[index.coerceIn(0, notebook.pageIds.lastIndex)]
        return notebook.pageWidthMm(id) / notebook.pageWidthUnits(id)
    }

    override fun pageWidth(index: Int): Float = notebook.pageWidthUnits(notebook.pageIds[index])

    override fun document(index: Int): PageDocument = docFor(notebook.pageIds[index])

    override fun pdfBitmap(index: Int): Bitmap? {
        val pageId = notebook.pageIds[index]
        pdfBitmaps[pageId]?.let { return it }
        val ref = notebook.pdfPages[pageId] ?: return null
        val v = view ?: return null
        if (pdfPending.add(pageId)) {
            val widthPx = (v.resources.displayMetrics.widthPixels * PDF_RENDER_SCALE).toInt().coerceAtMost(MAX_PDF_WIDTH_PX)
            pdfTextPage(ref)
            pdfPages.renderAsync(notebook, ref, widthPx, pdfDark) { bitmap ->
                pdfPending.remove(pageId)
                if (bitmap != null && view === v) {
                    pdfBitmaps[pageId] = bitmap
                    v.refresh()
                }
            }
        }
        return null
    }

    override fun pdfRegion(index: Int): PdfRegion? {
        val nb = notebook
        val ref = nb.pdfPages[nb.pageIds[index]] ?: return null
        val pages = pdfPages
        val dark = pdfDark
        return PdfRegion { fullWidthPx, left, top, w, h -> pages.renderRegionBlocking(nb, ref, fullWidthPx, left, top, w, h, dark) }
    }

    override fun image(file: String): Bitmap? {
        if (file.startsWith(PageImage.TEXT_PREFIX)) return null
        imageCache.get(file)?.let { return it }
        val nb = notebook
        if (imagePending.add(file)) {
            runCatching {
                imageExec.execute {
                    val bitmap = repo.loadImage(nb, file)
                    handler.post {
                        imagePending.remove(file)
                        if (bitmap != null) {
                            imageCache.put(file, bitmap)
                            view?.refresh()
                        }
                    }
                }
            }
        }
        return null
    }

    // ---------------------------------------------------------------- insert

    /** Copies the picked picture into the notebook and places it, selected, on the current page. */
    fun insertImage(uri: Uri, resolver: ContentResolver) {
        importingImage = true
        repo.importImageWhy(notebook, uri, resolver) { result, why ->
            importingImage = false
            // Why, as the system said it: what to send when a picture will not go in.
            val (file, pxW, pxH) = result ?: return@importImageWhy showStatus(tr("Не удалось вставить картинку", "Could not insert the picture") + (why?.let { " ($it)" } ?: ""))
            // About 40% of the page width, smaller pictures not upscaled past 2× their pixels.
            placeNewImage(file, pxW, pxH, pageIndex)
        }
    }

    /** A stamp at the middle of the screen, selected so it can be dragged into place. */
    // ------------------------------------------------------------------- sound

    /** When the recording under way began (ms since 1970), or null. */
    var recordingSince by mutableStateOf<Long?>(null)
        private set
    private var recorder: android.media.MediaRecorder? = null
    private var recordingFile: File? = null
    private val pendingMarks = ArrayList<dev.inknotes.data.AudioMark>()

    /** Playing: which recording; [playPosition] polled by the screen. */
    var playing by mutableStateOf<dev.inknotes.data.Recording?>(null)
        private set
    var playPaused by mutableStateOf(false)
        private set
    private var player: android.media.MediaPlayer? = null

    /**
     * A finger tap on writing made during a recording plays it from that moment; such places
     * are underlined. On by itself in a notebook that has them (it was hidden behind a switch
     * before 0.35, so recordings looked as if nothing could be heard from them).
     */
    var listenByTouch by mutableStateOf(notebook.audioMarks.isNotEmpty())
        private set

    fun toggleListenByTouch() {
        listenByTouch = !listenByTouch
        if (listenByTouch && notebook.audioMarks.isEmpty()) showStatus(tr("Пока нечего слушать: запишите звук и пишите во время записи", "Nothing to listen to yet: record sound and write while recording"))
        view?.refresh()
    }

    fun startRecording(context: Context) {
        if (recorder != null) return
        stopPlaying()
        val file = repo.newRecordingFile(notebook)
        val r = if (android.os.Build.VERSION.SDK_INT >= 31) android.media.MediaRecorder(context) else @Suppress("DEPRECATION") android.media.MediaRecorder()
        val ok = runCatching {
            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            // AAC in ADTS frames, not an MP4 box: MP4 is readable only once the recorder has
            // finished it, while ADTS plays up to wherever it was cut off (the app killed in the
            // middle of a lecture). The name stays .m4a: players go by the contents.
            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.AAC_ADTS)
            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(file.path)
            r.prepare()
            r.start()
        }.isSuccess
        if (!ok) {
            runCatching { r.release() }
            file.delete()
            showStatus(tr("Не удалось начать запись", "Could not start recording"))
            return
        }
        recorder = r
        recordingFile = file
        pendingMarks.clear()
        val since = System.currentTimeMillis()
        recordingSince = since
        repo.saveRecordingJournal(notebook, file.name, since, emptyList())
        // Keeps the microphone with the app when the screen goes off or another app is opened.
        appContext = context.applicationContext
        RecordingService.onStopRequested = { stopRecording() }
        RecordingService.onNotKept = { if (recorder != null) showStatus(RECORDING_ON_SCREEN_ONLY) }
        if (!RecordingService.start(context.applicationContext, notebook.title)) showStatus(RECORDING_ON_SCREEN_ONLY)
    }

    /** For stopping the recording service from wherever the recording is stopped. */
    private var appContext: Context? = null

    fun stopRecording() {
        val r = recorder ?: return
        val since = recordingSince ?: return
        val file = recordingFile ?: return
        recorder = null
        recordingSince = null
        recordingFile = null
        RecordingService.onStopRequested = null
        RecordingService.onNotKept = null
        appContext?.let(RecordingService::stop)
        val ok = runCatching { r.stop() }.isSuccess
        runCatching { r.release() }
        repo.endRecordingJournal(notebook, file.name)
        if (!ok && file.length() < MIN_RECORDING_BYTES) {
            // Stopped right after starting: nothing was recorded.
            file.delete()
            if (closeAfterRecording && !closed) close()
            return
        }
        // A stop that failed (a call came, the system took the microphone) still keeps what was
        // recorded up to then: AAC in ADTS frames plays without being finished.
        if (!ok) showStatus(tr("Запись прервана системой — сохранено то, что успело записаться", "The recording was interrupted by the system — what was recorded so far is saved"))
        val rec = dev.inknotes.data.Recording(file.name, since, System.currentTimeMillis() - since)
        val marks = pendingMarks.toList()
        notebook = repo.addRecording(notebook, rec, marks)
        pendingMarks.clear()
        if (marks.isNotEmpty()) {
            listenByTouch = true
            showStatus(tr("Запись сохранена. Написанное во время неё подчёркнуто оранжевым — коснитесь пальцем, и включится звук", "Recording saved. Writing made during it is underlined in orange — touch it with a finger to play the sound"))
        } else {
            showStatus(tr("Запись сохранена. Во время неё ничего не написано — слушайте её в «Записи звука…»", "Recording saved. Nothing was written during it — listen to it in “Sound recordings…”"))
        }
        view?.refresh()
        if (closeAfterRecording && !closed) close()
    }

    override fun onInkAdded(page: Int, bounds: android.graphics.RectF) {
        val since = recordingSince ?: return
        val file = recordingFile ?: return
        val pageId = notebook.pageIds.getOrNull(page) ?: return
        val at = System.currentTimeMillis() - since
        val last = pendingMarks.lastOrNull()
        // Strokes of one word or formula, written one after another, are one mark.
        if (last != null && last.pageId == pageId && at - last.atMs < MARK_JOIN_MS &&
            bounds.left < last.right + MARK_JOIN_GAP && bounds.right > last.left - MARK_JOIN_GAP &&
            bounds.top < last.bottom + MARK_JOIN_GAP && bounds.bottom > last.top - MARK_JOIN_GAP
        ) {
            pendingMarks[pendingMarks.lastIndex] = last.copy(
                left = minOf(last.left, bounds.left), top = minOf(last.top, bounds.top),
                right = maxOf(last.right, bounds.right), bottom = maxOf(last.bottom, bounds.bottom),
            )
        } else {
            pendingMarks += dev.inknotes.data.AudioMark(pageId, bounds.left, bounds.top, bounds.right, bounds.bottom, file.name, at)
        }
        // What was written so far survives the app being stopped mid-recording.
        repo.saveRecordingJournal(notebook, file.name, since, pendingMarks.toList())
    }

    /** Plays [rec] from [fromMs]. */
    fun play(rec: dev.inknotes.data.Recording, fromMs: Long = 0) {
        val file = repo.recordingFile(notebook, rec.file) ?: return showStatus(tr("Файл записи не найден", "Recording file not found"))
        if (playing == rec && player != null) {
            player?.seekTo(fromMs.coerceAtLeast(0), android.media.MediaPlayer.SEEK_CLOSEST)
            player?.start()
            playPaused = false
            return
        }
        stopPlaying()
        val p = android.media.MediaPlayer()
        val ok = runCatching {
            p.setDataSource(file.path)
            p.prepare()
            p.seekTo(fromMs.coerceAtLeast(0), android.media.MediaPlayer.SEEK_CLOSEST)
            p.start()
        }.isSuccess
        if (!ok) {
            p.release()
            return showStatus(tr("Не удалось включить запись", "Could not play the recording"))
        }
        p.setOnCompletionListener { stopPlaying() }
        player = p
        playing = rec
        playPaused = false
    }

    fun togglePause() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
            playPaused = true
        } else {
            p.start()
            playPaused = false
        }
    }

    fun seekPlaying(ms: Long) {
        player?.seekTo(ms.coerceAtLeast(0), android.media.MediaPlayer.SEEK_CLOSEST)
    }

    fun playPosition(): Long = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L

    fun stopPlaying() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playing = null
        playPaused = false
    }

    fun deleteRecording(rec: dev.inknotes.data.Recording) {
        if (playing == rec) stopPlaying()
        if (dev.inknotes.speech.Speech.task?.let { it.nbId == notebook.id && it.file == rec.file } == true) dev.inknotes.speech.Speech.cancel()
        notebook = repo.deleteRecording(notebook, rec)
        view?.refresh()
    }

    override fun listenAt(page: Int, x: Float, y: Float): Boolean {
        if (!listenByTouch) return false
        val pageId = notebook.pageIds.getOrNull(page) ?: return false
        val doc = docs[pageId]
        val mark = notebook.audioMarks.lastOrNull { it.pageId == pageId && it.contains(x, y, MARK_SLOP) && (doc == null || hasInk(doc, it)) } ?: return false
        val rec = notebook.recordings.firstOrNull { it.file == mark.file } ?: return false
        // A little before the writing began: what was being said then.
        play(rec, (mark.atMs - LISTEN_LEAD_MS).coerceAtLeast(0))
        // With a transcript: what was said while it was written, in words.
        transcripts[rec.file]?.phraseAt(mark.atMs)?.let { showStatus("«${it.text}»") }
        return true
    }

    // ------------------------------------------------------------- transcripts

    /** Transcripts of this notebook's recordings, by file ([refreshTranscripts]). */
    var transcripts by mutableStateOf<Map<String, dev.inknotes.speech.Transcript>>(emptyMap())
        private set

    /** Reads the transcripts again (after one was made or changed). */
    suspend fun refreshTranscripts() {
        val recs = notebook.recordings.map { it.file }.toSet()
        if (recs.isEmpty()) {
            transcripts = emptyMap()
            return
        }
        val id = notebook.id
        transcripts = repo.io { dev.inknotes.speech.Speech.transcripts(this, id) }.filterKeys { it in recs }
    }

    /** Turns recording [rec] into text with the [model] (downloaded first if need be). */
    fun transcribe(context: Context, rec: dev.inknotes.data.Recording, model: dev.inknotes.speech.Speech.Model) {
        val file = repo.recordingFile(notebook, rec.file) ?: return showStatus(tr("Файл записи не найден", "Recording file not found"))
        val started = dev.inknotes.speech.Speech.start(context, repo, notebook.id, file, rec.file, rec.durationMs, model) { why ->
            showStatus(why ?: tr("Расшифровка готова: «Записи звука → Текст»", "The transcript is ready: “Sound recordings → Text”"))
        }
        if (!started) showStatus(tr("Уже идёт расшифровка другой записи", "Another recording is being transcribed"))
    }

    /** The transcript of [rec] as plain text, to the clipboard. */
    fun copyTranscript(context: Context, rec: dev.inknotes.data.Recording) {
        val text = transcripts[rec.file]?.text?.takeIf { it.isNotBlank() } ?: return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(tr("Текст записи", "Recording text"), text))
        showStatus(tr("Текст скопирован", "Text copied"))
    }

    override fun soundMarks(index: Int): List<android.graphics.RectF> {
        if (!listenByTouch) return emptyList()
        val pageId = notebook.pageIds.getOrNull(index) ?: return emptyList()
        val doc = docs[pageId]
        // Erased writing has no sound any more.
        return notebook.audioMarks.filter { it.pageId == pageId && (doc == null || hasInk(doc, it)) }
            .map { android.graphics.RectF(it.left, it.top, it.right, it.bottom) }
    }

    // ------------------------------------------------------------------ layers

    private fun saveLayers(layers: List<dev.inknotes.data.LayerInfo>, active: Int = notebook.activeLayer) {
        notebook = repo.setLayers(notebook, layers, active)
        dev.inknotes.data.Layers.active = notebook.activeLayer
        view?.clearSelection()
        syncView()
        invalidateThumbnails()
    }

    /** Writing goes onto layer [i] from now on (shown and unlocked, so it can be seen). */
    fun setActiveLayer(i: Int) {
        val list = notebook.layerList().toMutableList()
        if (i !in list.indices) return
        list[i] = list[i].copy(visible = true, locked = false)
        saveLayers(list, i)
    }

    fun toggleLayerVisible(i: Int) {
        val list = notebook.layerList().toMutableList()
        if (i !in list.indices) return
        list[i] = list[i].copy(visible = !list[i].visible)
        saveLayers(list)
        if (!list[i].visible && i == notebook.activeLayer) showStatus(tr("Новое пишется на скрытый слой: выберите другой", "New writing goes to a hidden layer: choose another one"))
    }

    fun toggleLayerLocked(i: Int) {
        val list = notebook.layerList().toMutableList()
        if (i !in list.indices) return
        list[i] = list[i].copy(locked = !list[i].locked)
        saveLayers(list)
    }

    fun addLayer(name: String) {
        val list = notebook.layerList()
        if (list.size >= dev.inknotes.data.Layers.MAX) return showStatus(tr("Не больше ${dev.inknotes.data.Layers.MAX} слоёв", "No more than ${dev.inknotes.data.Layers.MAX} layers"))
        saveLayers(list + dev.inknotes.data.LayerInfo(name.trim().ifEmpty { tr("Слой ${list.size + 1}", "Layer ${list.size + 1}") }), list.size)
    }

    fun renameLayer(i: Int, name: String) {
        val list = notebook.layerList().toMutableList()
        if (i !in list.indices || name.isBlank()) return
        list[i] = list[i].copy(name = name.trim())
        saveLayers(list)
    }

    /** Removes layer [i]; what is on it moves to the main layer (layers after it move down one). */
    fun deleteLayer(i: Int) {
        val list = notebook.layerList()
        if (i <= 0 || i !in list.indices) return
        flush()
        fun map(l: Int) = when {
            l == i -> 0
            l > i -> l - 1
            else -> l
        }
        editsTogether {
            for (pageId in notebook.pageIds) {
                val doc = docFor(pageId)
                if (doc.strokes.none { it.layer >= i } && doc.fills.none { it.layer >= i } && doc.images.none { it.layer >= i }) continue
                doc.edit(
                    doc.strokes.map { if (it.layer >= i) it.onLayer(map(it.layer)) else it },
                    doc.fills.map { if (it.layer >= i) it.copy(layer = map(it.layer)) else it },
                    doc.images.map { if (it.layer >= i) it.onLayer(map(it.layer)) else it },
                )
            }
        }
        saveLayers(list.filterIndexed { k, _ -> k != i }, map(notebook.activeLayer))
        // Every step of undo refers to layers by number: after this one they would put writing
        // on the wrong layer, or one that is gone. So it is not undone (the dialog says so).
        undoPages.clear()
        redoPages.clear()
        for (d in docs.values) d.clearHistory()
        updateUndo()
        onDocumentChanged()
        view?.refresh()
    }

    fun moveSelectionToLayer(i: Int) {
        if (i !in notebook.layerList().indices) return
        view?.moveSelectionToLayer(i)
        showStatus(tr("Перенесено на слой «${notebook.layerList()[i].name}»", "Moved to the layer “${notebook.layerList()[i].name}”"))
    }

    // ------------------------------------------------------------- typed text

    var editingText by mutableStateOf(false)

    /** The selection is one text box (it can be edited). */
    var selectedText by mutableStateOf<String?>(null)
        private set

    /** Semantic block types for the inline "+" (WYSIWYM) menu. */
    enum class SemanticBlockKind(val title: String, val badge: String, val accentArgb: Int, val placeholder: String) {
        HEADING(tr("Заголовок", "Heading"), "H", 0xFF3D63C9.toInt(), tr("Заголовок раздела…", "Section heading…")),
        TERM(tr("Термин / определение", "Term / definition"), "T", 0xFF2B6CB0.toInt(), tr("Термин — определение…", "Term — definition…")),
        IMPORTANT(tr("Важно", "Important"), "!", 0xFFD94A38.toInt(), tr("Важное замечание…", "Important note…")),
        FORMULA(tr("Формула", "Formula"), "Σ", 0xFF7B4BB8.toInt(), tr("f(x) = …", "f(x) = …")),
        EXAMPLE(tr("Пример", "Example"), "▸", 0xFF2F855A.toInt(), tr("Пример…", "Example…")),
        QUESTION(tr("Вопрос", "Question"), "?", 0xFFD69E2E.toInt(), tr("Вопрос для повторения…", "Review question…")),
    }

    /**
     * Inserts a structured WYSIWYM-style block (callout frame + typed text) onto the current page
     * as native strokes and a text box, so it works with undo, lasso, PDF export and older versions.
     */
    fun insertSemanticBlock(kind: SemanticBlockKind, text: String) {
        val v = view ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        val page = pageIndex
        val c = v.visibleCenter(page)
        val width = pageWidth(page)
        val maxW = (width * 0.72f).coerceAtLeast(240f)
        if (kind == SemanticBlockKind.HEADING) {
            val t = dev.inknotes.data.PageText(body.take(dev.inknotes.data.PageText.MAX_CHARS), TEXT_SIZE * 1.45f, penColor)
            val box = dev.inknotes.editor.TextBoxes.box(t, 0f, 0f, maxW)
            val x = (c[0] - box.w / 2f).coerceIn(16f, (width - box.w - 16f).coerceAtLeast(16f))
            val y = (c[1] - box.h / 2f).coerceAtLeast(16f)
            val underline = Stamps.stroke(floatArrayOf(x, y + box.h + 6f, x + box.w, y + box.h + 6f), kind.accentArgb, 2.2f)
            selectTool(Tool.LASSO)
            v.insert(page, strokes = listOf(underline), images = listOf(box.moved(x = x, y = y)))
            return
        }
        val prefix = when (kind) {
            SemanticBlockKind.TERM -> tr("Определение: ", "Definition: ")
            SemanticBlockKind.IMPORTANT -> tr("! Важно: ", "! Important: ")
            SemanticBlockKind.FORMULA -> ""
            SemanticBlockKind.EXAMPLE -> tr("▸ Пример: ", "▸ Example: ")
            SemanticBlockKind.QUESTION -> tr("? Вопрос: ", "? Question: ")
            SemanticBlockKind.HEADING -> ""
        }
        val full = (prefix + body).take(dev.inknotes.data.PageText.MAX_CHARS)
        val fontSize = if (kind == SemanticBlockKind.FORMULA) TEXT_SIZE * 1.15f else TEXT_SIZE
        val padX = 22f
        val padY = 14f
        val t = dev.inknotes.data.PageText(full, fontSize, penColor)
        val box = dev.inknotes.editor.TextBoxes.box(t, 0f, 0f, (maxW - padX * 2f).coerceAtLeast(180f))
        val frameW = (box.w + padX * 2f).coerceAtMost(width - 32f)
        val frameH = box.h + padY * 2f
        val left = (c[0] - frameW / 2f).coerceIn(16f, (width - frameW - 16f).coerceAtLeast(16f))
        val top = (c[1] - frameH / 2f).coerceAtLeast(16f)
        val right = left + frameW
        val bottom = top + frameH
        val accent = kind.accentArgb
        val borderColor = (accent and 0x00FFFFFF) or 0x88000000.toInt()
        val strokes = listOf(
            // Bold left accent bar (Notion callout style)
            Stamps.stroke(floatArrayOf(left, top, left, bottom), accent, 5.5f),
            // Subtle frame around the block
            Stamps.stroke(floatArrayOf(left, top, right, top, right, bottom, left, bottom), borderColor, 1.4f),
        )
        selectTool(Tool.LASSO)
        v.insert(page, strokes = strokes, images = listOf(box.moved(x = left + padX, y = top + padY)))
    }

    /** Typed text in the middle of the page in view, in the pen's colour. */
    fun insertText(text: String) {
        val v = view ?: return
        if (text.isBlank()) return
        val page = pageIndex
        val c = v.visibleCenter(page)
        val width = pageWidth(page)
        val t = dev.inknotes.data.PageText(text.take(dev.inknotes.data.PageText.MAX_CHARS), TEXT_SIZE, penColor)
        val box = dev.inknotes.editor.TextBoxes.box(t, 0f, 0f, width * 0.7f)
        v.insert(page, images = listOf(box.moved(x = (c[0] - box.w / 2).coerceIn(0f, width - box.w), y = c[1] - box.h / 2)))
    }

    fun editSelectedText(text: String) {
        val v = view ?: return
        val old = v.selectedTextBox() ?: return
        if (text.isBlank()) {
            v.deleteSelection()
            return
        }
        v.replaceTextBox(dev.inknotes.editor.TextBoxes.edited(old, old.text!!.copy(text = text.take(dev.inknotes.data.PageText.MAX_CHARS))))
    }

    /** Changes the size of the selected text's letters (×[k]), its box fitted again. */
    fun scaleSelectedText(k: Float) {
        val v = view ?: return
        val old = v.selectedTextBox() ?: return
        val t = old.text!!
        v.replaceTextBox(dev.inknotes.editor.TextBoxes.edited(old, t.copy(size = (t.size * k).coerceIn(dev.inknotes.data.PageText.MIN_SIZE, dev.inknotes.data.PageText.MAX_SIZE))))
    }

    /**
     * The selected handwriting replaced by [text] typed in its place: as wide as the writing,
     * letters about as tall as its lines, in the colour of its ink.
     */
    fun replaceSelectionWithText(text: String) {
        val v = view ?: return
        val r = v.selectionRect() ?: return
        if (text.isBlank()) return
        val ink = v.selectedInk()
        val lines = text.lines().count { it.isNotBlank() }.coerceAtLeast(1)
        val size = (r.height() / lines * 0.55f).coerceIn(10f, 80f)
        val color = ink.groupingBy { it.stroke.brush.colorIntArgb }.eachCount().maxByOrNull { it.value }?.key ?: penColor
        val t = dev.inknotes.data.PageText(text.take(dev.inknotes.data.PageText.MAX_CHARS), size, color)
        val w = maxOf(r.width(), size * 3)
        v.replaceSelection(PageImage.textBox(t, r.left, r.top, w, dev.inknotes.editor.TextBoxes.height(t, w)))
        recognizedText = null
    }

    fun insertStamp(stamp: Stamps.Stamp) {
        val v = view ?: return
        val page = pageIndex
        val c = v.visibleCenter(page)
        selectTool(Tool.LASSO)
        val placed = Stamps.place(stamp, c[0], c[1], Stamps.SIZE, penColor, penSize)
        v.insert(page, strokes = placed.strokes, fills = placed.fills)
    }

    fun insertTable(rows: Int, cols: Int) {
        val v = view ?: return
        val page = pageIndex
        val c = v.visibleCenter(page)
        selectTool(Tool.LASSO)
        v.insert(page, strokes = Stamps.table(rows, cols, c[0], c[1], penColor, penSize, pageWidth(page)))
    }

    private fun docFor(pageId: String): PageDocument = docs[pageId] ?: install(pageId, repo.loadPage(notebook, pageId))

    private fun install(pageId: String, content: dev.inknotes.data.PageContent): PageDocument =
        PageDocument(pageId, content).also {
            docs[pageId] = it
            savedRevision[pageId] = it.revision
            it.onEdit = ::onPageEdited
            repo.takeDamaged(notebook, pageId)?.let { copy ->
                val n = notebook.pageIds.indexOf(pageId) + 1
                showStatus(tr("Страница $n повреждена и открыта пустой. Её файл не удалён: он сохранён рядом как $copy — пришлите его разработчику или верните из автокопии", "Page $n is damaged and opened empty. Its file was not deleted: it is kept as $copy — send it to the developer or restore it from an auto backup"))
            }
        }

    private fun prefetch(index: Int) {
        val id = notebook.pageIds.getOrNull(index) ?: return
        if (id !in docs && id !in loading) loadedDocument(index)
    }

    /**
     * Pages are read in the background as they come into view, so scrolling never waits for
     * a page file: a page with thousands of strokes takes a noticeable moment to decode.
     */
    override fun loadedDocument(index: Int): PageDocument? {
        val pageId = notebook.pageIds.getOrNull(index) ?: return null
        docs[pageId]?.let {
            // The neighbours are read ahead, so a touch there finds them ready.
            prefetch(index - 1)
            prefetch(index + 1)
            return it
        }
        if (loading.add(pageId)) {
            val nb = notebook
            val ref = java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<dev.inknotes.data.PageContent?>>()
            runCatching {
                val future = loader.submit<dev.inknotes.data.PageContent?> {
                    // Scrolled far away while waiting in the queue: skip decoding so visible pages open at once.
                    val far = kotlin.math.abs(index - visiblePage) > KEEP_PAGES
                    val content = if (far) null else runCatching { repo.loadPage(nb, pageId) }.getOrNull()
                    handler.post {
                        if (loads[pageId] === ref.get()) {
                            loading.remove(pageId)
                            loads.remove(pageId)
                        }
                        if (!closed && content != null && pageId in notebook.pageIds && pageId !in docs) {
                            install(pageId, content)
                            view?.refresh()
                            handler.removeCallbacks(mathRunnable)
                            handler.postDelayed(mathRunnable, MATH_DELAY_MS / 2)
                        }
                    }
                    content
                }
                ref.set(future)
                loads[pageId] = future
            }.onFailure { loading.remove(pageId) }
        }
        return null
    }

    override fun awaitDocument(index: Int, timeoutMs: Long): PageDocument? {
        loadedDocument(index)?.let { return it }
        val pageId = notebook.pageIds.getOrNull(index) ?: return null
        val pending = loads[pageId]
        val content = if (pending != null && pending.cancel(false)) {
            // Still queued behind prefetches: decode immediately so the pen never waits on off-screen pages.
            loading.remove(pageId)
            loads.remove(pageId)
            runCatching { repo.loadPage(notebook, pageId) }.getOrNull()
        } else {
            runCatching { pending?.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
                ?: runCatching { repo.loadPage(notebook, pageId) }.getOrNull()
        } ?: return null
        // Installed now; the read's own post then finds it there and does nothing.
        return docs[pageId] ?: install(pageId, content).also { view?.refresh() }
    }

    override fun onPageNotReady(page: Int) {
        showStatus(tr("Страница ${page + 1} ещё открывается — коснитесь пером ещё раз", "Page ${page + 1} is still opening — touch it with the pen again"))
    }

    override fun thumbnail(index: Int): Bitmap? =
        notebook.pageIds.getOrNull(index)?.let { thumbnails[it] }?.asAndroidBitmap()

    /**
     * Pages far from the screen leave memory, unless they have unsaved changes or an undo
     * history: a notebook of a hundred full pages would otherwise hold all their strokes.
     */
    private fun unloadFarPages() {
        val keep = (pageIndex - KEEP_PAGES..pageIndex + KEEP_PAGES).mapNotNull { notebook.pageIds.getOrNull(it) }.toSet()
        // Cancel queued reads for pages already scrolled out of range (only if not yet started).
        val itLoads = loads.entries.iterator()
        while (itLoads.hasNext()) {
            val (id, f) = itLoads.next()
            if (id !in keep && f.cancel(false)) {
                itLoads.remove()
                loading.remove(id)
            }
        }
        val selectionPage = view?.selectionPageIndex?.let { notebook.pageIds.getOrNull(it) }
        val drop = docs.filter { (id, doc) ->
            id !in keep && id != selectionPage && savedRevision[id] == doc.revision && !doc.canUndo && !doc.canRedo
        }.keys
        for (id in drop) docs.remove(id)
    }

    // ------------------------------------------------------------------ PDF

    /** Reads words, links and contents of the notebook's PDFs (made when the editor is first shown). */
    private var pdfText: PdfText? = null
    private val pdfTextPages = object : LinkedHashMap<String, PdfText.Page>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PdfText.Page>?) = size > MAX_PDF_TEXT_PAGES
    }
    private val pdfTextPending = HashSet<String>()

    /** Words of each PDF page in its page units, with the layout they were placed for. */
    private val pdfWordCache = HashMap<String, Pair<PdfPageRef, List<PdfWord>>>()

    /** PDF pages shown dark. */
    var pdfDark by mutableStateOf(prefs.pdfDark)
        private set

    fun togglePdfDark() {
        pdfDark = !pdfDark
        prefs.pdfDark = pdfDark
        pdfBitmaps.clear()
        view?.pdfDark = pdfDark
        view?.refresh()
        showStatus(if (pdfDark) tr("PDF тёмный: светлый текст на тёмном", "Dark PDF: light text on dark") else tr("PDF как есть", "PDF as it is"))
    }

    /** The pen picks words of PDF text instead of writing. */
    var pdfTextOn by mutableStateOf(false)
        private set

    fun togglePdfText() {
        if (!pdfTextOn && notebook.pdfPages.isEmpty()) {
            showStatus(tr("В тетради нет страниц PDF", "This notebook has no PDF pages"))
            return
        }
        pdfTextOn = !pdfTextOn
        if (pdfTextOn && compassOn) toggleCompass()
        view?.pdfTextOn = pdfTextOn
        if (pdfTextOn) showStatus(tr("Текст PDF: проведите пером по словам — их можно скопировать или выделить маркером", "PDF text: run the pen over words — they can be copied or highlighted"))
    }

    /** Words of PDF text picked with the pen and what they say. */
    class PdfPick(val page: Int, val from: Int, val to: Int, val text: String)

    var pdfPick by mutableStateOf<PdfPick?>(null)
        private set

    override fun onPdfTextPicked(page: Int, from: Int, to: Int) {
        val words = if (page >= 0) pdfWords(page) else null
        pdfPick = if (words == null || from < 0) null else PdfPick(page, from, to, PdfWords.text(words, from, to))
    }

    fun highlightPdfPick() {
        view?.highlightPdfText()
        pdfPick = null
    }

    fun closePdfPick() {
        view?.clearPdfText()
        pdfPick = null
    }

    private fun pdfReader(): PdfText? {
        pdfText?.let { return it }
        val ctx = view?.context ?: return null
        return runCatching { PdfText(ctx) }.getOrNull()?.also { pdfText = it }
    }

    private fun pdfKey(ref: PdfPageRef) = "${ref.file}#${ref.index}"

    /** Words and links of the PDF page under [ref]; null while they are read (the view is refreshed then). */
    private fun pdfTextPage(ref: PdfPageRef): PdfText.Page? {
        val key = pdfKey(ref)
        pdfTextPages[key]?.let { return it }
        val reader = pdfReader() ?: return null
        val file = repo.pdfFile(notebook, ref.file) ?: return null
        if (pdfTextPending.add(key)) {
            reader.pageAsync(file, ref.index) { page ->
                pdfTextPending.remove(key)
                pdfTextPages[key] = page ?: PdfText.Page(emptyList(), emptyList())
                view?.refresh()
            }
        }
        return null
    }

    /** From shares (0…1) of the PDF page as shown to page units. */
    private fun unitToPage(ref: PdfPageRef) = PdfGeometry.then(PdfGeometry.scale(ref.width, ref.height), ref.pdfToUnits())

    override fun pageLocked(index: Int): Boolean =
        notebook.pageIds.getOrNull(index)?.let { repo.isLocked(notebook, it) } == true

    override fun onPageLocked(page: Int) {
        showStatus(tr("Страницу ${page + 1} не удалось прочитать, она открыта только для просмотра. Файл не тронут — откройте тетрадь заново позже.", "Page ${page + 1} could not be read, it is open read-only. The file is untouched — reopen the notebook later."))
    }

    override fun pdfWords(index: Int): List<PdfWord>? {
        val pageId = notebook.pageIds.getOrNull(index) ?: return null
        val ref = notebook.pdfPages[pageId] ?: return null
        pdfWordCache[pageId]?.takeIf { it.first == ref }?.let { return it.second }
        val page = pdfTextPage(ref) ?: return null
        val m = unitToPage(ref)
        val words = page.words.map { it.mapped(m) }
        pdfWordCache[pageId] = ref to words
        return words
    }

    /** A link of the PDF itself at ([x], [y]) of page [pageId]: to another of its pages or to the web. */
    private fun followPdfLink(pageId: String, x: Float, y: Float): Boolean {
        val ref = notebook.pdfPages[pageId] ?: return false
        val page = pdfTextPage(ref) ?: return false
        if (page.links.isEmpty()) return false
        val (u, v) = PdfGeometry.map(PdfGeometry.invert(unitToPage(ref)), x, y)
        val link = page.links.lastOrNull { it.contains(u, v) } ?: return false
        val url = link.url
        if (url != null) {
            if (!dev.inknotes.data.PdfText.Reader.isSafeLinkUri(url)) return false
            val ctx = view?.context ?: return false
            val ok = runCatching {
                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            showStatus(if (ok) tr("Открываю $url", "Opening $url") else tr("Нечем открыть ссылку $url", "Nothing can open the link $url"))
            return true
        }
        val target = notebook.pageIds.indexOfFirst { id -> notebook.pdfPages[id]?.let { it.file == ref.file && it.index == link.page } == true }
        if (target < 0) {
            showStatus(tr("Страницы ${link.page + 1} этого PDF нет в тетради", "Page ${link.page + 1} of this PDF is not in the notebook"))
            return true
        }
        val tref = notebook.pdfPages.getValue(notebook.pageIds[target])
        goToPage(target, PdfGeometry.map(unitToPage(tref), 0f, link.y).second.coerceAtLeast(0f))
        showStatus(tr("Страница ${target + 1}", "Page ${target + 1}"))
        return true
    }

    /** Is the page shown now a PDF page, and are there any in the notebook. */
    val hasPdf get() = notebook.pdfPages.isNotEmpty()

    fun pdfRef(index: Int = pageIndex): PdfPageRef? = notebook.pageIds.getOrNull(index)?.let { notebook.pdfPages[it] }

    /**
     * PDF pages laid out anew: turned by [rotateBy] degrees more and/or with [margins] round
     * them; this page or every PDF page ([all]). What is written moves with the PDF.
     */
    fun setPdfLayout(all: Boolean, rotateBy: Int? = null, margins: PdfGeometry.Margins? = null) {
        val here = notebook.pageIds.getOrNull(pageIndex)
        val ids = if (all) notebook.pageIds.filter { it in notebook.pdfPages } else listOfNotNull(here?.takeIf { it in notebook.pdfPages })
        if (ids.isEmpty()) {
            showStatus(tr("Это не страница PDF", "This is not a PDF page"))
            return
        }
        flush()
        view?.clearSelection()
        closePdfPick()
        val changed = HashMap<String, PdfPageRef>()
        val moves = HashMap<String, FloatArray>()
        for (id in ids) {
            val old = notebook.pdfPages.getValue(id)
            val new = old.copy(
                rotation = rotateBy?.let { PdfGeometry.normalRotation(old.rotation + it) } ?: old.rotation,
                margins = margins?.sane() ?: old.margins,
            )
            if (new == old) continue
            changed[id] = new
            moves[id] = PdfGeometry.moveContent(old.width, old.height, old.rotation, old.margins, new.rotation, new.margins, Notebook.PAGE_UNITS)
        }
        if (changed.isEmpty()) return
        val nb = notebook
        for ((id, m) in moves) {
            val content = docs[id]?.content() ?: repo.loadPage(nb, id)
            val moved = movedContent(content, m)
            repo.savePageAsync(nb, id, moved, { problem, saved -> notSaved(id, problem, saved) }) { handwriting.pageSaved(nb, id, moved) }
            val open = docs.remove(id) != null
            savedRevision.remove(id)
            if (open) install(id, moved)
            pdfBitmaps.remove(id)
            pdfWordCache.remove(id)
            thumbnails.remove(id)
            thumbRevision.remove(id)
        }
        // Undo steps of the moved pages would put the writing back where the PDF no longer is.
        for (history in listOf(undoPages, redoPages)) {
            val kept = history.map { step -> HistoryStep(step.pages.filter { it !in moves }, step.hidden) }.filter { !it.isEmpty }
            history.clear()
            history.addAll(kept)
        }
        fun mapY(id: String, y: Float): Float {
            val m = moves[id] ?: return y
            return PdfGeometry.map(m, Notebook.PAGE_UNITS / 2, y).second.coerceAtLeast(0f)
        }
        val toc = nb.toc.map { if (it.pageId in moves) it.copy(y = mapY(it.pageId, it.y)) else it }
        val links = nb.links.map { l ->
            val m = moves[l.pageId]
            var out = if (m == null) l else {
                val (x1, y1) = PdfGeometry.map(m, l.left, l.top)
                val (x2, y2) = PdfGeometry.map(m, l.right, l.bottom)
                l.copy(left = min(x1, x2), top = min(y1, y2), right = max(x1, x2), bottom = max(y1, y2))
            }
            if (l.target in moves) out = out.copy(targetY = mapY(l.target, l.targetY))
            out
        }
        notebook = repo.setPdfPages(nb, changed, toc, links)
        updateUndo()
        view?.relayout()
        goToPage(pageIndex)
    }

    private fun movedContent(c: dev.inknotes.data.PageContent, m: FloatArray): dev.inknotes.data.PageContent {
        val t = PageEdits.Transform(
            android.graphics.Matrix().apply { setValues(PdfGeometry.toMatrixValues(m)) },
            PdfGeometry.scaleOf(m),
            PdfGeometry.degreesOf(m),
        )
        return dev.inknotes.data.PageContent(
            c.strokes.map { PageEdits.transform(it, t) },
            c.fills.map { PageEdits.transform(it, t) },
            c.images.map { PageEdits.transform(it, t) },
        )
    }

    var insertingPdf by mutableStateOf(false)
        private set

    /** The pages of another PDF put in after the page shown, its contents added to the notebook's. */
    fun insertPdf(uri: android.net.Uri, resolver: ContentResolver, context: Context) {
        if (insertingPdf) return
        insertingPdf = true
        showStatus(tr("Вставляю страницы PDF…", "Inserting PDF pages…"))
        flush()
        val id = notebook.id
        repo.copyPdfAsync(notebook, uri, resolver, outline = { PdfText.outlineOf(context, it) }) { part ->
            insertingPdf = false
            if (part == null) {
                showStatus(tr("Не удалось открыть PDF", "Could not open the PDF"))
                return@copyPdfAsync
            }
            if (notebook.id != id) return@copyPdfAsync
            val at = (pageIndex + 1).coerceAtMost(notebook.pageIds.size)
            notebook = repo.addPdfPages(notebook, at, part)
            view?.relayout()
            goToPage(at)
            showStatus(tr("Вставлено страниц: ${part.refs.size}", "Pages inserted: ${part.refs.size}"))
        }
    }

    /** The contents of the notebook's PDFs added to its own (entries already there are kept once). */
    fun readPdfOutline() {
        val reader = pdfReader() ?: return
        val files = notebook.pdfPages.values.map { it.file }.distinct()
        if (files.isEmpty()) {
            showStatus(tr("В тетради нет страниц PDF", "This notebook has no PDF pages"))
            return
        }
        var left = files.size
        val found = ArrayList<dev.inknotes.data.Bookmark>()
        for (name in files) {
            val file = repo.pdfFile(notebook, name)
            if (file == null) {
                left--
                continue
            }
            reader.outlineAsync(file) { items ->
                // Pages of this PDF in the notebook, by their page in the PDF (the first if repeated).
                val byIndex = HashMap<Int, String>()
                for (pid in notebook.pageIds) notebook.pdfPages[pid]?.takeIf { it.file == name }?.let { byIndex.putIfAbsent(it.index, pid) }
                val n = (byIndex.keys.maxOrNull() ?: -1) + 1
                val ids = List(n) { byIndex[it] ?: "" }
                val refs = List(n) { i -> byIndex[i]?.let(notebook.pdfPages::get) ?: PdfPageRef(name, i, 1f, 1f) }
                found += repo.bookmarks(items, ids, refs).filter { it.pageId.isNotEmpty() }
                if (--left == 0) {
                    val have = notebook.toc.map { it.pageId to it.title.trim() }.toSet()
                    val add = found.filter { (it.pageId to it.title.trim()) !in have }
                    if (add.isNotEmpty()) notebook = repo.setToc(notebook, notebook.toc + add)
                    showStatus(if (found.isEmpty()) tr("В PDF нет оглавления", "The PDF has no contents") else tr("Оглавление PDF: добавлено ${add.size}", "PDF contents: added ${add.size}"))
                }
            }
        }
    }

    // ---------------------------------------------------------------- export

    /** What to export: PDF or PNG pictures, and which pages. */
    enum class ExportFormat(val ext: String, val mime: String) { PDF("pdf", "application/pdf"), PNG("png", "image/png"), MD("md", "text/markdown") }

    sealed class ExportPages {
        data object All : ExportPages()
        data object Current : ExportPages()
        data class Range(val from: Int, val to: Int) : ExportPages()
    }

    /** Page indices of [sel], in order (a range given backwards is turned round). */
    fun exportIndices(sel: ExportPages): List<Int> {
        val n = notebook.pageIds.size
        return when (sel) {
            ExportPages.All -> (0 until n).toList()
            ExportPages.Current -> listOf(pageIndex.coerceIn(0, max(0, n - 1)))
            is ExportPages.Range -> {
                val a = (min(sel.from, sel.to) - 1).coerceIn(0, max(0, n - 1))
                val b = (max(sel.from, sel.to) - 1).coerceIn(0, max(0, n - 1))
                (a..b).toList()
            }
        }.filter { it < n }
    }

    /** File name of an export: the notebook's title, with the page or pages when not all. */
    fun exportName(pages: List<Int>, format: ExportFormat, page: Int? = null): String {
        val base = fileName(notebook.title)
        val all = pages.size == notebook.pageIds.size
        val part = when {
            page != null -> tr(" — стр. ${page + 1}", " — p. ${page + 1}")
            all -> ""
            pages.size == 1 -> tr(" — стр. ${pages[0] + 1}", " — p. ${pages[0] + 1}")
            else -> tr(" — стр. ${pages.first() + 1}-${pages.last() + 1}", " — pp. ${pages.first() + 1}-${pages.last() + 1}")
        }
        return "$base$part.${format.ext}"
    }

    var exportPagesChoice: String
        get() = prefs.exportPages
        set(value) {
            prefs.exportPages = value
        }

    var exportFormat: ExportFormat
        get() = when (prefs.exportFormat) {
            "png" -> ExportFormat.PNG
            "md" -> ExportFormat.MD
            else -> ExportFormat.PDF
        }
        set(value) {
            prefs.exportFormat = value.ext
        }

    /** Writes [pages] as PDF to [out] or as PNG files (one per page) from [outFor], on a background thread. */
    private fun runExport(pages: List<Int>, format: ExportFormat, outFor: (page: Int, index: Int) -> java.io.OutputStream?, done: (Boolean) -> Unit) {
        flush()
        val nb = notebook
        status = if (format == ExportFormat.PDF) tr("Экспорт PDF…", "Exporting PDF…") else tr("Экспорт PNG…", "Exporting PNG…")
        Thread({
            val missing = ArrayList<Int>()
            val result = runCatching {
                if (format == ExportFormat.PDF) {
                    (outFor(-1, 0) ?: error("cannot open output")).use { out ->
                        missing += PdfExporter.export(repo, nb, out, pages, exportDark) { k, total ->
                            handler.post { status = tr("Экспорт PDF: $k / $total", "Exporting PDF: $k / $total") }
                        }
                    }
                } else {
                    pages.forEachIndexed { k, i ->
                        (outFor(i, k) ?: error("cannot open output")).use { out -> if (!PdfExporter.writePng(repo, nb, i, out, exportDark)) missing += i + 1 }
                        handler.post { status = tr("Экспорт PNG: ${k + 1} / ${pages.size}", "Exporting PNG: ${k + 1} / ${pages.size}") }
                    }
                }
            }
            handler.post {
                status = null
                done(result.isSuccess)
                // Said after the caller's own message, so it is the one seen.
                exportWarning(result.exceptionOrNull(), missing)?.let(::showStatus)
            }
        }, "export").start()
    }

    /** What went wrong with an export beyond "not saved": too little memory, pages that came out incomplete. */
    private fun exportWarning(error: Throwable?, missing: List<Int>): String? = when {
        error is OutOfMemoryError -> tr("Не хватило памяти: экспортируйте страницы частями (диапазоном)", "Out of memory: export the pages in parts (a range)")
        error != null -> null
        missing.isEmpty() -> null
        else -> tr("Сохранено, но ", "Saved, but ") + (if (missing.size == 1) tr("страницу ${missing[0]}", "page ${missing[0]}") else tr("страницы ${missing.take(10).joinToString(", ")}", "pages ${missing.take(10).joinToString(", ")}") + (if (missing.size > 10) tr(" и другие", " and others") else "")) +
            tr(" не удалось прочитать — в файле они пустые или без PDF", " could not be read — they are blank or without the PDF in the file")
    }

    /** Writes the whole notebook as PDF to [uri] (from the system "save as" dialog). */
    fun exportPdf(uri: Uri, resolver: ContentResolver) = exportTo(uri, resolver, notebook.pageIds.indices.toList(), ExportFormat.PDF)

    /** [pages] in [format] to [uri] chosen in the system "save as" dialog (PNG: one page). */
    fun exportTo(uri: Uri, resolver: ContentResolver, pages: List<Int>, format: ExportFormat) {
        if (pages.isEmpty()) return
        val only = if (format == ExportFormat.PNG) pages.take(1) else pages
        runExport(only, format, { _, _ -> resolver.openOutputStream(uri, "wt") }) { ok ->
            showStatus(if (!ok) tr("Не удалось сохранить", "Could not save") else if (format == ExportFormat.PDF) tr("PDF сохранён", "PDF saved") else tr("Картинка сохранена", "Picture saved"))
        }
    }

    /** PNG pictures of [pages] into the folder [tree] (picked in the system dialog). */
    fun exportPngToFolder(tree: Uri, resolver: ContentResolver, pages: List<Int>) {
        if (pages.isEmpty()) return
        val dir = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree))
        runExport(pages, ExportFormat.PNG, { page, _ ->
            val name = exportName(pages, ExportFormat.PNG, page).removeSuffix(".png")
            android.provider.DocumentsContract.createDocument(resolver, dir, "image/png", name)?.let { resolver.openOutputStream(it, "wt") }
        }) { ok -> showStatus(if (ok) tr("Сохранено картинок: ${pages.size}", "Pictures saved: ${pages.size}") else tr("Не удалось сохранить картинки", "Could not save the pictures")) }
    }

    /** [pages] in [format] as files in the cache, handed to [onReady] as content:// URIs to share. */
    fun exportForSharing(context: Context, pages: List<Int>, format: ExportFormat, onReady: (List<Uri>) -> Unit) {
        if (pages.isEmpty()) return
        if (format == ExportFormat.MD) return markdownForSharing(context, pages, onReady)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only the latest shared files are kept
        val files = ArrayList<File>()
        runExport(pages, format, { page, _ ->
            val f = File(dir, if (format == ExportFormat.PDF) exportName(pages, format) else exportName(pages, format, page))
            synchronized(files) { files += f }
            f.outputStream()
        }) { ok ->
            if (ok) onReady(files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) })
            else showStatus(tr("Не удалось подготовить файл", "Could not prepare the file"))
        }
    }

    /** Where a Markdown export writes: the note, and the pictures' folder beside it. */
    private interface MarkdownOut {
        fun note(name: String): java.io.OutputStream?
        fun image(folder: String, name: String): java.io.OutputStream?
    }

    /**
     * [pages] as an Obsidian note: a picture of each page, its handwriting read as text (when
     * search by handwriting is on) and its formulas in LaTeX with their answers. On a
     * background thread; [done] gets whether it was written.
     */
    private fun runMarkdown(pages: List<Int>, out: MarkdownOut, base: String? = null, done: (Boolean) -> Unit) {
        flush()
        val nb = notebook
        // The files are named after [base] (one not taken in the folder), the note after the notebook.
        val name = base ?: nb.title
        status = tr("Экспорт Markdown…", "Exporting Markdown…")
        Thread({
            val missing = ArrayList<Int>()
            var textMissing = handwriting.state != HandwritingIndex.State.Ready
            val result = runCatching {
                val folder = dev.inknotes.data.MarkdownNote.folderName(name)
                val list = pages.mapIndexed { k, i ->
                    val pageId = nb.pageIds[i]
                    val image = dev.inknotes.data.MarkdownNote.imageName(name, i + 1)
                    val wrote = out.image(folder, image)?.use { o -> PdfExporter.writePng(repo, nb, i, o, exportDark).also { if (!it) missing += i + 1 } } != null
                    // The handwriting as the search index read it.
                    val lines = if (textMissing) emptyList() else waitFor<List<TextLine>> { cb -> handwriting.pageText(nb, pageId, cb) }.orEmpty().map { it.text }
                    // Formulas and their answers, as on the page.
                    val content = runCatching { repo.loadPage(nb, pageId) }.getOrNull()
                    val answers = if (content == null || math.state != MathNotes.State.Ready) emptyList() else
                        waitFor<List<PageAnswer>> { cb -> math.analyze("export/${nb.id}/$pageId", content.strokes, nb.pageWidthUnits(pageId), onResult = cb) }.orEmpty()
                    val formulas = answers.mapNotNull { a ->
                        val fix = a.fix ?: return@mapNotNull null
                        val left = fix.leftRead ?: return@mapNotNull null
                        val source = Printer.expr(left) + "=" + (fix.rightRead?.let { Printer.expr(it) } ?: "")
                        val latex = runCatching { dev.inknotes.math.Typeset.latex(source) }.getOrNull() ?: return@mapNotNull null
                        val answer = if (a.missing || fix.right != null && fix.graph) null else (a.answer as? dev.inknotes.math.Answer.Text)?.lines?.joinToString("; ")
                        latex to answer
                    }
                    handler.post { status = tr("Экспорт Markdown: ${k + 1} / ${pages.size}", "Exporting Markdown: ${k + 1} / ${pages.size}") }
                    dev.inknotes.data.MarkdownNote.Page(i + 1, image.takeIf { wrote }, lines, formulas)
                }
                if (!textMissing && list.all { it.lines.isEmpty() }) textMissing = true
                val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
                val text = dev.inknotes.data.MarkdownNote.build(nb.title, date, list, textMissing, folder)
                (out.note(dev.inknotes.data.MarkdownNote.noteName(name)) ?: error("cannot open output")).use { it.write(text.toByteArray()) }
            }
            handler.post {
                status = null
                done(result.isSuccess)
                exportWarning(result.exceptionOrNull(), missing)?.let(::showStatus)
            }
        }, "export-md").start()
    }

    /** Waits (on a background thread) for an answer given on the main thread; null after 20 s. */
    private fun <T> waitFor(start: ((T) -> Unit) -> Unit): T? {
        val latch = java.util.concurrent.CountDownLatch(1)
        var value: T? = null
        handler.post {
            runCatching {
                start { v ->
                    value = v
                    latch.countDown()
                }
            }.onFailure { latch.countDown() }
        }
        latch.await(20, java.util.concurrent.TimeUnit.SECONDS)
        return value
    }

    /** [pages] as an Obsidian note into the folder [tree] (picked in the system dialog): the note and a folder of pictures. */
    fun exportMarkdownToFolder(tree: Uri, resolver: ContentResolver, pages: List<Int>) {
        if (pages.isEmpty()) return
        val root = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree))
        // Exported here before (or another notebook of this name): new names, not "X (1).md"
        // linking to the old pictures' folder.
        val taken = HashSet<String>()
        runCatching {
            val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree))
            resolver.query(children, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) c.getString(0)?.let(taken::add)
            }
        }
        val base = dev.inknotes.data.MarkdownNote.freeName(notebook.title, taken)
        var dir: Uri? = null
        runMarkdown(pages, base = base, out = object : MarkdownOut {
            override fun note(name: String) = android.provider.DocumentsContract.createDocument(resolver, root, "text/markdown", name)?.let { resolver.openOutputStream(it, "wt") }
            override fun image(folder: String, name: String): java.io.OutputStream? {
                val d = dir ?: android.provider.DocumentsContract.createDocument(resolver, root, android.provider.DocumentsContract.Document.MIME_TYPE_DIR, folder).also { dir = it } ?: return null
                return android.provider.DocumentsContract.createDocument(resolver, d, "image/png", name)?.let { resolver.openOutputStream(it, "wt") }
            }
        }) { ok -> showStatus(if (ok) tr("Заметка Markdown сохранена", "Markdown note saved") else tr("Не удалось сохранить заметку", "Could not save the note")) }
    }

    /** [pages] as an Obsidian note in the cache, handed to [onReady] (the note and its pictures) to share. */
    private fun markdownForSharing(context: Context, pages: List<Int>, onReady: (List<Uri>) -> Unit) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.deleteRecursively() }
        val files = ArrayList<File>()
        runMarkdown(pages, object : MarkdownOut {
            override fun note(name: String) = File(dir, name).also { files += it }.outputStream()
            override fun image(folder: String, name: String) = File(dir, name).also { files += it }.outputStream()
        }) { ok ->
            if (ok) onReady(files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) })
            else showStatus(tr("Не удалось подготовить файл", "Could not prepare the file"))
        }
    }

    /** Sends [pages] to the system print dialog (as the PDF the notebook exports to). */
    fun print(context: Context, pages: List<Int>) {
        if (pages.isEmpty()) return
        flush()
        val pm = context.getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager ?: return showStatus(tr("Печать недоступна", "Printing is unavailable"))
        val nb = notebook
        val name = exportName(pages, ExportFormat.PDF).removeSuffix(".pdf")
        val adapter = object : android.print.PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: android.print.PrintAttributes?,
                newAttributes: android.print.PrintAttributes,
                cancellationSignal: android.os.CancellationSignal,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?,
            ) {
                if (cancellationSignal.isCanceled) return callback.onLayoutCancelled()
                val info = android.print.PrintDocumentInfo.Builder("$name.pdf")
                    .setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pages.size)
                    .build()
                callback.onLayoutFinished(info, oldAttributes == null)
            }

            override fun onWrite(
                ranges: Array<out android.print.PageRange>,
                destination: android.os.ParcelFileDescriptor,
                cancellationSignal: android.os.CancellationSignal,
                callback: WriteResultCallback,
            ) {
                Thread({
                    val result = runCatching {
                        java.io.FileOutputStream(destination.fileDescriptor).use { out -> PdfExporter.export(repo, nb, out, pages, dark = false) { _, _ -> } }
                    }
                    handler.post {
                        when {
                            cancellationSignal.isCanceled -> callback.onWriteCancelled()
                            result.isSuccess -> callback.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES))
                            else -> callback.onWriteFailed(result.exceptionOrNull()?.message)
                        }
                        exportWarning(result.exceptionOrNull(), result.getOrNull().orEmpty())?.let(::showStatus)
                    }
                }, "print").start()
            }
        }
        pm.print(name, adapter, null)
    }

    /** Saves the notebook as an `.inknote` file at [uri] (system "save as" dialog). */
    fun saveNotebookFile(uri: Uri, resolver: ContentResolver) {
        flush()
        status = tr("Сохраняю файл…", "Saving the file…")
        repo.exportArchiveAsync(notebook, { resolver.openOutputStream(uri, "wt") }) { ok ->
            showStatus(if (ok) tr("Файл сохранён", "File saved") else tr("Не удалось сохранить файл", "Could not save the file"))
        }
    }

    /** Packs the notebook into a cache file and hands a shareable content:// URI to [onReady]. */
    fun shareNotebookFile(context: Context, onReady: (Uri) -> Unit) {
        flush()
        status = tr("Готовлю файл…", "Preparing the file…")
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only the latest shared file is kept
        val file = File(dir, fileName(notebook.title) + ".inknote")
        repo.exportArchiveAsync(notebook, { file.outputStream() }) { ok ->
            if (ok) {
                status = null
                onReady(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
            } else {
                showStatus(tr("Не удалось подготовить файл", "Could not prepare the file"))
            }
        }
    }

    fun fileName(title: String) = title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_").trim().take(60).ifEmpty { "notebook" }

    fun showStatus(text: String) {
        status = text
        handler.postDelayed({ if (status == text) status = null }, 4000)
    }

    // ----------------------------------------------------------------- tools

    /** The pen button stands for the pen kinds and the fountain pen: the one chosen last. */
    var penIsFountain by mutableStateOf(tool == Tool.FOUNTAIN)
        private set

    fun selectTool(t: Tool) {
        if (t == Tool.PEN) penIsFountain = false
        if (t == Tool.FOUNTAIN) penIsFountain = true
        if (t == Tool.PEN || t == Tool.FOUNTAIN || t == Tool.HIGHLIGHTER || t == Tool.NEON || t == Tool.SPOILER) lastInkTool = t
        tool = t
        pickingColor = false
        syncView()
    }

    fun selectColor(color: Int) {
        // With something selected the colour bar recolours it, whatever the tool.
        if (selectionCount > 0 && tool != Tool.LASSO) {
            view?.recolorSelection(color)
            return
        }
        when (tool) {
            Tool.HIGHLIGHTER -> highlighterColor = color
            Tool.PEN -> penColor = color
            Tool.FOUNTAIN -> fountainColor = color
            Tool.NEON -> neonColor = color
            Tool.SPOILER -> spoilerColor = color
            Tool.AREA -> fillColor = color
            Tool.LASSO -> view?.recolorSelection(color)
            Tool.ERASER, Tool.LASER -> Unit
        }
        syncView()
    }



    /** Swatches the current tool always offers. */
    fun presetColors(): List<Int> = if (selectionCount > 0) penColors(paperDark) else when (tool) {
        Tool.HIGHLIGHTER -> HIGHLIGHTER_COLORS
        Tool.NEON -> NEON_COLORS
        Tool.SPOILER -> SPOILER_COLORS
        Tool.AREA -> fillColors(paperDark)
        else -> penColors(paperDark)
    }

    /**
     * The theme or the paper turned dark or light: the pens and the fill take the same place
     * in the other palette (the second swatch stays the second); a colour of the writer's own
     * stays as it is.
     */
    private fun followPalette() {
        val now = paperDark
        if (now == paletteDark) return
        fun swap(color: Int, from: List<Int>, to: List<Int>): Int {
            val i = from.indexOfFirst { sameColor(it, color) }
            return if (i >= 0) to[i] else color
        }
        penColor = swap(penColor, penColors(paletteDark), penColors(now))
        fountainColor = swap(fountainColor, penColors(paletteDark), penColors(now))
        fillColor = swap(fillColor, fillColors(paletteDark), fillColors(now))
        paletteDark = now
        syncView()
    }

    /** The user's own colours, in the order they were added, except twins of the tool's presets. */
    fun customChoices(): List<Int> = recentColors.filter { r -> presetColors().none { sameColor(it, r) } }

    /** Takes a custom colour out of the palette. */
    fun removeCustomColor(color: Int) {
        setRecentColors(recentColors.filter { (it and 0xFFFFFF) != (color and 0xFFFFFF) })
    }

    /**
     * A colour from the picker or the eyedropper. One that matches a swatch already shown
     * selects that swatch instead of adding a twin. Highlighter colours are always translucent.
     */
    fun pickCustomColor(color: Int) {
        val opaque = color or 0xFF000000.toInt()
        val existing = (presetColors() + recentColors).firstOrNull { sameColor(it, opaque) }
        if (existing == null) {
            // New colours go to the end of the palette; the oldest leave only past the limit.
            setRecentColors((recentColors + opaque).takeLast(MAX_CUSTOM))
        }
        val chosen = (existing ?: opaque) or 0xFF000000.toInt()
        // A recoloured highlighter stroke keeps its own translucency (see PageEdits.recolor).
        selectColor(if (tool == Tool.HIGHLIGHTER && selectionCount == 0) (chosen and 0x00FFFFFF) or 0x80000000.toInt() else chosen)
    }

    /** Same colour to the eye: every channel within a few steps (alpha ignored). */
    private fun sameColor(a: Int, b: Int): Boolean =
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) <= COLOR_TOLERANCE &&
            abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) <= COLOR_TOLERANCE &&
            abs((a and 0xFF) - (b and 0xFF)) <= COLOR_TOLERANCE

    /** Colour the current tool would paint with (for preselecting the picker). */
    fun currentColor(): Int = when (tool) {
        Tool.HIGHLIGHTER -> highlighterColor
        Tool.SPOILER -> spoilerColor
        Tool.AREA -> fillColor
        Tool.FOUNTAIN -> fountainColor
        Tool.NEON -> neonColor
        else -> penColor
    }

    /** Eyedropper on or off; the picked colour goes to the current tool like a custom one. */
    fun toggleColorPick() {
        pickingColor = !pickingColor
        if (pickingColor) showStatus(tr("Коснитесь места, откуда взять цвет", "Touch the spot to take the colour from"))
        syncView()
    }

    /** What the pen tool draws: a pen line, pencil or dashes. */
    var penKind by mutableStateOf(prefs.penKind)
        private set

    fun selectPenKind(kind: InkKind) {
        penKind = kind
        prefs.penKind = kind
        syncView()
    }

    /** Room kept beside the pages (see [PageEditorView.pageShift]). */
    var pageShift by mutableFloatStateOf(prefs.pageShift)
        private set

    fun changePageShift(value: Float) {
        pageShift = value.coerceIn(-PageEditorView.MAX_PAGE_SHIFT, PageEditorView.MAX_PAGE_SHIFT)
        prefs.pageShift = pageShift
        syncView()
    }

    /** Pattern of new dashed lines. */
    var dashStyle by mutableStateOf(prefs.dashStyle)
        private set

    fun changeDashStyle(style: DashStyle) {
        dashStyle = style.sane()
        prefs.dashStyle = dashStyle
        syncView()
    }

    /** The current dash pattern given to the selected dashed lines. */
    fun applyDashToSelection() {
        view?.restyleSelectedDashes(dashStyle)
    }

    /** Width the selected lines show (page units), or null when no lines are selected. */
    var selectionLineWidth by mutableStateOf<Float?>(null)
        private set

    /** Live while the slider moves; [endSelectionLineWidth] makes it one undo step. */
    fun setSelectionLineWidth(width: Float) {
        view?.setSelectionLineWidth(width)
        selectionLineWidth = width
    }

    fun endSelectionLineWidth() {
        view?.endSelectionLineWidth()
    }

    /** Text read from the selected handwriting, shown to copy (null: none). */
    var recognizedText by mutableStateOf<String?>(null)

    /** Reads the handwriting in the lasso selection as text. */
    fun recognizeSelection() {
        val ink = view?.selectedInk().orEmpty()
        when {
            ink.isEmpty() -> showStatus(tr("В выделении нет рукописных строк", "There are no handwritten lines in the selection"))
            handwriting.state != HandwritingIndex.State.Ready ->
                showStatus(tr("Сначала включите распознавание почерка: «Включить» под строкой поиска в библиотеке", "Turn on handwriting recognition first: “Turn on” under the search line in the library"))
            else -> {
                showStatus(tr("Распознаю…", "Recognising…"))
                handwriting.recognizeText(ink) { text ->
                    if (text == null) showStatus(tr("Не удалось распознать", "Could not recognise")) else recognizedText = text
                }
            }
        }
    }

    // --- spelling

    private val typos = HashMap<String, dev.inknotes.search.PageTypos>()
    private var spell: dev.inknotes.search.SpellCheck? = null

    /** A word with a wavy line under it that a finger tapped, and its page (null: none). */
    var tappedTypo by mutableStateOf<Pair<String, dev.inknotes.search.Spelling.Typo>?>(null)

    override fun typos(index: Int): dev.inknotes.search.PageTypos? = typos[notebook.pageIds.getOrNull(index)]

    override fun hand(): dev.inknotes.math.HandGlyphs? = math.fixes.hand.takeIf { math.fixes.inHand && !it.isEmpty() }

    override fun onTypoTapped(page: Int, typo: dev.inknotes.search.Spelling.Typo) {
        val id = notebook.pageIds.getOrNull(page) ?: return
        tappedTypo = id to typo
    }

    /** Spelling of the handwritten lines of the current page: maybe misspelt words underlined. */
    fun checkSpelling() {
        val index = pageIndex
        val id = notebook.pageIds.getOrNull(index) ?: return
        val context = view?.context?.applicationContext ?: return
        if (handwriting.state != HandwritingIndex.State.Ready) {
            return showStatus(tr("Сначала включите распознавание почерка: «Включить» под строкой поиска в библиотеке", "Turn on handwriting recognition first: “Turn on” under the search line in the library"))
        }
        val strokes = document(index).strokes
        val ink = strokes.filter { it.kind.isInk }
        if (ink.isEmpty()) return showStatus(tr("На странице нет рукописного текста", "There is no handwriting on the page"))
        val checker = spell ?: dev.inknotes.search.SpellCheck(context).also { spell = it }
        showStatus(tr("Проверяю орфографию…", "Checking spelling…"))
        handwriting.recognizeLines(ink) { lines ->
            if (lines == null) return@recognizeLines showStatus(tr("Не удалось распознать", "Could not recognise"))
            // Every checkable word of every line of prose, where it is on the page.
            class Spot(val word: dev.inknotes.search.Spelling.Word, val place: dev.inknotes.search.Spelling.Place, val h: Float)
            val spots = ArrayList<Spot>()
            for (line in lines) {
                if (!dev.inknotes.search.Spelling.prose(line.text)) continue
                val boxes = line.strokes.mapNotNull { i -> ink.getOrNull(i)?.let(PageEdits::bounds)?.let { dev.inknotes.search.Spelling.Box(it.left, it.top, it.right, it.bottom) } }
                val words = dev.inknotes.search.Spelling.words(line.text)
                val places = dev.inknotes.search.Spelling.places(line.text, words, boxes)
                val h = boxes.map { it.bottom - it.top }.sorted().getOrNull(boxes.size / 2) ?: line.box.height()
                for ((k, w) in words.withIndex()) if (w.checkable && k < places.size) spots += Spot(w, places[k], h)
            }
            if (spots.isEmpty()) return@recognizeLines showStatus(tr("Нет строк текста для проверки", "No lines of text to check"))
            val found = ArrayList<dev.inknotes.search.Spelling.Typo>()
            val problems = ArrayList<String>()
            val langs = spots.mapNotNull { it.word.lang }.distinct()
            var left = langs.size
            for (lang in langs) {
                checker.check(spots.filter { it.word.lang == lang }.map { it.word.text }, lang) { r ->
                    when (r) {
                        is dev.inknotes.search.SpellCheck.Result.Typos -> for (s in spots) {
                            if (s.word.lang == lang) r.words[s.word.text]?.let { found += dev.inknotes.search.Spelling.Typo(s.word.text, it, s.place.left, s.place.right, s.place.base, s.h) }
                        }
                        dev.inknotes.search.SpellCheck.Result.NoChecker -> problems += tr("в системе нет проверки правописания (Настройки Android → Язык и ввод → Проверка правописания)", "the system has no spell checker (Android settings → Language & input → Spell checker)")
                        dev.inknotes.search.SpellCheck.Result.NoLanguage -> problems += if (lang == dev.inknotes.search.Spelling.Lang.RU) tr("проверка правописания системы не знает русского", "the system spell checker does not know Russian") else tr("проверка правописания системы не знает английского", "the system spell checker does not know English")
                        dev.inknotes.search.SpellCheck.Result.Silent -> problems += tr("проверка правописания не ответила", "the spell checker did not answer")
                    }
                    if (--left > 0) return@check
                    // Marks only while the page is as it was checked.
                    typos[id] = dev.inknotes.search.PageTypos(strokes, found)
                    view?.refresh()
                    showStatus(
                        when {
                            problems.isNotEmpty() && found.isEmpty() -> tr("Не проверено: ", "Not checked: ") + problems.distinct().joinToString("; ")
                            found.isEmpty() -> tr("Ошибок не найдено", "No mistakes found")
                            else -> tr("Возможных ошибок: ${found.size}. Коснитесь подчёркнутого слова пальцем", "Possible mistakes: ${found.size}. Tap an underlined word with a finger")
                        },
                    )
                }
            }
        }
    }

    /** The tapped word is right: not underlined again, here or later. */
    fun ignoreTypo(word: String) {
        spell?.ignore(word)
        for ((k, t) in typos.toList()) typos[k] = dev.inknotes.search.PageTypos(t.strokes, t.items.filterNot { it.word.equals(word, ignoreCase = true) })
        tappedTypo = null
        view?.refresh()
    }

    /** The answer a finger tapped, shown with how it was found (null: none). */
    var tappedAnswer by mutableStateOf<PageAnswer?>(null)

    /** The answer whose formula is being corrected in the correction window (null: none). */
    var fixing by mutableStateOf<PageAnswer?>(null)

    /** A formula just written that may be misread: a small question offers to check it (null: none). */
    var checkOffer by mutableStateOf<PageAnswer?>(null)

    /** Formulas already seen on each page, so that only newly written ones are asked about. */
    private val seenFormulas = HashMap<String, MutableSet<String>>()
    private val askRandom = java.util.Random()

    /**
     * After the answers of the page being written on came: asks about one newly written formula
     * as the settings say (when it is unsure or got nothing, or now and then any).
     */
    private fun offerCheck(pageId: String, answers: List<PageAnswer>) {
        val keys = answers.mapNotNull { a -> a.fix?.let { f -> a to Correct.fingerprint(f.rows.flatMap { it.left + it.right.orEmpty() }) } }
        val seen = seenFormulas[pageId]
        if (seen == null) {
            // The page as it was opened: nothing on it is new.
            seenFormulas[pageId] = keys.mapTo(HashSet()) { it.second }
            return
        }
        val fresh = keys.filter { seen.add(it.second) }.map { it.first }
        checkOffer = checkOffer?.takeIf { old -> answers.any { it === old } }
        if (fresh.isEmpty()) return
        val pick = when (math.fixes.ask) {
            FixStore.Ask.NEVER -> null
            FixStore.Ask.UNSURE -> fresh.lastOrNull { it.unsure || it.missing }
            FixStore.Ask.SOMETIMES -> fresh.lastOrNull { it.unsure || it.missing } ?: fresh.last().takeIf { askRandom.nextInt(ASK_EVERY) == 0 }
        }
        if (pick != null) checkOffer = pick
    }

    /** A correction just made: its page and the fingerprints of the sides pinned, until the page is read again. */
    private class PinCheck(val pageId: String, val keys: Set<String>, val defines: Boolean)

    private var pinCheck: PinCheck? = null

    /**
     * After a correction the page is read again: when no answer comes from the corrected
     * formula any more, the writer is told so (the page reads it from other strokes, or it is
     * now a definition with nothing to show) instead of seeing the old answer stay.
     */
    private fun checkPinTook(pageId: String, answers: List<PageAnswer>) {
        val check = pinCheck ?: return
        val keys = check.keys
        if (check.pageId != pageId || keys.isEmpty()) return
        pinCheck = null
        val took = answers.any { a -> a.fix?.rows?.any { r -> Correct.fingerprint(r.left) in keys || r.right?.let { Correct.fingerprint(it) in keys } == true } == true }
        if (took) return
        if (check.defines) showStatus(tr("Запомнено как определение — для строк ниже", "Remembered as a definition — for the lines below"))
        else showStatus(tr("Исправление сохранено, но страница его не взяла. Если ответ остался прежним, нажмите на него → «Неверно…» → «Сохранить пример» и пришлите файл.", "The correction is saved, but the page did not take it. If the answer stayed as it was, tap it → “Wrong…” → “Save example” and send the file."))
    }

    /** The formula of [answer] was set by hand (pinned to its strokes). */
    fun isPinned(answer: PageAnswer): Boolean {
        val fix = answer.fix ?: return false
        val pins = math.fixes.pins()
        return fix.rows.any { row -> Correct.fingerprint(row.left) in pins || row.right?.let { Correct.fingerprint(it) in pins } == true }
    }

    /** Back to reading the formula of [answer] as recognised: its pins taken off. */
    fun unpinFix(answer: PageAnswer) {
        val fix = answer.fix ?: return
        for (row in fix.rows) {
            math.fixes.unpin(Correct.fingerprint(row.left))
            row.right?.let { math.fixes.unpin(Correct.fingerprint(it)) }
        }
        val pageId = mathAnswers.entries.firstOrNull { (_, list) -> list.any { it === answer } }?.key
        if (pageId != null) mathRevision.remove(pageId) else mathRevision.clear()
        requestMath()
    }

    /**
     * The eraser went over [answer]: it stays away until its "=" is written anew (the pin is
     * the fingerprint of the "=" strokes). Said once per stroke of the eraser.
     */
    override fun onAnswerErased(page: Int, answer: PageAnswer) {
        val key = answer.key ?: return
        val hideKey = dev.inknotes.math.MathPage.hideKey(key)
        math.fixes.pin(hideKey, "1")
        val pageId = mathAnswers.entries.firstOrNull { (_, list) -> list.any { it === answer } }?.key
            ?: notebook.pageIds.getOrNull(page)
        // Gone from the page at once, not when the page is read again.
        if (pageId != null) {
            mathAnswers[pageId] = mathAnswers[pageId].orEmpty().filter { it !== answer }
            record(HistoryStep(emptyList(), listOf(HiddenAnswer(pageId, hideKey, answer))))
        }
        view?.refresh()
        if (pageId != null) mathRevision.remove(pageId) else mathRevision.clear()
        requestMath()
        showStatus(
            if (answer.answer is dev.inknotes.math.Answer.Graph || answer.answer is dev.inknotes.math.Answer.Surface) tr("График стёрт. Вернуть — «Отменить» или переписать «=»", "Graph erased. Undo or write “=” again to bring it back")
            else tr("Ответ стёрт. Вернуть — «Отменить» или переписать «=»", "Answer erased. Undo or write “=” again to bring it back"),
        )
    }

    /** Opens the correction window for [answer]. */
    fun startFix(answer: PageAnswer) {
        checkOffer = null
        tappedAnswer = null
        if (answer.fix != null) fixing = answer
    }

    /**
     * The writer's corrections: [texts] (left and right formula text of every formula, the
     * equations of a system in order) pinned to the strokes they read; the symbols chosen
     * learned. The page is then read anew.
     */
    fun applyFix(answer: PageAnswer, texts: List<Pair<String, String?>>, read: List<String>, chosen: List<String>, strokes: List<List<dev.inknotes.math.Ink>> = emptyList(), places: List<dev.inknotes.math.Placements.P> = emptyList()) {
        val fix = answer.fix ?: return
        for ((row, text) in fix.rows.zip(texts)) {
            val (left, right) = text
            if (left.isNotBlank()) math.fixes.pin(Correct.fingerprint(row.left), left)
            if (right != null && right.isNotBlank() && row.right != null) math.fixes.pin(Correct.fingerprint(row.right), right)
        }
        math.fixes.learn(read, chosen, strokes, places)
        val pageId = mathAnswers.entries.firstOrNull { (_, list) -> list.any { it === answer } }?.key
        pinCheck = pageId?.let { id ->
            val keys = fix.rows.zip(texts).flatMap { (row, t) ->
                listOfNotNull(
                    Correct.fingerprint(row.left).takeIf { t.first.isNotBlank() },
                    row.right?.let { r -> Correct.fingerprint(r).takeIf { t.second?.isNotBlank() == true } },
                )
            }.toSet()
            // a = …, f(x) = …: a definition for the lines below, no answer of its own.
            val defines = !fix.graph && texts.any { (l, r) ->
                r != null && dev.inknotes.math.MathPage.parseText(l)?.let { runCatching { dev.inknotes.math.Calc.isDefinition(it) }.getOrDefault(false) } == true
            }
            PinCheck(id, keys, defines)
        }
        if (pageId != null) mathRevision.remove(pageId) else mathRevision.clear()
        requestMath()
    }

    /**
     * Saves the page of [answer] as a test case with the answer it should have given, and offers
     * to send the file ([onReady] gets a shareable link). Kept in the app's files too.
     */
    fun reportWrongAnswer(context: Context, answer: PageAnswer, expected: String, onReady: (Uri) -> Unit) {
        val pageId = mathAnswers.entries.firstOrNull { (_, list) -> list.any { it === answer } }?.key ?: return showStatus(tr("Страница ответа не найдена", "The answer's page was not found"))
        val doc = docs[pageId] ?: return
        showStatus(tr("Сохраняю пример…", "Saving the example…"))
        math.report(doc.strokes, notebook.pageWidthUnits(pageId), answer.x, answer.y, expected) { json ->
            if (json == null) return@report showStatus(tr("Не удалось сохранить пример", "Could not save the example"))
            val name = "math-report-${java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(java.util.Date())}.json"
            runCatching { context.getExternalFilesDir("math-reports")?.let { File(it, name).writeText(json) } }
            val shared = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(shared, name)
            runCatching { file.writeText(json) }.onFailure { return@report showStatus(tr("Не удалось сохранить пример", "Could not save the example")) }
            showStatus(tr("Пример сохранён", "Example saved"))
            onReady(FileProvider.getUriForFile(context, context.packageName + ".files", file))
        }
    }

    /** A number on its scale: [knob] of page [pageId], now at [value]. */
    class Scaling(val pageId: String, val knob: dev.inknotes.math.Knob, val value: Double)

    /** The scale shown under the page, or null. */
    var scaling by mutableStateOf<Scaling?>(null)
        private set

    override fun onKnobTapped(page: Int, knob: dev.inknotes.math.Knob) {
        val id = notebook.pageIds.getOrNull(page) ?: return
        scaling?.let { if (it.knob.key != knob.key) endScaling() }
        checkOffer = null
        scaling = Scaling(id, knob, knob.value)
        math.turning = knob.key to knob.value
        view?.refresh()
    }

    override fun knobs(index: Int): List<dev.inknotes.math.Knob> =
        if (math.state == MathNotes.State.Ready) mathKnobs[notebook.pageIds.getOrNull(index)].orEmpty() else emptyList()

    override fun turning(): Pair<String, Double>? = scaling?.let { it.knob.key to it.value }

    /** The number on the scale set to [value]: the page's answers follow at once. */
    fun turnTo(value: Double) {
        val s = scaling ?: return
        if (!value.isFinite() || value == s.value) return
        scaling = Scaling(s.pageId, s.knob, value)
        math.turning = s.knob.key to value
        mathRevision.remove(s.pageId)
        requestMath()
        view?.refresh()
    }

    /** The scale closed: the value kept (as written again when it is the written one). */
    fun endScaling() {
        val s = scaling ?: return
        math.fixes.scale(s.knob.key, s.value.takeIf { abs(it - s.knob.written) > 1e-12 })
        math.turning = null
        scaling = null
        mathRevision.remove(s.pageId)
        requestMath()
        view?.refresh()
    }

    /** Back to the number as written. */
    fun resetScaling() {
        val s = scaling ?: return
        turnTo(s.knob.written)
    }

    override fun onAnswerTapped(answer: PageAnswer) {
        val g = answer.answer as? dev.inknotes.math.Answer.Graph
        val surface = (answer.answer as? dev.inknotes.math.Answer.Surface)?.spec(graphKey(answer))
        when {
            // Unsure or nothing: straight to correcting how it was read.
            answer.fix != null && (answer.unsure || answer.missing || answer.error) -> startFix(answer)
            // A graph: its own window over the page.
            (g != null && g.fns.isNotEmpty() && g.exprs.size == g.fns.size) || surface != null -> {
                val id = mathAnswers.entries.firstOrNull { (_, list) -> answer in list }?.key ?: notebook.pageIds.getOrNull(pageIndex)
                val spec = surface ?: g!!.spec(graphKey(answer))
                if (id != null) graphWin = GraphWin(spec, id, answer, null)
            }
            else -> tappedAnswer = answer
        }
    }

    // --- graphs as pictures in the notebook

    /** Answers as analysed, before the small graphs already put in the notebook as pictures are left out. */
    private val mathRaw = HashMap<String, List<PageAnswer>>()

    /** What each graph picture of the notebook shows, by file (null: an ordinary picture). */
    private val graphSpecs = HashMap<String, dev.inknotes.math.GraphSpec?>()

    private fun graphKey(a: PageAnswer): String? =
        a.fix?.takeIf { a.answer is dev.inknotes.math.Answer.Graph || a.answer is dev.inknotes.math.Answer.Surface }?.let { f -> dev.inknotes.math.Correct.fingerprint(f.left + f.right.orEmpty()) }

    /** What the picture [file] shows when it is a graph's; read once from the file. */
    private fun graphSpecOf(file: String): dev.inknotes.math.GraphSpec? =
        graphSpecs.getOrPut(file) { repo.graphSpec(notebook, file)?.let { dev.inknotes.math.GraphSpec.decode(it) } }

    override fun isGraphPicture(file: String): Boolean = graphSpecOf(file) != null

    /** The answers of page [id], without the small graphs whose picture is already on the page. */
    private fun placeAnswers(id: String) {
        val raw = mathRaw[id]
        if (raw == null) {
            mathAnswers.remove(id)
            return
        }
        val doc = docs[id]
        val inPictures = doc?.images.orEmpty().mapNotNull { if (it.isText) null else graphSpecOf(it.file)?.key }.toSet()
        mathAnswers[id] = if (inPictures.isEmpty()) raw else raw.filter { a -> graphKey(a)?.let { it !in inPictures } ?: true }
    }

    /**
     * A graph in its own window: from a small graph after "=" ([answer]) or from its picture
     * in the notebook ([image]), on page [pageId].
     */
    class GraphWin(val spec: dev.inknotes.math.GraphSpec, val pageId: String, val answer: PageAnswer?, val image: PageImage?)

    var graphWin by mutableStateOf<GraphWin?>(null)
        private set

    /** The page's answer a graph window shows: its own, or for a picture, the graph it was made from. */
    fun graphAnswer(w: GraphWin): PageAnswer? =
        w.answer?.takeIf { it.fix != null } ?: w.spec.key?.let { key -> mathRaw[w.pageId]?.firstOrNull { graphKey(it) == key && it.fix != null } }

    /** A picture to redraw once its graph is read again: page, graph key, the picture, its old view. */
    private var redrawAfterFix: GraphWin? = null

    /** "How it was read" for the function of a graph: the correction window over the graph's formula. */
    fun fixGraph(w: GraphWin) {
        val a = graphAnswer(w) ?: return showStatus(tr("Формула этого графика не найдена на странице", "The formula of this graph is not on the page"))
        graphWin = null
        // A picture keeps the graph as it was drawn: redrawn when the formula is corrected.
        redrawAfterFix = w.takeIf { it.image != null }
        startFix(a)
    }

    /** After the page is read again: a graph picture whose formula was corrected, redrawn in its place with its view. */
    private fun redrawCorrectedGraph(id: String, answers: List<PageAnswer>) {
        val w = redrawAfterFix ?: return
        if (w.pageId != id || fixing != null) return
        val key = w.spec.key ?: return
        val a = answers.firstOrNull { graphKey(it) == key } ?: return
        val fresh = (a.answer as? dev.inknotes.math.Answer.Graph)?.spec(key)?.let { if (it.isSurface) it else it.with(w.spec.x0, w.spec.x1, w.spec.y0, w.spec.y1, w.spec.points, w.spec.square) }
            ?: (a.answer as? dev.inknotes.math.Answer.Surface)?.spec(key)
            ?: return
        // The page read before the correction took: still waited for (cleared only once redrawn).
        if (fresh.encode() == w.spec.encode()) return
        redrawAfterFix = null
        val img = w.image ?: return
        saveGraph(GraphWin(fresh, id, a, img), fresh, img.w / img.h.coerceAtLeast(1f))
    }

    fun closeGraph() {
        graphWin = null
    }

    override fun onGraphPictureTapped(page: Int, image: PageImage): Boolean {
        val spec = graphSpecOf(image.file) ?: return false
        val id = notebook.pageIds.getOrNull(page) ?: return false
        graphWin = GraphWin(spec, id, null, image)
        return true
    }

    /**
     * What the window shows ([spec]) into the notebook as a picture, [aspect] wide to tall: a
     * new picture where the small graph was, or the old picture redrawn in its place.
     */
    fun saveGraph(w: GraphWin, spec: dev.inknotes.math.GraphSpec, aspect: Float) {
        val nb = notebook
        val k = aspect.takeIf { it.isFinite() && it > 0.2f && it < 5f } ?: 1.5f
        val pxW = GRAPH_PICTURE_PX
        val pxH = (pxW / k).toInt().coerceIn(200, 2400)
        val darkPaper = paperDark
        graphWin = null
        showStatus(tr("Рисую график…", "Drawing the graph…"))
        Thread {
            val bmp = runCatching { dev.inknotes.editor.GraphPainter.picture(spec, pxW, pxH, darkPaper) }.getOrNull()
            handler.post {
                if (bmp == null) return@post showStatus(tr("Не удалось нарисовать график", "Could not draw the graph"))
                repo.saveGraphAsync(nb, bmp, spec.encode()) { saved ->
                    val (file, _, _) = saved ?: return@saveGraphAsync showStatus(tr("Не удалось сохранить график", "Could not save the graph"))
                    graphSpecs[file] = spec
                    val page = notebook.pageIds.indexOf(w.pageId).takeIf { it >= 0 } ?: return@saveGraphAsync
                    val v = view ?: return@saveGraphAsync
                    val old = w.image
                    if (old != null) {
                        // Redrawn in its place: as wide as it was, as tall as the window's view.
                        v.replaceImage(page, old, PageImage(file, old.x, old.y, old.w, old.w / k, old.rotation, null, old.layer))
                    } else {
                        val a = w.answer
                        val width = (a?.size ?: 40f) * dev.inknotes.math.Plot.WIDTH * 1.6f
                        val x = a?.x ?: v.visibleCenter(page)[0] - width / 2
                        val y = a?.y ?: v.visibleCenter(page)[1]
                        v.insert(page, images = listOf(PageImage(file, x, y, width, width / k)))
                    }
                    placeAnswers(w.pageId)
                    view?.refresh()
                    showStatus(tr("График в тетради. Коснитесь его, затем ещё раз — откроется окно графика", "The graph is in the notebook. Tap it, then again, to open its window"))
                }
            }
        }.start()
    }

    override fun onHint(text: String) = showStatus(text)

    override fun onColorPicked(color: Int) {
        pickingColor = false
        pickCustomColor(color)
    }

    fun setDarkTheme(value: Boolean) {
        if (dark == value) return
        dark = value
        view?.dark = value
        applyBackground()
        invalidateThumbnails()
    }

    fun setBackground(forDark: Boolean, bg: PageBackground) {
        notebook = repo.setBackground(notebook, forDark, bg)
        applyBackground()
        invalidateThumbnails()
    }

    fun importPhoto(forDark: Boolean, uri: Uri, resolver: ContentResolver) {
        importingPhoto = true
        repo.importPhotoAsync(notebook, uri, resolver) { name ->
            importingPhoto = false
            if (name != null) setBackground(forDark, PageBackground(PaperKind.PHOTO, name))
        }
    }

    /** Thumbnail source for the background dialog; decoded once per photo. */
    fun photo(name: String?): Bitmap? =
        name?.let { photoCache.getOrPut(it) { repo.loadPhoto(notebook, it) } }

    private fun applyBackground() {
        val v = view ?: return
        val bg = notebook.background(dark)
        v.paper = bg
        v.paperPhoto = if (bg.kind == PaperKind.PHOTO) photo(bg.photo) else null
        followPalette()
    }

    fun selectEraserMode(m: EraserMode) {
        eraserMode = m
        syncView()
    }

    fun selectFillPattern(p: FillPattern) {
        fillPattern = p
        prefs.hatchPattern = p
        syncView()
    }

    fun changeFillStyle(style: HatchStyle) {
        fillStyle = style.sane()
        prefs.hatchStyle = fillStyle
        syncView()
    }

    fun applyFill() = view?.applyFill(fillPattern, fillColor, fillStyle)

    /** Current pattern and hatch settings onto the selected fills (one undo step). */
    fun restyleSelection() = view?.restyleSelection(fillPattern, fillStyle)

    fun cancelArea() = view?.clearPendingArea()

    fun deleteSelection() = view?.deleteSelection()

    fun duplicateSelection() = view?.duplicateSelection()

    fun clearSelection() = view?.clearSelection()

    fun selectSize(size: Float) {
        when (tool) {
            Tool.HIGHLIGHTER -> highlighterSize = size.also { prefs.setToolSize("highlighter", it) }
            Tool.FOUNTAIN -> fountainSize = size.also { prefs.setToolSize("fountain", it) }
            Tool.NEON -> neonSize = size.also { prefs.setToolSize("neon", it) }
            Tool.SPOILER -> spoilerSize = size.also { prefs.setToolSize("spoiler", it) }
            Tool.ERASER -> eraserSize = size.also { prefs.setToolSize("eraser", it) }
            else -> penSize = size.also { prefs.setToolSize("pen", it) }
        }
        syncView()
    }

    // ------------------------------------------------------------ undo / redo

    private fun onPageEdited(doc: PageDocument) {
        group?.let {
            if (doc.pageId !in it) it += doc.pageId
            return
        }
        record(HistoryStep(listOf(doc.pageId), beforeSelection = view?.selectionBeforeEdit()))
    }

    private fun record(step: HistoryStep) {
        undoPages.addLast(step)
        if (undoPages.size > MAX_HISTORY) undoPages.removeFirst()
        redoPages.clear()
        for ((id, other) in docs) if (id !in step.pages) other.clearRedo()
        if (step.pages.isNotEmpty()) pendingSelectionStep = step
        updateUndo()
    }

    /** Edits made by [block] undo and redo as one step. */
    override fun editsTogether(block: () -> Unit) {
        if (group != null) return block()
        val pages = ArrayList<String>()
        group = pages
        groupBeforeSelection = view?.selectionBeforeEdit()
        try {
            block()
        } finally {
            val beforeSel = groupBeforeSelection
            group = null
            groupBeforeSelection = null
            if (pages.isNotEmpty()) record(HistoryStep(pages, beforeSelection = beforeSel))
        }
    }

    /** The undo button: not in the middle of a stroke or a drag, which would be recorded against the undone page. */
    fun undo() {
        if (view?.busy != true) undoStep()
    }

    fun redo() {
        if (view?.busy != true) redoStep()
    }

    private fun undoStep() {
        pendingSelectionStep = null
        while (undoPages.isNotEmpty()) {
            val step = undoPages.removeLast()
            val done = step.pages.asReversed().filter { docs[it]?.undo() == true }
            val restored = step.hidden
            if (done.isEmpty() && restored.isEmpty()) continue
            for (h in restored) {
                math.fixes.unpin(h.hideKey)
                val list = mathAnswers[h.pageId].orEmpty()
                if (list.none { it === h.answer || (h.answer.key != null && it.key == h.answer.key) }) mathAnswers[h.pageId] = list + h.answer
                mathRevision.remove(h.pageId)
            }
            redoPages.addLast(HistoryStep(done.asReversed(), restored, step.beforeSelection, step.afterSelection))
            val focusPage = done.lastOrNull() ?: restored.last().pageId
            if (done.isNotEmpty()) {
                contentReplaced(focusPage, step.beforeSelection)
            } else {
                view?.refresh()
                val index = notebook.pageIds.indexOf(focusPage)
                if (index >= 0 && index != pageIndex) view?.scrollToPage(index)
                updateUndo()
                requestMath()
            }
            return
        }
        updateUndo()
    }

    private fun redoStep() {
        pendingSelectionStep = null
        while (redoPages.isNotEmpty()) {
            val step = redoPages.removeLast()
            val done = step.pages.filter { docs[it]?.redo() == true }
            val hidden = step.hidden
            if (done.isEmpty() && hidden.isEmpty()) continue
            for (h in hidden) {
                math.fixes.pin(h.hideKey, "1")
                mathAnswers[h.pageId] = mathAnswers[h.pageId].orEmpty().filter { it !== h.answer && (h.answer.key == null || it.key != h.answer.key) }
                mathRevision.remove(h.pageId)
            }
            undoPages.addLast(HistoryStep(done, hidden, step.beforeSelection, step.afterSelection))
            val focusPage = done.lastOrNull() ?: hidden.last().pageId
            if (done.isNotEmpty()) {
                contentReplaced(focusPage, step.afterSelection)
            } else {
                view?.refresh()
                val index = notebook.pageIds.indexOf(focusPage)
                if (index >= 0 && index != pageIndex) view?.scrollToPage(index)
                updateUndo()
                requestMath()
            }
            return
        }
        updateUndo()
    }

    /** Shows the page an undo/redo touched if it is off screen, and restores selection if the step had one. */
    private fun contentReplaced(pageId: String, selection: PageEditorView.SelectionSnapshot? = null) {
        val selPage = selection?.let { notebook.pageIds.indexOf(it.pageId) } ?: -1
        view?.onContentReplaced(selection, selPage)
        val index = notebook.pageIds.indexOf(pageId)
        if (index >= 0 && index != pageIndex) view?.scrollToPage(index)
        onDocumentChanged()
    }

    private fun updateUndo() {
        canUndo = undoPages.isNotEmpty()
        canRedo = redoPages.isNotEmpty()
    }

    // ------------------------------------------------------------------ pages

    /** Jumps to a search hit and highlights the found line. */
    fun showHit(hit: SearchHit) {
        val line = hit.line
        val said = hit.speech
        when {
            said != null -> {
                goToPage(hit.pageIndex)
                // The phrase is heard from its start, a little before (the word may begin early).
                notebook.recordings.firstOrNull { it.file == said.file }?.let { rec ->
                    play(rec, (said.atMs - SPEECH_LEAD_MS).coerceAtLeast(0))
                    showStatus("«${said.text}»")
                }
            }
            line == null -> goToPage(hit.pageIndex)
            else -> view?.flash(hit.pageIndex, line.box)
        }
    }

    fun searchHere(query: String, onResult: (List<SearchHit>) -> Unit) {
        flush()
        handwriting.search(query, notebook, onResult)
    }

    fun currentPageText(onResult: (List<TextLine>) -> Unit) {
        flush()
        handwriting.pageText(notebook, notebook.pageIds[pageIndex], onResult)
    }

    fun goToPage(index: Int, y: Float = 0f) {
        if (index !in notebook.pageIds.indices) return
        view?.scrollToPage(index, y)
    }

    // ------------------------------------------------------ contents and links

    /** Dialogs asked for from the selection bar. */
    var showLinkDialog by mutableStateOf(false)
    var showAddBookmark by mutableStateOf(false)
    var showLayersDialog by mutableStateOf(false)

    fun goToBookmark(b: dev.inknotes.data.Bookmark) = goToPage(notebook.pageIds.indexOf(b.pageId), b.y)

    /** A new entry of the table of contents at the selection (or the top of the current page). */
    fun addBookmark(title: String, page: Int, y: Float) {
        val pageId = notebook.pageIds.getOrNull(page) ?: return
        notebook = repo.setToc(notebook, notebook.toc + dev.inknotes.data.Bookmark(pageId, y, title.trim().ifEmpty { tr("Страница ${page + 1}", "Page ${page + 1}") }))
        showStatus(tr("Добавлено в оглавление", "Added to contents"))
    }

    fun renameBookmark(b: dev.inknotes.data.Bookmark, title: String) {
        notebook = repo.setToc(notebook, notebook.toc.map { if (it == b) it.copy(title = title.trim().ifEmpty { it.title }) else it })
    }

    fun deleteBookmark(b: dev.inknotes.data.Bookmark) {
        notebook = repo.setToc(notebook, notebook.toc - b)
    }

    /** Where a new entry or link from the selection goes: its page and top; else the page in view. */
    fun selectionPlace(): Pair<Int, android.graphics.RectF?> {
        val v = view
        val r = if (selectionCount > 0) v?.selectionRect() else null
        return (if (r != null && v != null) v.selectionPageIndex else pageIndex) to r
    }

    /** The selection's handwriting as text (for the title of an entry), or null when it cannot be read. */
    fun selectionText(onResult: (String?) -> Unit) {
        val ink = view?.selectedInk().orEmpty()
        if (ink.isEmpty() || handwriting.state != HandwritingIndex.State.Ready) return onResult(null)
        handwriting.recognizeText(ink) { onResult(it?.lines()?.firstOrNull { l -> l.isNotBlank() }?.trim()) }
    }

    /** Makes the selection a link to page [target] (at [targetY]). */
    fun linkSelection(target: Int, targetY: Float = 0f) {
        val (page, r) = selectionPlace()
        val pageId = notebook.pageIds.getOrNull(page) ?: return
        val targetId = notebook.pageIds.getOrNull(target) ?: return
        if (r == null) return
        val link = dev.inknotes.data.PageLink(pageId, r.left, r.top, r.right, r.bottom, targetId, targetY)
        // A new link over an old one replaces it.
        notebook = repo.setLinks(notebook, notebook.links.filterNot { it.pageId == pageId && overlaps(it, r) } + link)
        view?.clearSelection()
        view?.refresh()
        showStatus(tr("Ссылка на страницу ${target + 1}: коснитесь её пальцем", "Link to page ${target + 1}: touch it with a finger"))
    }

    /** Links under the selection. */
    fun selectionLinks(): List<dev.inknotes.data.PageLink> {
        val (page, r) = selectionPlace()
        val pageId = notebook.pageIds.getOrNull(page) ?: return emptyList()
        if (r == null) return emptyList()
        return notebook.links.filter { it.pageId == pageId && overlaps(it, r) }
    }

    fun removeLinks(links: List<dev.inknotes.data.PageLink>) {
        notebook = repo.setLinks(notebook, notebook.links - links.toSet())
        view?.refresh()
    }

    private fun overlaps(l: dev.inknotes.data.PageLink, r: android.graphics.RectF) =
        l.left < r.right && l.right > r.left && l.top < r.bottom && l.bottom > r.top

    override fun links(index: Int): List<android.graphics.RectF> {
        val pageId = notebook.pageIds.getOrNull(index) ?: return emptyList()
        return notebook.links.filter { it.pageId == pageId }.map { android.graphics.RectF(it.left, it.top, it.right, it.bottom) }
    }

    override fun followLink(index: Int, x: Float, y: Float): Boolean {
        val pageId = notebook.pageIds.getOrNull(index) ?: return false
        val link = notebook.links.lastOrNull { it.pageId == pageId && it.contains(x, y) } ?: return followPdfLink(pageId, x, y)
        val target = notebook.pageIds.indexOf(link.target)
        if (target < 0) return false
        goToPage(target, link.targetY)
        showStatus(tr("Страница ${target + 1}", "Page ${target + 1}"))
        return true
    }

    fun addPageAfterCurrent() = addPageAt(pageIndex + 1)

    /** The next stroke down a page opens room there (see [PageEditorView.insertingSpace]). */
    var insertingSpace by mutableStateOf(false)
        private set

    fun toggleInsertSpace() {
        insertingSpace = !insertingSpace
        if (insertingSpace) showStatus(tr("Проведите вниз от места, где нужна строка; вверх — убрать пустое место", "Swipe down from where you need a line; up to remove empty space"))
        syncView()
    }

    override fun onSpaceDone() {
        insertingSpace = false
    }

    override fun addPageAfter(after: Int): Int? {
        if (after !in notebook.pageIds.indices) return null
        val pageId = notebook.pageIds[after]
        val size = pageId.takeIf { it !in notebook.pdfPages }?.let(notebook::pageSize)?.let(::freshSize) ?: PageSize.DEFAULT
        notebook = repo.insertPage(notebook, after + 1, size)
        view?.relayout()
        showStatus(tr("Не поместившееся — на новой странице ${after + 2}", "What did not fit is on a new page ${after + 2}"))
        return after + 1
    }

    override fun onPullForNewPage(): Boolean {
        val n = notebook.pageIds.size
        addPageAt(n)
        if (notebook.pageIds.size == n) return false
        showStatus(tr("Новая страница ${n + 1}", "New page ${n + 1}"))
        return true
    }

    fun addPageAt(index: Int) {
        flush()
        // A new page continues the one before it: same paper size and orientation.
        val before = notebook.pageIds.getOrNull(index - 1)
        val size = before?.takeIf { it !in notebook.pdfPages }?.let(notebook::pageSize)?.let(::freshSize) ?: PageSize.DEFAULT
        notebook = repo.insertPage(notebook, index.coerceIn(0, notebook.pageIds.size), size)
        view?.relayout()
        goToPage(index)
    }

    fun deletePage(index: Int) {
        if (notebook.pageIds.size <= 1 || index !in notebook.pageIds.indices) return
        flush()
        val pageId = notebook.pageIds[index]
        notebook = repo.deletePage(notebook, pageId)
        docs.remove(pageId)
        savedRevision.remove(pageId)
        for (history in listOf(undoPages, redoPages)) {
            val kept = history.map { HistoryStep(it.pages - pageId, it.hidden.filter { h -> h.pageId != pageId }) }.filter { !it.isEmpty }
            history.clear()
            history.addAll(kept)
        }
        pdfBitmaps.remove(pageId)
        thumbnails.remove(pageId)
        updateUndo()
        view?.relayout()
        goToPage(index.coerceAtMost(notebook.pageIds.lastIndex))
    }

    /** A new page after one of [size]: the same paper; a canvas starts small again. */
    private fun freshSize(size: PageSize) = if (size.isCanvas) PageSize.CANVAS else size

    private val growRunnable = Runnable { growCanvases() }

    /**
     * Canvas pages whose writing came near the right or bottom edge get room past it. Checked
     * a moment after a change, once the pen is off and nothing is selected.
     */
    private fun growCanvases() {
        val v = view ?: return
        if (notebook.pageSizes.values.none { it.isCanvas }) return
        if (v.isBusy) {
            handler.postDelayed(growRunnable, GROW_DELAY_MS)
            return
        }
        var nb = notebook
        val k = dev.inknotes.data.Notebook.MM_PER_UNIT
        for ((i, id) in nb.pageIds.withIndex()) {
            val size = nb.pageSize(id)
            if (!size.isCanvas) continue
            val b = v.contentBounds(i) ?: continue
            val (w, h) = dev.inknotes.data.CanvasGrowth.grow(size.canvasW, size.canvasH, b.right * k, b.bottom * k) ?: continue
            nb = repo.setPageSize(nb, listOf(id), size.copy(canvasW = w, canvasH = h))
        }
        if (nb === notebook) return
        notebook = nb
        invalidateThumbnails()
        v.relayout(keepZoom = true)
    }

    /** Page size of page [index] if it is a canvas: back to what is written on it. */
    fun fitCanvas(index: Int) {
        val id = notebook.pageIds.getOrNull(index) ?: return
        val size = notebook.pageSize(id)
        if (!size.isCanvas) return
        flush()
        val k = dev.inknotes.data.Notebook.MM_PER_UNIT
        val b = view?.contentBounds(index)
        val (w, h) = if (b == null) PageSize.CANVAS.canvasW to PageSize.CANVAS.canvasH else dev.inknotes.data.CanvasGrowth.fit(b.right * k, b.bottom * k)
        notebook = repo.setPageSize(notebook, listOf(id), size.copy(canvasW = w, canvasH = h))
        invalidateThumbnails()
        view?.relayout()
        goToPage(index)
    }

    /** Paper size of page [index], or of every paper page when [all]. */
    fun setPageSize(index: Int, size: PageSize, all: Boolean = false) {
        if (index !in notebook.pageIds.indices) return
        flush()
        val ids = if (all) notebook.pageIds else listOf(notebook.pageIds[index])
        notebook = repo.setPageSize(notebook, ids, size)
        invalidateThumbnails()
        view?.relayout()
        goToPage(index)
    }

    /** The size dialog's lock and unit, kept while the notebook is open. */
    var keepProportions by mutableStateOf(true)
    var sizeUnit by mutableStateOf(LengthUnit.MM)

    /** Width and height of the selection on paper, in millimetres. */
    fun selectionSizeMm(): Pair<Float, Float>? {
        val v = view ?: return null
        val (w, h) = v.selectionSize() ?: return null
        val k = mmPerUnit(v.selectionPageIndex)
        return w * k to h * k
    }

    fun resizeSelectionMm(wMm: Float, hMm: Float) {
        val v = view ?: return
        val k = mmPerUnit(v.selectionPageIndex)
        v.resizeSelection(wMm / k, hMm / k, proportional = keepProportions)
    }

    fun isPdfPage(index: Int = pageIndex) = notebook.pageIds.getOrNull(index)?.let { it in notebook.pdfPages } == true

    fun pageSize(index: Int = pageIndex): PageSize = notebook.pageIds.getOrNull(index)?.let(notebook::pageSize) ?: PageSize.DEFAULT

    /**
     * Moves page [from] to [to]. With [follow] the moved page is shown; otherwise the page
     * on screen stays where it is on screen (dragging thumbnails around).
     */
    fun movePage(from: Int, to: Int, follow: Boolean = false) {
        if (from !in notebook.pageIds.indices || to !in notebook.pageIds.indices || from == to) return
        val shown = notebook.pageIds.getOrNull(pageIndex)
        val place = view?.pagePlace(pageIndex)
        notebook = repo.movePage(notebook, from, to)
        view?.relayout()
        val now = notebook.pageIds.indexOf(shown)
        when {
            follow -> goToPage(to)
            place != null && now >= 0 -> view?.restorePagePlace(now, place)
        }
    }

    /** Puts a copy of page [index] right after it and shows the copy. */
    fun duplicatePage(index: Int) {
        if (index !in notebook.pageIds.indices) return
        flush()
        val pageId = notebook.pageIds[index]
        val content = docs[pageId]?.content() ?: repo.loadPage(notebook, pageId)
        // New elements: selection and undo go by identity, so the pages share none.
        val copy = PageContent(
            content.strokes.map { PageStroke(it.kind, it.stroke, it.dash, it.layer, it.follows) },
            content.fills.map { it.copy() },
            content.images.map { it.moved() },
        )
        notebook = repo.duplicatePage(notebook, index, copy)
        handwriting.pageSaved(notebook, notebook.pageIds[index + 1], copy)
        view?.relayout()
        goToPage(index + 1)
    }

    // ------------------------------------------------------------- thumbnails

    /**
     * Renders a small picture of a page on a background thread unless the stored one is
     * current. Content is snapshotted on the main thread (page lists are immutable).
     */
    fun requestThumbnail(pageId: String) {
        val doc = docs[pageId]
        val revision = doc?.revision ?: -1
        if (thumbRevision[pageId] == revision && thumbnails.containsKey(pageId)) return
        thumbRevision[pageId] = revision
        val nb = notebook
        val content = doc?.content()
        val ref = nb.pdfPages[pageId]
        val bg = nb.background(dark)
        val photo = if (bg.kind == PaperKind.PHOTO) photo(bg.photo) else null
        val darkNow = dark
        runCatching {
            thumbExec.execute {
                // A broken page must cost a thumbnail, never the app: an uncaught throwable
                // on this thread would kill the process.
                val bitmap = runCatching { renderThumbnail(nb, pageId, content, ref, bg, photo, darkNow) }.getOrNull()
                    ?: return@execute
                handler.post { thumbnails[pageId] = bitmap.asImageBitmap() }
            }
        }
    }

    private fun renderThumbnail(
        nb: Notebook,
        pageId: String,
        content: dev.inknotes.data.PageContent?,
        ref: dev.inknotes.data.PdfPageRef?,
        bg: PageBackground,
        photo: Bitmap?,
        darkNow: Boolean,
    ): Bitmap {
        val c = content ?: repo.loadPage(nb, pageId)
        val pageHeight = nb.pageHeightUnits(pageId)
        val pdf = ref?.let { runCatching { pdfPages.renderBlocking(nb, it, THUMB_WIDTH) }.getOrNull() }
        val pageWidth = nb.pageWidthUnits(pageId)
        val k = THUMB_WIDTH / pageWidth
        val bitmap = Bitmap.createBitmap(THUMB_WIDTH, (pageHeight * k).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scale = Matrix().apply { setScale(k, k) }
        canvas.concat(scale)
        thumbRenderer.apply {
            this.dark = darkNow
            paper = bg
            this.photo = photo
            this.pdf = pdf
            this.pageHeight = pageHeight
            this.pageWidth = pageWidth
            drawBackground(canvas, edgeWidth = 0f)
            val shown = dev.inknotes.data.Layers.visible(c, nb.hiddenLayers())
            drawContent(canvas, shown.strokes, shown.fills, scale, shown.images, loadImage = { file -> imageCache.get(file) ?: thumbImages.getOrPut(file) { repo.loadImage(nb, file, THUMB_IMAGE_SIDE) } })
        }
        return bitmap
    }

    /** Small decodes of pictures for thumbnails; thumbnail thread only. */
    private val thumbImages = object : LinkedHashMap<String, Bitmap?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap?>) = size > THUMB_IMAGE_CACHE
    }

    /** Used only on the thumbnail thread. */
    private val thumbRenderer by lazy { PageRenderer() }

    private fun invalidateThumbnails() {
        thumbRevision.clear()
        thumbnailTick++
    }

    // ------------------------------------------------------------- flash cards

    /** A band of the hint marker as a card: [band] hides the answer, [area] is the part of the page shown. */
    class StudyCard(val pageIndex: Int, val pageId: String, val key: String, val band: android.graphics.RectF, val area: android.graphics.RectF)

    /** Cards of the notebook while the review is open (null: closed, empty list: none at all). */
    var studyCards by mutableStateOf<List<StudyCard>?>(null)
        private set
    var cardStates by mutableStateOf<Map<String, dev.inknotes.data.Cards.State>>(emptyMap())
        private set
    private val cardPages = HashMap<String, PageContent>()
    private val cardExec = dev.inknotes.data.idleExecutor("cards", background = true)
    private val cardRenderer by lazy { PageRenderer() }

    /** Collects the cards of all pages (in the background) and opens the review. */
    fun openCards() {
        flush()
        val nb = notebook
        // Pages open in the editor are taken as they are now; the rest from their files.
        val open = nb.pageIds.associateWith { docs[it]?.content() }
        status = tr("Собираю карточки…", "Collecting cards…")
        runCatching {
            cardExec.execute {
                val pages = HashMap<String, PageContent>()
                val cards = ArrayList<StudyCard>()
                val skipped = HashSet<String>()
                for ((index, pageId) in nb.pageIds.withIndex()) {
                    // A page that does not read now: its cards are not shown, and their history is kept.
                    val content = open[pageId] ?: runCatching { repo.readPage(nb, pageId) }.getOrNull()
                    if (content == null) {
                        skipped += pageId
                        continue
                    }
                    val w = nb.pageWidthUnits(pageId)
                    val h = nb.pageHeightUnits(pageId)
                    val bands = content.strokes.filter { it.kind == InkKind.SPOILER }
                    if (bands.isEmpty()) continue
                    pages[pageId] = content
                    for (st in bands.sortedWith(compareBy({ PageEdits.bounds(it)?.top ?: 0f }, { PageEdits.bounds(it)?.left ?: 0f }))) {
                        val b = PageEdits.bounds(st) ?: continue
                        val line = maxOf(b.height(), CARD_MIN_LINE)
                        val area = android.graphics.RectF(0f, (b.top - CARD_CONTEXT * line).coerceAtLeast(0f), w, (b.bottom + CARD_CONTEXT * line).coerceAtMost(h))
                        cards += StudyCard(index, pageId, dev.inknotes.data.Cards.key(pageId, b.left, b.top, b.right, b.bottom), b, area)
                    }
                }
                val states = repo.loadCardsOrNull(nb.id)
                handler.post {
                    status = null
                    cardPages.clear()
                    cardPages.putAll(pages)
                    cardStates = states.orEmpty()
                    cardsUnreadable = states == null
                    cardsSkipped = skipped
                    studyCards = cards
                    if (states == null) showStatus(tr("Файл повторений карточек не читается: оценки сейчас не сохранятся, прежняя история не тронута", "The card review file does not read: grades will not be saved now, the old history is left as it is"))
                }
            }
        }
    }

    fun closeCards() {
        studyCards = null
        cardPages.clear()
    }

    /** The card's part of the page, the band hidden or [revealed], [widthPx] wide; [onDone] on the main thread. */
    fun renderCard(card: StudyCard, revealed: Boolean, widthPx: Int, onDone: (ImageBitmap) -> Unit) {
        val content = cardPages[card.pageId] ?: return
        val nb = notebook
        val bg = nb.background(dark)
        val photo = if (bg.kind == PaperKind.PHOTO) photo(bg.photo) else null
        val ref = nb.pdfPages[card.pageId]
        val darkNow = dark
        runCatching {
            cardExec.execute {
                val bitmap = runCatching {
                    val pageWidth = nb.pageWidthUnits(card.pageId)
                    val pageHeight = nb.pageHeightUnits(card.pageId)
                    val k = widthPx / card.area.width()
                    val bmp = Bitmap.createBitmap(widthPx, maxOf(1, (card.area.height() * k).toInt()), Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    val m = Matrix().apply {
                        setTranslate(-card.area.left, -card.area.top)
                        postScale(k, k)
                    }
                    canvas.concat(m)
                    cardRenderer.apply {
                        this.dark = darkNow
                        paper = bg
                        this.photo = photo
                        pdf = ref?.let { runCatching { pdfPages.renderBlocking(nb, it, (pageWidth * k).toInt().coerceIn(1, 4096)) }.getOrNull() }
                        this.pageHeight = pageHeight
                        this.pageWidth = pageWidth
                        drawBackground(canvas, edgeWidth = 0f)
                        drawContent(canvas, content.strokes, content.fills, m, content.images, { file -> imageCache.get(file) ?: repo.loadImage(nb, file, THUMB_IMAGE_SIDE * 2) }) { st ->
                            revealed && PageEdits.bounds(st)?.let { b -> dev.inknotes.data.Cards.key(card.pageId, b.left, b.top, b.right, b.bottom) == card.key } == true
                        }
                    }
                    bmp
                }.getOrNull() ?: return@execute
                handler.post { onDone(bitmap.asImageBitmap()) }
            }
        }
    }

    fun gradeCard(card: StudyCard, grade: dev.inknotes.data.Cards.Grade) {
        val today = dev.inknotes.data.Cards.today()
        cardStates = cardStates + (card.key to dev.inknotes.data.Cards.grade(cardStates[card.key], grade, today))
        // Never over a history that could not be read.
        if (cardsUnreadable) return
        // Cards of bands no longer on the pages are dropped from the file; those of pages that
        // did not read just now are kept (the page is not gone).
        val keys = studyCards.orEmpty().map { it.key }.toSet()
        val skipped = cardsSkipped
        repo.saveCardsAsync(notebook.id, cardStates.filterKeys { it in keys || it.substringBefore(':') in skipped })
    }

    private var cardsUnreadable = false
    private var cardsSkipped: Set<String> = emptySet()

    /** Leaves the review at the card's page. */
    fun showCard(card: StudyCard) {
        closeCards()
        goToPage(card.pageIndex)
    }

    // ------------------------------------------------------------------- keys

    /** Returns true if the key was consumed (pen button or button learning). */
    fun handleKey(e: KeyEvent): Boolean {
        if (learningPenButton) {
            // Back cancels learning; it is not a pen button.
            if (e.keyCode == KeyEvent.KEYCODE_BACK) {
                if (e.action == KeyEvent.ACTION_UP) learningPenButton = false
                return true
            }
            if (e.action != KeyEvent.ACTION_DOWN) return true
            if (penButton.learn(e)) {
                learningPenButton = false
                penButtonLabel = penButton.describe()
                return true
            }
            // A typing key or a keyboard's key: refused, it keeps its meaning.
            showStatus(tr("Эту клавишу назначить нельзя: она нужна для набора текста. Нажмите кнопку пера.", "This key can't be assigned: it is needed for typing. Press the pen button."))
            return false
        }
        if (!penButton.matches(e)) return false
        // M-Pencil reports one double-tap as two presses ~70 ms apart; count it once.
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 &&
            e.eventTime - lastPenButtonPress > PEN_BUTTON_DEBOUNCE_MS
        ) {
            lastPenButtonPress = e.eventTime
            selectTool(if (tool == Tool.ERASER) lastInkTool else Tool.ERASER)
        }
        return true
    }

    // ------------------------------------------------------------------- save

    /**
     * Page [id] holds more than a page file may and was not written (the copy on disk is the
     * last one that fit): said on screen, and tried again at the next save.
     */
    private val warnedComplex = HashSet<String>()

    private fun notSaved(id: String, problem: String, saved: Boolean) {
        val n = notebook.pageIds.indexOf(id) + 1
        if (saved) {
            // Said once per page: it is saved at every pause in writing.
            if (!warnedComplex.add(id)) return
            showStatus(tr("Страница $n сохранена, но $problem — на другой планшет и в файл тетради она так не попадёт. Перенесите часть на другую страницу или сотрите лишнее", "Page $n is saved, but $problem — in this form it won't reach another tablet or a notebook file. Move part of it to another page or erase what is not needed"))
            return
        }
        savedRevision.remove(id)
        showStatus(tr("Страница $n не сохранена: $problem. Перенесите часть на другую страницу", "Page $n is not saved: $problem. Move part of it to another page"))
    }

    /**
     * Page [id] could not be written (no space, a storage error): the copy on disk is the last
     * one written. Said, kept as unsaved, and tried again shortly.
     */
    private fun notWritten(id: String) {
        savingRevision.remove(id)
        savedRevision.remove(id)
        if (closed) return
        val n = notebook.pageIds.indexOf(id) + 1
        showStatus(tr("Страница $n не записана: нет места на устройстве или ошибка памяти. Повторю через 10 секунд — освободите место", "Page $n is not written: no space on the device or a storage error. Trying again in 10 seconds: free some space"))
        handler.removeCallbacks(saveRunnable)
        handler.postDelayed(saveRunnable, WRITE_RETRY_MS)
    }

    /**
     * The sheet the export goes on, chosen in the export window (the theme in use to begin
     * with). The starting colours of the other paper take their place on it ([dev.inknotes.data.BasePalette]).
     * Printing is always on a light sheet.
     */
    var exportDark by mutableStateOf(false)

    /** Title, cover, folder and favourite as the library set them while this tab was open. */
    fun adoptLibraryEdits() {
        notebook = repo.withLibraryEdits(notebook)
    }

    /** Writes every page whose revision changed since the last save. */
    fun flush() {
        if (closed) return
        handler.removeCallbacks(saveRunnable)
        var any = false
        for ((id, doc) in docs) {
            val rev = doc.revision
            if (savedRevision[id] == rev || savingRevision[id] == rev) continue
            val content = doc.content()
            val nb = notebook
            savingRevision[id] = rev
            repo.savePageAsync(
                nb,
                id,
                content,
                { problem, saved ->
                    if (!saved && savingRevision[id] == rev) savingRevision.remove(id)
                    notSaved(id, problem, saved)
                },
                {
                    if (savingRevision[id] == rev) savingRevision.remove(id)
                    savedRevision[id] = rev
                    handwriting.pageSaved(nb, id, content)
                },
            ) { notWritten(id) }
            any = true
        }
        if (any) notebook = pruneMarks() ?: repo.touch(notebook)
    }

    /**
     * Sound marks whose writing is gone (erased, moved away) are dropped: the notebook saved
     * without them, or null when every mark still has its writing.
     */
    private fun pruneMarks(): Notebook? {
        if (notebook.audioMarks.isEmpty()) return null
        val kept = notebook.audioMarks.filter { m -> docs[m.pageId]?.let { hasInk(it, m) } ?: true }
        if (kept.size == notebook.audioMarks.size) return null
        return repo.setAudioMarks(notebook, kept)
    }

    /** Some of the writing a mark was made for is still there: a stroke with its middle inside the mark. */
    private fun hasInk(doc: PageDocument, m: dev.inknotes.data.AudioMark): Boolean {
        val pad = MARK_SLOP
        return doc.strokes.any { s ->
            s.kind.isInk && dev.inknotes.editor.PageCache.strokeBounds(s)?.let { b ->
                b.centerX() in m.left - pad..m.right + pad && b.centerY() in m.top - pad..m.bottom + pad
            } == true
        }
    }

    override fun onDocumentChanged() {
        pendingSelectionStep?.let {
            it.afterSelection = view?.selectionSnapshot()
            pendingSelectionStep = null
        }
        updateUndo()
        handler.removeCallbacks(saveRunnable)
        handler.postDelayed(saveRunnable, SAVE_DELAY_MS)
        handler.removeCallbacks(thumbnailRunnable)
        handler.postDelayed(thumbnailRunnable, THUMBNAIL_DELAY_MS)
        handler.removeCallbacks(mathRunnable)
        handler.postDelayed(mathRunnable, MATH_DELAY_MS)
        handler.removeCallbacks(growRunnable)
        handler.postDelayed(growRunnable, GROW_DELAY_MS)
    }

    // The finger gesture itself is still on: it ends right after.
    override fun onUndoGesture() = undoStep()

    override fun onRedoGesture() = redoStep()

    override fun onSelectionChanged(count: Int) {
        selectionCount = count
        selectedFills = view?.selectedFillCount() ?: 0
        selectionIsTable = count > 0 && view?.selectionIsTable() == true
        selectionLineKinds = if (count > 0) view?.selectedLineKinds().orEmpty() else emptySet()
        selectionCanBind = count > 0 && view?.canBind() == true
        selectionBound = if (selectionCanBind) view?.selectedBinding() else null
        selectionLineWidth = if (count > 0) view?.selectionLineWidth() else null
        selectedText = if (count == 1) view?.selectedTextBox()?.text?.text else null
        selectedPicture = if (count == 1) view?.selectedPicture() else null
        selectionViewBox = if (count > 0) view?.selectionViewRect() else null
    }

    override fun onSelectionBoundsChanged(rect: android.graphics.RectF?) {
        selectionViewBox = if (selectionCount > 0) rect else null
    }

    /** Size of a letter of a formula picture put on the page, and the least height of one (page units). */
    private val HOLD_KEY_MS = 400L
    private val FORMULA_PX = 72f
    private val MIN_FORMULA_HEIGHT = 30f
    private val FORMULA_GAP = 12f

    /** The one selected picture: it can be cropped, straightened… */
    var selectedPicture by mutableStateOf<PageImage?>(null)
        private set

    /** A picture open in the photo editor: what to edit, and the picture on the page it replaces (null: a new one). */
    class PhotoEdit(val bitmap: Bitmap, val target: PageImage?, val page: Int, val mode: PhotoMode)

    var photoEdit by mutableStateOf<PhotoEdit?>(null)
        private set

    /** Opens the selected picture in the photo editor. */
    fun editSelectedPicture() {
        val img = view?.selectedPicture() ?: return
        val nb = notebook
        val page = view?.selectionPageIndex ?: pageIndex
        status = tr("Открываю картинку…", "Opening the picture…")
        Thread({
            val bmp = repo.loadImage(nb, img.file)?.let { it.copy(Bitmap.Config.ARGB_8888, true).also { c -> if (c !== it) it.recycle() } }
            handler.post {
                status = null
                if (bmp == null) showStatus(tr("Не удалось открыть картинку", "Could not open the picture")) else photoEdit = PhotoEdit(bmp, img, page, PhotoMode.CROP)
            }
        }, "photo-open").start()
    }

    /** A photo from the camera for the document scanner: straightened first, then put on the page. */
    fun scanned(uri: Uri, resolver: ContentResolver) {
        status = tr("Открываю снимок…", "Opening the photo…")
        Thread({
            val bmp = repo.decodePicture(uri, resolver)
            handler.post {
                status = null
                if (bmp == null) showStatus(tr("Снимок не получился", "The photo did not work")) else photoEdit = PhotoEdit(bmp, null, pageIndex, PhotoMode.CORNERS)
            }
        }, "scan-open").start()
    }

    fun cancelPhotoEdit() {
        photoEdit = null
    }

    /** The edited picture saved into the notebook: in place of the old one (as wide), or new on the page. */
    fun finishPhotoEdit(result: Bitmap) {
        val edit = photoEdit ?: return
        photoEdit = null
        val nb = notebook
        status = tr("Сохраняю картинку…", "Saving the picture…")
        repo.saveImageAsync(nb, result) { saved ->
            status = null
            val (file, pxW, pxH) = saved ?: return@saveImageAsync showStatus(tr("Не удалось сохранить картинку", "Could not save the picture"))
            val v = view ?: return@saveImageAsync
            val old = edit.target
            if (old != null && v.selectedPicture() === old) {
                val w = old.w
                val h = w * pxH / pxW
                val cy = old.y + old.h / 2
                v.replaceSelection(PageImage(file, old.x, cy - h / 2, w, h, old.rotation, layer = old.layer))
            } else {
                placeNewImage(file, pxW, pxH, edit.page)
            }
        }
    }

    private fun placeNewImage(file: String, pxW: Int, pxH: Int, page: Int) {
        val v = view ?: return
        var w = min(IMAGE_WIDTH, pxW * 2f)
        var h = w * pxH / pxW
        if (h > IMAGE_MAX_HEIGHT) {
            w *= IMAGE_MAX_HEIGHT / h
            h = IMAGE_MAX_HEIGHT
        }
        val c = v.visibleCenter(page)
        selectTool(Tool.LASSO)
        v.insert(page, images = listOf(PageImage(file, c[0] - w / 2, c[1] - h / 2, w, h)))
    }

    /** The selected lines drawn as [kind]: neon as an ordinary pen line, a pen line as pencil… */
    fun restyleSelection(kind: InkKind) {
        view?.restyleSelection(kind)
    }

    override fun onPendingAreaChanged(pending: Boolean) {
        hasPendingArea = pending
    }

    override fun onVisiblePageChanged(index: Int) {
        pageIndex = index
        visiblePage = index
        // Keep rendered PDF pages only around what is on screen.
        val keep = (index - 2..index + 2).mapNotNull { notebook.pageIds.getOrNull(it) }.toSet()
        pdfBitmaps.keys.retainAll(keep)
        unloadFarPages()
        handler.removeCallbacks(mathRunnable)
        handler.postDelayed(mathRunnable, MATH_DELAY_MS / 2)
    }

    // ------------------------------------------------------------------ math

    /** Recomputes the answers of the pages around the current one whose ink changed. */
    private fun requestMath() {
        if (math.state != MathNotes.State.Ready) return
        // Not while the pen writes, nor right after opening: tried again a little later.
        val wait = mathQuietUntil - android.os.SystemClock.uptimeMillis()
        if (wait > 0 || view?.busy == true) {
            handler.removeCallbacks(mathRunnable)
            handler.postDelayed(mathRunnable, if (wait > 0) wait else MATH_RETRY_MS)
            return
        }
        val ids = notebook.pageIds
        for (i in pageIndex - 1..pageIndex + 1) {
            val id = ids.getOrNull(i) ?: continue
            val doc = docs[id] ?: continue
            if (mathRevision[id] == doc.revision) continue
            mathRevision[id] = doc.revision
            math.analyze("${notebook.id}/$id", doc.strokes, notebook.pageWidthUnits(id), onKnobs = { k -> if (k.isEmpty()) mathKnobs.remove(id) else mathKnobs[id] = k }) { answers ->
                if (answers.isEmpty()) mathRaw.remove(id) else mathRaw[id] = answers
                checkPinTook(id, answers)
                redrawCorrectedGraph(id, answers)
                placeAnswers(id)
                if (id == notebook.pageIds.getOrNull(pageIndex)) offerCheck(id, answers)
                view?.refresh()
            }
        }
    }

    /** Switches answers after "=" on (downloading the formula model the first time) or off. */
    fun toggleMath() {
        if (math.state == MathNotes.State.Ready || math.state == MathNotes.State.Downloading) {
            math.disable()
            mathAnswers.clear()
            mathRaw.clear()
            mathKnobs.clear()
            scaling = null
            mathRevision.clear()
            view?.refresh()
        } else {
            math.enable()
        }
    }

    // ---------------------------------------------------------------- formulas

    /** A handwritten formula read for the formula window: its LaTeX, or null text when it could not be read. */
    class FormulaRead(val latex: String, val failed: Boolean)

    var formula by mutableStateOf<FormulaRead?>(null)
        private set

    /** Reads the selected handwriting as a formula and opens the formula window. */
    fun formulaFromSelection() {
        val v = view ?: return
        val ink = v.selectedInk()
        if (ink.isEmpty()) return showStatus(tr("Выделите формулу лассо, затем нажмите «Формула»", "Select a formula with the lasso, then press “Formula”"))
        when (math.state) {
            MathNotes.State.Ready -> Unit
            MathNotes.State.Downloading -> return showStatus(tr("Скачивается распознавание формул, подождите немного", "Formula recognition is downloading, wait a little"))
            else -> return showStatus(tr("Формуле нужно распознавание: включите «Ответы после „=“» и нажмите «Формула» снова", "The formula needs recognition: turn on “Answers after =” and press “Formula” again"))
        }
        status = tr("Читаю формулу…", "Reading the formula…")
        math.readFormula(ink) { source ->
            status = null
            formula = if (source.isNullOrBlank()) FormulaRead("", failed = true) else FormulaRead(dev.inknotes.math.Typeset.latex(source), failed = false)
        }
    }

    fun closeFormula() {
        formula = null
    }

    fun copyFormulaLatex(context: Context, latex: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("LaTeX", latex))
        showStatus(tr("LaTeX скопирован", "LaTeX copied"))
    }

    fun copyFormulaPicture(context: Context, latex: String) {
        val bmp = FormulaArt.bitmap(latex, FORMULA_PX, android.graphics.Color.BLACK) ?: return
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "formula.png")
        runCatching { file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newUri(context.contentResolver, tr("Формула", "Formula"), uri))
        showStatus(tr("Картинка формулы скопирована", "Formula picture copied"))
    }

    /** The formula set in print on the page: in place of the selected handwriting, or under it. */
    fun placeFormula(latex: String, replace: Boolean) {
        val v = view ?: return
        val rect = v.selectionRect() ?: return
        val page = v.selectionPageIndex
        val bmp = FormulaArt.bitmap(latex, FORMULA_PX, penColor) ?: return
        formula = null
        // As tall as the handwriting was, but letters no smaller than a line of writing.
        val h = max(rect.height(), MIN_FORMULA_HEIGHT) * bmp.height / (bmp.height - FORMULA_PX * 0.5f).coerceAtLeast(1f)
        val w = h * bmp.width / bmp.height
        repo.saveImageAsync(notebook, bmp) { saved ->
            val (file, _, _) = saved ?: return@saveImageAsync showStatus(tr("Не удалось вставить формулу", "Could not insert the formula"))
            val vv = view ?: return@saveImageAsync
            if (replace) {
                vv.replaceSelection(PageImage(file, rect.left, rect.centerY() - h / 2, w, h))
            } else {
                vv.insert(page, images = listOf(PageImage(file, rect.left, rect.bottom + FORMULA_GAP, w, h)))
            }
        }
    }

    /** Answers as fractions (1/3) or decimals (0,333333); recomputed at once. */
    var fractionAnswers by mutableStateOf(prefs.fractionAnswers.also(::applyNumbers))
        private set

    fun toggleFractionAnswers() {
        fractionAnswers = !fractionAnswers
        prefs.fractionAnswers = fractionAnswers
        applyNumbers(fractionAnswers)
        mathRevision.clear()
        requestMath()
    }

    /** Units after numbers and physical constants in formulas; recomputed at once. */
    var mathUnits by mutableStateOf(prefs.mathUnits.also { dev.inknotes.math.Parser.units = it })
        private set

    fun toggleMathUnits() {
        mathUnits = !mathUnits
        prefs.mathUnits = mathUnits
        dev.inknotes.math.Parser.units = mathUnits
        mathRevision.clear()
        requestMath()
    }

    private fun applyNumbers(fractions: Boolean) {
        Printer.numbers = if (fractions) Printer.Numbers.FRACTION else Printer.Numbers.DECIMAL
    }

    override fun answers(index: Int): List<PageAnswer> =
        if (math.state == MathNotes.State.Ready) mathAnswers[notebook.pageIds.getOrNull(index)].orEmpty() else emptyList()

    private fun syncView() {
        val v = view ?: return
        v.tool = tool
        v.penKind = penKind
        v.dashStyle = dashStyle
        v.pageShift = pageShift
        v.penColor = penColor
        v.penSize = penSize
        v.fountainColor = fountainColor
        v.fountainSize = fountainSize
        v.neonColor = neonColor
        v.neonSize = neonSize
        if (v.pickingColor != pickingColor) v.pickingColor = pickingColor
        v.highlighterColor = highlighterColor
        v.highlighterSize = highlighterSize
        v.spoilerColor = spoilerColor
        v.spoilerSize = spoilerSize
        v.scribbleErase = scribbleErase
        v.haptics = prefs.haptics
        v.brushPreview = prefs.brushPreview
        v.penPressure = penPressure
        v.compassOn = compassOn
        v.pdfDark = pdfDark
        if (v.pdfTextOn != pdfTextOn) v.pdfTextOn = pdfTextOn
        v.straightHighlighter = straightHighlighter
        v.eraserRadiusDp = eraserSize
        v.eraserMode = eraserMode
        v.eraserTarget = eraserTarget
        if (v.insertingSpace != insertingSpace) v.insertingSpace = insertingSpace
        v.hiddenLayers = notebook.hiddenLayers()
        v.frozenLayers = notebook.frozenLayers()
        v.fillPattern = fillPattern
        v.fillStyle = fillStyle
        v.fillColor = fillColor
        v.refresh()
    }

    companion object {
        val RECORDING_ON_SCREEN_ONLY: String get() = tr("Запись идёт, но Android не дал записывать в фоне: не выключайте экран и не уходите из приложения до конца записи", "Recording, but Android did not allow recording in the background: keep the screen on and stay in the app until the recording ends")

        /** Less than this is a recording header with no sound in it. */
        private const val MIN_RECORDING_BYTES = 2048L

        private const val SAVE_DELAY_MS = 800L

        /** Pages either side of the current one kept in memory. */
        private const val KEEP_PAGES = 4
        private const val THUMBNAIL_DELAY_MS = 1200L
        private const val MATH_DELAY_MS = 700L
        /** "Sometimes": about one formula in this many is asked about even when sure. */
        private const val ASK_EVERY = 5
        private const val GROW_DELAY_MS = 500L
        private const val PEN_BUTTON_DEBOUNCE_MS = 400L
        /** Custom colours kept in the palette (it scrolls). */
        private const val MAX_CUSTOM = 40
        private const val COLOR_TOLERANCE = 10
        private const val MAX_HISTORY = 500
        private const val THUMB_WIDTH = 240

        /** A card shows this many line heights above and below its band; a line is at least [CARD_MIN_LINE] units. */
        private const val CARD_CONTEXT = 2.5f

        /** Strokes this close in time (ms) and place (units) make one sound mark; a tap finds one this far off. */
        private const val MARK_JOIN_MS = 4000L
        private const val MARK_JOIN_GAP = 60f
        private const val MARK_SLOP = 6f

        /** Playing from a mark starts this much before the writing. */
        private const val LISTEN_LEAD_MS = 2000L
        private const val SPEECH_LEAD_MS = 300L
        private const val WRITE_RETRY_MS = 10_000L
        /** After opening a notebook: the pen alone, no recognition yet. */
        private const val OPEN_QUIET_MS = 2_500L
        private const val MATH_RETRY_MS = 600L

        /** Height of typed letters, page units (about 4 mm on A4). */
        private const val TEXT_SIZE = 20f
        private const val CARD_MIN_LINE = 24f
        private const val IMAGE_CACHE_BYTES = 64 * 1024 * 1024
        private const val THUMB_IMAGE_SIDE = 256
        private const val THUMB_IMAGE_CACHE = 64
        private const val IMAGE_WIDTH = 400f
        private const val IMAGE_MAX_HEIGHT = 600f

        /** PDF pages are rendered a bit above screen width so light zoom stays sharp. */
        private const val PDF_RENDER_SCALE = 1.25f
        private const val MAX_PDF_TEXT_PAGES = 200
        private const val MAX_PDF_WIDTH_PX = 2560
        /** The starting palette of light paper: black, blue, red, green. */
        /** A graph's picture in the notebook: this many pixels wide. */
        const val GRAPH_PICTURE_PX = 1200

        val PEN_COLORS = dev.inknotes.data.BasePalette.PEN_LIGHT

        /** The starting palette of dark paper: the same four, light enough to read on it. */
        val PEN_COLORS_DARK = dev.inknotes.data.BasePalette.PEN_DARK

        fun penColors(dark: Boolean) = if (dark) PEN_COLORS_DARK else PEN_COLORS
        val HIGHLIGHTER_COLORS = listOf(0x80FFEB3B, 0x8076FF03, 0x80FF80AB, 0x8040C4FF).map { it.toInt() }
        val FILL_COLORS = dev.inknotes.data.BasePalette.FILL_LIGHT
        val FILL_COLORS_DARK = dev.inknotes.data.BasePalette.FILL_DARK

        fun fillColors(dark: Boolean) = if (dark) FILL_COLORS_DARK else FILL_COLORS
        /** Slider range of a tool's size and its default. */
        class SizeRange(val min: Float, val max: Float, val default: Float)

        /** Page units (1000 = page width). */
        val PEN_RANGE = SizeRange(0.8f, 12f, 2.8f)

        /** Broad side of the fountain nib; the fine side is a quarter of it. */
        val FOUNTAIN_RANGE = SizeRange(2f, 24f, 6.5f)
        val HIGHLIGHTER_RANGE = SizeRange(6f, 60f, 22f)
        /** Width of the neon tube; its light core and halo follow ([dev.inknotes.editor.Neon]). */
        val NEON_RANGE = SizeRange(3f, 20f, 6.5f)

        /** Bright tube colours: pink, violet, cyan, green, orange. */
        val NEON_COLORS = listOf(0xFFFF2BD6, 0xFFB14DFF, 0xFF00E5FF, 0xFF39FF14, 0xFFFF9100).map { it.toInt() }

        /** Hint-marker bands: slate, ink blue, graphite, plum. */
        val SPOILER_COLORS = listOf(0xFF7E8A9A, 0xFF3D5A80, 0xFF4A4A4A, 0xFF7B4B8C).map { it.toInt() }
        val SPOILER_RANGE = SizeRange(10f, 70f, 26f)

        /** Eraser radius in dp on screen. */
        val ERASER_RANGE = SizeRange(4f, 60f, 10f)
    }
}
