package dev.purpura.tv.player

import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ControlCambioCanalTest {

    private val canalUno = Directo(
        login = "canal_uno",
        nombreVisible = "Canal Uno",
        titulo = "Directo 1",
        categoria = "Charlando",
        espectadores = 1_200,
    )
    private val canalDos = Directo(
        login = "canal_dos",
        nombreVisible = "Canal Dos",
        titulo = "Directo 2",
        categoria = "Retro",
        espectadores = 850,
    )
    private val canalTres = Directo(
        login = "canal_tres",
        nombreVisible = "Canal Tres",
        titulo = "Directo 3",
        categoria = "Acción",
        espectadores = 400,
    )
    private val canalCuatro = Directo(
        login = "canal_cuatro",
        nombreVisible = "Canal Cuatro",
        titulo = "Directo 4",
        categoria = "Música",
        espectadores = 150,
    )

    @Test
    fun siguienteAnteriorYVueltaCircular() {
        val lista = listOf(canalUno, canalDos, canalTres)

        assertEquals(canalDos, calcularCanalDestino(lista, "canal_uno", DireccionCanal.SIGUIENTE))
        assertEquals(canalTres, calcularCanalDestino(lista, "canal_dos", DireccionCanal.SIGUIENTE))
        assertEquals(canalUno, calcularCanalDestino(lista, "canal_tres", DireccionCanal.SIGUIENTE))

        assertEquals(canalTres, calcularCanalDestino(lista, "canal_uno", DireccionCanal.ANTERIOR))
        assertEquals(canalUno, calcularCanalDestino(lista, "canal_dos", DireccionCanal.ANTERIOR))
        assertEquals(canalDos, calcularCanalDestino(lista, "canal_tres", DireccionCanal.ANTERIOR))
    }

    @Test
    fun canalFueraDeListaYLoginSinDistinguirMayusculas() {
        val lista = listOf(canalUno, canalDos, canalTres)

        assertEquals(canalUno, calcularCanalDestino(lista, "otro_canal", DireccionCanal.SIGUIENTE))
        assertEquals(canalTres, calcularCanalDestino(lista, "otro_canal", DireccionCanal.ANTERIOR))

        assertEquals(canalDos, calcularCanalDestino(lista, "CANAL_UNO", DireccionCanal.SIGUIENTE))
        assertEquals(canalDos, calcularCanalDestino(lista, "Canal_Tres", DireccionCanal.ANTERIOR))

        // Lista con un solo canal distinto al actual sí cambia a ese canal
        assertEquals(canalDos, calcularCanalDestino(listOf(canalDos), "externo", DireccionCanal.SIGUIENTE))
        assertEquals(canalDos, calcularCanalDestino(listOf(canalDos), "externo", DireccionCanal.ANTERIOR))
    }

    @Test
    fun listaVaciaOSoloCanalActualNoCambiaYMuestraAviso() = runBlocking {
        val reloj = RelojVirtual()
        val cambios = mutableListOf<Directo>()
        val controlVacio = ControlCambioCanal(
            scope = this,
            cargarLista = { EstadoSiguiendo.Listo(enVivo = emptyList(), recomendados = emptyList()) },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )
        controlVacio.iniciarParaDirecto("canal_uno")
        yield()

        controlVacio.solicitarCambio(DireccionCanal.SIGUIENTE)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)

        assertEquals(emptyList<Directo>(), cambios)
        assertEquals(EstadoAvisoCanal.SinMasCanales, controlVacio.aviso.value)
        reloj.avanzar(ControlCambioCanal.DURACION_AVISO_MS)
        assertNull(controlVacio.aviso.value)

        val controlUnico = ControlCambioCanal(
            scope = this,
            cargarLista = { EstadoSiguiendo.Listo(enVivo = listOf(canalUno), recomendados = emptyList()) },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )
        controlUnico.iniciarParaDirecto("CANAL_UNO")
        yield()

        controlUnico.solicitarCambio(DireccionCanal.ANTERIOR)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)

        assertEquals(emptyList<Directo>(), cambios)
        assertEquals(EstadoAvisoCanal.SinMasCanales, controlUnico.aviso.value)
        controlUnico.cancelar()
    }

    @Test
    fun variasPulsacionesSeguidasAvanzanDesdeAvisoYDisparanUnSoloCambioTrasDebounce() = runBlocking {
        val reloj = RelojVirtual()
        val cambios = mutableListOf<Directo>()
        val control = ControlCambioCanal(
            scope = this,
            cargarLista = {
                EstadoSiguiendo.Listo(
                    enVivo = listOf(canalUno, canalDos, canalTres, canalCuatro),
                    recomendados = emptyList(),
                )
            },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )
        control.iniciarParaDirecto("canal_uno")
        yield()

        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        assertEquals(EstadoAvisoCanal.Canal(canalDos), control.aviso.value)
        reloj.avanzar(200L)
        assertEquals(emptyList<Directo>(), cambios)

        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        assertEquals(EstadoAvisoCanal.Canal(canalTres), control.aviso.value)
        reloj.avanzar(200L)
        assertEquals(emptyList<Directo>(), cambios)

        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        assertEquals(EstadoAvisoCanal.Canal(canalCuatro), control.aviso.value)
        reloj.avanzar(399L)
        assertEquals(emptyList<Directo>(), cambios)

        reloj.avanzar(1L)
        assertEquals(listOf(canalCuatro), cambios)
        // El aviso sigue visible hasta completar los 3 segundos desde la última pulsación
        assertEquals(EstadoAvisoCanal.Canal(canalCuatro), control.aviso.value)

        reloj.avanzar(ControlCambioCanal.DURACION_AVISO_MS - ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertNull(control.aviso.value)
    }

    @Test
    fun volverAlCanalActualDuranteDebounceNoRelanzaVideo() = runBlocking {
        val reloj = RelojVirtual()
        val cambios = mutableListOf<Directo>()
        val control = ControlCambioCanal(
            scope = this,
            cargarLista = {
                EstadoSiguiendo.Listo(
                    enVivo = listOf(canalUno, canalDos),
                    recomendados = emptyList(),
                )
            },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )
        control.iniciarParaDirecto("canal_uno")
        yield()

        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        assertEquals(EstadoAvisoCanal.Canal(canalDos), control.aviso.value)
        reloj.avanzar(100L)
        control.solicitarCambio(DireccionCanal.ANTERIOR)
        assertEquals(EstadoAvisoCanal.Canal(canalUno), control.aviso.value)

        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertEquals(emptyList<Directo>(), cambios)
        control.cancelar()
    }

    @Test
    fun pulsacionAntesDeTerminarCargaSeAplicaAlCompletar() = runBlocking {
        val reloj = RelojVirtual()
        val cargaPendiente = CompletableDeferred<EstadoSiguiendo>()
        val cambios = mutableListOf<Directo>()
        val control = ControlCambioCanal(
            scope = this,
            cargarLista = { cargaPendiente.await() },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )
        control.iniciarParaDirecto("canal_uno")
        yield()

        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        assertNull(control.aviso.value)
        assertEquals(emptyList<Directo>(), cambios)

        // Si la carga tarda menos de 400 ms, muestra el aviso al llegar y espera lo restante
        reloj.avanzar(150L)
        cargaPendiente.complete(
            EstadoSiguiendo.Listo(
                enVivo = listOf(canalUno, canalDos, canalTres),
                recomendados = emptyList(),
            ),
        )
        yield()

        assertEquals(EstadoAvisoCanal.Canal(canalDos), control.aviso.value)
        assertEquals(emptyList<Directo>(), cambios)

        reloj.avanzar(250L)
        assertEquals(listOf(canalDos), cambios)
        control.cancelar()
    }

    @Test
    fun renovacionALosCincoMinutosYFalloAlRenovarConservaListaAnterior() = runBlocking {
        val reloj = RelojVirtual()
        val respuestas = ArrayDeque<EstadoSiguiendo>(
            listOf(
                EstadoSiguiendo.Listo(
                    enVivo = listOf(canalUno, canalDos),
                    recomendados = emptyList(),
                ),
                EstadoSiguiendo.Error("sin red"),
                EstadoSiguiendo.Listo(
                    enVivo = listOf(canalDos, canalTres, canalCuatro),
                    recomendados = emptyList(),
                ),
            ),
        )
        var invocacionesCarga = 0
        val cambios = mutableListOf<Directo>()
        val control = ControlCambioCanal(
            scope = this,
            cargarLista = {
                invocacionesCarga++
                respuestas.removeFirst()
            },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )

        control.iniciarParaDirecto("canal_uno")
        yield()
        assertEquals(1, invocacionesCarga)

        // Antes de 5 minutos no renueva
        reloj.avanzar(ControlCambioCanal.CADUCIDAD_LISTA_MS - 1L)
        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        yield()
        assertEquals(1, invocacionesCarga)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertEquals(listOf(canalDos), cambios)

        // A los 5 minutos renueva en segundo plano; si falla conserva la lista anterior
        reloj.avanzar(1L)
        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        yield()
        assertEquals(2, invocacionesCarga)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertEquals(listOf(canalDos, canalUno), cambios)

        // Como la renovación falló, el siguiente cambio usa la lista conservada y reintenta renovar;
        // la nueva lista vale para el cambio siguiente
        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        yield()
        assertEquals(3, invocacionesCarga)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertEquals(listOf(canalDos, canalUno, canalDos), cambios)

        // Ahora ya aplica la lista renovada [canalDos, canalTres, canalCuatro]
        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertEquals(listOf(canalDos, canalUno, canalDos, canalTres), cambios)
        control.cancelar()
    }

    @Test
    fun falloInicialNoBloqueaYSiguientePulsacionReintenta() = runBlocking {
        val reloj = RelojVirtual()
        val respuestas = ArrayDeque<EstadoSiguiendo>(
            listOf(
                EstadoSiguiendo.Error("fallo inicial"),
                EstadoSiguiendo.SinSesion,
                EstadoSiguiendo.Listo(
                    enVivo = listOf(canalUno, canalDos),
                    recomendados = emptyList(),
                ),
            ),
        )
        val cambios = mutableListOf<Directo>()
        val control = ControlCambioCanal(
            scope = this,
            cargarLista = { respuestas.removeFirst() },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )

        // El fallo en la precarga silenciosa no muestra aviso
        control.iniciarParaDirecto("canal_uno")
        yield()
        assertNull(control.aviso.value)

        // Primera pulsación reintenta y recibe SinSesion -> muestra aviso breve
        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        yield()
        assertEquals(EstadoAvisoCanal.SinMasCanales, control.aviso.value)
        assertEquals(emptyList<Directo>(), cambios)

        // Segunda pulsación vuelve a reintentar y ahora funciona
        control.solicitarCambio(DireccionCanal.SIGUIENTE)
        yield()
        assertEquals(EstadoAvisoCanal.Canal(canalDos), control.aviso.value)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertEquals(listOf(canalDos), cambios)
        control.cancelar()
    }

    @Test
    fun cancelarAlSalirDetieneDebounceYCargaPendiente() = runBlocking {
        val reloj = RelojVirtual()
        val cambios = mutableListOf<Directo>()
        val cargaPendiente = CompletableDeferred<EstadoSiguiendo>()
        val controlCargando = ControlCambioCanal(
            scope = this,
            cargarLista = { cargaPendiente.await() },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )
        controlCargando.iniciarParaDirecto("canal_uno")
        yield()
        controlCargando.solicitarCambio(DireccionCanal.SIGUIENTE)
        controlCargando.cancelar()
        cargaPendiente.complete(
            EstadoSiguiendo.Listo(
                enVivo = listOf(canalUno, canalDos),
                recomendados = emptyList(),
            ),
        )
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS)
        assertEquals(emptyList<Directo>(), cambios)
        assertNull(controlCargando.aviso.value)

        val controlDebounce = ControlCambioCanal(
            scope = this,
            cargarLista = {
                EstadoSiguiendo.Listo(
                    enVivo = listOf(canalUno, canalDos),
                    recomendados = emptyList(),
                )
            },
            onCambiarCanal = cambios::add,
            ahoraMs = reloj::ahoraMs,
            esperar = reloj::esperar,
        )
        controlDebounce.iniciarParaDirecto("canal_uno")
        yield()
        controlDebounce.solicitarCambio(DireccionCanal.SIGUIENTE)
        assertEquals(EstadoAvisoCanal.Canal(canalDos), controlDebounce.aviso.value)
        controlDebounce.cancelar()
        assertNull(controlDebounce.aviso.value)
        reloj.avanzar(ControlCambioCanal.ESPERA_DEBOUNCE_MS * 2)
        assertEquals(emptyList<Directo>(), cambios)
    }

    @Test
    fun tablaDeTeclasPorOrigenEstadoYRepeticion() {
        val directo = OrigenStream.Directo("canal_uno")
        val vod = OrigenStream.Vod("123")
        val clip = OrigenStream.Clip("slug")
        val reproduciendo = EstadoReproductor.Reproduciendo("https://ejemplo/stream.m3u8")
        val error = EstadoReproductor.Error("error")

        val estados = listOf(
            Triple(EstadoReproductor.Cargando, false, false),
            Triple(reproduciendo, false, false),
            Triple(reproduciendo, true, false),
            Triple(reproduciendo, true, true),
            Triple(EstadoReproductor.Desconectado, false, false),
            Triple(error, false, false),
        )
        val teclas = listOf(
            TeclaCambioCanal.CANAL_ARRIBA,
            TeclaCambioCanal.CANAL_ABAJO,
            TeclaCambioCanal.DPAD_ARRIBA,
            TeclaCambioCanal.DPAD_ABAJO,
        )

        // En VOD y clip siempre se ignoran todas las teclas
        for (origenNoDirecto in listOf(vod, clip)) {
            for ((estado, capa, calidad) in estados) {
                for (tecla in teclas) {
                    assertEquals(
                        DecisionTeclaCanal.Ignorar,
                        decidirTeclaCanal(tecla, true, false, 0, origenNoDirecto, estado, capa, calidad),
                    )
                }
            }
        }

        // En directo: CH+ y CH- funcionan en todos los estados
        for ((estado, capa, calidad) in estados) {
            assertEquals(
                DecisionTeclaCanal.Cambiar(DireccionCanal.SIGUIENTE),
                decidirTeclaCanal(TeclaCambioCanal.CANAL_ARRIBA, true, false, 0, directo, estado, capa, calidad),
            )
            assertEquals(
                DecisionTeclaCanal.Cambiar(DireccionCanal.ANTERIOR),
                decidirTeclaCanal(TeclaCambioCanal.CANAL_ABAJO, true, false, 0, directo, estado, capa, calidad),
            )
            // Repetición (repeatCount > 0) y ACTION_UP se consumen sin disparar otro cambio
            assertEquals(
                DecisionTeclaCanal.ConsumirSinAccion,
                decidirTeclaCanal(TeclaCambioCanal.CANAL_ARRIBA, true, false, 1, directo, estado, capa, calidad),
            )
            assertEquals(
                DecisionTeclaCanal.ConsumirSinAccion,
                decidirTeclaCanal(TeclaCambioCanal.CANAL_ABAJO, false, true, 0, directo, estado, capa, calidad),
            )
        }

        // En directo: Arriba y Abajo cambian cargando, desconectado o reproduciendo con controles ocultos
        assertEquals(
            DecisionTeclaCanal.Cambiar(DireccionCanal.SIGUIENTE),
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ARRIBA, true, false, 0, directo, EstadoReproductor.Desconectado, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.Cambiar(DireccionCanal.ANTERIOR),
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ABAJO, true, false, 0, directo, EstadoReproductor.Desconectado, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.Cambiar(DireccionCanal.SIGUIENTE),
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ARRIBA, true, false, 0, directo, EstadoReproductor.Cargando, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.Cambiar(DireccionCanal.ANTERIOR),
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ABAJO, true, false, 0, directo, EstadoReproductor.Cargando, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.Cambiar(DireccionCanal.SIGUIENTE),
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ARRIBA, true, false, 0, directo, reproduciendo, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.Cambiar(DireccionCanal.ANTERIOR),
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ABAJO, true, false, 0, directo, reproduciendo, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.ConsumirSinAccion,
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ARRIBA, true, false, 2, directo, reproduciendo, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.ConsumirSinAccion,
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ABAJO, false, true, 0, directo, reproduciendo, false, false),
        )

        // Con controles abiertos, calidad abierta o en error, Arriba y Abajo se ignoran para mover el foco
        assertEquals(
            DecisionTeclaCanal.Ignorar,
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ARRIBA, true, false, 0, directo, reproduciendo, true, false),
        )
        assertEquals(
            DecisionTeclaCanal.Ignorar,
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ABAJO, true, false, 0, directo, reproduciendo, true, true),
        )
        assertEquals(
            DecisionTeclaCanal.Ignorar,
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ARRIBA, true, false, 0, directo, error, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.Ignorar,
            decidirTeclaCanal(TeclaCambioCanal.DPAD_ABAJO, true, false, 0, directo, error, false, false),
        )
        assertEquals(
            DecisionTeclaCanal.Ignorar,
            decidirTeclaCanal(TeclaCambioCanal.OTRA, true, false, 0, directo, reproduciendo, false, false),
        )
    }

    private class RelojVirtual {
        var ahoraMs: Long = 0L
            private set

        private data class Espera(
            val objetivoMs: Long,
            val deferred: CompletableDeferred<Unit>,
        )

        private val pendientes = mutableListOf<Espera>()

        suspend fun esperar(ms: Long) {
            val espera = Espera(
                objetivoMs = ahoraMs + ms,
                deferred = CompletableDeferred(),
            )
            pendientes.add(espera)
            try {
                espera.deferred.await()
            } finally {
                pendientes.remove(espera)
            }
        }

        suspend fun avanzar(ms: Long) {
            yield()
            val objetivoFinal = ahoraMs + ms
            while (true) {
                val siguiente = pendientes
                    .filter { it.objetivoMs <= objetivoFinal }
                    .minByOrNull { it.objetivoMs }
                    ?: break
                ahoraMs = siguiente.objetivoMs
                pendientes.remove(siguiente)
                siguiente.deferred.complete(Unit)
                yield()
            }
            ahoraMs = objetivoFinal
            yield()
        }
    }
}
