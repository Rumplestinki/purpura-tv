package dev.purpura.tv.datos.auth

import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.ACCESO_NUEVO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.ACCESO_VIEJO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.CODIGO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.CODIGO_OK
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.PENDIENTE
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.RECHAZADO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKEN
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_NUEVOS
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_OK
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_VIEJOS
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.VALIDAR
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.VALIDO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Respuesta
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** La sesión sobrevive a cancelaciones, fallos del almacén y cortes de red. */
@OptIn(ExperimentalCoroutinesApi::class)
class GestorSesionRenovacionTest {

    private val twitch = TwitchDePrueba()
    private val estados = CopyOnWriteArrayList<EstadoSesion>()

    /** Falla las primeras [fallosAlLeer] lecturas y, si se pide, nunca llega a escribir en disco. */
    private class AlmacenConFallos(
        inicial: Tokens?,
        fallosAlLeer: Int = 0,
        private val escribe: Boolean = true,
    ) : AlmacenTokens {
        private val real = AlmacenTokensMemoria(inicial)
        private val fallosPendientes = AtomicInteger(fallosAlLeer)
        val contenido: Tokens? get() = real.leer()

        override fun guardar(tokens: Tokens): Boolean = real.guardar(tokens) && escribe

        override fun leer(): Tokens? {
            if (fallosPendientes.getAndDecrement() > 0) throw AlmacenNoDisponibleException()
            return real.leer()
        }

        override fun borrar() = real.borrar()
    }

    private fun TestScope.crearGestor(
        almacen: AlmacenTokens,
        esperar: suspend (Long) -> Unit = { delay(it) },
    ): GestorSesion {
        val gestor = GestorSesion(
            cliente = twitch.cliente(esperar),
            almacen = almacen,
            clientId = TwitchDePrueba.CLIENTE,
            scope = this,
            dispatcherIo = UnconfinedTestDispatcher(testScheduler),
            ahoraMs = { currentTime },
            esperaMaxCodigoMs = 0L,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            gestor.estado.collect { estados += it }
        }
        return gestor
    }

    /** Cancela a quien pidió la renovación mientras Twitch contesta. */
    private suspend fun TestScope.cancelarConRefrescoEnVuelo(operacion: suspend () -> Unit) {
        twitch.responder(VALIDAR, RECHAZADO)
        twitch.responder(TOKEN, TOKENS_OK)
        val compuerta = twitch.retener(TOKEN)
        val trabajo = launch(UnconfinedTestDispatcher(testScheduler)) { operacion() }
        compuerta.entrada.await()
        trabajo.cancel()
        compuerta.soltar()
        trabajo.join()
        assertTrue(trabajo.isCancelled)
    }

    @Test
    fun cancelarAQuienPideElTokenNoPierdeLosTokensRenovados() = runTest {
        val almacen = AlmacenTokensMemoria(TOKENS_VIEJOS)
        val gestor = crearGestor(almacen)

        cancelarConRefrescoEnVuelo { gestor.tokenVigente() }

        assertEquals(TOKENS_NUEVOS, almacen.leer())
        assertEquals(ACCESO_NUEVO, gestor.tokenVigente())
        assertEquals(1, twitch.veces(TOKEN))
    }

    @Test
    fun cancelarAQuienRenuevaTrasUn401NoPierdeLosTokensRenovados() = runTest {
        val almacen = AlmacenTokensMemoria(TOKENS_VIEJOS)
        val gestor = crearGestor(almacen)

        cancelarConRefrescoEnVuelo { gestor.renovarToken(ACCESO_VIEJO) }

        assertEquals(TOKENS_NUEVOS, almacen.leer())
        assertEquals(ACCESO_NUEVO, gestor.renovarToken(ACCESO_VIEJO))
        assertEquals(1, twitch.veces(TOKEN))
    }

    @Test
    fun cancelarElArranqueNoPierdeLosTokensRenovados() = runTest {
        val almacen = AlmacenTokensMemoria(TOKENS_VIEJOS)
        val gestor = crearGestor(almacen)

        cancelarConRefrescoEnVuelo { gestor.restaurar() }

        assertEquals(TOKENS_NUEVOS, almacen.leer())
        assertEquals(1, twitch.veces(TOKEN))
    }

    @Test
    fun elArranqueYUnaPeticionALaVezGastanUnSoloRefresco() = runTest {
        twitch.responder(VALIDAR, RECHAZADO, RECHAZADO, VALIDO)
        twitch.responder(TOKEN, TOKENS_OK)
        val compuerta = twitch.retener(TOKEN)
        val almacen = AlmacenTokensMemoria(TOKENS_VIEJOS)
        val gestor = crearGestor(almacen)

        val pedido = CompletableDeferred<String?>()
        launch { pedido.complete(gestor.tokenVigente()) }
        compuerta.entrada.await()
        val arranque = launch(UnconfinedTestDispatcher(testScheduler)) { gestor.restaurar() }
        while (twitch.veces(VALIDAR) < 2) delay(1)
        compuerta.soltar()
        arranque.join()

        assertEquals(ACCESO_NUEVO, pedido.await())
        assertTrue(gestor.estado.value is EstadoSesion.Conectado)
        assertEquals(1, twitch.veces(TOKEN))
    }

    @Test
    fun cerrarSesionConLaRenovacionEnVueloNoLaResucita() = runTest {
        val almacen = AlmacenTokensMemoria(TOKENS_VIEJOS)
        val gestor = crearGestor(almacen)
        twitch.responder(VALIDAR, RECHAZADO)
        twitch.responder(TOKEN, TOKENS_OK)
        val compuerta = twitch.retener(TOKEN)
        val trabajo = launch(UnconfinedTestDispatcher(testScheduler)) { gestor.restaurar() }
        compuerta.entrada.await()

        gestor.cerrarSesion()
        compuerta.soltar()
        trabajo.join()

        assertNull(almacen.leer())
        assertNull(gestor.tokenVigente())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
    }

    @Test
    fun siElDiscoFallaElTokenNuevoSigueSirviendo() = runTest {
        twitch.responder(VALIDAR, RECHAZADO, VALIDO)
        twitch.responder(TOKEN, TOKENS_OK)
        val gestor = crearGestor(AlmacenConFallos(TOKENS_VIEJOS, escribe = false))

        gestor.restaurar()

        assertTrue(gestor.estado.value is EstadoSesion.Conectado)
        assertEquals(ACCESO_NUEVO, gestor.tokenVigente())
        assertEquals(1, twitch.veces(TOKEN))
    }

    @Test
    fun almacenIlegibleAlArrancarSeReintentaSinPasarPorSinSesion() = runTest {
        twitch.responder(VALIDAR, VALIDO)
        val almacen = AlmacenConFallos(TOKENS_VIEJOS, fallosAlLeer = 2)
        val gestor = crearGestor(almacen)

        gestor.restaurar()
        gestor.estado.first { it is EstadoSesion.Conectado }

        assertEquals(TOKENS_VIEJOS, almacen.contenido)
        assertFalse(estados.any { it is EstadoSesion.SinSesion || it is EstadoSesion.Error })
    }

    @Test
    fun almacenIlegibleMuchoTiempoAvisaSinBorrarYAcabaConectando() = runTest {
        twitch.responder(VALIDAR, VALIDO)
        val almacen = AlmacenConFallos(TOKENS_VIEJOS, fallosAlLeer = 6)
        val gestor = crearGestor(almacen)

        gestor.restaurar()
        gestor.estado.first { it is EstadoSesion.Error }
        assertEquals(TOKENS_VIEJOS, almacen.contenido)
        gestor.estado.first { it is EstadoSesion.Conectado }

        assertFalse(estados.any { it is EstadoSesion.SinSesion })
    }

    @Test
    fun falloDeRedAlValidarTrasAprobarConectaSinPedirOtroCodigo() = runTest {
        twitch.responder(CODIGO, CODIGO_OK)
        twitch.responder(TOKEN, TOKENS_OK)
        twitch.responder(VALIDAR, Respuesta.SinRed, VALIDO)
        val almacen = AlmacenTokensMemoria()
        val gestor = crearGestor(almacen)

        gestor.iniciarSesion()
        gestor.estado.first { it is EstadoSesion.Conectado }

        assertEquals(1, twitch.veces(CODIGO))
        assertEquals(1, twitch.veces(TOKEN))
        assertEquals(TOKENS_NUEVOS, almacen.leer())
        assertFalse(estados.any { it is EstadoSesion.Error })
    }

    @Test
    fun cancelarElInicioConLaValidacionEnVueloNoDejaSesionGuardada() = runTest {
        twitch.responder(CODIGO, CODIGO_OK)
        twitch.responder(TOKEN, TOKENS_OK)
        twitch.responder(VALIDAR, VALIDO)
        val compuerta = twitch.retener(VALIDAR)
        val almacen = AlmacenTokensMemoria()
        val gestor = crearGestor(almacen)
        val trabajo = gestor.iniciarSesion()
        compuerta.entrada.await()
        assertEquals(TOKENS_NUEVOS, almacen.leer())

        gestor.cancelarInicio()
        assertNull(almacen.leer())
        compuerta.soltar()
        trabajo.join()

        assertNull(almacen.leer())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
        assertFalse(estados.any { it is EstadoSesion.Conectado })
    }

    @Test
    fun cancelarElInicioAntesDeAprobarNoBorraLoQueYaHabia() = runTest {
        twitch.responder(CODIGO, CODIGO_OK)
        twitch.responder(TOKEN, PENDIENTE)
        val almacen = AlmacenTokensMemoria(TOKENS_VIEJOS)
        val esperando = CompletableDeferred<Unit>()
        val gestor = crearGestor(almacen) { ms ->
            esperando.complete(Unit)
            delay(ms)
        }
        val trabajo = gestor.iniciarSesion()
        esperando.await()

        gestor.cancelarInicio()
        trabajo.join()

        assertEquals(TOKENS_VIEJOS, almacen.leer())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
    }
}
