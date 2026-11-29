package dev.inknotes.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BasePaletteTest {
    @Test
    fun onlyTheStartingColoursTakeTheirPlaceOnTheOtherPaper() {
        // The dark paper's white pen comes out black on light paper; its red, red.
        assertEquals(0xFF1A1A1A.toInt(), BasePalette.forPaper(0xFFF5F5F5.toInt(), dark = false))
        assertEquals(0xFFD32F2F.toInt(), BasePalette.forPaper(0xFFEF5350.toInt(), dark = false))
        assertEquals(0xFF7B1FA2.toInt(), BasePalette.forPaper(0xFFBA68C8.toInt(), dark = false))
        // And the other way.
        assertEquals(0xFFF5F5F5.toInt(), BasePalette.forPaper(0xFF1A1A1A.toInt(), dark = true))
        // Already of this paper, or the writer's own: as it is.
        assertEquals(0xFF1E5BD8.toInt(), BasePalette.forPaper(0xFF1E5BD8.toInt(), dark = false))
        assertEquals(0xFF123456.toInt(), BasePalette.forPaper(0xFF123456.toInt(), dark = false))
        assertEquals(0xFFFFEEDD.toInt(), BasePalette.forPaper(0xFFFFEEDD.toInt(), dark = true))
        // Transparency kept (a fill drawn translucent).
        assertEquals(0x801A1A1A.toInt(), BasePalette.forPaper(0x80F5F5F5.toInt(), dark = false))
    }

    @Test
    fun theTwoPalettesGoPlaceByPlace() {
        assertEquals(BasePalette.PEN_LIGHT.size, BasePalette.PEN_DARK.size)
        assertEquals(BasePalette.FILL_LIGHT.size, BasePalette.FILL_DARK.size)
        for (i in BasePalette.FILL_LIGHT.indices) {
            assertEquals(BasePalette.FILL_LIGHT[i], BasePalette.forPaper(BasePalette.FILL_DARK[i], dark = false))
            assertEquals(BasePalette.FILL_DARK[i], BasePalette.forPaper(BasePalette.FILL_LIGHT[i], dark = true))
        }
    }
}
