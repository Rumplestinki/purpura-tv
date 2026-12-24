package dev.purpura.tv.ui.siguiendo

import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasSiguiendoTest {

    @Test
    fun resumenSinNadieNoTieneFilas() {
        assertEquals(emptyList<FilaResumen>(), filasDelResumen(ConteoResumen()))
    }

    @Test
    fun resumenSoloMuestraLasFilasConContenidoYEnSuOrden() {
        val filas = filasDelResumen(
            ConteoResumen(enVivo = 2, videos = 5, proximos = 1, categorias = 3),
        )

        assertEquals(
            listOf(FilaResumen.EN_VIVO, FilaResumen.VIDEOS, FilaResumen.PROXIMOS, FilaResumen.CATEGORIAS),
            filas,
        )
    }

    @Test
    fun resumenConTodoSigueElOrdenDeLaSpec() {
        val filas = filasDelResumen(ConteoResumen(1, 1, 1, 1, 1))

        assertEquals(
            listOf(
                FilaResumen.EN_VIVO,
                FilaResumen.CONTINUAR_VIENDO,
                FilaResumen.VIDEOS,
                FilaResumen.PROXIMOS,
                FilaResumen.CATEGORIAS,
            ),
            filas,
        )
    }

    @Test
    fun mostrarTodoSoloSaleSiLaPestanaTieneMasQueLaFila() {
        assertNull(destinoMostrarTodo(FilaResumen.EN_VIVO, total = MAXIMO_POR_FILA_RESUMEN))
        assertEquals(
            PestanaSiguiendo.EN_VIVO,
            destinoMostrarTodo(FilaResumen.EN_VIVO, total = MAXIMO_POR_FILA_RESUMEN + 1),
        )
        assertEquals(
            PestanaSiguiendo.CATEGORIAS,
            destinoMostrarTodo(FilaResumen.CATEGORIAS, total = 30),
        )
    }

    @Test
    fun mostrarTodoDeVideosTambienSaleSiQuedanPorPedir() {
        assertEquals(PestanaSiguiendo.VIDEOS, destinoMostrarTodo(FilaResumen.VIDEOS, total = 4, hayMas = true))
        assertNull(destinoMostrarTodo(FilaResumen.VIDEOS, total = 4, hayMas = false))
    }

    @Test
    fun continuarViendoYProximosNuncaLlevanMostrarTodo() {
        assertNull(destinoMostrarTodo(FilaResumen.CONTINUAR_VIENDO, total = 100, hayMas = true))
        assertNull(destinoMostrarTodo(FilaResumen.PROXIMOS, total = 100, hayMas = true))
    }

    @Test
    fun atrasDesdeOtraPestanaVuelveAResumen() {
        PestanaSiguiendo.entries.filter { it != PestanaSiguiendo.RESUMEN }.forEach {
            assertEquals(PestanaSiguiendo.RESUMEN, pestanaAlPulsarAtras(it))
        }
    }

    @Test
    fun atrasDesdeResumenNoHaceNada() {
        assertNull(pestanaAlPulsarAtras(PestanaSiguiendo.RESUMEN))
    }

    @Test
    fun alPulsarOkEnUnaPestanaElFocoNoSeToca() {
        assertEquals(
            DestinoFocoPestana.NINGUNO,
            destinoFocoAlCambiarPestana(OrigenCambioPestana.OK_EN_PESTANA, focoEnMenu = false),
        )
    }

    @Test
    fun alVolverConAtrasElFocoVaALaPestana() {
        assertEquals(
            DestinoFocoPestana.PESTANA_ACTIVA,
            destinoFocoAlCambiarPestana(OrigenCambioPestana.ATRAS, focoEnMenu = false),
        )
    }

    @Test
    fun conElFocoEnElMenuNuncaSeMueve() {
        OrigenCambioPestana.entries.forEach {
            assertEquals(DestinoFocoPestana.NINGUNO, destinoFocoAlCambiarPestana(it, focoEnMenu = true))
        }
    }

    @Test
    fun abajoLlevaALaUltimaTarjetaSiSigueAhi() {
        val ultima = UltimaTarjeta("videos", "v2")
        val primera = UltimaTarjeta("en_vivo", "a")

        assertEquals(ultima, tarjetaAlBajar(ultima, primera) { true })
    }

    @Test
    fun abajoLlevaALaPrimeraSiLaUltimaYaNoEsta() {
        val ultima = UltimaTarjeta("videos", "v2")
        val primera = UltimaTarjeta("en_vivo", "a")

        assertEquals(primera, tarjetaAlBajar(ultima, primera) { it == primera })
        assertEquals(primera, tarjetaAlBajar(null, primera) { true })
    }

    @Test
    fun abajoSinNingunaTarjetaNoLlevaAParteAlguna() {
        assertNull(tarjetaAlBajar(null, null) { true })
        assertNull(tarjetaAlBajar(UltimaTarjeta("a", "b"), UltimaTarjeta("c", "d")) { false })
    }

    @Test
    fun unaListaQueNuncaSePidioSePide() {
        assertTrue(debeCargarLista(EstadoSeguidos.Cargando, cargadaEn = null, ahora = 0, enCurso = false))
    }

    @Test
    fun unaListaRecienteNoSeVuelveAPedir() {
        val lista = EstadoSeguidos.Lista(listOf(1), hayMas = true)

        assertFalse(
            debeCargarLista(lista, cargadaEn = 1_000, ahora = 1_000 + EDAD_MAXIMA_LISTA_MS - 1, enCurso = false),
        )
        assertFalse(debeCargarLista(EstadoSeguidos.Vacio, cargadaEn = 1_000, ahora = 2_000, enCurso = false))
    }

    @Test
    fun unaListaVejaSeVuelveAPedir() {
        val lista = EstadoSeguidos.Lista(listOf(1), hayMas = false)

        assertTrue(debeCargarLista(lista, cargadaEn = 1_000, ahora = 1_000 + EDAD_MAXIMA_LISTA_MS, enCurso = false))
    }

    @Test
    fun unErrorOUnaCuentaNuevaSePidenDeNuevoAunqueSeanRecientes() {
        assertTrue(debeCargarLista(EstadoSeguidos.Error("x"), cargadaEn = 1_000, ahora = 1_001, enCurso = false))
        assertTrue(debeCargarLista(EstadoSeguidos.SinSesion, cargadaEn = 1_000, ahora = 1_001, enCurso = false))
        // La cuenta cambió: el repositorio vació la lista y volvió a «cargando».
        assertTrue(debeCargarLista(EstadoSeguidos.Cargando, cargadaEn = 1_000, ahora = 1_001, enCurso = false))
    }

    @Test
    fun conUnaCargaEnCursoNoSePideOtra() {
        assertFalse(debeCargarLista(EstadoSeguidos.Error("x"), cargadaEn = null, ahora = 0, enCurso = true))
    }

    @Test
    fun okAbreElDirectoSiElCanalEstaEnVivo() {
        assertEquals(DestinoCanal.DIRECTO, destinoDeCanal(enVivo = true, pulsacionLarga = false))
    }

    @Test
    fun okAbreLaPaginaSiElCanalNoEstaEnVivo() {
        assertEquals(DestinoCanal.PAGINA_DEL_CANAL, destinoDeCanal(enVivo = false, pulsacionLarga = false))
    }

    @Test
    fun okMantenidoSiempreAbreLaPagina() {
        assertEquals(DestinoCanal.PAGINA_DEL_CANAL, destinoDeCanal(enVivo = true, pulsacionLarga = true))
        assertEquals(DestinoCanal.PAGINA_DEL_CANAL, destinoDeCanal(enVivo = false, pulsacionLarga = true))
    }

    @Test
    fun enVivoSeOrdenaPorEspectadoresYNombreSinRepetir() {
        val ordenados = ordenarEnVivoPorEspectadores(
            listOf(
                directo("b", "Beta", 10),
                directo("a", "Alfa", 10),
                directo("c", "Ceta", 500),
                directo("a", "Alfa", 10),
            ),
        )

        assertEquals(listOf("c", "a", "b"), ordenados.map { it.login })
    }

    @Test
    fun columnasQuedanEntreUnoYLasQueCaben() {
        // 1000 dp de ancho, miniaturas de 200 y 20 de separación: 4 caben (4*200 + 3*20 = 860), 5 no.
        assertEquals(4, columnasRejilla(1_000f, 200f, 20f))
        assertEquals(5, columnasRejilla(1_100f, 200f, 20f))
        assertEquals(1, columnasRejilla(100f, 200f, 20f))
        assertEquals(1, columnasRejilla(0f, 200f, 20f))
    }

    @Test
    fun cargarMasEmpiezaAlLlegarALaUltimaFila() {
        // 10 tarjetas en 4 columnas: la última fila empieza en el índice 6.
        assertFalse(debeCargarMas(indiceEnfocado = 5, total = 10, columnas = 4, hayMas = true, cargandoMas = false))
        assertTrue(debeCargarMas(indiceEnfocado = 6, total = 10, columnas = 4, hayMas = true, cargandoMas = false))
    }

    @Test
    fun cargarMasNoSePideSiNoHayMasOYaSeEstaPidiendo() {
        assertFalse(debeCargarMas(9, 10, 4, hayMas = false, cargandoMas = false))
        assertFalse(debeCargarMas(9, 10, 4, hayMas = true, cargandoMas = true))
        assertFalse(debeCargarMas(0, 0, 4, hayMas = true, cargandoMas = false))
    }

    @Test
    fun resumenConFilasSiempreEnsenaLasFilas() {
        val situacion = situacionResumen(
            ConteoResumen(enVivo = 1),
            canales = EstadoSeguidos.Cargando,
            videos = EstadoSeguidos.Error("x"),
            proximos = EstadoSeguidos.SinSesion,
        )

        assertEquals(SituacionResumen.FILAS, situacion)
    }

    @Test
    fun resumenSinFilasMientrasCargaEnsenaEsqueletos() {
        val situacion = situacionResumen(
            ConteoResumen(),
            canales = EstadoSeguidos.Lista(listOf(1), hayMas = false),
            videos = EstadoSeguidos.Cargando,
            proximos = EstadoSeguidos.Vacio,
        )

        assertEquals(SituacionResumen.CARGANDO, situacion)
    }

    @Test
    fun resumenSinFilasConUnErrorEnsenaElError() {
        val situacion = situacionResumen(
            ConteoResumen(),
            canales = EstadoSeguidos.Lista(listOf(1), hayMas = false),
            videos = EstadoSeguidos.Error("x"),
            proximos = EstadoSeguidos.Vacio,
        )

        assertEquals(SituacionResumen.ERROR, situacion)
    }

    @Test
    fun resumenSinFilasYSesionCaducadaPideIniciarSesion() {
        val situacion = situacionResumen(
            ConteoResumen(),
            canales = EstadoSeguidos.SinSesion,
            videos = EstadoSeguidos.Error("x"),
            proximos = EstadoSeguidos.Cargando,
        )

        assertEquals(SituacionResumen.SESION_CADUCADA, situacion)
    }

    @Test
    fun resumenSinFilasConTodoRespondidoDiceQueNoHayNada() {
        val situacion = situacionResumen(
            ConteoResumen(),
            canales = EstadoSeguidos.Lista(listOf(1), hayMas = false),
            videos = EstadoSeguidos.Vacio,
            proximos = EstadoSeguidos.Vacio,
        )

        assertEquals(SituacionResumen.VACIO, situacion)
    }

    @Test
    fun noSigueANadieSoloSiTwitchDiceCeroCanalesYNoHayDirectos() {
        assertTrue(noSigueANadie(EstadoSeguidos.Vacio, hayDirectos = false))
        assertFalse(noSigueANadie(EstadoSeguidos.Vacio, hayDirectos = true))
        assertFalse(noSigueANadie(EstadoSeguidos.Cargando, hayDirectos = false))
        assertFalse(noSigueANadie(EstadoSeguidos.Error("x"), hayDirectos = false))
    }

    @Test
    fun alCambiarElEstadoElFocoVaAlContenido() {
        assertTrue(debePedirFocoAlCambiarEstado("cargando", "listo", focoEnMenu = false, restaurandoFoco = false))
        assertTrue(debePedirFocoAlCambiarEstado("error", "cargando", focoEnMenu = false, restaurandoFoco = false))
    }

    @Test
    fun alEntrarOSinCambioElFocoNoSePide() {
        assertFalse(debePedirFocoAlCambiarEstado(null, "listo", focoEnMenu = false, restaurandoFoco = false))
        assertFalse(debePedirFocoAlCambiarEstado("listo", "listo", focoEnMenu = false, restaurandoFoco = false))
    }

    @Test
    fun conElFocoEnElMenuOVolviendoDelMosaicoElFocoNoSeRoba() {
        assertFalse(debePedirFocoAlCambiarEstado("cargando", "listo", focoEnMenu = true, restaurandoFoco = false))
        assertFalse(debePedirFocoAlCambiarEstado("cargando", "listo", focoEnMenu = false, restaurandoFoco = true))
    }

    @Test
    fun miniaturaPropiaSeUsaSiExiste() {
        assertEquals("https://v/a.jpg", miniaturaDeVideo("https://v/a.jpg", "https://d/a.jpg"))
    }

    @Test
    fun miniaturaVaciaOProcesandoUsaLaDelDirecto() {
        assertEquals("https://d/a.jpg", miniaturaDeVideo(null, "https://d/a.jpg"))
        assertEquals("https://d/a.jpg", miniaturaDeVideo("  ", "https://d/a.jpg"))
        assertEquals(
            "https://d/a.jpg",
            miniaturaDeVideo("https://x/_404/404_processing_%{width}x%{height}.png", "https://d/a.jpg"),
        )
    }

    @Test
    fun sinMiniaturaPropiaNiDeDirectoNoHayMiniatura() {
        assertNull(miniaturaDeVideo("", null))
        assertNull(miniaturaDeVideo("https://x/404_processing.png", ""))
        assertNull(miniaturaDeVideo("https://x/404_processing.png", "https://x/404_processing.png"))
    }

    @Test
    fun unoPorCanalSeQuedaConElMasCercano() {
        val base = java.time.Instant.parse("2026-12-22T12:00:00Z")
        val lista = listOf("a" to 50L, "b" to 10L, "a" to 5L, "a" to 70L, "b" to 99L)

        val resultado = unoPorCanal(lista, { base.plusSeconds(it.second) }, { it.first })

        assertEquals(listOf("a" to 5L, "b" to 10L), resultado)
    }

    @Test
    fun tituloDeProximoUsaTituloCategoriaOAlternativa() {
        assertEquals("Mi directo", tituloDeProximo("Mi directo", "Elden Ring", "Directo programado"))
        assertEquals("Elden Ring", tituloDeProximo("  ", "Elden Ring", "Directo programado"))
        assertEquals("Directo programado", tituloDeProximo("", " ", "Directo programado"))
    }

    private fun directo(login: String, nombre: String, espectadores: Int) = Directo(
        login = login,
        nombreVisible = nombre,
        titulo = "",
        categoria = "",
        espectadores = espectadores,
    )
}
