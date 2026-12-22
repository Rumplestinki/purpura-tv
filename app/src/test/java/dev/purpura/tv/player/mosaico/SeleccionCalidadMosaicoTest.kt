package dev.purpura.tv.player.mosaico

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import org.junit.Assert.assertTrue
import org.junit.Test

class SeleccionCalidadMosaicoTest {

    @OptIn(UnstableApi::class)
    @Test
    fun minimoParaSubirCabeEnElBuferDelMosaico() {
        assertTrue(MosaicoActivity.MIN_BUFFER_SUBIR_CALIDAD_MS >= MosaicoActivity.BUFFER_MIN_MS)
        assertTrue(MosaicoActivity.MIN_BUFFER_SUBIR_CALIDAD_MS < MosaicoActivity.BUFFER_MAX_MS)
        assertTrue(
            MosaicoActivity.MIN_BUFFER_SUBIR_CALIDAD_MS <
                AdaptiveTrackSelection.DEFAULT_MIN_DURATION_FOR_QUALITY_INCREASE_MS,
        )
    }
}
