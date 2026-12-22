package dev.purpura.tv.ui.inicio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocoInicioTest {

    @Test
    fun `al quitar la primera tarjeta el foco pasa a la siguiente`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = FilasInicio(continuarViendo = listOf("a", "b", "c")),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "b"), destino)
    }

    @Test
    fun `al quitar una tarjeta del medio el foco pasa a la vecina derecha`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = FilasInicio(continuarViendo = listOf("a", "b", "c")),
            idEliminado = "b",
        )
        assertEquals(DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "c"), destino)
    }

    @Test
    fun `al quitar la ultima tarjeta el foco pasa a la anterior`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = FilasInicio(continuarViendo = listOf("a", "b", "c")),
            idEliminado = "c",
        )
        assertEquals(DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "b"), destino)
    }

    @Test
    fun `al quitar la unica tarjeta el foco pasa al estado vacio`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = FilasInicio(continuarViendo = listOf("a")),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoInicio.EstadoVacio, destino)
    }

    @Test
    fun `al volver del reproductor mantiene foco en vod reordenado o cae al primero`() {
        val tarjetaB = DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "b")
        assertEquals(
            tarjetaB,
            calcularFocoAlVolver(
                filasAnteriores = FilasInicio(continuarViendo = listOf("a", "b", "c")),
                filasActuales = FilasInicio(continuarViendo = listOf("b", "a", "c")),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "a"),
            calcularFocoAlVolver(
                filasAnteriores = FilasInicio(continuarViendo = listOf("b", "a", "c")),
                filasActuales = FilasInicio(continuarViendo = listOf("a", "c")),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "a"),
            calcularFocoAlVolver(
                filasAnteriores = FilasInicio(continuarViendo = listOf("a", "c")),
                filasActuales = FilasInicio(continuarViendo = listOf("a", "c")),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoAlVolver(
                filasAnteriores = FilasInicio(continuarViendo = listOf("b")),
                filasActuales = FilasInicio(),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
    }

    @Test
    fun `foco inicial elige primera tarjeta de la primera fila disponible`() {
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "vod1"),
            calcularFocoInicial(
                filas = FilasInicio(
                    continuarViendo = listOf("vod1", "vod2"),
                    enDirecto = listOf("live1"),
                    recomendados = listOf("rec1"),
                ),
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live1"),
            calcularFocoInicial(
                filas = FilasInicio(
                    enDirecto = listOf("live1", "live2"),
                    recomendados = listOf("rec1"),
                ),
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.RECOMENDADOS, "rec1"),
            calcularFocoInicial(
                filas = FilasInicio(recomendados = listOf("rec1", "rec2")),
            ),
        )
        assertEquals(
            DestinoFocoInicio.IndicadorCarga,
            calcularFocoInicial(filas = FilasInicio(), cargandoDirectos = true),
        )
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoInicial(filas = FilasInicio(), cargandoDirectos = false),
        )
    }

    @Test
    fun `al llegar contenido inicial enfoca primera tarjeta solo si el usuario no movio el foco`() {
        val filasConDirectos = FilasInicio(enDirecto = listOf("live1", "live2"))
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live1"),
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = false,
                filas = filasConDirectos,
                cargandoDirectos = false,
            ),
        )
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = false,
                filas = FilasInicio(),
                cargandoDirectos = false,
            ),
        )
        assertNull(
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = true,
                focoEnMenu = false,
                filas = filasConDirectos,
                cargandoDirectos = false,
            ),
        )
        assertNull(
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = true,
                filas = filasConDirectos,
                cargandoDirectos = false,
            ),
        )
        assertNull(
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = false,
                usuarioMovioFoco = false,
                focoEnMenu = false,
                filas = FilasInicio(
                    continuarViendo = listOf("vod1"),
                    enDirecto = listOf("live1"),
                ),
                cargandoDirectos = false,
            ),
        )
    }

    @Test
    fun `arranque en frio enfoca primera tarjeta frente a foco inicial del menu pero respeta apertura manual`() {
        val filasConDirectos = FilasInicio(enDirecto = listOf("live1", "live2"))

        // Arranque en frio: el menu tomo foco por defecto antes de que la carga recibiera foco
        assertFalse(
            debeRegistrarMenuAbiertoEnCarga(
                soloCargando = true,
                cargaTuvoFoco = false,
                focoEnMenu = true,
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live1"),
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = true,
                filas = filasConDirectos,
                cargandoDirectos = false,
                cargaTuvoFoco = false,
            ),
        )
        assertTrue(
            debeMantenerAnclaCarga(
                soloCargando = false,
                estabaSoloCargando = true,
                usuarioMovioFocoEnCarga = false,
            ),
        )

        // Apertura manual del menu mientras carga: la carga ya tuvo foco y el usuario fue al menu
        assertTrue(
            debeRegistrarMenuAbiertoEnCarga(
                soloCargando = true,
                cargaTuvoFoco = true,
                focoEnMenu = true,
            ),
        )
        assertNull(
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = true,
                focoEnMenu = true,
                filas = filasConDirectos,
                cargandoDirectos = false,
                cargaTuvoFoco = true,
            ),
        )
        assertFalse(
            debeMantenerAnclaCarga(
                soloCargando = false,
                estabaSoloCargando = true,
                usuarioMovioFocoEnCarga = true,
            ),
        )
        assertFalse(
            debeRegistrarMenuAbiertoEnCarga(
                soloCargando = false,
                cargaTuvoFoco = true,
                focoEnMenu = true,
            ),
        )
    }

    @Test
    fun `al refrescar no salta el foco si la tarjeta enfocada sigue presente`() {
        val anteriores = FilasInicio(
            continuarViendo = listOf("vod1"),
            enDirecto = listOf("c1", "c2", "c3"),
        )
        val actuales = FilasInicio(
            continuarViendo = listOf("vod1"),
            enDirecto = listOf("c4", "c2", "c1"),
            recomendados = listOf("r1", "r2"),
        )
        assertNull(
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = actuales,
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c2"),
            ),
        )
        assertNull(
            calcularFocoTrasCambioDatos(
                filasAnteriores = FilasInicio(continuarViendo = listOf("vod1")),
                filasActuales = actuales,
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "vod1"),
            ),
        )
    }

    @Test
    fun `si la tarjeta enfocada desaparece al refrescar pasa a la vecina de la misma fila`() {
        val anteriores = FilasInicio(enDirecto = listOf("c1", "c2", "c3", "c4"))

        // Desaparece del medio -> vecina derecha
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c3"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = FilasInicio(enDirecto = listOf("c1", "c3", "c4")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c2"),
            ),
        )

        // Desaparece la ultima -> vecina izquierda
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c3"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = FilasInicio(enDirecto = listOf("c1", "c2", "c3")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c4"),
            ),
        )

        // Desaparecen varias consecutivas -> siguiente superviviente
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c4"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = FilasInicio(enDirecto = listOf("c1", "c4")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c2"),
            ),
        )
    }

    @Test
    fun `si la fila enfocada se vacia al refrescar pasa a la fila mas cercana recordando su tarjeta`() {
        val anteriores = FilasInicio(
            continuarViendo = listOf("vod1", "vod2"),
            enDirecto = listOf("c1"),
            recomendados = listOf("r1", "r2"),
        )
        val memoria = mapOf(
            FilaInicio.CONTINUAR_VIENDO to "vod2",
            FilaInicio.RECOMENDADOS to "r2",
        )

        // Se vacia En directo con Recomendados presente -> baja a Recomendados (recordando r2)
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.RECOMENDADOS, "r2"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = anteriores.copy(enDirecto = emptyList()),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c1"),
                ultimoIdPorFila = memoria,
            ),
        )

        // Se vacia En directo y solo queda Continuar viendo -> sube a Continuar viendo (recordando vod2)
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "vod2"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = FilasInicio(continuarViendo = listOf("vod1", "vod2")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c1"),
                ultimoIdPorFila = memoria,
            ),
        )

        // Se vacia Recomendados -> sube a En directo (mas cercana que Continuar viendo)
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c1"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = anteriores.copy(recomendados = emptyList()),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.RECOMENDADOS, "r2"),
                ultimoIdPorFila = memoria,
            ),
        )

        // Se vacian todas las filas -> EstadoVacio
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoTrasCambioDatos(
                filasAnteriores = FilasInicio(enDirecto = listOf("c1")),
                filasActuales = FilasInicio(),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "c1"),
            ),
        )
    }

    @Test
    fun `al quitar el ultimo vod el foco pasa a la primera fila de directos si existe`() {
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live1"),
            calcularFocoTrasQuitarVod(
                filas = FilasInicio(
                    continuarViendo = listOf("vod1"),
                    enDirecto = listOf("live1", "live2"),
                    recomendados = listOf("rec1"),
                ),
                idEliminado = "vod1",
            ),
        )

        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.RECOMENDADOS, "rec2"),
            calcularFocoTrasQuitarVod(
                filas = FilasInicio(
                    continuarViendo = listOf("vod1"),
                    recomendados = listOf("rec1", "rec2"),
                ),
                idEliminado = "vod1",
                ultimoIdPorFila = mapOf(FilaInicio.RECOMENDADOS to "rec2"),
            ),
        )

        assertEquals(
            DestinoFocoInicio.IndicadorCarga,
            calcularFocoTrasQuitarVod(
                filas = FilasInicio(continuarViendo = listOf("vod1")),
                idEliminado = "vod1",
                cargandoDirectos = true,
            ),
        )

        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoTrasQuitarVod(
                filas = FilasInicio(continuarViendo = listOf("vod1")),
                idEliminado = "vod1",
                cargandoDirectos = false,
            ),
        )
    }

    @Test
    fun `al volver del reproductor regresa a la tarjeta abierta en cualquier fila o cae a vecina`() {
        val filasAntes = FilasInicio(
            continuarViendo = listOf("vod1", "vod2"),
            enDirecto = listOf("live1", "live2", "live3"),
            recomendados = listOf("rec1", "rec2"),
        )

        // Vuelve a directo en En directo aunque cambio de posicion
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live2"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes,
                filasActuales = filasAntes.copy(enDirecto = listOf("live3", "live2", "live1")),
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live2"),
                ultimaTarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "vod1"),
            ),
        )

        // Vuelve a directo en Recomendados que sigue presente
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.RECOMENDADOS, "rec2"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes,
                filasActuales = filasAntes,
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(FilaInicio.RECOMENDADOS, "rec2"),
                ultimaTarjetaEnfocada = null,
            ),
        )

        // Directo abierto se desconecto al volver -> pasa a vecino de la misma fila
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live3"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes,
                filasActuales = filasAntes.copy(enDirecto = listOf("live1", "live3")),
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live2"),
                ultimaTarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live2"),
            ),
        )

        // VOD abierto se completo y desaparecio siendo el unico -> pasa a En directo
        assertEquals(
            DestinoFocoInicio.Tarjeta(FilaInicio.EN_DIRECTO, "live1"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes.copy(continuarViendo = listOf("vod1")),
                filasActuales = filasAntes.copy(continuarViendo = emptyList()),
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "vod1"),
                ultimaTarjetaEnfocada = DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, "vod1"),
            ),
        )
    }
}
