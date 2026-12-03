package dev.inknotes.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Layout tests on drawn-by-code strokes; the "reader" knows what each stroke was meant to be. */
class MathPageTest {

    internal class Sheet {
        val strokes = ArrayList<Ink>()
        val labels = HashMap<Ink, String>()

        fun add(label: String?, xs: List<Float>, ys: List<Float>): Ink {
            val ink = Ink(xs.toFloatArray(), ys.toFloatArray(), strokes.size)
            strokes += ink
            if (label != null) labels[ink] = label
            return ink
        }

        /** A symbol drawn as a zigzag filling its box. */
        fun glyph(label: String, x: Float, top: Float, w: Float = 14f, h: Float = 24f) =
            add(label, listOf(x, x + w, x, x + w), listOf(top, top + h / 3, top + 2 * h / 3, top + h))

        fun dash(x: Float, y: Float, w: Float, label: String? = "-") = add(label, listOf(x, x + w / 2, x + w), listOf(y, y + 0.6f, y))

        fun equals(x: Float, cy: Float, w: Float = 18f) {
            dash(x, cy - 4, w, null)
            dash(x, cy + 4, w, null)
        }

        /** Curve x(t) over a tall box, t from top (0) to bottom (1). */
        fun tall(label: String?, x: Float, top: Float, h: Float, w: Float, shape: (Float) -> Float) {
            val ts = (0..40).map { it / 40f }
            add(label, ts.map { x + w * shape(it) }, ts.map { top + h * it })
        }

        fun reader(alt: Map<String, List<String>> = emptyMap()) = RunReader { run, _ ->
            val label = run.sortedBy { it.left }.mapNotNull { labels[it] }.joinToString("")
            alt[label] ?: listOf(label)
        }
        fun answers(alt: Map<String, List<String>> = emptyMap()) = MathPage.analyze(strokes, reader(alt))
    }

    private fun text(a: PageAnswer) = (a.answer as Answer.Text).lines.joinToString("\n")

    @Test
    fun crossedSevenOverFractionBarIsNotEquals() {
        // 7/9 + 4/3 = with a crossed 7: its crossbar and the fraction bar under it are not an
        // "=" (the left side was cut there and 4/3 answered).
        val s = Sheet()
        s.add("7", listOf(100f, 114f, 104f), listOf(70f, 70f, 94f))
        s.dash(102f, 84f, 13f, null)
        s.dash(96f, 100f, 24f)
        s.glyph("9", 101f, 106f)
        s.glyph("+", 128f, 94f, 12f, 12f)
        s.glyph("4", 150f, 70f)
        s.dash(146f, 100f, 22f)
        s.glyph("3", 150f, 106f)
        s.equals(178f, 100f)
        val a = s.answers()
        assertTrue(a.joinToString { text(it) }, a.none { text(it).startsWith("1,33") })
        assertEquals("19/9", text(a.single()))
    }

    @Test
    fun wordWithColonBeforeFormulaIsLeftOut() {
        // "Ответ: 2 + 3 =": the word and the colon are not part of the formula.
        val s = Sheet()
        s.glyph("О", 20f, 100f)
        s.glyph("т", 38f, 104f, 12f, 20f)
        s.glyph("в", 54f, 104f, 12f, 20f)
        s.glyph("е", 70f, 104f, 12f, 20f)
        s.glyph("т", 86f, 104f, 12f, 20f)
        s.add(null, listOf(104f, 105f, 106f), listOf(108f, 109f, 108f))
        s.add(null, listOf(104f, 105f, 106f), listOf(120f, 121f, 120f))
        s.glyph("2", 118f, 100f)
        s.glyph("+", 138f, 106f, 12f, 12f)
        s.glyph("3", 158f, 100f)
        s.equals(180f, 112f)
        assertEquals("5", text(s.answers().single()))
    }

    @Test
    fun crossedLetterTAfterDefinition() {
        // t = 7, then 2t = under it: 14. The bar of the t is not a minus or an "=".
        val s = Sheet()
        s.add("t", listOf(106f, 106f, 114f), listOf(60f, 82f, 84f))
        s.dash(100f, 68f, 12f, null)
        s.equals(122f, 72f)
        s.glyph("7", 146f, 60f)
        s.glyph("2", 100f, 120f)
        s.add("t", listOf(126f, 126f, 134f), listOf(120f, 142f, 144f))
        s.dash(120f, 128f, 12f, null)
        s.equals(142f, 132f)
        val a = s.answers()
        assertEquals(a.joinToString { text(it) }, "14", text(a.single()))
    }

    @Test
    fun equationWithTwoUnknownsIsReadAgainWithOne() {
        // 9a + 6 = 2 with the 9 read as g: two unknowns, nothing to solve. Read again with one
        // letter (g → 9): a = −4/9, shown unsure with the reason.
        val s = Sheet()
        s.glyph("g", 100f, 100f)
        s.glyph("a", 116f, 106f, 12f, 18f)
        s.glyph("+", 136f, 106f, 12f, 12f)
        s.glyph("6", 156f, 100f)
        s.equals(178f, 112f)
        s.glyph("2", 204f, 100f)
        val a = s.answers().single()
        assertEquals("a = −4/9", text(a))
        assertTrue(a.unsure)
    }

    @Test
    fun xEqualToAFormulaInXIsAnEquation() {
        // x = 2x − 3: solved (x = 3), not stored as x defined by itself.
        val s = Sheet()
        s.glyph("x", 100f, 106f, 12f, 18f)
        s.equals(122f, 112f)
        s.glyph("2", 150f, 100f)
        s.glyph("x", 166f, 106f, 12f, 18f)
        s.dash(184f, 112f, 12f)
        s.glyph("3", 202f, 100f)
        assertEquals("x = 3", s.answers().filter { !it.missing && !it.repeated && !it.mismatch }.joinToString { text(it) })
    }

    @Test
    fun aLinkOfAChainOfWorkingIsNotSolved() {
        // a + 1 = 5 = 5: the written working of a value, not an equation in a.
        val s = Sheet()
        s.glyph("a", 100f, 106f, 12f, 18f)
        s.glyph("+", 118f, 106f, 12f, 12f)
        s.glyph("1", 138f, 100f, 8f)
        s.equals(154f, 112f)
        s.glyph("5", 180f, 100f)
        s.equals(200f, 112f)
        s.glyph("5", 226f, 100f)
        assertTrue(s.answers().none { !it.missing })
    }

    /** Runs [block] with a [Tune] switch set to [value], then puts it back. */
    private fun <T> with(set: (Float) -> Unit, get: () -> Float, value: Float, block: () -> T): T {
        val was = get()
        set(value)
        try {
            return block()
        } finally {
            set(was)
        }
    }

    @Test
    fun theBarsOfAnFAreNotEquals() {
        // 5 + 2F (as ΣS/F on the owner's page): the two bars of the F start on its stem; taken
        // for "=" they gave a confident answer.
        val s = Sheet()
        s.glyph("5", 60f, 100f)
        s.glyph("+", 80f, 106f, 12f, 12f)
        s.glyph("2", 100f, 100f)
        s.add(null, listOf(130f, 130f, 130f), listOf(98f, 110f, 124f))
        s.dash(130f, 99f, 13f, null)
        s.dash(130f, 109f, 11f, null)
        assertTrue(s.answers().none { !it.missing })
        val off = with({ Tune.letterBars = it }, { Tune.letterBars }, 0f) { s.answers().filter { !it.missing && !it.repeated && !it.mismatch } }
        assertEquals("without the rule the bars are an =", "7", off.joinToString { text(it) })
    }

    @Test
    fun anArrowheadOfAnAxisIsNotASign() {
        // ——> z: the head of an axis is no ">".
        val s = Sheet()
        s.add(null, listOf(0f, 100f, 200f), listOf(100f, 100f, 100f))
        s.add(null, listOf(194f, 199f, 205f, 199f, 194f), listOf(92f, 96f, 100f, 104f, 108f))
        s.glyph("z", 212f, 92f, 12f, 16f)
        assertTrue(MathPage.findInequalities(s.strokes).isEmpty())
        val off = with({ Tune.arrowHeads = it }, { Tune.arrowHeads }, 0f) { MathPage.findInequalities(s.strokes) }
        assertEquals("without the rule it is a >", 1, off.size)
    }

    @Test
    fun anInequalityWorkedOnIsNotSolved() {
        // x > 3 = 3: the value is written already; the inequality is not solved.
        val s = Sheet()
        s.glyph("x", 100f, 104f, 14f, 16f)
        s.add(null, listOf(122f, 128f, 134f, 128f, 122f), listOf(102f, 106f, 110f, 114f, 118f))
        s.glyph("3", 144f, 98f)
        s.equals(166f, 110f)
        s.glyph("3", 192f, 98f)
        assertTrue(s.answers().none { !it.missing && text(it).contains("∈") })
        val off = with({ Tune.workedInequalities = it }, { Tune.workedInequalities }, 0f) { s.answers().filter { !it.missing && text(it).contains("∈") } }
        assertEquals("without the rule it is solved", 1, off.size)
    }

    @Test
    fun aSystemWithInfinitelyManySolutionsIsNotShown() {
        // { x + y = 3 / x + y = 3: lines of values under a stem that looks like "{".
        val s = Sheet()
        s.tall(null, 90f, 66f, 100f, 12f) { t -> if (t < 0.5f) 1 - 2 * t * (1 - 0.0f) else 2 * t - 1 }
        for (y in listOf(80f, 136f)) {
            s.glyph("x", 110f, y, 14f, 16f)
            s.glyph("+", 128f, y, 12f, 12f)
            s.glyph("y", 146f, y, 14f, 22f)
            s.equals(166f, y + 8f)
            s.glyph("3", 190f, y - 4f)
        }
        assertTrue(s.answers().none { !it.missing && text(it).contains("∞") })
    }

    @Test
    fun aDecimalCommaInANumeratorIsNoIndex() {
        // 327,2 over 24,54: the comma starts low on the 7 before it and hangs a little below
        // it; taken for an index (327₍,₎2) the numerator could not be read.
        val s = Sheet()
        s.glyph("327", 100f, 72f, 26f, 15f)
        s.add(",", listOf(128f, 128f, 127.5f), listOf(84f, 87f, 89f))
        s.glyph("2", 135f, 74f, 10f, 14f)
        s.dash(98f, 93f, 50f)
        s.glyph("24,54", 100f, 97f, 36f, 19f)
        s.equals(156f, 93f)
        // 327,2 / 24,54 = 40/3
        assertTrue(text(s.answers().single()).startsWith("40/3"))
    }

    @Test
    fun aLongDecimalCommaHangingBelowIsNoIndex() {
        // 0,5 + 1 with the comma a long tick hanging well below the 0 (−0,1169 on the owner's
        // page read −o₁·1169): the comma is no index.
        val s = Sheet()
        s.glyph("0", 100f, 100f, 10f, 13f)
        s.add(",", listOf(107f, 106f, 105f), listOf(110f, 113f, 116f))
        s.glyph("5", 112f, 100f, 10f, 13f)
        s.glyph("+", 128f, 102f, 10f, 10f)
        s.glyph("1", 144f, 100f, 4f, 13f)
        s.equals(158f, 106f)
        val a = s.answers().single { !it.missing }
        assertTrue(text(a), text(a) == "3/2" || text(a) == "1,5")
    }

    @Test
    fun aDecimalCommaUnderADenominatorIsKept() {
        // 1/2,5 = 0,4: the comma hangs under the foot of the denominator's digits.
        val s = Sheet()
        s.glyph("1", 112f, 80f, 8f)
        s.dash(100f, 106f, 40f)
        s.glyph("2", 102f, 112f)
        s.add(",", listOf(118f, 117f, 116f), listOf(135f, 139f, 142f))
        s.glyph("5", 122f, 112f)
        s.equals(150f, 106f)
        assertEquals("0,4", text(s.answers().single()))
    }

    @Test
    fun simpleSum() {
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.glyph("+", 120f, 106f, 12f, 12f)
        s.glyph("3", 140f, 100f)
        s.equals(162f, 112f)
        val a = s.answers().single()
        assertEquals("5", text(a))
        assertTrue(a.x > 180f && a.y in 108f..116f)
    }

    @Test
    fun plusOfTwoStraightStrokes() {
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.glyph("3", 120f, 100f)
        s.add("+", listOf(146f, 146f), listOf(103f, 121f))
        s.add(null, listOf(137f, 155f), listOf(112f, 112f))
        s.glyph("1", 162f, 100f, 8f)
        s.equals(180f, 112f)
        val a = s.answers().single()
        assertEquals("24", text(a))
    }

    @Test
    fun handAnsweredLineGetsNothing() {
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.glyph("+", 120f, 106f, 12f, 12f)
        s.glyph("3", 140f, 100f)
        s.equals(162f, 112f)
        s.glyph("5", 190f, 100f)
        assertTrue(s.answers().isEmpty())
    }

    @Test
    fun variableAndPower() {
        val s = Sheet()
        // x = 3
        s.glyph("x", 100f, 58f, 14f, 16f)
        s.equals(122f, 66f)
        s.glyph("3", 148f, 50f)
        // x² + 1 =
        s.glyph("x", 100f, 108f, 14f, 16f)
        s.glyph("2", 116f, 95f, 9f, 12f)
        s.glyph("+", 132f, 106f, 12f, 12f)
        s.glyph("1", 150f, 100f, 8f)
        s.equals(166f, 112f)
        assertEquals("10", text(s.answers().single()))
    }

    @Test
    fun fraction() {
        val s = Sheet()
        s.glyph("6", 104f, 84f, 14f, 22f)
        s.dash(100f, 112f, 24f)
        s.glyph("3", 104f, 117f, 14f, 22f)
        s.glyph("+", 132f, 106f, 12f, 12f)
        s.glyph("1", 152f, 100f, 8f)
        s.equals(170f, 112f)
        assertEquals("3", text(s.answers().single()))
    }

    @Test
    fun determinant() {
        val s = Sheet()
        s.tall(null, 100f, 80f, 64f, 2f) { 0f }
        s.glyph("1", 112f, 86f)
        s.glyph("2", 140f, 86f)
        s.glyph("3", 112f, 118f)
        s.glyph("4", 140f, 118f)
        s.tall(null, 164f, 80f, 64f, 2f) { 0f }
        s.equals(176f, 112f)
        assertEquals("−2", text(s.answers().single()))
    }

    @Test
    fun matrixProduct() {
        val s = Sheet()
        // (1 2; 3 4) · 2 =
        s.tall(null, 100f, 80f, 64f, 10f) { t -> (2 * t - 1) * (2 * t - 1) }
        s.glyph("1", 114f, 86f)
        s.glyph("2", 140f, 86f)
        s.glyph("3", 114f, 118f)
        s.glyph("4", 140f, 118f)
        s.tall(null, 160f, 80f, 64f, 10f) { t -> 1 - (2 * t - 1) * (2 * t - 1) }
        s.glyph("2", 180f, 100f)
        s.equals(202f, 112f)
        val a = s.answers().single().answer as Answer.Grid
        assertEquals(listOf(listOf("2", "4"), listOf("6", "8")), a.rows)
    }

    @Test
    fun aLettersDigitsRightAfterItAreItsIndex() {
        assertEquals("r_{1}+r_{2}", MathPage.digitIndex("r1+r2"))
        assertEquals("2x_{12}", MathPage.digitIndex("2x12"))
        assertEquals("a_{2}b", MathPage.digitIndex("a2b"))
        // Function words, digits before the letter, exponents and decimals stay as they are.
        for (t in listOf("log2", "sin2x", "ln2", "2x", "x^{2}", "x_{1}", "x1.5", "12")) assertEquals(t, MathPage.digitIndex(t))
        ReadOptions.digitIndex = false
        try {
            assertEquals("r1", MathPage.digitIndex("r1"))
        } finally {
            ReadOptions.digitIndex = true
        }
    }

    @Test
    fun exponentsInBracketsAreNotAMatrixRow() {
        val s = Sheet()
        // (x² + x) in brackets as tall as the exponent makes them: a group, not a matrix (x; 2).
        s.tall(null, 100f, 84f, 44f, 10f) { t -> (2 * t - 1) * (2 * t - 1) }
        s.glyph("x", 114f, 100f, 14f, 16f)
        s.glyph("2", 129f, 88f, 7f, 10f)
        s.glyph("+", 142f, 102f, 12f, 12f)
        s.glyph("x", 160f, 100f, 14f, 16f)
        s.tall(null, 180f, 84f, 44f, 10f) { t -> 1 - (2 * t - 1) * (2 * t - 1) }
        val text = MathLayout.formula(s.strokes, 24f, 108f).joinToString("") { if (it is Piece.Text) it.s else "#" }
        assertTrue(text, "mat" !in text)
    }

    @Test
    fun definiteIntegral() {
        val s = Sheet()
        // ∫ from 0 to 1 of x² dx
        s.tall(null, 100f, 80f, 64f, 14f) { t -> if (t < 0.2f) 0.5f + 2.25f * (0.2f - t) else if (t > 0.8f) 0.5f - 2.25f * (t - 0.8f) else 0.5f }
        s.glyph("1", 118f, 70f, 7f, 12f)
        s.glyph("0", 118f, 146f, 8f, 12f)
        s.glyph("x", 134f, 108f, 14f, 16f)
        s.glyph("2", 150f, 95f, 9f, 12f)
        s.glyph("d", 166f, 100f)
        s.glyph("x", 184f, 108f, 14f, 16f)
        s.equals(206f, 112f)
        assertEquals("1/3", text(s.answers().single()))
    }

    @Test
    fun system() {
        val s = Sheet()
        // { x + y = 3
        //   x − y = 1
        s.tall(null, 90f, 66f, 100f, 12f) { t -> if (t < 0.5f) 1 - 2 * t * (1 - 0.0f) else 2 * t - 1 }
        s.glyph("x", 110f, 80f, 14f, 16f)
        s.glyph("+", 128f, 80f, 12f, 12f)
        s.glyph("y", 146f, 80f, 14f, 22f)
        s.equals(166f, 88f)
        s.glyph("3", 190f, 76f)
        s.glyph("x", 110f, 136f, 14f, 16f)
        s.dash(128f, 143f, 12f)
        s.glyph("y", 146f, 136f, 14f, 22f)
        s.equals(166f, 144f)
        s.glyph("1", 190f, 132f, 8f)
        val a = s.answers().single()
        assertEquals("x = 2; y = 1", text(a))
        // Under the system, from the brace, never over the equations.
        assertTrue(a.x < 110f)
        assertTrue(a.y > 158f)
    }

    @Test
    fun braceHooksOverTheFirstLettersKeepThem() {
        // { a/b + 1 = 3
        //   a + b = 6     the brace's hooks curl right over the a/b and the a below.
        val s = Sheet()
        s.add(null, listOf(128f, 110f, 100f, 100f, 100f, 88f, 100f, 100f, 100f, 112f, 132f), listOf(52f, 54f, 62f, 80f, 112f, 120f, 128f, 160f, 178f, 186f, 188f))
        s.glyph("a", 112f, 70f, 14f, 16f)
        s.dash(108f, 91f, 22f)
        s.glyph("b", 112f, 96f, 14f, 20f)
        s.glyph("+", 136f, 86f, 12f, 12f)
        s.glyph("1", 156f, 80f, 8f)
        s.equals(172f, 92f)
        s.glyph("3", 198f, 80f)
        s.glyph("a", 110f, 140f, 14f, 16f)
        s.glyph("+", 130f, 142f, 12f, 12f)
        s.glyph("b", 150f, 134f, 14f, 22f)
        s.equals(172f, 148f)
        s.glyph("6", 198f, 136f)
        assertEquals("a = 4; b = 2", text(s.answers().single()))
    }

    @Test
    fun aSystemCanBeCorrectedEquationByEquation() {
        val s = Sheet()
        s.tall(null, 90f, 66f, 100f, 12f) { t -> if (t < 0.5f) 1 - 2 * t * (1 - 0.0f) else 2 * t - 1 }
        s.glyph("x", 110f, 80f, 14f, 16f)
        s.glyph("+", 128f, 80f, 12f, 12f)
        s.glyph("y", 146f, 80f, 14f, 22f)
        s.equals(166f, 88f)
        s.glyph("3", 190f, 76f)
        s.glyph("x", 110f, 136f, 14f, 16f)
        s.dash(128f, 143f, 12f)
        s.glyph("y", 146f, 136f, 14f, 22f)
        s.equals(166f, 144f)
        s.glyph("1", 190f, 132f, 8f)
        val fix = s.answers().single().fix!!
        assertEquals("a row per equation", 2, fix.rows.size)
        assertEquals("x+y", Printer.expr(fix.rows[0].leftRead!!).replace(" ", ""))
        // The first right side set by hand to 5: x + y = 5, x − y = 1.
        val pinned = mapOf(Correct.fingerprint(fix.rows[0].right!!) to "5")
        val a = MathPage.analyze(s.strokes, s.reader(emptyMap()), pinned = pinned).single()
        assertEquals("x = 3; y = 2", text(a))
        assertEquals("x = 3; y = 2", (Correct.outcomeSystem(listOf("x+y" to "5", "x-y" to "1"), Env()).answer as Answer.Text).lines.joinToString("; "))
    }

    @Test
    fun aSystemTypedByHandIsTaken() {
        val s = Sheet()
        s.tall(null, 90f, 66f, 100f, 12f) { t -> if (t < 0.5f) 1 - 2 * t * (1 - 0.0f) else 2 * t - 1 }
        s.glyph("x", 110f, 80f, 14f, 16f)
        s.glyph("+", 128f, 80f, 12f, 12f)
        s.glyph("y", 146f, 80f, 14f, 22f)
        s.equals(166f, 88f)
        s.glyph("3", 190f, 76f)
        s.glyph("x", 110f, 136f, 14f, 16f)
        s.dash(128f, 143f, 12f)
        s.glyph("y", 146f, 136f, 14f, 22f)
        s.equals(166f, 144f)
        s.glyph("1", 190f, 132f, 8f)
        val fix = s.answers().single().fix!!
        // Typed in the window, as LaTeX: \frac{x}{2}+y = 3 and x − y = 0.
        val pinned = mapOf(
            Correct.fingerprint(fix.rows[0].left) to "\\frac{x}{2}+y", Correct.fingerprint(fix.rows[0].right!!) to "3",
            Correct.fingerprint(fix.rows[1].left) to "x-y", Correct.fingerprint(fix.rows[1].right!!) to "0",
        )
        assertEquals("x = 2; y = 2", text(MathPage.analyze(s.strokes, s.reader(emptyMap()), pinned = pinned).single()))
    }

    /** A Russian б reads as 6 first: in a system whose unknowns are a and б, 3б is 3·b, not 36. */
    @Test
    fun systemWithCyrillicB() {
        val s = Sheet()
        // { a = 3б + 6
        //   б = 7a − 11
        s.tall(null, 90f, 66f, 100f, 12f) { t -> if (t < 0.5f) 1 - 2 * t else 2 * t - 1 }
        s.glyph("a", 110f, 84f, 14f, 16f)
        s.equals(130f, 92f)
        s.glyph("3", 156f, 80f)
        s.glyph("Б", 174f, 80f)
        s.glyph("+", 194f, 86f, 12f, 12f)
        s.glyph("6", 212f, 80f)
        s.glyph("Б", 110f, 132f)
        s.equals(130f, 144f)
        s.glyph("7", 156f, 132f)
        s.glyph("a", 174f, 140f, 14f, 16f)
        s.dash(194f, 147f, 12f)
        s.glyph("1", 212f, 132f, 8f)
        s.glyph("1", 224f, 132f, 8f)
        // How ML Kit reads them: digits first.
        val a = s.answers(mapOf("3Б+6" to listOf("36+6", "3b+6"), "Б" to listOf("6", "b"))).single()
        val answer = text(a)
        assertTrue(answer, answer.startsWith("a = ") && "b = " in answer && "42" !in answer)
    }

    @Test
    fun userFunction() {
        val s = Sheet()
        // f(x) = x²
        s.glyph("f(x)", 100f, 50f, 40f)
        s.equals(150f, 62f)
        s.glyph("x", 176f, 58f, 14f, 16f)
        s.glyph("2", 192f, 45f, 9f, 12f)
        // f(3) =
        s.glyph("f(3)", 100f, 100f, 40f)
        s.equals(150f, 112f)
        val answers = s.answers()
        assertEquals("9", text(answers.single { it.answer is Answer.Text }))
        // f(x) = x² gets its graph as well.
        assertEquals("x", (answers.single { it.answer is Answer.Graph }.answer as Answer.Graph).variable)
    }

    @Test
    fun inequality() {
        val s = Sheet()
        // x² < 4
        s.glyph("x", 100f, 108f, 14f, 16f)
        s.glyph("2", 116f, 95f, 9f, 12f)
        s.add(null, listOf(152f, 136f, 152f), listOf(102f, 112f, 122f))
        s.glyph("4", 162f, 100f)
        assertEquals("x ∈ (−2; 2)", text(s.answers().single()))
        // 2x − 4 ≥ 0, the ≥ with its dash under it, on a line of its own
        val t = Sheet()
        t.glyph("2", 100f, 200f)
        t.glyph("x", 116f, 208f, 14f, 16f)
        t.dash(134f, 214f, 12f)
        t.glyph("4", 150f, 200f)
        t.add(null, listOf(170f, 186f, 170f), listOf(202f, 210f, 218f))
        t.dash(170f, 224f, 16f, null)
        t.glyph("0", 196f, 200f)
        assertEquals("x ∈ [2; +∞)", text(t.answers().single()))
    }

    @Test
    fun graphOfY() {
        val s = Sheet()
        // y = x² beside free paper: a graph to the right of the line.
        s.glyph("y", 100f, 108f, 14f, 22f)
        s.equals(122f, 112f)
        s.glyph("x", 148f, 108f, 14f, 16f)
        s.glyph("2", 164f, 95f, 9f, 12f)
        val a = s.answers().single()
        val g = a.answer as Answer.Graph
        assertEquals("x", g.variable)
        assertTrue(a.x > 170f)
        // The vertex at 0 is in view, and the parabola is one piece.
        assertTrue(g.x0 < 0f && g.x1 > 0f && g.y0 <= 0f)
        assertEquals(1, g.segments.size)
    }

    @Test
    fun functionsOnLinesUnderOneAnotherShareAGraph() {
        val s = Sheet()
        // f(x) = x², then right under it g(x) = x + 1: one graph with two curves.
        s.glyph("f(x)", 70f, 108f, 44f, 22f)
        s.equals(122f, 112f)
        s.glyph("x", 148f, 108f, 14f, 16f)
        s.glyph("2", 164f, 95f, 9f, 12f)
        s.glyph("g(x)", 70f, 158f, 44f, 22f)
        s.equals(122f, 162f)
        s.glyph("x+1", 148f, 156f, 40f, 16f)
        val answers = s.answers()
        val g = answers.single { it.answer is Answer.Graph }.answer as Answer.Graph
        assertEquals(1, g.more.size)
        assertEquals(2, g.names.size)
        // y = … lines under one another: a graph each, as on the owner's pages.
        val u = Sheet()
        u.glyph("y", 100f, 108f, 14f, 22f)
        u.equals(122f, 112f)
        u.glyph("x", 148f, 108f, 14f, 16f)
        u.glyph("2", 164f, 95f, 9f, 12f)
        u.glyph("y", 100f, 158f, 14f, 22f)
        u.equals(122f, 162f)
        u.glyph("x+1", 148f, 156f, 40f, 16f)
        assertEquals(2, u.answers().count { it.answer is Answer.Graph })
        // Far apart on the page: two graphs.
        val t = Sheet()
        t.glyph("y", 100f, 108f, 14f, 22f)
        t.equals(122f, 112f)
        t.glyph("x", 148f, 108f, 14f, 16f)
        t.glyph("2", 164f, 95f, 9f, 12f)
        t.glyph("y", 100f, 408f, 14f, 22f)
        t.equals(122f, 412f)
        t.glyph("x+1", 148f, 406f, 40f, 16f)
        assertEquals(2, t.answers().count { it.answer is Answer.Graph })
    }

    @Test
    fun definitionBelowCounts() {
        val s = Sheet()
        // v + 1 = ; and v = 4 written later, lower on the page
        s.glyph("v", 100f, 108f, 14f, 16f)
        s.glyph("+", 120f, 106f, 12f, 12f)
        s.glyph("1", 140f, 100f, 8f)
        s.equals(156f, 112f)
        s.glyph("v", 100f, 208f, 14f, 16f)
        s.equals(122f, 216f)
        s.glyph("4", 148f, 200f)
        assertEquals("5", text(s.answers().single()))
    }

    @Test
    fun questionMarkAfterEquals() {
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.glyph("+", 120f, 106f, 12f, 12f)
        s.glyph("3", 140f, 100f)
        s.equals(162f, 112f)
        s.glyph("?", 188f, 100f)
        val a = s.answers().single()
        assertEquals("5", text(a))
        assertTrue(a.x > 202f)
    }

    @Test
    fun oneStrokeEquals() {
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.glyph("+", 120f, 106f, 12f, 12f)
        s.glyph("3", 140f, 100f)
        // top line, back diagonally, bottom line
        s.add(null, listOf(162f, 172f, 180f, 171f, 162f, 171f, 180f), listOf(108f, 108.5f, 108f, 112f, 116f, 116.3f, 116f))
        assertEquals("5", text(s.answers().single()))
    }

    @Test
    fun twoStrokeRoot() {
        val s = Sheet()
        // tick, then a bar over 9
        s.add(null, listOf(96f, 100f, 104f, 110f), listOf(112f, 110f, 124f, 96f))
        s.add(null, listOf(110f, 122f, 134f), listOf(96f, 96.5f, 96f))
        s.glyph("9", 114f, 100f)
        s.equals(142f, 112f)
        assertEquals("3", text(s.answers().single()))
    }

    @Test
    fun lettersThatAreDigits() {
        val s = Sheet()
        // the reader takes 60 for "Go" without context
        s.glyph("Go", 100f, 100f, 28f)
        s.glyph("+", 134f, 106f, 12f, 12f)
        s.glyph("1", 152f, 100f, 8f)
        s.equals(168f, 112f)
        assertEquals("61", text(s.answers().single()))
    }

    @Test
    fun wordsBeforeTheFormula() {
        val s = Sheet()
        // "Otvet:" then, after a space, 2+3=
        s.glyph("Otvet:", 20f, 100f, 60f)
        s.glyph("2", 100f, 100f)
        s.glyph("+", 120f, 106f, 12f, 12f)
        s.glyph("3", 140f, 100f)
        s.equals(162f, 112f)
        assertEquals("5", text(s.answers().single()))
    }

    @Test
    fun plusAddedLater() {
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.glyph("3", 140f, 100f)
        s.equals(162f, 112f)
        s.glyph("+", 120f, 106f, 12f, 12f) // written last
        val reader = RunReader { run, _ -> listOf(run.mapNotNull { s.labels[it] }.joinToString("")) }
        assertEquals("5", text(MathPage.analyze(s.strokes, reader).single()))
    }

    @Test
    fun normalize() {
        assertEquals("10", MathText.normalize("1O"))
        assertEquals("2*3", MathText.normalize("2x3"))
        assertEquals("ln2", MathText.normalize("In2"))
        assertEquals("2x", MathText.normalize("2×"))
        assertEquals("11", MathText.normalize("l1"))
    }

    /** A small circle (a degree sign) with its top-left corner at ([x], [top]). */
    private fun Sheet.ring(x: Float, top: Float, d: Float = 6f) {
        val ts = (0..16).map { it / 16f * 2 * Math.PI }
        add("o", ts.map { x + d / 2 + d / 2 * Math.sin(it).toFloat() }, ts.map { top + d / 2 - d / 2 * Math.cos(it).toFloat() })
    }

    @Test
    fun degreeSigns() {
        val s = Sheet()
        s.glyph("3", 100f, 100f)
        s.glyph("0", 118f, 100f)
        s.ring(134f, 99f)
        s.glyph("+", 146f, 106f, 12f, 12f)
        s.glyph("6", 164f, 100f)
        s.glyph("0", 182f, 100f)
        s.ring(198f, 99f)
        s.equals(212f, 112f)
        assertEquals("90°", text(s.answers().single()))
    }

    @Test
    fun sineOfDegrees() {
        val s = Sheet()
        s.glyph("sin", 100f, 104f, 30f, 20f)
        s.glyph("3", 140f, 100f)
        s.glyph("0", 158f, 100f)
        s.ring(174f, 99f)
        s.equals(190f, 112f)
        assertEquals("0,5", text(s.answers().single()))
    }

    @Test
    fun exponentRaisedOnlyALittle() {
        val s = Sheet()
        s.glyph("3", 100f, 100f)
        s.glyph("2", 116f, 94f, 9f, 13f)
        s.equals(134f, 112f)
        assertEquals("9", text(s.answers().single()))
    }

    @Test
    fun decimalCommaIsNoIndex() {
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.add(",", listOf(117f, 116f), listOf(122f, 128f))
        s.glyph("5", 120f, 100f)
        s.glyph("+", 140f, 106f, 12f, 12f)
        s.glyph("1", 160f, 100f, 8f)
        s.equals(176f, 112f)
        assertEquals("3,5", text(s.answers().single()))
    }

    @Test
    fun misreadBracketsAndNames() {
        assertTrue("(2+3)*4" in MathPage.bracketFixes("C2+3)*4"))
        assertTrue("(2+3*4)" in MathPage.bracketFixes("(2+3*4"))
        assertEquals("sin30", MathText.normalize("5in30"))
        assertEquals("cos60", MathText.normalize("c0s60"))
        assertEquals("25in", MathText.normalize("25in"))
    }

    @Test
    fun surfaceWhenZIsReadAsTwo() {
        val s = Sheet()
        // z = x² + y², the reader taking the z for a 2 first.
        s.glyph("z", 100f, 100f)
        s.equals(122f, 112f)
        s.glyph("x", 150f, 106f, 14f, 16f)
        s.glyph("2", 166f, 94f, 9f, 12f)
        s.glyph("+", 182f, 106f, 12f, 12f)
        s.glyph("y", 200f, 106f, 14f, 16f)
        s.glyph("2", 216f, 94f, 9f, 12f)
        val answers = s.answers(mapOf("z" to listOf("2", "z")))
        assertTrue(answers.any { it.answer is Answer.Surface })
    }

    @Test
    fun surfaceInBothAxesWhenYIsReadAsFour() {
        val s = Sheet()
        // z = x + y, the reader taking the y for a 4 first: a surface in x and y, not z = x + 4.
        s.glyph("z", 100f, 100f)
        s.equals(122f, 112f)
        s.glyph("x", 150f, 106f, 14f, 16f)
        s.glyph("+", 170f, 106f, 12f, 12f)
        s.glyph("y", 188f, 106f, 14f, 16f)
        val answers = s.answers(mapOf("x+y" to listOf("x+4", "x+y")))
        assertTrue(answers.toString(), answers.any { it.answer is Answer.Surface })
    }

    @Test
    fun aLoneUprightIsOne() {
        val s = Sheet()
        // A lone upright read as l: a 1 (nine times in ten on CROHME), not the letter.
        s.glyph("l", 100f, 100f)
        val reader = s.reader()
        assertEquals(Expr.Num(1.0), MathPage.read(s.strokes, 24f, 112f, reader, MathPage.Prefer.FIRST))
        ReadOptions.oneFirst = false
        try {
            assertEquals(Expr.Sym("l"), MathPage.read(s.strokes, 24f, 112f, reader, MathPage.Prefer.FIRST))
        } finally {
            ReadOptions.oneFirst = true
        }
    }

    @Test
    fun primeMayBeARaisedOne() {
        val s = Sheet()
        // 2 with a short straight upright at its top right: a prime first, then the exponent 1.
        s.glyph("2", 100f, 100f)
        s.add("'", listOf(120f, 120.5f, 121f), listOf(92f, 98f, 104f))
        val reader = s.reader()
        val readings = MathPage.readings(s.strokes, 24f, 112f, reader)
        assertEquals(readings.toString(), Parser.parse("2'"), readings.first())
        assertTrue(readings.toString(), Parser.parse("2^{1}") in readings)
        ReadOptions.signAlternatives = false
        try {
            assertTrue(Parser.parse("2^{1}") !in MathPage.readings(s.strokes, 24f, 112f, reader))
        } finally {
            ReadOptions.signAlternatives = true
        }
    }

    @Test
    fun unitsBeatDigitsForLetters() {
        // 9,8 м/с² · 3 с with units on: the reader's first guess has digits for the letters.
        val s = Sheet()
        s.glyph("9,8m/c^2*3c", 100f, 100f, 160f, 24f)
        s.equals(280f, 112f)
        Parser.units = true
        try {
            val answers = s.answers(mapOf("9,8m/c^2*3c" to listOf("9,84/2^2*32", "9,8m/c^2*3c")))
            val text = (answers.single().answer as Answer.Text).lines.single()
            assertEquals("29,4 м/с", text)
        } finally {
            Parser.units = false
        }
    }

    @Test
    fun aMisreadUnitGivesWayToAReadingThatComputes() {
        // 8,5 + 4 with units on, a stray mark read as m: "8,5 + 4 m" (a reading with units
        // comes first) cannot be added.
        val s = Sheet()
        s.glyph("8,5+4", 100f, 100f, 80f, 24f)
        s.equals(200f, 112f)
        Parser.units = true
        try {
            val a = s.answers(mapOf("8,5+4" to listOf("8,5+4m", "8,5+4"))).single()
            assertEquals("12,5", (a.answer as Answer.Text).lines.single())
            assertTrue("shown unsure, the error as the other: ${a.others}", a.unsure)
            assertTrue(a.others.toString(), a.others.any { "единиц" in it })
        } finally {
            Parser.units = false
        }
    }

    @Test
    fun surfaceAxesAreNotTheYDefinedAbove() {
        val env = Env()
        env.vars["y"] = Parser.parse("x^2-3")
        assertTrue(Calc.surface(Parser.parse("x+y"), env) is Answer.Surface)
    }

    @Test
    fun aHighDotOverAShortStemIsAnI() {
        // A blob a quarter of the line high, well over a stem of lower-case height.
        val dot = Ink(floatArrayOf(108f, 113f, 113f, 108f, 108f), floatArrayOf(85f, 85f, 90f, 90f, 85f), 0)
        val stem = Ink(floatArrayOf(110.5f, 110.5f), floatArrayOf(103f, 119f), 1)
        val items = MathLayout.items(listOf(dot, stem), 24f)
        assertEquals("one glyph: i", 1, items.size)
    }

    // ------------------------------------------------------------ 0.41

    /** A dot of [r] around ([cx], [cy]). */
    private fun Sheet.dot(cx: Float, cy: Float, r: Float = 1.2f) = add(".", listOf(cx - r, cx + r, cx, cx - r), listOf(cy, cy, cy + r, cy))

    /** A ring (0 or a degree sign) in the box at ([x], [top]). */
    private fun Sheet.ring(label: String, x: Float, top: Float, w: Float, h: Float) {
        val ts = (0..24).map { it / 24f * 2 * Math.PI }
        add(label, ts.map { (x + w / 2 + w / 2 * Math.sin(it)).toFloat() }, ts.map { (top + h / 2 - h / 2 * Math.cos(it)).toFloat() })
    }

    /** [block] with English handwriting: a low dot between digits is a decimal point. */
    private fun <T> englishHandwriting(block: () -> T): T {
        val point = Tune.decimalPoint
        Tune.decimalPoint = 1f
        try {
            return block()
        } finally {
            Tune.decimalPoint = point
        }
    }

    @Test
    fun lowDotIsMultiplicationInRussianHandwriting() {
        // Russian handwriting: decimals take a comma; a dot a little below the middle is a
        // hasty · (8·5 + 1), as on real pages. English handwriting reads it as 8.5.
        val s = Sheet()
        s.glyph("8", 100f, 100f)
        s.dot(119f, 116f)
        s.glyph("5", 124f, 100f)
        s.glyph("+", 144f, 106f, 12f, 12f)
        s.glyph("1", 162f, 100f)
        s.equals(184f, 112f)
        assertEquals("41", text(s.answers().single()))
        assertTrue(englishHandwriting { text(s.answers().single()) } in setOf("9,5", "9.5", "19/2"))
    }

    @Test
    fun lowDotIsADecimalPoint() = englishHandwriting {
        val s = Sheet()
        s.glyph("8", 100f, 100f)
        s.dot(119f, 121f)
        s.glyph("5", 124f, 100f)
        s.glyph("+", 144f, 106f, 12f, 12f)
        s.glyph("1", 162f, 100f)
        s.equals(184f, 112f)
        assertTrue(text(s.answers().single()) in setOf("9,5", "9.5", "19/2"))
    }

    @Test
    fun dotInTheMiddleIsMultiplication() {
        val s = Sheet()
        s.glyph("8", 100f, 100f)
        s.dot(119f, 112f)
        s.glyph("5", 124f, 100f)
        s.equals(150f, 112f)
        assertEquals("40", text(s.answers().single()))
    }

    @Test
    fun oneAndZeroOfAnExponentAreNotAPrimeAndADegree() {
        // 2¹⁰: the 1 is a short upright like a prime, the 0 a small ring like a degree sign.
        val s = Sheet()
        s.glyph("2", 100f, 100f)
        s.add("1", listOf(118f, 118.5f, 119f), listOf(88f, 95f, 102f))
        s.ring("0", 123f, 88f, 8f, 14f)
        s.equals(145f, 112f)
        assertEquals("1024", text(s.answers().single()))
    }

    @Test
    fun cubeRoot() {
        // ∛8 =: a √ in one stroke, a small 3 in its crook.
        val s = Sheet()
        val xs = listOf(100f, 104f, 108f, 112f) + (0..10).map { 116f + 4f * it }
        val ys = listOf(112f, 122f, 130f, 96f) + (0..10).map { 94f }
        s.add(null, xs, ys)
        s.glyph("3", 97f, 95f, 8f, 12f)
        s.glyph("8", 124f, 102f)
        s.equals(170f, 112f)
        assertEquals("2", text(s.answers().single()))
    }

    @Test
    fun indexBesideItsLetter() {
        // T₈₅₀ with the indices about half the height of the T, reaching below its foot.
        val s = Sheet()
        s.glyph("T", 100f, 100f)
        s.glyph("8", 117f, 117f, 7f, 12f)
        s.glyph("5", 126f, 117f, 7f, 12f)
        s.glyph("0", 135f, 117f, 7f, 12f)
        val pieces = MathLayout.formula(s.strokes, 24f, 112f)
        assertEquals("#_{#}", pieces.joinToString("") { if (it is Piece.Text) it.s else "#" })
    }

    @Test
    fun unsureWhenAShiftedLayoutGivesAnotherAnswer() {
        val five = Answer.Text(listOf("5"))
        assertEquals(emptyList<String>(), MathPage.otherAnswers(five) { five })
        val others = MathPage.otherAnswers(five) { shift -> if (shift == MathLayout.Shift.SUP_HARDER) Answer.Text(listOf("32")) else five }
        assertEquals(listOf("32"), others)
        assertTrue(PageAnswer(0f, 0f, 1f, five, others = others).unsure)
    }

    @Test
    fun rootOfDegreeParses() {
        assertEquals("2", (Calc.evaluate(Parser.parse("\\sqrt[3]{8}"), Env()) as Answer.Text).lines.single())
        assertEquals(Printer.MINUS + "2", (Calc.evaluate(Parser.parse("\\sqrt[3]{-8}"), Env()) as Answer.Text).lines.single())
    }

    @Test
    fun equationOnTheEdgeOfAnExponentIsUnsure() {
        // x2 = 4 with the 2 moved up step by step: low it is x₂ = 4, a value given, no answer
        // (a letter's digits right after it are its index, 0.64); high x² = 4 (x = ±2); in
        // between, where the layout is in doubt, the answer is unsure.
        fun answerAt(top: Float): PageAnswer? {
            val s = Sheet()
            s.glyph("x", 100f, 100f)
            s.add("2", listOf(117f, 124.2f, 117f, 124.2f), listOf(top, top + 4f, top + 8f, top + 12f))
            s.equals(140f, 112f)
            s.glyph("4", 164f, 100f)
            return s.answers().singleOrNull()
        }
        val all = (0..40).map { answerAt(112f - it * 0.5f) }
        val seen = all.joinToString(" | ") { it?.let { a -> text(a).replace("\n", ";") + if (a.unsure) "?" else "" } ?: "-" }
        assertNull(seen, all.first())
        assertTrue(seen, all.any { it != null && it.unsure })
        assertTrue(seen, all.last()!!.let { !it.unsure && "−2" in text(it) && "2" in text(it) })
    }

    @Test
    fun unsureWhenTheReaderIsUnsure() {
        // 7+1 = : the reader reads the 7 also as 1 and is not sure: 8, grey, 2 offered.
        val s = Sheet()
        s.glyph("7", 100f, 100f)
        s.glyph("+", 118f, 106f, 12f, 12f)
        s.glyph("1", 134f, 100f)
        s.equals(156f, 112f)
        val base = s.reader(mapOf("7+1" to listOf("7+1", "1+1")))
        fun answer(sure: Boolean) = MathPage.analyze(
            s.strokes,
            object : RunReader {
                override fun read(strokes: List<Ink>, lineHeight: Float) = base.read(strokes, lineHeight)
                override fun sure(strokes: List<Ink>) = sure
            },
        ).single()
        val unsure = answer(false)
        assertEquals("8", text(unsure))
        assertTrue(unsure.unsure)
        assertEquals(listOf("2"), unsure.others)
        assertTrue(!answer(true).unsure)
    }

    /** Glyphs [text] from [x] on the line whose middle is [cy]; "=" drawn as two dashes. Returns the end. */
    private fun Sheet.write(text: String, x0: Float, cy: Float): Float {
        var x = x0
        for (c in text) {
            if (c == ' ') { x += 10f; continue }
            if (c == '=') equals(x, cy) else glyph(c.toString(), x, cy - 12f)
            x += 24f
        }
        return x
    }

    @Test
    fun workingCarriedToTheNextLineIsAnsweredAtItsEndOnly() {
        // 2·3 + 4 =            (the line ends: carried over)
        // = 6 + 4 =  → 10
        val s = Sheet()
        s.write("2*3+4=", 100f, 100f)
        s.write("=6+4=", 100f, 150f)
        val a = s.answers().filter { !it.missing }
        assertEquals(listOf("10"), a.map { text(it) })
        assertTrue("on the second line", a.single().y > 130f)
        // The next line not starting with "=": two formulas, two answers.
        val t = Sheet()
        t.write("2*3+4=", 100f, 100f)
        t.write("6+4=", 100f, 150f)
        assertEquals(listOf("10", "10"), t.answers().filter { !it.missing }.map { text(it) })
        // A small "=" written low after tall letters (∫2·dx =, twice): still two formulas.
        val u = Sheet()
        for (cy in listOf(100f, 170f)) {
            u.glyph("6", 100f, cy - 20f, 14f, 40f)
            u.glyph("+", 124f, cy - 6f, 12f, 12f)
            u.glyph("4", 148f, cy - 20f, 14f, 40f)
            u.equals(176f, cy + 8f, 14f)
        }
        assertEquals(listOf("10", "10"), u.answers().filter { !it.missing }.map { text(it) })
    }

    @Test
    fun lettersWithoutValuesArePutInOrRepeated() {
        // m = 2 above: F/m = gives F/2; with nothing known, F/k = is repeated as read (grey).
        val s = Sheet()
        s.write("m=2", 100f, 60f)
        s.write("F/m=", 100f, 120f)
        s.write("F/k=", 100f, 180f)
        val a = s.answers().filter { !it.missing }.sortedBy { it.y }
        val put = a.first { it.y > 100f && it.y < 140f }
        assertTrue(text(put), text(put).replace(" ", "").let { it == "F/2" || it == "0.5F" || it == "0,5F" || it == "F·0,5" || it == "0,5·F" })
        assertTrue(!put.repeated)
        val same = a.first { it.y > 160f }
        assertTrue(same.repeated)
        assertEquals("F/k", text(same).replace(" ", ""))
        assertTrue(Calc.unknownsNote(MathPage.parseText("F/k")!!, Env())!!.let { it.endsWith("F, k") })
    }

    @Test
    fun anErasedAnswerStaysAwayUntilTheEqualsIsWrittenAgain() {
        val s = Sheet()
        s.write("2+3=", 100f, 100f)
        val a = s.answers().single { !it.missing }
        val key = a.key!!
        assertTrue(MathPage.analyze(s.strokes, s.reader(), pinned = mapOf(MathPage.hideKey(key) to "1")).none { !it.missing })
        // The "=" written anew (other strokes): its answer is back.
        val t = Sheet()
        t.write("2+3", 100f, 100f)
        t.equals(173f, 101f, 19f)
        assertEquals(listOf("5"), MathPage.analyze(t.strokes, t.reader(), pinned = mapOf(MathPage.hideKey(key) to "1")).filter { !it.missing }.map { text(it) })
    }

    /** One line: [left] "=" [right] (each a block read as written), at [cy]. */
    private fun Sheet.line(left: String, right: String?, cy: Float, x: Float = 100f) {
        glyph(left, x, cy - 12f, 16f * left.length, 24f)
        val ex = x + 16f * left.length + 14f
        equals(ex, cy)
        if (right != null) glyph(right, ex + 32f, cy - 12f, 16f * right.length, 24f)
    }

    @Test
    fun unequalLinksOfWorkingAreCrossedOut() {
        fun marks(build: Sheet.() -> Unit): List<String> {
            val s = Sheet()
            s.build()
            return s.answers().filter { it.mismatch }.map { text(it) }
        }
        // Numbers alone: 2·3 = 7 is wrong, 2·3 = 6 is right.
        assertEquals("check 1", 1, marks { line("2*3", "7", 100f) }.size)
        assertEquals("check 2", emptyList<String>(), marks { line("2*3", "6", 100f) })
        // To the written last digit, rounded or cut: 1/3 = 0,33, 2/3 = 0,7 and 0,6 are equal; 2/3 = 0,5 is not.
        assertEquals("check 3", emptyList<String>(), marks { line("1/3", "0,33", 100f) })
        assertEquals("check 4", emptyList<String>(), marks { line("2/3", "0,7", 100f) })
        assertEquals("check 5", emptyList<String>(), marks { line("2/3", "0,6", 100f) })
        assertEquals("check 6", 1, marks { line("2/3", "0,5", 100f) }.size)
        // Terms cut to the last digit, then added (the owner's 7,18 + 11,88 for 19,067).
        assertEquals("check 7", emptyList<String>(), marks { line("7,1834+11,8841", "7,18+11,88", 100f) })
        // An equation and a definition are not claims: 2x + 5 = 0, a = 5.
        assertEquals("check 8", emptyList<String>(), marks { line("2x+5", "0", 100f) })
        assertEquals("check 9", emptyList<String>(), marks { line("x", "3", 60f); line("x", "5", 100f) })
        // A link of a chain with letters, a written above: a = 2; 3a = 6 = 7 (only 6 = 7).
        val chain = marks {
            line("a", "2", 60f)
            glyph("3a", 100f, 88f, 32f, 24f); equals(146f, 100f); glyph("6", 178f, 88f); equals(206f, 100f); glyph("7", 238f, 88f)
        }
        assertEquals("check 10", 1, chain.size)
        // Carried to the next line: 2·3 = (next line) = 7.
        assertEquals("check 11", 1, marks {
            glyph("2*3", 100f, 88f, 48f, 24f); equals(162f, 100f)
            equals(100f, 160f); glyph("7", 132f, 148f)
        }.size)
    }

    @Test
    fun aMisreadingThatWouldBeEqualIsNotCrossedOut() {
        // 68·51 = 3468, the 1 of 51 read first as 7: 68·57 = 3876 ≠ 3468, but read otherwise equal.
        val s = Sheet()
        s.line("68*51", "3468", 100f)
        val a = s.answers(mapOf("68*51" to listOf("68*57", "68*51")))
        assertTrue(a.none { it.mismatch })
    }

    @Test
    fun valuesWithUnitsArePutIn() {
        Parser.units = true
        try {
            val s = Sheet()
            s.line("F", "10H", 60f)
            s.line("m", "2kg", 110f)
            s.line("F/m", null, 160f)
            val a = s.answers().filter { !it.missing && it.y > 140f }.single()
            assertEquals("5 м/с²", text(a))
        } finally {
            Parser.units = false
        }
    }

    @Test
    fun tinyUnevenEqualsInAColumnAreFound() {
        // The owner's "Дано" written small (as on his page): R_p = 1, R_c = 5, γ_c = 1, the "="
        // of pen taps 2–7 px, one line shorter, farther apart than long.
        val s = Sheet()
        fun flat(x: Float, y: Float, w: Float) = s.add(null, listOf(x, x + w / 2, x + w), listOf(y, y + 0.2f, y + 0.1f))
        flat(744f, 60.3f, 5.9f); flat(745f, 63.9f, 4.8f)
        flat(746f, 83.4f, 2.85f); flat(745f, 87.1f, 6.55f)
        flat(747f, 107.8f, 2.2f); flat(747f, 112.6f, 2.85f)
        assertEquals(3, MathPage.findEquals(s.strokes).size)
        // Two dots one over the other (a colon, a ratio) are not an "=".
        val c = Sheet()
        c.add(null, listOf(300f, 301.5f, 302.5f), listOf(100f, 101f, 102f))
        c.add(null, listOf(300f, 301.5f, 302.5f), listOf(106f, 107f, 108f))
        assertEquals(0, MathPage.findEquals(c.strokes).size)
    }
}
