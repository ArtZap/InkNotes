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
}
