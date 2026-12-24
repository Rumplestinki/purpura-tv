package dev.purpura.tv.ui.categoria

import dev.purpura.tv.datos.helix.Categoria
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatosCategoriaIntentTest {

    @Test
    fun laCategoriaLlegaIgualQueSalio() {
        val conCaratula = Categoria("509658", "Just Chatting", "https://img.example/1.jpg")
        val sinCaratula = Categoria("26936", "Música", null)

        listOf(conCaratula, sinCaratula).forEach { categoria ->
            assertEquals(categoria, categoriaDeExtras(extrasDeCategoria(categoria)::get))
        }
    }

    @Test
    fun sinIdNoHayCategoria() {
        assertNull(categoriaDeExtras { null })
        assertNull(categoriaDeExtras(mapOf(EXTRA_ID_CATEGORIA to "  ", EXTRA_NOMBRE_CATEGORIA to "Música")::get))
    }

    @Test
    fun conSoloElIdSePuedeAbrir() {
        assertEquals(
            Categoria("1", "", null),
            categoriaDeExtras(mapOf(EXTRA_ID_CATEGORIA to " 1 ", EXTRA_CARATULA_CATEGORIA to "")::get),
        )
    }
}
