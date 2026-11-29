package dev.inknotes.data

import kotlin.math.abs

/**
 * The starting colours of light and dark paper, place by place: the dark paper's first pen is
 * the light paper's first, made light enough to read on it. A page written on one paper and
 * put out on the other (export, print) takes the same place in the other palette for these
 * colours only; a colour the writer added stays as it is (decision 6: colours are never
 * changed to suit a paper, except this agreed swap of the starting ones).
 */
object BasePalette {
    val PEN_LIGHT = listOf(0xFF1A1A1A, 0xFF1E5BD8, 0xFFD32F2F, 0xFF2E7D32).map { it.toInt() }
    val PEN_DARK = listOf(0xFFF5F5F5, 0xFF64B5F6, 0xFFEF5350, 0xFF81C784).map { it.toInt() }
    val FILL_LIGHT = PEN_LIGHT + listOf(0xFFF9A825, 0xFF7B1FA2).map { it.toInt() }
    val FILL_DARK = PEN_DARK + listOf(0xFFFFD54F, 0xFFBA68C8).map { it.toInt() }

    /** How far apart two colours may be per channel and still be the same swatch. */
    const val TOLERANCE = 10

    fun same(a: Int, b: Int): Boolean =
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) <= TOLERANCE &&
            abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) <= TOLERANCE &&
            abs((a and 0xFF) - (b and 0xFF)) <= TOLERANCE

    /**
     * [color] for paper [dark]: a starting colour of the other paper becomes the one in its
     * place on this one (its transparency kept); any other colour is returned as it is.
     */
    fun forPaper(color: Int, dark: Boolean): Int {
        val (from, to) = if (dark) FILL_LIGHT to FILL_DARK else FILL_DARK to FILL_LIGHT
        val i = from.indexOfFirst { same(it, color) }
        if (i < 0) return color
        return (color and 0xFF000000.toInt()) or (to[i] and 0x00FFFFFF)
    }
}
