package dev.purpura.tv.ui.inicio

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.portada.ClipPortada
import dev.purpura.tv.datos.portada.EstadoPortada
import dev.purpura.tv.datos.portada.FalloPortada
import dev.purpura.tv.datos.portada.FilaPortada
import dev.purpura.tv.datos.portada.MotivoFila
import dev.purpura.tv.datos.portada.Portada
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.theme.PurpuraTvTheme

private fun directosDeMuestra(prefijo: String) = List(6) { i ->
    Directo(
        login = "$prefijo-$i",
        nombreVisible = if (i == 1) "布団ちゃんと申します" else "Canal $prefijo $i",
        titulo = "Un título bastante largo que en el carrusel ocupa dos líneas y en la fila se corta",
        categoria = "Minecraft",
        espectadores = 14_329 / (i + 1),
        etiquetas = listOf("Español", "Aventura", "México"),
        esPartner = i % 2 == 0,
    )
}

private val ProgresosDeMuestra = List(3) { i ->
    ProgresoVod(
        idVod = "vod-$i",
        titulo = "Un video a medias $i",
        canal = "Canal $i",
        posicionMs = 1_800_000L,
        duracionMs = 7_200_000L,
        actualizadoEn = 0L,
    )
}

private val PortadaDeMuestra = Portada(
    destacados = directosDeMuestra("destacado"),
    filas = listOf(
        FilaPortada.DeDirectos(MotivoFila.PodrianGustarte, directosDeMuestra("a")),
        FilaPortada.DeCategorias(
            MotivoFila.CategoriasParaTi,
            List(8) { Categoria("$it", "Categoría $it", caratulaUrl = null) },
        ),
        FilaPortada.DeDirectos(
            MotivoFila.DeCategoria(Categoria("1", "Minecraft", caratulaUrl = null)),
            directosDeMuestra("b"),
        ),
        FilaPortada.DeClips(
            MotivoFila.ClipsPopulares,
            List(5) { i ->
                ClipPortada(
                    clip = Clip("$i", "Clip $i", null, 30, 2_543, "alguien", "2026-12-23T10:00:00Z"),
                    idCanal = "$i",
                    loginCanal = "canal$i",
                    nombreCanal = "Canal $i",
                    avatarUrl = null,
                    esPartner = true,
                )
            },
        ),
    ),
)

@Composable
private fun MuestraInicio(portada: EstadoPortada, progresos: List<ProgresoVod> = emptyList()) {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PantallaInicio(
                progresos = progresos,
                portada = portada,
                sesion = EstadoSesion.Conectado(login = "usuario", userId = "1"),
                acciones = AccionesInicio(),
                onQuitarVod = {},
                onReintentar = {},
            )
        }
    }
}

@Preview(name = "Inicio completo (alto)", widthDp = 960, heightDp = 1700, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun PreviewInicioCompleto() {
    MuestraInicio(EstadoPortada.Lista(PortadaDeMuestra, faltanFilas = false), ProgresosDeMuestra)
}

@Preview(name = "Inicio 1080p", widthDp = 960, heightDp = 540, showBackground = true, backgroundColor = 0xFF000000)
@Preview(name = "Inicio Compacto", widthDp = 1200, heightDp = 675, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun PreviewInicio() {
    MuestraInicio(EstadoPortada.Lista(PortadaDeMuestra, faltanFilas = true))
}

@Preview(name = "Inicio cargando", widthDp = 960, heightDp = 540, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun PreviewInicioCargando() {
    MuestraInicio(EstadoPortada.Cargando)
}

@Preview(name = "Inicio con Reintentar", widthDp = 960, heightDp = 540, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun PreviewInicioReintentar() {
    MuestraInicio(EstadoPortada.Error(FalloPortada.SIN_RESPUESTA), ProgresosDeMuestra)
}
