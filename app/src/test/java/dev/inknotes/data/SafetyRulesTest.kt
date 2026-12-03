package dev.inknotes.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Rules learned from audits (0.92), checked in the sources so the same mistakes do not come
 * back. Each rule says why; break one only with a reason written beside the line.
 */
class SafetyRulesTest {
    private val sources = File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun lines(f: File) = f.readLines()

    private fun where(f: File, i: Int) = "${f.path.substringAfter("dev/inknotes/")}:${i + 1}"

    /**
     * What cannot be taken back is asked about first: a recording, a page, a layer, a notebook
     * from the trash for good. "✕" next to "▶" cost a whole lecture by a slip of the finger.
     */
    @Test
    fun whatCannotBeUndoneIsAskedFirst() {
        assertTrue(sources.size > 20)
        val calls = Regex("""\b(deleteRecording|deletePage|deleteLayer|purge|emptyTrash)\(""")
        val problems = ArrayList<String>()
        for (f in sources.filter { "/ui/" in it.path.replace('\\', '/') && !it.name.startsWith("EditorController") }) {
            val ls = lines(f)
            for ((i, line) in ls.withIndex()) {
                if (!calls.containsMatchIn(line) || line.trimStart().startsWith("fun ") || line.trimStart().startsWith("//")) continue
                val before = ls.subList((i - 12).coerceAtLeast(0), i + 1).joinToString("\n")
                if ("onConfirm" !in before && "confirmButton" !in before) problems += where(f, i) + ": " + line.trim()
            }
        }
        assertTrue("Asked first (ConfirmDialog) before:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /**
     * A file of the user's that does not read is never taken for empty: the next save would
     * write the empty one over it (transcripts and card reviews were lost so). Return null
     * and put the file aside, as [NotebookRepository.updateSpeech] does.
     */
    @Test
    fun aFileThatDoesNotReadIsNotTakenForEmpty() {
        val bad = Regex("""readText\(\).*getOrDefault\((emptyMap|emptyList)\(\)\)""")
        val problems = ArrayList<String>()
        for (f in sources) for ((i, line) in lines(f).withIndex()) if (bad.containsMatchIn(line)) problems += where(f, i) + ": " + line.trim()
        assertTrue("Unreadable is not empty:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /**
     * Counting terms by a Double stops counting past 2⁵³ (k + 1 == k) and never ends; sums go
     * by a whole-number index with a budget of work.
     */
    @Test
    fun loopsInMathCountInWholeNumbers() {
        val bad = Regex("""\b\w+\s*\+=\s*1\.0\b""")
        val problems = ArrayList<String>()
        for (f in sources.filter { "/math/" in it.path.replace('\\', '/') }) for ((i, line) in lines(f).withIndex()) if (bad.containsMatchIn(line)) problems += where(f, i) + ": " + line.trim()
        assertTrue("A Double as a counter:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private fun sourceText(name: String): String =
        sources.first { it.name == name }.readText()

    /** Transient storage/memory errors must never overwrite a valid notebook.json with a recovered stub. */
    @Test
    fun recoverMetaGuardsTransientIoAndOom() {
        val text = sourceText("Notebooks.kt")
        val body = text.substringAfter("private fun recoverMeta(").take(300)
        assertTrue("recoverMeta must return null on IOException", "IOException" in body)
        assertTrue("recoverMeta must return null on OutOfMemoryError", "OutOfMemoryError" in body)
    }

    /** PhotoEditorDialog may still draw the same Bitmap for <= 900px photos: saveImageAsync must not recycle it. */
    @Test
    fun saveImageAsyncDoesNotRecycleBitmap() {
        val text = sourceText("Notebooks.kt")
        val body = text.substringAfter("fun saveImageAsync(").take(600)
        assertTrue("saveImageAsync must not call bitmap.recycle()", "bitmap.recycle()" !in body)
    }

    /** Third-party PDFs must only open safe external URI schemes (http/https/mailto). */
    @Test
    fun pdfLinksFilterExternalSchemes() {
        val pdfText = sourceText("PdfText.kt")
        val readLink = pdfText.substringAfter("fun readLink(").take(900)
        assertTrue("PdfText.readLink must filter URI via isSafeLinkUri", "isSafeLinkUri" in readLink)
        val helper = pdfText.substringAfter("fun isSafeLinkUri(").take(400)
        assertTrue("isSafeLinkUri must parse scheme via java.net.URI", "java.net.URI" in helper)
        assertTrue("isSafeLinkUri must allow only http/https/mailto", "\"http\"" in helper && "\"https\"" in helper && "\"mailto\"" in helper)
        val controller = sourceText("EditorController.kt")
        val follow = controller.substringAfter("private fun followPdfLink(").take(600)
        assertTrue("followPdfLink must verify isSafeLinkUri", "isSafeLinkUri" in follow)
    }

    /** DriveSync must always respect busy() for replacing actions and surface invalid_grant errors. */
    @Test
    fun driveSyncGuardsBusyAndInvalidGrant() {
        val text = sourceText("DriveSync.kt")
        assertTrue("DriveSync must not gate busy() check on 'in notebooks'", "a.notebookId in notebooks && a.notebookId in busy()" !in text)
        assertTrue("DriveSync must rethrow invalid_grant", "invalid_grant" in text)
    }

    /** flush() must not mark savedRevision before savePageAsync confirms the write (otherwise sleep() drops unsaved pages). */
    @Test
    fun flushOnlyMarksSavedOnWritten() {
        val text = sourceText("EditorController.kt")
        val flush = text.substringAfter("fun flush()").substringBefore("private fun pruneMarks()")
        assertTrue("flush() must track savingRevision separately from savedRevision", "savingRevision[id]" in flush)
    }

    /** Closing PdfPages / PdfText must guard executor submission and per-FD close against exceptions. */
    @Test
    fun pdfCloseGuardsExceptions() {
        val pdfPages = sourceText("PdfPages.kt").substringAfter("override fun close()").take(400)
        assertTrue("PdfPages.close must wrap exec.execute in runCatching", "runCatching" in pdfPages)
        assertTrue("PdfPages.close must wrap pdf.close() in runCatching", "runCatching { pdf.close() }" in pdfPages)
        val pdfText = sourceText("PdfText.kt").substringAfter("override fun close()").take(300)
        assertTrue("PdfText.close must wrap exec.execute in runCatching", "runCatching" in pdfText)
    }

    /** Android 10 (API 29) drops the first stroke unless InProgressStrokesView.eagerInit() is called before first touch. */
    @Test
    fun inProgressStrokesUseEagerInit() {
        assertTrue("PageEditorView must call eagerInit()", "inProgressView.eagerInit()" in sourceText("PageEditorView.kt"))
        assertTrue("ZoomPad must call eagerInit()", "ink.eagerInit()" in sourceText("ZoomPad.kt"))
    }
}
