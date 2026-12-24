package dev.purpura.tv.datos.seguidos

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoriasSeguidasTest {

    @Test
    fun agrupaPorCategoriaYOrdenaDeMasAMenosCanales() = runTest {
        val directos = listOf(
            directo("a", 100, "Just Chatting", "1"),
            directo("b", 50, "Valorant", "2"),
            directo("c", 30, "Just Chatting", "1"),
            directo("d", 5_000, "Valorant", "2"),
            directo("e", 10, "Minecraft", "3"),
            directo("f", 7, "Just Chatting", "1"),
        )
        var idsPedidos: List<String>? = null

        val categorias = categoriasEnVivoSeguidas(directos) { ids ->
            idsPedidos = ids
            mapOf("1" to "chat.jpg", "2" to "val.jpg")
        }

        assertEquals(listOf("Just Chatting", "Valorant", "Minecraft"), categorias.map { it.nombre })
        assertEquals(listOf(3, 2, 1), categorias.map { it.canales })
        assertEquals(listOf(137, 5_050, 10), categorias.map { it.espectadores })
        assertEquals(listOf("chat.jpg", "val.jpg", null), categorias.map { it.caratulaUrl })
        assertEquals(setOf("1", "2", "3"), idsPedidos?.toSet())
    }

    @Test
    fun empateEnCanalesSeDesempataPorEspectadores() = runTest {
        val categorias = categoriasEnVivoSeguidas(
            listOf(
                directo("a", 10, "Poca", "1"),
                directo("b", 900, "Mucha", "2"),
            ),
        ) { emptyMap() }

        assertEquals(listOf("Mucha", "Poca"), categorias.map { it.nombre })
    }

    @Test
    fun losDirectosSinCategoriaNoCuentan() = runTest {
        var preguntada = false
        val categorias = categoriasEnVivoSeguidas(
            listOf(directo("a", 10, categoria = ""), directo("b", 20, categoria = "  ")),
        ) {
            preguntada = true
            emptyMap()
        }

        assertEquals(emptyList<CategoriaSeguida>(), categorias)
        assertEquals(false, preguntada)
    }

    @Test
    fun sinIdDeCategoriaSeAgrupaPorNombreYNoSePideCaratula() = runTest {
        var preguntada = false
        val categorias = categoriasEnVivoSeguidas(
            listOf(
                directo("a", 10, "Música", idCategoria = null),
                directo("b", 20, "musica", idCategoria = null),
            ),
        ) {
            preguntada = true
            emptyMap()
        }

        assertEquals(1, categorias.size)
        assertEquals(2, categorias.single().canales)
        assertNull(categorias.single().caratulaUrl)
        assertEquals(false, preguntada)
    }

    @Test
    fun siLaCaratulaFallaLasCategoriasSalenSinCaratula() = runTest {
        val categorias = categoriasEnVivoSeguidas(listOf(directo("a", 10, "Minecraft", "3"))) {
            error("sin red")
        }

        assertEquals(1, categorias.size)
        assertNull(categorias.single().caratulaUrl)
    }

    @Test
    fun unCanalRepetidoCuentaUnaSolaVez() = runTest {
        val categorias = categoriasEnVivoSeguidas(
            listOf(directo("a", 10, "Minecraft", "3"), directo("A", 10, "Minecraft", "3")),
        ) { emptyMap() }

        assertEquals(1, categorias.single().canales)
        assertEquals(10, categorias.single().espectadores)
    }
}
