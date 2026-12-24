package dev.purpura.tv.ui.inicio

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.portada.EstadoPortada
import dev.purpura.tv.datos.portada.FalloPortada
import dev.purpura.tv.datos.portada.FilaPortada
import dev.purpura.tv.datos.portada.MotivoFila
import dev.purpura.tv.datos.portada.Portada
import dev.purpura.tv.datos.progreso.ProgresoVod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnaInicioTest {

    private val conectado = EstadoSesion.Conectado(login = "usuario", userId = "1")
    private val error = EstadoPortada.Error(FalloPortada.SIN_RESPUESTA)
    private val videos = listOf(ProgresoVod("v1", "Video", "Canal", null, 1, 2, 0))

    private fun directo(login: String) = Directo(login, login, "Título", "Juego", 10)
    private fun deDirectos(motivo: MotivoFila, vararg logins: String) =
        FilaPortada.DeDirectos(motivo, logins.map(::directo))

    private val primeras = listOf(
        FilaPortada.DeCategorias(MotivoFila.CategoriasParaTi, listOf(Categoria("9", "Juego", null))),
        deDirectos(MotivoFila.PodrianGustarte, "a", "b"),
    )
    private val portada = Portada(destacados = listOf(directo("d1"), directo("d2")), filas = primeras)

    private fun columna(estado: EstadoPortada, sesion: EstadoSesion? = conectado, progresos: List<ProgresoVod> = videos) =
        construirColumna(progresos, estado, resolverFasePortada(estado, sesion))

    private fun pantalla(estado: EstadoPortada, sesion: EstadoSesion?, progresos: List<ProgresoVod> = emptyList()) =
        resolverEstadoPantallaInicio(
            filas = filasDeFoco(columna(estado, sesion, progresos)),
            fase = resolverFasePortada(estado, sesion),
        )

    private fun claves(columna: List<ElementoInicio>) = columna.map { it.clave }

    @Test
    fun `al llegar por partes nada de lo que se ve cambia de sitio`() {
        val cargando = columna(EstadoPortada.Cargando)
        val primera = columna(EstadoPortada.Lista(portada, faltanFilas = true))
        val completa = columna(
            EstadoPortada.Lista(
                portada.copy(filas = primeras + deDirectos(MotivoFila.EnTendencia, "c")),
                faltanFilas = false,
            ),
        )

        assertEquals(
            listOf(FILA_DESTACADOS, FILA_CONTINUAR_VIENDO, "esqueleto-0", "esqueleto-1"),
            claves(cargando),
        )
        assertEquals(
            listOf(FILA_DESTACADOS, FILA_CONTINUAR_VIENDO, "categorias", "podrian-gustarte", "esqueleto-0"),
            claves(primera),
        )
        assertEquals(claves(primera).dropLast(1) + "tendencia", claves(completa))
    }

    @Test
    fun `el carrusel es un solo elemento y su hueco tambien recibe el foco`() {
        assertEquals(
            listOf(
                FilaFoco(FILA_DESTACADOS, listOf(FILA_DESTACADOS)),
                FilaFoco(FILA_CONTINUAR_VIENDO, listOf("v1")),
            ),
            filasDeFoco(columna(EstadoPortada.Cargando)).filas,
        )
        assertEquals(
            listOf(
                FilaFoco(FILA_DESTACADOS, listOf(FILA_DESTACADOS)),
                FilaFoco(FILA_CONTINUAR_VIENDO, listOf("v1")),
                FilaFoco("categorias", listOf("9")),
                FilaFoco("podrian-gustarte", listOf("a", "b")),
            ),
            filasDeFoco(columna(EstadoPortada.Lista(portada, faltanFilas = true))).filas,
        )
    }

    @Test
    fun `la ayuda sale solo en la primera fila de directos`() {
        val lista = portada.copy(filas = primeras + deDirectos(MotivoFila.EnTendencia, "c"))
        val conAyuda = columna(EstadoPortada.Lista(lista, faltanFilas = false))
            .filterIsInstance<ElementoInicio.DePortada>()
            .filter { it.conAyuda }
        assertEquals(listOf("podrian-gustarte"), claves(conAyuda))
    }

    @Test
    fun `si la portada falla con videos a medias se ven y debajo Reintentar`() {
        assertEquals(listOf(FILA_CONTINUAR_VIENDO, FILA_REINTENTAR), claves(columna(error)))
        assertEquals(EstadoPantallaInicio.CONTENIDO, pantalla(error, conectado, videos))
        assertEquals(
            listOf(FILA_CONTINUAR_VIENDO, FILA_REINTENTAR),
            claves(columna(EstadoPortada.Cargando, EstadoSesion.SinConexion)),
        )
    }

    @Test
    fun `si la portada falla sin videos a medias muestra el error`() {
        assertTrue(columna(error, progresos = emptyList()).isEmpty())
        assertEquals(EstadoPantallaInicio.ERROR, pantalla(error, conectado))
    }

    @Test
    fun `restaurando sesion sin contenido muestra carga y no bienvenida`() {
        listOf(EstadoPortada.Cargando, EstadoPortada.SinSesion).forEach {
            assertEquals(EstadoPantallaInicio.CONTENIDO, pantalla(it, EstadoSesion.Restaurando))
        }
    }

    @Test
    fun `sin sesion y sin videos a medias muestra bienvenida`() {
        val cerradas = listOf(
            EstadoSesion.SinSesion(),
            EstadoSesion.PidiendoCodigo,
            EstadoSesion.EsperandoAprobacion("ABCD-1234", "https://www.twitch.tv/activate", 600),
            EstadoSesion.Error("Error de red"),
        )
        cerradas.forEach { sesion ->
            assertEquals(EstadoPantallaInicio.BIENVENIDA, pantalla(EstadoPortada.SinSesion, sesion))
            // Tampoco se enseña la portada de la cuenta que se acaba de cerrar.
            assertEquals(
                EstadoPantallaInicio.BIENVENIDA,
                pantalla(EstadoPortada.Lista(portada, faltanFilas = false), sesion),
            )
        }
        assertEquals(EstadoPantallaInicio.BIENVENIDA, pantalla(EstadoPortada.SesionCaducada, conectado))
    }

    @Test
    fun `sin sesion con videos a medias se ven solo ellos`() {
        val sinSesion = columna(EstadoPortada.SinSesion, EstadoSesion.SinSesion())
        assertEquals(listOf(FILA_CONTINUAR_VIENDO), claves(sinSesion))
    }

    @Test
    fun `recien iniciada la sesion se ve la carga y no la bienvenida`() {
        assertEquals(EstadoPantallaInicio.CONTENIDO, pantalla(EstadoPortada.SinSesion, conectado))
    }

    @Test
    fun `sin conexion muestra reintento salvo que ya hubiera portada`() {
        listOf(EstadoPortada.Cargando, EstadoPortada.SinSesion, error).forEach {
            assertEquals(EstadoPantallaInicio.SIN_CONEXION, pantalla(it, EstadoSesion.SinConexion))
        }
        val lista = EstadoPortada.Lista(portada, faltanFilas = false)
        assertEquals(EstadoPantallaInicio.CONTENIDO, pantalla(lista, EstadoSesion.SinConexion))
    }

    @Test
    fun `una portada sin nada muestra el estado vacio`() {
        val vacia = EstadoPortada.Lista(Portada(), faltanFilas = false)
        assertEquals(EstadoPantallaInicio.VACIO_CON_SESION, pantalla(vacia, conectado))
        assertEquals(EstadoPantallaInicio.CONTENIDO, pantalla(vacia.copy(faltanFilas = true), conectado))
    }
}
