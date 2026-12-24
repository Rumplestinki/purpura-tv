package dev.purpura.tv.ui.inicio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val GUSTARTE = "podrian-gustarte"
private const val TENDENCIA = "tendencia"

private fun filas(
    continuarViendo: List<String> = emptyList(),
    enDirecto: List<String> = emptyList(),
    recomendados: List<String> = emptyList(),
) = FilasInicio(
    listOf(
        FilaFoco(FILA_CONTINUAR_VIENDO, continuarViendo),
        FilaFoco(GUSTARTE, enDirecto),
        FilaFoco(TENDENCIA, recomendados),
    ),
)

class FocoInicioTest {

    @Test
    fun `al quitar la primera tarjeta el foco pasa a la siguiente`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = filas(continuarViendo = listOf("a", "b", "c")),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "b"), destino)
    }

    @Test
    fun `al quitar una tarjeta del medio el foco pasa a la vecina derecha`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = filas(continuarViendo = listOf("a", "b", "c")),
            idEliminado = "b",
        )
        assertEquals(DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "c"), destino)
    }

    @Test
    fun `al quitar la ultima tarjeta el foco pasa a la anterior`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = filas(continuarViendo = listOf("a", "b", "c")),
            idEliminado = "c",
        )
        assertEquals(DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "b"), destino)
    }

    @Test
    fun `al quitar la unica tarjeta el foco pasa al estado vacio`() {
        val destino = calcularFocoTrasQuitarVod(
            filas = filas(continuarViendo = listOf("a")),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoInicio.EstadoVacio, destino)
    }

    @Test
    fun `al volver del reproductor mantiene foco en vod reordenado o cae al primero`() {
        val tarjetaB = DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "b")
        assertEquals(
            tarjetaB,
            calcularFocoAlVolver(
                filasAnteriores = filas(continuarViendo = listOf("a", "b", "c")),
                filasActuales = filas(continuarViendo = listOf("b", "a", "c")),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "a"),
            calcularFocoAlVolver(
                filasAnteriores = filas(continuarViendo = listOf("b", "a", "c")),
                filasActuales = filas(continuarViendo = listOf("a", "c")),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "a"),
            calcularFocoAlVolver(
                filasAnteriores = filas(continuarViendo = listOf("a", "c")),
                filasActuales = filas(continuarViendo = listOf("a", "c")),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoAlVolver(
                filasAnteriores = filas(continuarViendo = listOf("b")),
                filasActuales = filas(),
                tarjetaAbierta = tarjetaB,
                ultimaTarjetaEnfocada = tarjetaB,
            ),
        )
    }

    @Test
    fun `foco inicial elige primera tarjeta de la primera fila disponible`() {
        assertEquals(
            DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "vod1"),
            calcularFocoInicial(
                filas = filas(
                    continuarViendo = listOf("vod1", "vod2"),
                    enDirecto = listOf("live1"),
                    recomendados = listOf("rec1"),
                ),
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "live1"),
            calcularFocoInicial(
                filas = filas(
                    enDirecto = listOf("live1", "live2"),
                    recomendados = listOf("rec1"),
                ),
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(TENDENCIA, "rec1"),
            calcularFocoInicial(
                filas = filas(recomendados = listOf("rec1", "rec2")),
            ),
        )
        assertEquals(
            DestinoFocoInicio.IndicadorCarga,
            calcularFocoInicial(filas = filas(), cargando = true),
        )
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoInicial(filas = filas(), cargando = false),
        )
    }

    @Test
    fun `al llegar contenido inicial enfoca primera tarjeta solo si el usuario no movio el foco`() {
        val filasConDirectos = filas(enDirecto = listOf("live1", "live2"))
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "live1"),
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = false,
                filas = filasConDirectos,
                cargando = false,
            ),
        )
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = false,
                filas = filas(),
                cargando = false,
            ),
        )
        assertNull(
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = true,
                focoEnMenu = false,
                filas = filasConDirectos,
                cargando = false,
            ),
        )
        assertNull(
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = true,
                filas = filasConDirectos,
                cargando = false,
            ),
        )
        assertNull(
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = false,
                usuarioMovioFoco = false,
                focoEnMenu = false,
                filas = filas(
                    continuarViendo = listOf("vod1"),
                    enDirecto = listOf("live1"),
                ),
                cargando = false,
            ),
        )
    }

    @Test
    fun `arranque en frio enfoca primera tarjeta frente a foco inicial del menu pero respeta apertura manual`() {
        val filasConDirectos = filas(enDirecto = listOf("live1", "live2"))

        // Arranque en frio: el menu tomo foco por defecto antes de que la carga recibiera foco
        assertFalse(
            debeRegistrarMenuAbiertoEnCarga(
                soloCargando = true,
                cargaTuvoFoco = false,
                focoEnMenu = true,
            ),
        )
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "live1"),
            calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = false,
                focoEnMenu = true,
                filas = filasConDirectos,
                cargando = false,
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
                cargando = false,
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
        val anteriores = filas(
            continuarViendo = listOf("vod1"),
            enDirecto = listOf("c1", "c2", "c3"),
        )
        val actuales = filas(
            continuarViendo = listOf("vod1"),
            enDirecto = listOf("c4", "c2", "c1"),
            recomendados = listOf("r1", "r2"),
        )
        assertNull(
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = actuales,
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "c2"),
            ),
        )
        assertNull(
            calcularFocoTrasCambioDatos(
                filasAnteriores = filas(continuarViendo = listOf("vod1")),
                filasActuales = actuales,
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "vod1"),
            ),
        )
    }

    @Test
    fun `si la tarjeta enfocada desaparece al refrescar pasa a la vecina de la misma fila`() {
        val anteriores = filas(enDirecto = listOf("c1", "c2", "c3", "c4"))

        // Desaparece del medio -> vecina derecha
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "c3"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = filas(enDirecto = listOf("c1", "c3", "c4")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "c2"),
            ),
        )

        // Desaparece la ultima -> vecina izquierda
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "c3"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = filas(enDirecto = listOf("c1", "c2", "c3")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "c4"),
            ),
        )

        // Desaparecen varias consecutivas -> siguiente superviviente
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "c4"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = filas(enDirecto = listOf("c1", "c4")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "c2"),
            ),
        )
    }

    @Test
    fun `si la fila enfocada se vacia al refrescar pasa a la fila mas cercana recordando su tarjeta`() {
        val anteriores = filas(
            continuarViendo = listOf("vod1", "vod2"),
            enDirecto = listOf("c1"),
            recomendados = listOf("r1", "r2"),
        )
        val memoria = mapOf(
            FILA_CONTINUAR_VIENDO to "vod2",
            TENDENCIA to "r2",
        )

        // Se vacia En directo con Recomendados presente -> baja a Recomendados (recordando r2)
        assertEquals(
            DestinoFocoInicio.Tarjeta(TENDENCIA, "r2"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = anteriores.con(GUSTARTE, emptyList()),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "c1"),
                ultimoIdPorFila = memoria,
            ),
        )

        // Se vacia En directo y solo queda Continuar viendo -> sube a Continuar viendo (recordando vod2)
        assertEquals(
            DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "vod2"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = filas(continuarViendo = listOf("vod1", "vod2")),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "c1"),
                ultimoIdPorFila = memoria,
            ),
        )

        // Se vacia Recomendados -> sube a En directo (mas cercana que Continuar viendo)
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "c1"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = anteriores,
                filasActuales = anteriores.con(TENDENCIA, emptyList()),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(TENDENCIA, "r2"),
                ultimoIdPorFila = memoria,
            ),
        )

        // Se vacian todas las filas -> EstadoVacio
        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoTrasCambioDatos(
                filasAnteriores = filas(enDirecto = listOf("c1")),
                filasActuales = filas(),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "c1"),
            ),
        )
    }

    @Test
    fun `al quitar el ultimo vod el foco pasa a la primera fila de directos si existe`() {
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "live1"),
            calcularFocoTrasQuitarVod(
                filas = filas(
                    continuarViendo = listOf("vod1"),
                    enDirecto = listOf("live1", "live2"),
                    recomendados = listOf("rec1"),
                ),
                idEliminado = "vod1",
            ),
        )

        assertEquals(
            DestinoFocoInicio.Tarjeta(TENDENCIA, "rec2"),
            calcularFocoTrasQuitarVod(
                filas = filas(
                    continuarViendo = listOf("vod1"),
                    recomendados = listOf("rec1", "rec2"),
                ),
                idEliminado = "vod1",
                ultimoIdPorFila = mapOf(TENDENCIA to "rec2"),
            ),
        )

        assertEquals(
            DestinoFocoInicio.IndicadorCarga,
            calcularFocoTrasQuitarVod(
                filas = filas(continuarViendo = listOf("vod1")),
                idEliminado = "vod1",
                cargando = true,
            ),
        )

        assertEquals(
            DestinoFocoInicio.EstadoVacio,
            calcularFocoTrasQuitarVod(
                filas = filas(continuarViendo = listOf("vod1")),
                idEliminado = "vod1",
                cargando = false,
            ),
        )
    }

    @Test
    fun `al volver del reproductor regresa a la tarjeta abierta en cualquier fila o cae a vecina`() {
        val filasAntes = filas(
            continuarViendo = listOf("vod1", "vod2"),
            enDirecto = listOf("live1", "live2", "live3"),
            recomendados = listOf("rec1", "rec2"),
        )

        // Vuelve a directo en En directo aunque cambio de posicion
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "live2"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes,
                filasActuales = filasAntes.con(GUSTARTE, listOf("live3", "live2", "live1")),
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(GUSTARTE, "live2"),
                ultimaTarjetaEnfocada = DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "vod1"),
            ),
        )

        // Vuelve a directo en Recomendados que sigue presente
        assertEquals(
            DestinoFocoInicio.Tarjeta(TENDENCIA, "rec2"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes,
                filasActuales = filasAntes,
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(TENDENCIA, "rec2"),
                ultimaTarjetaEnfocada = null,
            ),
        )

        // Directo abierto se desconecto al volver -> pasa a vecino de la misma fila
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "live3"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes,
                filasActuales = filasAntes.con(GUSTARTE, listOf("live1", "live3")),
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(GUSTARTE, "live2"),
                ultimaTarjetaEnfocada = DestinoFocoInicio.Tarjeta(GUSTARTE, "live2"),
            ),
        )

        // VOD abierto se completo y desaparecio siendo el unico -> pasa a En directo
        assertEquals(
            DestinoFocoInicio.Tarjeta(GUSTARTE, "live1"),
            calcularFocoAlVolver(
                filasAnteriores = filasAntes.con(FILA_CONTINUAR_VIENDO, listOf("vod1")),
                filasActuales = filasAntes.con(FILA_CONTINUAR_VIENDO, emptyList()),
                tarjetaAbierta = DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "vod1"),
                ultimaTarjetaEnfocada = DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "vod1"),
            ),
        )
    }

    @Test
    fun `que lleguen filas por partes no mueve el foco`() {
        val antes = filas(continuarViendo = listOf("vod1"))
        val despues = FilasInicio(
            listOf(
                FilaFoco(FILA_DESTACADOS, listOf(FILA_DESTACADOS)),
                FilaFoco(FILA_CONTINUAR_VIENDO, listOf("vod1")),
                FilaFoco(GUSTARTE, listOf("c1")),
            ),
        )
        assertNull(
            calcularFocoTrasCambioDatos(
                filasAnteriores = antes,
                filasActuales = despues,
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, "vod1"),
            ),
        )
    }

    @Test
    fun `si desaparecen varias filas gana la que estaba mas cerca aunque haya otras nuevas`() {
        fun de(vararg ids: String) = FilasInicio(ids.map { FilaFoco(it, listOf("$it-1")) })
        val destino = calcularFocoTrasCambioDatos(
            filasAnteriores = de("a", "b", "c", "d", "e"),
            filasActuales = de("nueva", "a", "e", "otra"),
            tarjetaEnfocada = DestinoFocoInicio.Tarjeta("d", "d-1"),
        )
        assertEquals(DestinoFocoInicio.Tarjeta("e", "e-1"), destino)
        assertEquals(
            DestinoFocoInicio.Tarjeta("nueva", "nueva-1"),
            calcularFocoTrasCambioDatos(
                filasAnteriores = de("a"),
                filasActuales = de("nueva"),
                tarjetaEnfocada = DestinoFocoInicio.Tarjeta("a", "a-1"),
            ),
        )
    }

    @Test
    fun `con el foco en Mostrar todo un cambio de datos no lo mueve mientras siga su fila`() {
        val tarjeta = DestinoFocoInicio.Tarjeta(GUSTARTE, "c1")
        assertTrue(focoEnMostrarTodo(GUSTARTE, tarjetaConFoco = null, filas(enDirecto = listOf("c2"))))
        assertFalse(focoEnMostrarTodo(GUSTARTE, tarjetaConFoco = tarjeta, filas(enDirecto = listOf("c2"))))
        assertFalse(focoEnMostrarTodo(GUSTARTE, tarjetaConFoco = null, filas(recomendados = listOf("r1"))))
        assertFalse(focoEnMostrarTodo(null, tarjetaConFoco = null, filas(enDirecto = listOf("c2"))))
    }

    @Test
    fun `solo se sujeta la columna si cambia lo de arriba de la fila enfocada`() {
        val antes = listOf("destacados", "a", "b")
        assertFalse(cambiaLoDeArriba(antes, antes + "c", fila = "b"))
        assertTrue(cambiaLoDeArriba(antes, listOf("destacados", "nueva", "a", "b"), fila = "b"))
        assertTrue(cambiaLoDeArriba(antes, listOf("a", "b"), fila = "b"))
        assertFalse(cambiaLoDeArriba(antes, listOf("destacados", "a"), fila = "b"))
        assertFalse(cambiaLoDeArriba(antes, listOf("destacados", "a", "nueva"), fila = "a"))
    }
}
