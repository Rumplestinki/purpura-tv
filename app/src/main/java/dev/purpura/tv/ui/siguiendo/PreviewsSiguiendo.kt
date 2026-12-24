package dev.purpura.tv.ui.siguiendo

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.purpura.tv.datos.helix.VideoDeCanal
import dev.purpura.tv.datos.helix.Vod
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.datos.seguidos.CategoriaSeguida
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.datos.seguidos.VideoSeguido
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import java.time.Instant

private val AHORA_MUESTRA: Instant = Instant.parse("2026-12-22T12:00:00Z")

private fun directoMuestra(n: Int) = Directo(
    login = "canal$n",
    nombreVisible = "Canal $n",
    titulo = "Directo número $n con un título bastante largo",
    categoria = if (n % 2 == 0) "Just Chatting" else "Elden Ring",
    espectadores = 1_000 * n + n,
    idCanal = n.toString(),
    idCategoria = (n % 2).toString(),
)

private fun videoMuestra(n: Int) = VideoSeguido(
    video = VideoDeCanal(
        vod = Vod(
            id = "v$n",
            titulo = "Video número $n",
            miniaturaUrl = null,
            duracion = "1:23:45",
            fecha = AHORA_MUESTRA.minusSeconds(3_600L * n).toString(),
            vistas = 1_234 * n,
        ),
        idCanal = n.toString(),
        loginCanal = "canal$n",
        nombreCanal = "Canal $n",
        creadoEn = AHORA_MUESTRA.minusSeconds(3_600L * n),
    ),
    avatarUrl = null,
    esPartner = n % 2 == 0,
)

private fun categoriaMuestra(n: Int) = CategoriaSeguida(
    idCategoria = n.toString(),
    nombre = "Categoría número $n",
    caratulaUrl = null,
    canales = n,
    espectadores = 100 * n,
)

private fun progresoMuestra(n: Int) = ProgresoVod(
    idVod = "p$n",
    titulo = "Un video a medias $n",
    canal = "Canal $n",
    miniaturaUrl = null,
    posicionMs = 20 * 60_000L * n,
    duracionMs = 120 * 60_000L,
    actualizadoEn = 0L,
)

private fun <T> lista(elementos: List<T>, hayMas: Boolean = false) =
    EstadoSeguidos.Lista(elementos = elementos, hayMas = hayMas)

private fun datosCompletos(
    enVivo: Int = 12,
    canales: Int = 30,
) = DatosSiguiendo(
    enVivo = List(enVivo) { directoMuestra(it + 1) },
    progresos = List(3) { progresoMuestra(it + 1) },
    canales = lista(
        List(canales) { n ->
            muestraCanal(n + 1, "Canal ${n + 1}", enVivo = n < enVivo, espectadores = if (n < enVivo) 1_000 * (n + 1) else 0)
        },
    ),
    videos = lista(List(24) { videoMuestra(it + 1) }, hayMas = true),
    proximos = lista(muestrasProximos(AHORA_MUESTRA)),
    categorias = lista(List(14) { categoriaMuestra(it + 1) }),
)

private fun datosVacios() = DatosSiguiendo(
    enVivo = emptyList(),
    progresos = emptyList(),
    canales = lista(List(5) { muestraCanal(it + 1, "Canal ${it + 1}", enVivo = false, espectadores = 0) }),
    videos = EstadoSeguidos.Vacio,
    proximos = EstadoSeguidos.Vacio,
    categorias = EstadoSeguidos.Vacio,
)

@Composable
private fun Vista(pestana: PestanaSiguiendo, datos: DatosSiguiendo) {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PantallaSiguiendoContenido(
                directos = EstadoSiguiendo.Listo(enVivo = datos.enVivo, recomendados = emptyList()),
                datos = datos,
                pestana = pestana,
                onCambiarPestana = {},
                acciones = AccionesSiguiendo(onMantenerDirecto = {}),
            )
        }
    }
}

private const val ANCHO = 1280
private const val ALTO = 720

@Preview(name = "Resumen", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewResumen() = Vista(PestanaSiguiendo.RESUMEN, datosCompletos())

@Preview(name = "En vivo", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewEnVivo() = Vista(PestanaSiguiendo.EN_VIVO, datosCompletos())

@Preview(name = "Videos", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewVideos() = Vista(PestanaSiguiendo.VIDEOS, datosCompletos())

@Preview(name = "Categorías", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewCategorias() = Vista(PestanaSiguiendo.CATEGORIAS, datosCompletos())

@Preview(name = "Canales", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewCanales() = Vista(PestanaSiguiendo.CANALES, datosCompletos())

@Preview(name = "Resumen sin nadie en vivo", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewResumenSinNadieEnVivo() = Vista(
    PestanaSiguiendo.RESUMEN,
    datosCompletos(enVivo = 0).let {
        DatosSiguiendo(it.enVivo, it.progresos, it.canales, it.videos, EstadoSeguidos.Vacio, EstadoSeguidos.Vacio)
    },
)

@Preview(name = "Vacío: En vivo", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewVacioEnVivo() = Vista(PestanaSiguiendo.EN_VIVO, datosVacios())

@Preview(name = "Vacío: Videos", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewVacioVideos() = Vista(PestanaSiguiendo.VIDEOS, datosVacios())

@Preview(name = "Vacío: Categorías", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewVacioCategorias() = Vista(PestanaSiguiendo.CATEGORIAS, datosVacios())

@Preview(name = "Vacío: Resumen", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewVacioResumen() = Vista(PestanaSiguiendo.RESUMEN, datosVacios())

@Preview(name = "No sigues a nadie", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewNoSiguesANadie() = Vista(
    PestanaSiguiendo.RESUMEN,
    datosVacios().let {
        DatosSiguiendo(it.enVivo, it.progresos, EstadoSeguidos.Vacio, it.videos, it.proximos, it.categorias)
    },
)

@Preview(name = "Cargando: Videos", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewCargandoVideos() = Vista(
    PestanaSiguiendo.VIDEOS,
    datosCompletos().let {
        DatosSiguiendo(it.enVivo, it.progresos, it.canales, EstadoSeguidos.Cargando, it.proximos, it.categorias)
    },
)

@Preview(name = "Cargando: Canales", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewCargandoCanales() = Vista(
    PestanaSiguiendo.CANALES,
    datosCompletos().let {
        DatosSiguiendo(it.enVivo, it.progresos, EstadoSeguidos.Cargando, it.videos, it.proximos, it.categorias)
    },
)

@Preview(name = "Error: Videos", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewErrorVideos() = Vista(
    PestanaSiguiendo.VIDEOS,
    datosCompletos().let {
        DatosSiguiendo(
            it.enVivo, it.progresos, it.canales,
            EstadoSeguidos.Error("No se pudieron cargar los videos. Inténtalo de nuevo."), it.proximos, it.categorias,
        )
    },
)

@Preview(name = "Sesión caducada: Videos", showBackground = true, backgroundColor = 0xFF000000, widthDp = ANCHO, heightDp = ALTO)
@Composable
private fun PreviewSesionCaducadaVideos() = Vista(
    PestanaSiguiendo.VIDEOS,
    datosCompletos().let {
        DatosSiguiendo(it.enVivo, it.progresos, it.canales, EstadoSeguidos.SinSesion, it.proximos, it.categorias)
    },
)
