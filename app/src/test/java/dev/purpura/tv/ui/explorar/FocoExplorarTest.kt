package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.helix.Categoria
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocoExplorarTest {

    @Test
    fun devuelveLaCategoriaAbiertaYSuIndiceSiSigueEnLaLista() {
        val categorias = (1..24).map { n ->
            categoria(id = n.toString(), nombre = "Categoría $n")
        }

        assertEquals(
            DestinoFocoCategoria(id = "2", indice = 1),
            resolverDestinoFocoCategoria(categorias = categorias, idCategoriaObjetivo = "2"),
        )
        assertEquals(
            DestinoFocoCategoria(id = "19", indice = 18),
            resolverDestinoFocoCategoria(categorias = categorias, idCategoriaObjetivo = "19"),
        )
    }

    @Test
    fun siLaCategoriaYaNoEstaEnLaListaVuelveALaPrimera() {
        val categorias = listOf(
            categoria("1", "Just Chatting"),
            categoria("2", "League of Legends"),
            categoria("3", "VALORANT"),
        )

        assertEquals(
            DestinoFocoCategoria(id = "1", indice = 0),
            resolverDestinoFocoCategoria(categorias = categorias, idCategoriaObjetivo = "999"),
        )
        assertEquals(
            DestinoFocoCategoria(id = "1", indice = 0),
            resolverDestinoFocoCategoria(categorias = categorias, idCategoriaObjetivo = null),
        )
    }

    @Test
    fun devuelveNullSiLaListaDeCategoriasEstaVacia() {
        assertNull(resolverDestinoFocoCategoria(categorias = emptyList(), idCategoriaObjetivo = "2"))
        assertNull(resolverDestinoFocoCategoria(categorias = emptyList(), idCategoriaObjetivo = null))
    }

    private fun categoria(id: String, nombre: String) = Categoria(
        id = id,
        nombre = nombre,
        caratulaUrl = "https://img.example/$id.jpg",
    )
}
