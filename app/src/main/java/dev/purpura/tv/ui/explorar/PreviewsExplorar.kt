package dev.purpura.tv.ui.explorar

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.catalogo.IdiomaDirecto
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.theme.PurpuraTvTheme

private const val ANCHO_TV = 1200
private const val ALTO_TV = 675
private const val NEGRO = 0xFF000000

private val Etiquetas = listOf("Acción", "Aventura", "IRL", "RPG", "Shooter").map { EtiquetaCatalogo(it, it) }

private val Categorias = List(14) {
    CategoriaCatalogo(
        id = it.toString(),
        nombre = if (it % 3 == 0) "Una categoría con el nombre muy largo" else "Categoría $it",
        caratulaUrl = null,
        espectadores = 348_734 / (it + 1),
        etiquetas = Etiquetas.drop(it % 4).take(2),
        esNueva = it == 4,
    )
}

private val Directos = List(10) {
    Directo(
        login = "canal$it",
        nombreVisible = "Canal $it",
        titulo = "Título del directo número $it",
        categoria = "Charlando",
        espectadores = 14_329 / (it + 1),
        etiquetas = listOf("Español", "Drops"),
    )
}

@Composable
private fun Vista(datos: DatosExplorar, panel: BotonFiltro? = null) {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PantallaExplorar(datos = datos, acciones = AccionesExplorar(), panelInicial = panel)
        }
    }
}

@Preview(name = "Categorías", backgroundColor = NEGRO, showBackground = true, widthDp = ANCHO_TV, heightDp = ALTO_TV)
@Composable
private fun PreviewCategorias() = Vista(DatosExplorar(categorias = EstadoLista.Listo(Categorias)))

@Preview(name = "Canales", backgroundColor = NEGRO, showBackground = true, widthDp = ANCHO_TV, heightDp = ALTO_TV)
@Composable
private fun PreviewCanales() = Vista(
    DatosExplorar(
        pestana = PestanaExplorar.CANALES,
        canales = EstadoLista.Listo(Directos),
        eleccionCanales = EleccionCanales(idioma = IdiomaDirecto.ESPANOL),
    ),
)

@Preview(name = "Panel", backgroundColor = NEGRO, showBackground = true, widthDp = ANCHO_TV, heightDp = ALTO_TV)
@Composable
private fun PreviewPanelEtiquetas() = Vista(
    datos = DatosExplorar(
        categorias = EstadoLista.Listo(Categorias),
        eleccionCategorias = EleccionCategorias(etiquetas = Etiquetas.take(3)),
        etiquetas = Etiquetas,
    ),
    panel = BotonFiltro.ETIQUETAS,
)

@Preview(name = "Sin resultados", backgroundColor = NEGRO, showBackground = true, widthDp = ANCHO_TV, heightDp = ALTO_TV)
@Composable
private fun PreviewSinResultados() = Vista(
    DatosExplorar(
        categorias = EstadoLista.Listo(emptyList()),
        eleccionCategorias = EleccionCategorias(etiquetas = Etiquetas.take(2)),
    ),
)

@Preview(name = "Web caída", backgroundColor = NEGRO, showBackground = true, widthDp = ANCHO_TV, heightDp = ALTO_TV)
@Composable
private fun PreviewSinFiltros() = Vista(
    DatosExplorar(
        categorias = EstadoLista.Listo(Categorias.map { it.copy(espectadores = null, etiquetas = emptyList()) }),
        filtrosCategorias = FiltrosDisponibles.NINGUNO,
        webDisponible = false,
    ),
)

@Preview(name = "Categoría", backgroundColor = NEGRO, showBackground = true, widthDp = ANCHO_TV, heightDp = ALTO_TV)
@Composable
private fun PreviewCategoriaAbierta() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PantallaCategoria(
                categoria = Categorias.first(),
                estado = EstadoLista.Listo(Directos),
                eleccion = EleccionCanales(),
                disponibles = FiltrosDisponibles.TODOS,
                acciones = AccionesExplorar(onMantenerDirecto = {}),
            )
        }
    }
}
