package dev.purpura.tv.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ColoresTest {

    @Test
    fun fondoEsNegroPuro() {
        assertEquals(Color(0xFF000000), FondoOled)
        assertEquals(Color(0xFF000000), PurpuraColorScheme.background)
    }

    @Test
    fun acentoEsVioletaPurpura() {
        assertEquals(Color(0xFF9146FF), AcentoPurpura)
        assertEquals(Color(0xFF9146FF), PurpuraColorScheme.primary)
    }
}
