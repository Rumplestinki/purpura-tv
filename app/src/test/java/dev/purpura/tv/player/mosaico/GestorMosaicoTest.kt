package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.PistaVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestorMosaicoTest {

    private fun canales(cantidad: Int): List<CanalMosaico> = (1..cantidad).map {
        CanalMosaico(login = "canal_$it", nombreVisible = "Canal $it")
    }

    private fun pistasCompletas(): List<PistaVideo> = listOf(
        PistaVideo(alto = 1080, fps = 60f, bitrate = 6_000_000, indiceGrupo = 0, indicePista = 0),
        PistaVideo(alto = 720, fps = 60f, bitrate = 3_500_000, indiceGrupo = 0, indicePista = 1),
        PistaVideo(alto = 720, fps = 30f, bitrate = 2_300_000, indiceGrupo = 0, indicePista = 2),
        PistaVideo(alto = 480, fps = 30f, bitrate = 1_400_000, indiceGrupo = 0, indicePista = 3),
        PistaVideo(alto = 360, fps = 30f, bitrate = 800_000, indiceGrupo = 0, indicePista = 4),
        PistaVideo(alto = 160, fps = 30f, bitrate = 300_000, indiceGrupo = 0, indicePista = 5),
    )

    @Test
    fun darSonidoASecundarioSilenciaAlPrincipalYElChatLoSigue() {
        val gestor = GestorMosaico(canales(3))

        assertTrue(gestor.darSonido("canal_2"))

        val estado = gestor.estado.value
        assertEquals("canal_2", estado.loginConSonido)
        assertEquals(0f, requireNotNull(estado.principal).volumen)
        assertEquals(1f, requireNotNull(estado.buscarPorLogin("canal_2")).volumen)
        assertEquals(0f, requireNotNull(estado.buscarPorLogin("canal_3")).volumen)
        assertEquals("canal_2", estado.canalChat?.login)
        assertEquals("canal_1", estado.principal?.login)
    }

    @Test
    fun darSonidoAlPrincipalDevuelveElSonidoYSilenciaAlSecundario() {
        val gestor = GestorMosaico(canales(3))
        gestor.darSonido("canal_2")

        assertTrue(gestor.darSonido("canal_1"))

        val estado = gestor.estado.value
        assertEquals("canal_1", estado.loginConSonido)
        assertEquals(0f, requireNotNull(estado.buscarPorLogin("canal_2")).volumen)
        assertEquals("canal_1", estado.canalChat?.login)
    }

    @Test
    fun darSonidoRepetidoNoCambiaNadaYNuncaSilencia() {
        val gestor = GestorMosaico(canales(3))
        gestor.darSonido("canal_2")
        val antes = gestor.estado.value

        assertTrue(gestor.darSonido("canal_2"))

        assertEquals(antes, gestor.estado.value)
        assertEquals("canal_2", gestor.estado.value.loginConSonido)
    }

    @Test
    fun darSonidoConLoginInexistenteNoCambiaNada() {
        val gestor = GestorMosaico(canales(3))
        val antes = gestor.estado.value

        assertFalse(gestor.darSonido("nadie"))

        assertEquals(antes, gestor.estado.value)
    }

    @Test
    fun darSonidoDesdeTodoEnSilencioLoActivaEnEseDirecto() {
        val gestor = GestorMosaico(canales(3))
        gestor.alternarSonido("canal_1")
        assertTrue(gestor.estado.value.silenciado)

        assertTrue(gestor.darSonido("canal_3"))

        assertEquals("canal_3", gestor.estado.value.loginConSonido)
        assertEquals("canal_3", gestor.estado.value.canalChat?.login)
    }

    @Test
    fun quitarSecundarioSinSonidoConservaElSonidoYCierraMenus() {
        val gestor = GestorMosaico(canales(3))
        gestor.abrirMenuOpciones("canal_2")
        gestor.abrirSelectorCalidad("canal_2")

        assertTrue(gestor.quitar("canal_2"))

        val estado = gestor.estado.value
        assertEquals(listOf("canal_3"), estado.secundarios.map { it.login })
        assertEquals("canal_1", estado.principal?.login)
        assertEquals("canal_1", estado.loginConSonido)
        assertFalse(estado.hayMenuAbierto)
        assertNull(estado.avisoDegradacion)
    }

    @Test
    fun quitarSecundarioConSonidoPasaElSonidoAlPrincipal() {
        val gestor = GestorMosaico(canales(3))
        gestor.darSonido("canal_2")

        assertTrue(gestor.quitar("canal_2"))

        val estado = gestor.estado.value
        assertEquals("canal_1", estado.loginConSonido)
        assertEquals(1f, requireNotNull(estado.principal).volumen)
        assertNull(estado.avisoDegradacion)
    }

    @Test
    fun quitarSecundarioConTodoEnSilencioSigueEnSilencio() {
        val gestor = GestorMosaico(canales(3))
        gestor.alternarSonido("canal_1")

        assertTrue(gestor.quitar("canal_2"))

        assertTrue(gestor.estado.value.silenciado)
    }

    @Test
    fun quitarPrincipalConSonidoEnElLoReemplazaElPrimerSecundario() {
        val gestor = GestorMosaico(canales(3))

        assertTrue(gestor.quitar("canal_1"))

        val estado = gestor.estado.value
        val principal = requireNotNull(estado.principal)
        assertEquals("canal_2", principal.login)
        assertTrue(principal.esPrincipal)
        assertEquals(listOf("canal_3"), estado.secundarios.map { it.login })
        assertEquals("canal_2", estado.loginConSonido)
        assertEquals(1f, principal.volumen)
        assertEquals(CalidadSecundario.AUTO, principal.calidadEfectiva)
        assertNull(estado.avisoDegradacion)
    }

    @Test
    fun quitarPrincipalLoReemplazaElSecundarioQueTieneElSonido() {
        val gestor = GestorMosaico(canales(3))
        gestor.darSonido("canal_3")

        assertTrue(gestor.quitar("canal_1"))

        val estado = gestor.estado.value
        assertEquals("canal_3", estado.principal?.login)
        assertEquals(listOf("canal_2"), estado.secundarios.map { it.login })
        assertEquals("canal_3", estado.loginConSonido)
    }

    @Test
    fun quitarPrincipalPrefiereUnDirectoEnMarchaYLeDaElSonido() {
        val gestor = GestorMosaico(canales(3))
        gestor.marcarDesconectado("canal_2")
        assertTrue(gestor.quitar("canal_1"))
        assertEquals("canal_3", gestor.estado.value.principal?.login)
        assertEquals("canal_3", gestor.estado.value.loginConSonido)

        // Aunque el caído fuera el que tenía el sonido
        val conSonidoCaido = GestorMosaico(canales(3))
        conSonidoCaido.darSonido("canal_2")
        conSonidoCaido.actualizarEstadoRecuadro("canal_2", EstadoRecuadro.Error)
        assertTrue(conSonidoCaido.quitar("canal_1"))
        assertEquals("canal_3", conSonidoCaido.estado.value.principal?.login)
        assertEquals("canal_3", conSonidoCaido.estado.value.loginConSonido)
    }

    @Test
    fun quitarPrincipalConTodosLosDemasCaidosAsciendeAlPrimero() {
        val gestor = GestorMosaico(canales(3))
        gestor.marcarDesconectado("canal_2")
        gestor.marcarDesconectado("canal_3")

        assertTrue(gestor.quitar("canal_1"))

        assertEquals("canal_2", gestor.estado.value.principal?.login)
        assertEquals("canal_2", gestor.estado.value.loginConSonido)
    }

    @Test
    fun quitarPrincipalConTodoEnSilencioPromueveAlPrimeroYSigueEnSilencio() {
        val gestor = GestorMosaico(canales(3))
        gestor.alternarSonido("canal_1")

        assertTrue(gestor.quitar("canal_1"))

        val estado = gestor.estado.value
        assertEquals("canal_2", estado.principal?.login)
        assertEquals(listOf("canal_3"), estado.secundarios.map { it.login })
        assertTrue(estado.silenciado)
    }

    @Test
    fun puedeQuedarUnSoloDirectoYSiSeQuitaElUltimoElMosaicoQuedaVacio() {
        val gestor = GestorMosaico(canales(2))

        assertTrue(gestor.quitar("canal_2"))
        val unico = gestor.estado.value
        assertEquals("canal_1", unico.principal?.login)
        assertTrue(unico.secundarios.isEmpty())
        assertEquals("canal_1", unico.loginConSonido)

        assertTrue(gestor.quitar("canal_1"))
        val vacio = gestor.estado.value
        assertNull(vacio.principal)
        assertTrue(vacio.todosLosRecuadros.isEmpty())
        assertNull(vacio.loginConSonido)
    }

    @Test
    fun quitarLoginInexistenteNoCambiaNada() {
        val gestor = GestorMosaico(canales(3))
        val antes = gestor.estado.value

        assertFalse(gestor.quitar("nadie"))

        assertEquals(antes, gestor.estado.value)
    }

    @Test
    fun estadoInicialConfiguraPrincipalConAudioAutoYSecundariosEnSilencio480p() {
        val gestor = GestorMosaico(canales(4))
        val estado = gestor.estado.value

        val principal = requireNotNull(estado.principal)
        assertEquals("canal_1", principal.login)
        assertTrue(principal.esPrincipal)
        assertEquals(1f, principal.volumen)
        assertEquals(CalidadSecundario.AUTO, principal.calidadEfectiva)

        assertEquals(3, estado.secundarios.size)
        estado.secundarios.forEach { sec ->
            assertFalse(sec.esPrincipal)
            assertEquals(0f, sec.volumen)
            assertEquals(CalidadSecundario.P480, sec.calidadSecundario)
            assertEquals(CalidadSecundario.P480, sec.calidadEfectiva)
        }
    }

    @Test
    fun intercambioPrincipalSecundarioTransfiereAudioYAutoYConservaCalidadSecundarioElegida() {
        val gestor = GestorMosaico(canales(3))

        // Usuario elige 720p en canal_2
        assertTrue(gestor.seleccionarCalidadSecundario("canal_2", CalidadSecundario.P720))
        assertEquals(CalidadSecundario.P720, gestor.estado.value.buscarPorLogin("canal_2")?.calidadEfectiva)

        // Intercambiar canal_2 con el principal (canal_1)
        assertTrue(gestor.intercambiarConPrincipal("canal_2"))
        val trasPrimerCambio = gestor.estado.value

        val nuevoPrincipal = requireNotNull(trasPrimerCambio.principal)
        assertEquals("canal_2", nuevoPrincipal.login)
        assertEquals(1f, nuevoPrincipal.volumen)
        assertEquals(CalidadSecundario.AUTO, nuevoPrincipal.calidadEfectiva)

        val anteriorComoSecundario = requireNotNull(trasPrimerCambio.buscarPorLogin("canal_1"))
        assertFalse(anteriorComoSecundario.esPrincipal)
        assertEquals(0f, anteriorComoSecundario.volumen)
        assertEquals(CalidadSecundario.P480, anteriorComoSecundario.calidadEfectiva)

        // Usuario elige 360p para canal_1 (ahora secundario) y luego vuelve a hacerlo principal
        assertTrue(gestor.seleccionarCalidadSecundario("canal_1", CalidadSecundario.P360))
        assertTrue(gestor.intercambiarConPrincipal("canal_1"))
        val trasSegundoCambio = gestor.estado.value

        assertEquals("canal_1", trasSegundoCambio.principal?.login)
        assertEquals(1f, trasSegundoCambio.principal?.volumen)
        assertEquals(CalidadSecundario.AUTO, trasSegundoCambio.principal?.calidadEfectiva)

        // canal_2 vuelve a secundario con su calidad secundaria previamente elegida (720p)
        val canal2Secundario = requireNotNull(trasSegundoCambio.buscarPorLogin("canal_2"))
        assertEquals(0f, canal2Secundario.volumen)
        assertEquals(CalidadSecundario.P720, canal2Secundario.calidadEfectiva)
    }

    @Test
    fun soloExponeCalidadesSecundariasPresentesEnLaPlaylistYPorDefecto480p() {
        val gestor = GestorMosaico(canales(2))

        // Playlist completa: expone Auto, 360p, 480p, 720p (sin 1080p ni 160p)
        gestor.actualizarPistasDisponibles("canal_2", pistasCompletas())
        val recuadroCompleto = requireNotNull(gestor.estado.value.buscarPorLogin("canal_2"))
        assertEquals(
            listOf(
                CalidadSecundario.AUTO,
                CalidadSecundario.P360,
                CalidadSecundario.P480,
                CalidadSecundario.P720,
            ),
            recuadroCompleto.calidadesDisponibles,
        )
        assertEquals(CalidadSecundario.P480, recuadroCompleto.calidadEfectiva)

        // Playlist sin 480p ni 720p (solo 1080p y 360p): filtra y ajusta calidad a 360p
        val pistasLimitadas = listOf(
            PistaVideo(alto = 1080, fps = 60f, bitrate = 6_000_000, indiceGrupo = 0, indicePista = 0),
            PistaVideo(alto = 360, fps = 30f, bitrate = 800_000, indiceGrupo = 0, indicePista = 1),
        )
        gestor.actualizarPistasDisponibles("canal_2", pistasLimitadas)
        val recuadroLimitado = requireNotNull(gestor.estado.value.buscarPorLogin("canal_2"))
        assertEquals(
            listOf(CalidadSecundario.AUTO, CalidadSecundario.P360),
            recuadroLimitado.calidadesDisponibles,
        )
        assertEquals(CalidadSecundario.P360, recuadroLimitado.calidadEfectiva)
        assertFalse(gestor.seleccionarCalidadSecundario("canal_2", CalidadSecundario.P720))
    }

    @Test
    fun degradacionReactivaBaja720a480a360YDespuesQuitaConAvisoExacto() {
        val gestor = GestorMosaico(canales(4))
        gestor.actualizarPistasDisponibles("canal_2", pistasCompletas())
        assertTrue(gestor.seleccionarCalidadSecundario("canal_2", CalidadSecundario.P720))

        // 720p -> 480p
        val paso1 = gestor.manejarFalloSecundario("canal_2")
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "canal_2",
                nuevaCalidad = CalidadSecundario.P480,
                aviso = "Bajamos la calidad de Canal 2 para que no se trabe",
            ),
            paso1,
        )
        assertEquals(CalidadSecundario.P480, gestor.estado.value.buscarPorLogin("canal_2")?.calidadEfectiva)
        assertEquals(
            "Bajamos la calidad de Canal 2 para que no se trabe",
            gestor.estado.value.avisoDegradacion,
        )

        // 480p -> 360p
        val paso2 = gestor.manejarFalloSecundario("canal_2")
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "canal_2",
                nuevaCalidad = CalidadSecundario.P360,
                aviso = "Bajamos la calidad de Canal 2 para que no se trabe",
            ),
            paso2,
        )
        assertEquals(CalidadSecundario.P360, gestor.estado.value.buscarPorLogin("canal_2")?.calidadEfectiva)
        assertEquals(
            "Bajamos la calidad de Canal 2 para que no se trabe",
            gestor.estado.value.avisoDegradacion,
        )

        // 360p -> quitar con aviso exacto
        val paso3 = gestor.manejarFalloSecundario("canal_2")
        assertEquals(
            ResultadoDegradacion.Quitado(
                login = "canal_2",
                aviso = "Este dispositivo no puede reproducir tantos directos; quitamos uno",
            ),
            paso3,
        )
        assertNull(gestor.estado.value.buscarPorLogin("canal_2"))
        assertEquals(2, gestor.estado.value.secundarios.size)
        assertEquals(
            "Este dispositivo no puede reproducir tantos directos; quitamos uno",
            gestor.estado.value.avisoDegradacion,
        )
    }

    @Test
    fun principalNuncaSeDegradaPorCulpaDeUnSecundario() {
        val gestor = GestorMosaico(canales(3))
        gestor.actualizarEstadoRecuadro("canal_1", EstadoRecuadro.Reproduciendo)

        // Intento directo sobre el principal es ignorado
        assertEquals(ResultadoDegradacion.Ignorado, gestor.manejarFalloSecundario("canal_1"))

        // Degradar y quitar todos los secundarios no altera al principal
        gestor.manejarFalloSecundario("canal_2") // 480 -> 360
        gestor.manejarFalloSecundario("canal_2") // quitar
        gestor.manejarFalloSecundario("canal_3") // 480 -> 360
        gestor.manejarFalloSecundario("canal_3") // quitar

        val principal = requireNotNull(gestor.estado.value.principal)
        assertEquals("canal_1", principal.login)
        assertEquals(CalidadSecundario.AUTO, principal.calidadEfectiva)
        assertEquals(1f, principal.volumen)
        assertEquals(EstadoRecuadro.Reproduciendo, principal.estado)
        assertTrue(gestor.estado.value.secundarios.isEmpty())
    }

    @Test
    fun directoDesconectadoMuestraEstadoDesconectadoYSinAfectarALosDemas() {
        val gestor = GestorMosaico(canales(3))
        gestor.actualizarEstadoRecuadro("canal_1", EstadoRecuadro.Reproduciendo)
        gestor.actualizarEstadoRecuadro("canal_2", EstadoRecuadro.Reproduciendo)
        gestor.actualizarEstadoRecuadro("canal_3", EstadoRecuadro.Reproduciendo)

        gestor.marcarDesconectado("canal_2")

        val estado = gestor.estado.value
        assertEquals(EstadoRecuadro.Reproduciendo, estado.principal?.estado)
        assertEquals(EstadoRecuadro.Desconectado, estado.buscarPorLogin("canal_2")?.estado)
        assertEquals(EstadoRecuadro.Reproduciendo, estado.buscarPorLogin("canal_3")?.estado)
        assertNotNull(estado.buscarPorLogin("canal_2"))
        assertNull(estado.avisoDegradacion)
    }

    @Test
    fun elegirPistaParaAlturaPrefiere30FpsParaAligerarSecundarios() {
        val pista = elegirPistaParaAltura(pistasCompletas(), 720)
        assertNotNull(pista)
        assertEquals(720, pista?.alto)
        assertEquals(30f, pista?.fps)
    }

    @Test
    fun posicionPorDefectoEsDerechaYRotaLasCuatroPosicionesEnOrden() {
        val gestor = GestorMosaico(canales(4))

        assertEquals(PosicionSecundarios.Derecha, gestor.estado.value.posicionSecundarios)

        assertEquals(PosicionSecundarios.Abajo, gestor.siguientePosicion())
        assertEquals(PosicionSecundarios.Abajo, gestor.estado.value.posicionSecundarios)

        assertEquals(PosicionSecundarios.Izquierda, gestor.siguientePosicion())
        assertEquals(PosicionSecundarios.Izquierda, gestor.estado.value.posicionSecundarios)

        assertEquals(PosicionSecundarios.Arriba, gestor.siguientePosicion())
        assertEquals(PosicionSecundarios.Arriba, gestor.estado.value.posicionSecundarios)

        assertEquals(PosicionSecundarios.Derecha, gestor.siguientePosicion())
        assertEquals(PosicionSecundarios.Derecha, gestor.estado.value.posicionSecundarios)
    }

    @Test
    fun cambiarPosicionNoAlteraPrincipalSecundariosCalidadesNiAudio() {
        val gestor = GestorMosaico(canales(4), posicionInicial = PosicionSecundarios.Abajo)
        gestor.actualizarPistasDisponibles("canal_2", pistasCompletas())
        gestor.seleccionarCalidadSecundario("canal_2", CalidadSecundario.P720)
        gestor.actualizarEstadoRecuadro("canal_1", EstadoRecuadro.Reproduciendo)
        gestor.actualizarEstadoRecuadro("canal_2", EstadoRecuadro.Reproduciendo)

        val antes = gestor.estado.value
        assertEquals(PosicionSecundarios.Abajo, antes.posicionSecundarios)

        repeat(4) {
            gestor.siguientePosicion()
            val actual = gestor.estado.value
            assertEquals(antes.principal, actual.principal)
            assertEquals(antes.secundarios, actual.secundarios)
            assertEquals(1f, actual.principal?.volumen)
            assertTrue(actual.secundarios.all { it.volumen == 0f })
            assertEquals(CalidadSecundario.AUTO, actual.principal?.calidadEfectiva)
            assertEquals(CalidadSecundario.P720, actual.buscarPorLogin("canal_2")?.calidadEfectiva)
        }
    }

    @Test
    fun menuDeOpcionesSeAbreParaCualquierRecuadroYConviveConLaListaDeCalidad() {
        val gestor = GestorMosaico(canales(3))

        assertFalse(gestor.estado.value.hayMenuAbierto)
        assertTrue(gestor.abrirMenuOpciones("canal_1"))
        assertEquals("canal_1", gestor.estado.value.menuOpcionesLogin)

        // La lista de calidad se apila sobre el menú (Atrás vuelve al menú)
        assertTrue(gestor.abrirSelectorCalidad("canal_1"))
        assertEquals("canal_1", gestor.estado.value.menuOpcionesLogin)
        assertEquals("canal_1", gestor.estado.value.selectorCalidadLogin)
        gestor.cerrarSelectorCalidad()
        assertEquals("canal_1", gestor.estado.value.menuOpcionesLogin)
        assertNull(gestor.estado.value.selectorCalidadLogin)

        gestor.cerrarMenuOpciones()
        assertFalse(gestor.estado.value.hayMenuAbierto)

        // También con un secundario; un canal inexistente se ignora
        assertTrue(gestor.abrirMenuOpciones("canal_3"))
        assertEquals("canal_3", gestor.estado.value.menuOpcionesLogin)
        gestor.cerrarMenuOpciones()
        assertFalse(gestor.abrirMenuOpciones("no_existe"))
        assertFalse(gestor.estado.value.hayMenuAbierto)
    }

    @Test
    fun estadoInicialTieneSonidoSoloEnElPrincipal() {
        val estado = GestorMosaico(canales(3)).estado.value

        assertEquals("canal_1", estado.loginConSonido)
        assertFalse(estado.silenciado)
        assertTrue(estado.principal?.tieneSonido == true)
        assertTrue(estado.secundarios.none { it.tieneSonido })
    }

    @Test
    fun activarSonidoEnSecundarioSeLoPasaSinCambiarloDeSitio() {
        val gestor = GestorMosaico(canales(3))

        assertTrue(gestor.alternarSonido("canal_2"))
        val estado = gestor.estado.value

        assertEquals("canal_2", estado.loginConSonido)
        assertEquals("canal_1", estado.principal?.login)
        assertEquals(0f, estado.principal?.volumen)
        assertEquals(1f, estado.buscarPorLogin("canal_2")?.volumen)
        assertEquals(0f, estado.buscarPorLogin("canal_3")?.volumen)
        assertEquals(listOf("canal_2", "canal_3"), estado.secundarios.map { it.login })
    }

    @Test
    fun silenciarElQueSuenaDejaElMosaicoCallado() {
        val gestor = GestorMosaico(canales(3))

        assertTrue(gestor.alternarSonido("canal_1"))
        val estado = gestor.estado.value

        assertNull(estado.loginConSonido)
        assertTrue(estado.silenciado)
        assertTrue(estado.todosLosRecuadros.all { it.volumen == 0f })

        // Volver a activarlo en cualquiera
        assertTrue(gestor.alternarSonido("canal_3"))
        assertEquals("canal_3", gestor.estado.value.loginConSonido)
        assertEquals(1f, gestor.estado.value.buscarPorLogin("canal_3")?.volumen)
    }

    @Test
    fun alCambiarDePrincipalElSonidoVaAlNuevoPrincipalSalvoSiEstaSilenciado() {
        // Con sonido en un secundario: pasa al nuevo principal
        val conSonido = GestorMosaico(canales(3))
        conSonido.alternarSonido("canal_3")
        assertTrue(conSonido.intercambiarConPrincipal("canal_2"))
        assertEquals("canal_2", conSonido.estado.value.principal?.login)
        assertEquals("canal_2", conSonido.estado.value.loginConSonido)
        assertEquals(1f, conSonido.estado.value.principal?.volumen)
        assertEquals(0f, conSonido.estado.value.buscarPorLogin("canal_3")?.volumen)

        // Silenciado: el nuevo principal también queda en silencio
        val silenciado = GestorMosaico(canales(3))
        silenciado.alternarSonido("canal_1")
        assertTrue(silenciado.intercambiarConPrincipal("canal_2"))
        assertEquals("canal_2", silenciado.estado.value.principal?.login)
        assertNull(silenciado.estado.value.loginConSonido)
        assertTrue(silenciado.estado.value.todosLosRecuadros.all { it.volumen == 0f })
    }

    @Test
    fun siSeQuitaElRecuadroConSonidoElSonidoPasaAlPrincipalYSiEstabaSilenciadoSigueCallado() {
        val gestor = GestorMosaico(canales(3), calidadInicialSecundarios = CalidadSecundario.P360)
        gestor.alternarSonido("canal_2")

        val quitado = gestor.manejarFalloSecundario("canal_2")

        assertTrue(quitado is ResultadoDegradacion.Quitado)
        assertEquals("canal_1", gestor.estado.value.loginConSonido)
        assertEquals(1f, gestor.estado.value.principal?.volumen)

        val callado = GestorMosaico(canales(3), calidadInicialSecundarios = CalidadSecundario.P360)
        callado.alternarSonido("canal_1")
        callado.manejarFalloSecundario("canal_2")
        assertNull(callado.estado.value.loginConSonido)
        assertTrue(callado.estado.value.todosLosRecuadros.all { it.volumen == 0f })
    }

    @Test
    fun calidadesDelPrincipalSoloIncluyenLasQueOfreceElDirecto() {
        val gestor = GestorMosaico(canales(2))
        gestor.actualizarPistasDisponibles("canal_1", pistasCompletas())
        assertEquals(
            listOf(
                CalidadPrincipal.AUTO,
                CalidadPrincipal.P1080,
                CalidadPrincipal.P720,
                CalidadPrincipal.P480,
                CalidadPrincipal.P360,
            ),
            gestor.estado.value.principal?.calidadesPrincipalDisponibles,
        )

        val limitadas = listOf(
            PistaVideo(alto = 720, fps = 60f, bitrate = 3_500_000, indiceGrupo = 0, indicePista = 0),
            PistaVideo(alto = 360, fps = 30f, bitrate = 800_000, indiceGrupo = 0, indicePista = 1),
        )
        gestor.actualizarPistasDisponibles("canal_1", limitadas)
        assertEquals(
            listOf(CalidadPrincipal.AUTO, CalidadPrincipal.P720, CalidadPrincipal.P360),
            gestor.estado.value.principal?.calidadesPrincipalDisponibles,
        )
        assertFalse(gestor.seleccionarCalidadPrincipal(CalidadPrincipal.P1080))
        assertEquals(CalidadPrincipal.AUTO, gestor.estado.value.calidadPrincipal)
    }

    @Test
    fun laCalidadDelPrincipalEsDelPuestoYElQueBajaVuelveALaSuyaDeSecundario() {
        val gestor = GestorMosaico(canales(3))
        gestor.actualizarPistasDisponibles("canal_1", pistasCompletas())
        gestor.actualizarPistasDisponibles("canal_2", pistasCompletas())
        assertTrue(gestor.seleccionarCalidadSecundario("canal_2", CalidadSecundario.P720))

        assertTrue(gestor.seleccionarCalidadPrincipal(CalidadPrincipal.P1080))
        assertEquals(CalidadPrincipal.P1080, gestor.estado.value.calidadPrincipalEfectiva)

        assertTrue(gestor.intercambiarConPrincipal("canal_2"))
        val estado = gestor.estado.value
        // El nuevo principal usa la calidad del puesto
        assertEquals("canal_2", estado.principal?.login)
        assertEquals(CalidadPrincipal.P1080, estado.calidadPrincipalEfectiva)
        // El que bajó vuelve a su calidad de secundario (480p por defecto)
        assertEquals(CalidadSecundario.P480, estado.buscarPorLogin("canal_1")?.calidadEfectiva)

        // Y al volver, canal_2 recupera la suya de secundario (720p)
        assertTrue(gestor.intercambiarConPrincipal("canal_1"))
        assertEquals(CalidadSecundario.P720, gestor.estado.value.buscarPorLogin("canal_2")?.calidadEfectiva)
        assertEquals(CalidadPrincipal.P1080, gestor.estado.value.calidadPrincipalEfectiva)
    }

    @Test
    fun siElNuevoPrincipalNoOfreceLaCalidadDelPuestoBajaALaMasCercanaInferior() {
        val gestor = GestorMosaico(canales(2))
        gestor.actualizarPistasDisponibles("canal_1", pistasCompletas())
        gestor.seleccionarCalidadPrincipal(CalidadPrincipal.P1080)
        gestor.actualizarPistasDisponibles(
            "canal_2",
            listOf(
                PistaVideo(alto = 720, fps = 60f, bitrate = 3_500_000, indiceGrupo = 0, indicePista = 0),
                PistaVideo(alto = 480, fps = 30f, bitrate = 1_400_000, indiceGrupo = 0, indicePista = 1),
            ),
        )

        gestor.intercambiarConPrincipal("canal_2")

        assertEquals(CalidadPrincipal.P720, gestor.estado.value.calidadPrincipalEfectiva)
    }

    @Test
    fun elegirCalidadCierraLaTiraPeroNoElMenuYAlturaRealSeLimpiaSinSenal() {
        val gestor = GestorMosaico(canales(2))
        gestor.actualizarPistasDisponibles("canal_1", pistasCompletas())
        gestor.abrirMenuOpciones("canal_1")
        gestor.abrirSelectorCalidad("canal_1")
        assertTrue(gestor.seleccionarCalidadPrincipal(CalidadPrincipal.P720))
        assertNull(gestor.estado.value.selectorCalidadLogin)
        assertEquals("canal_1", gestor.estado.value.menuOpcionesLogin)

        gestor.abrirMenuOpciones("canal_2")
        gestor.abrirSelectorCalidad("canal_2")
        assertTrue(gestor.seleccionarCalidadSecundario("canal_2", CalidadSecundario.P360))
        assertNull(gestor.estado.value.selectorCalidadLogin)
        assertEquals("canal_2", gestor.estado.value.menuOpcionesLogin)

        gestor.actualizarAlturaRealVideo("canal_1", 720)
        assertEquals(720, gestor.estado.value.principal?.alturaRealVideo)
        gestor.actualizarAlturaRealVideo("canal_1", 0)
        assertNull(gestor.estado.value.principal?.alturaRealVideo)

        gestor.actualizarAlturaRealVideo("canal_2", 480)
        gestor.marcarDesconectado("canal_2")
        assertNull(gestor.estado.value.buscarPorLogin("canal_2")?.alturaRealVideo)
    }

    @Test
    fun etiquetaDeResolucionMuestraLaRealYEnAutoAnteponeAuto() {
        assertEquals("1080p", formatearEtiquetaResolucion(false, 1080, "720p"))
        assertEquals("Auto · 1080p", formatearEtiquetaResolucion(true, 1080, "Auto"))
        assertEquals("Auto", formatearEtiquetaResolucion(true, null, "Auto"))
        assertEquals("480p", formatearEtiquetaResolucion(false, null, "480p"))
        assertEquals("480p", formatearEtiquetaResolucion(false, 0, "480p"))
    }

    @Test
    fun degradarDesdeAutoUsaAlturaRealOEmpiezaEn480pSiEsDesconocida() {
        val disponibles = CalidadSecundario.TODAS_POR_DEFECTO

        assertEquals(
            CalidadSecundario.P720,
            CalidadSecundario.siguienteEscalonInferior(CalidadSecundario.AUTO, disponibles, 1080),
        )
        assertEquals(
            CalidadSecundario.P480,
            CalidadSecundario.siguienteEscalonInferior(CalidadSecundario.AUTO, disponibles, 720),
        )
        assertEquals(
            CalidadSecundario.P360,
            CalidadSecundario.siguienteEscalonInferior(CalidadSecundario.AUTO, disponibles, 480),
        )
        assertNull(
            CalidadSecundario.siguienteEscalonInferior(CalidadSecundario.AUTO, disponibles, 360),
        )
        assertEquals(
            CalidadSecundario.P480,
            CalidadSecundario.siguienteEscalonInferior(CalidadSecundario.AUTO, disponibles, null),
        )
        assertEquals(
            CalidadSecundario.P480,
            CalidadSecundario.siguienteEscalonInferior(CalidadSecundario.AUTO, disponibles, 0),
        )
    }

    @Test
    fun manejarFalloSecundarioEnAutoDegradaSegunAlturaActualYQuitaDesde360p() {
        // 1080p -> 720p
        val gestor1080 = GestorMosaico(canales(2))
        gestor1080.actualizarPistasDisponibles("canal_2", pistasCompletas())
        assertTrue(gestor1080.seleccionarCalidadSecundario("canal_2", CalidadSecundario.AUTO))
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "canal_2",
                nuevaCalidad = CalidadSecundario.P720,
                aviso = "Bajamos la calidad de Canal 2 para que no se trabe",
            ),
            gestor1080.manejarFalloSecundario("canal_2", alturaActualVideo = 1080),
        )

        // 720p -> 480p
        val gestor720 = GestorMosaico(canales(2))
        gestor720.actualizarPistasDisponibles("canal_2", pistasCompletas())
        assertTrue(gestor720.seleccionarCalidadSecundario("canal_2", CalidadSecundario.AUTO))
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "canal_2",
                nuevaCalidad = CalidadSecundario.P480,
                aviso = "Bajamos la calidad de Canal 2 para que no se trabe",
            ),
            gestor720.manejarFalloSecundario("canal_2", alturaActualVideo = 720),
        )

        // 480p -> 360p
        val gestor480 = GestorMosaico(canales(2))
        gestor480.actualizarPistasDisponibles("canal_2", pistasCompletas())
        assertTrue(gestor480.seleccionarCalidadSecundario("canal_2", CalidadSecundario.AUTO))
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "canal_2",
                nuevaCalidad = CalidadSecundario.P360,
                aviso = "Bajamos la calidad de Canal 2 para que no se trabe",
            ),
            gestor480.manejarFalloSecundario("canal_2", alturaActualVideo = 480),
        )

        // 360p -> quitar
        val gestor360 = GestorMosaico(canales(2))
        gestor360.actualizarPistasDisponibles("canal_2", pistasCompletas())
        assertTrue(gestor360.seleccionarCalidadSecundario("canal_2", CalidadSecundario.AUTO))
        assertEquals(
            ResultadoDegradacion.Quitado("canal_2", MENSAJE_AVISO_DEGRADACION),
            gestor360.manejarFalloSecundario("canal_2", alturaActualVideo = 360),
        )
        assertNull(gestor360.estado.value.buscarPorLogin("canal_2"))

        // Desconocida -> 480p
        val gestorDesconocida = GestorMosaico(canales(2))
        gestorDesconocida.actualizarPistasDisponibles("canal_2", pistasCompletas())
        assertTrue(gestorDesconocida.seleccionarCalidadSecundario("canal_2", CalidadSecundario.AUTO))
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "canal_2",
                nuevaCalidad = CalidadSecundario.P480,
                aviso = "Bajamos la calidad de Canal 2 para que no se trabe",
            ),
            gestorDesconocida.manejarFalloSecundario("canal_2", alturaActualVideo = null),
        )
    }

    @Test
    fun porBufferBajaDeCalidadYSinMasEscalonesNuncaQuitaElRecuadro() {
        val gestor = GestorMosaico(canales(3))
        gestor.actualizarPistasDisponibles("canal_2", pistasCompletas())
        val porBuffer = CausaDegradacion.BufferingProlongado

        val primero = gestor.manejarFalloSecundario("canal_2", 480, causa = porBuffer)
        assertEquals(
            CalidadSecundario.P360,
            (primero as ResultadoDegradacion.CalidadReducida).nuevaCalidad,
        )
        gestor.limpiarAvisoDegradacion()

        repeat(3) {
            assertEquals(
                ResultadoDegradacion.SinMasEscalones("canal_2"),
                gestor.manejarFalloSecundario("canal_2", 360, causa = porBuffer),
            )
        }
        assertEquals(2, gestor.estado.value.secundarios.size)
        assertNull(gestor.estado.value.avisoDegradacion)

        // Un fallo del dispositivo sí lo quita, con su aviso
        val porAparato = gestor.manejarFalloSecundario("canal_2", 360, causa = CausaDegradacion.Decodificador)
        assertTrue(porAparato is ResultadoDegradacion.Quitado)
        assertEquals(MENSAJE_AVISO_DEGRADACION, gestor.estado.value.avisoDegradacion)
    }

    @Test
    fun enAutoPorBufferVaAlEscalonMasBajoYPorTironesBajaDeUnoEnUno() {
        fun gestorEnAuto() = GestorMosaico(canales(2)).apply {
            actualizarPistasDisponibles("canal_2", pistasCompletas())
            seleccionarCalidadSecundario("canal_2", CalidadSecundario.AUTO)
        }

        for (altura in listOf(1080, 720, 480, null)) {
            val resultado = gestorEnAuto().manejarFalloSecundario(
                login = "canal_2",
                alturaActualVideo = altura,
                causa = CausaDegradacion.BufferingProlongado,
            )
            assertEquals(
                CalidadSecundario.P360,
                (resultado as ResultadoDegradacion.CalidadReducida).nuevaCalidad,
            )
        }

        // Si Auto ya va en 360p o menos no se fija nada: solo queda reintentar
        assertEquals(
            ResultadoDegradacion.SinMasEscalones("canal_2"),
            gestorEnAuto().manejarFalloSecundario("canal_2", 160, causa = CausaDegradacion.BufferingProlongado),
        )

        val porTirones = gestorEnAuto().degradarPorTirones(mapOf("canal_2" to 1080))
        assertEquals(
            CalidadSecundario.P720,
            (porTirones as ResultadoDegradacion.CalidadReducida).nuevaCalidad,
        )
    }

    @Test
    fun degradarPorTironesEligeSecundarioDeMayorResolucionYAvisaConSuNombre() {
        val canalesConNombres = listOf(
            CanalMosaico("prin", "PrincipalTV"),
            CanalMosaico("sec_a", "Alfa"),
            CanalMosaico("sec_b", "Beta"),
            CanalMosaico("sec_c", "Gamma"),
        )
        val gestor = GestorMosaico(canalesConNombres)
        canalesConNombres.forEach {
            gestor.actualizarPistasDisponibles(it.login, pistasCompletas())
            gestor.actualizarEstadoRecuadro(it.login, EstadoRecuadro.Reproduciendo)
        }
        assertTrue(gestor.seleccionarCalidadSecundario("sec_a", CalidadSecundario.P360))
        assertTrue(gestor.seleccionarCalidadSecundario("sec_b", CalidadSecundario.P720))
        assertTrue(gestor.seleccionarCalidadSecundario("sec_c", CalidadSecundario.P480))

        // La elección manual no genera aviso
        assertNull(gestor.estado.value.avisoDegradacion)

        // Debe degradar a Beta (720p -> 480p) con su nombre en el aviso y mantenerlo Reproduciendo
        val paso1 = gestor.degradarPorTirones()
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "sec_b",
                nuevaCalidad = CalidadSecundario.P480,
                aviso = "Bajamos la calidad de Beta para que no se trabe",
            ),
            paso1,
        )
        assertEquals(CalidadSecundario.P480, gestor.estado.value.buscarPorLogin("sec_b")?.calidadEfectiva)
        assertEquals(EstadoRecuadro.Reproduciendo, gestor.estado.value.buscarPorLogin("sec_b")?.estado)
        assertEquals(
            "Bajamos la calidad de Beta para que no se trabe",
            gestor.estado.value.avisoDegradacion,
        )

        // El principal no se ve afectado
        assertEquals("prin", gestor.estado.value.principal?.login)
        assertEquals(CalidadSecundario.AUTO, gestor.estado.value.principal?.calidadEfectiva)
    }

    @Test
    fun bajarSecundariosUnEscalonNoQuitaANadieNiTocaAlPrincipalNiALosCaidos() {
        val gestor = GestorMosaico(canales(4))
        gestor.seleccionarCalidadSecundario("canal_2", CalidadSecundario.P720)
        gestor.marcarDesconectado("canal_4")
        val principalAntes = gestor.estado.value.principal

        assertEquals(listOf("canal_2", "canal_3"), gestor.bajarSecundariosUnEscalon())

        val estado = gestor.estado.value
        assertEquals(principalAntes, estado.principal)
        assertEquals(
            listOf(CalidadSecundario.P480, CalidadSecundario.P360, CalidadSecundario.P480),
            estado.secundarios.map { it.calidadSecundario },
        )
        assertEquals(MENSAJE_AVISO_BAJADA_DEMAS, estado.avisoDegradacion)

        // Cuando todos van en lo más bajo no cambia nada ni sale otro aviso
        assertEquals(listOf("canal_2"), gestor.bajarSecundariosUnEscalon())
        gestor.limpiarAvisoDegradacion()
        assertEquals(emptyList<String>(), gestor.bajarSecundariosUnEscalon())
        assertEquals(3, gestor.estado.value.secundarios.size)
        assertNull(gestor.estado.value.avisoDegradacion)
    }

    @Test
    fun soloSePuedeReintentarUnRecuadroDesconectadoOEnError() {
        val base = requireNotNull(GestorMosaico(canales(2)).estado.value.principal)

        assertTrue(base.copy(estado = EstadoRecuadro.Desconectado).estaCaido)
        assertTrue(base.copy(estado = EstadoRecuadro.Error).estaCaido)
        for (estado in listOf(EstadoRecuadro.Cargando, EstadoRecuadro.Buffering, EstadoRecuadro.Reproduciendo)) {
            assertFalse(base.copy(estado = estado).estaCaido)
        }
    }

    @Test
    fun degradarPorTironesNuncaDegradaNiQuitaAlPrincipal() {
        val gestor = GestorMosaico(canales(2), calidadInicialSecundarios = CalidadSecundario.P360)
        gestor.actualizarEstadoRecuadro("canal_1", EstadoRecuadro.Reproduciendo)
        gestor.actualizarEstadoRecuadro("canal_2", EstadoRecuadro.Reproduciendo)

        // Sec en 360p se quita cuando ya no puede bajar más
        val quitado = gestor.degradarPorTirones()
        assertEquals(
            ResultadoDegradacion.Quitado("canal_2", MENSAJE_AVISO_DEGRADACION),
            quitado,
        )
        assertTrue(gestor.estado.value.secundarios.isEmpty())

        // Sin secundarios, nuevos tirones se ignoran y el principal sigue intacto
        assertEquals(ResultadoDegradacion.Ignorado, gestor.degradarPorTirones())
        val principal = requireNotNull(gestor.estado.value.principal)
        assertEquals("canal_1", principal.login)
        assertEquals(CalidadSecundario.AUTO, principal.calidadEfectiva)
        assertEquals(EstadoRecuadro.Reproduciendo, principal.estado)
    }

    @Test
    fun eleccionManualSeRespetaSinAvisoYLosTironesPuedenVolverABajarla() {
        val gestor = GestorMosaico(
            canalesIniciales = listOf(
                CanalMosaico("p1", "Uno"),
                CanalMosaico("s2", "StreamerDos"),
            ),
            calidadInicialSecundarios = CalidadSecundario.P360,
        )
        assertEquals(CalidadSecundario.P360, gestor.estado.value.buscarPorLogin("s2")?.calidadEfectiva)

        gestor.actualizarPistasDisponibles("s2", pistasCompletas())
        gestor.actualizarEstadoRecuadro("s2", EstadoRecuadro.Reproduciendo)

        // Usuario sube manualmente a 720p -> se respeta y NO sale aviso
        assertTrue(gestor.seleccionarCalidadSecundario("s2", CalidadSecundario.P720))
        assertEquals(CalidadSecundario.P720, gestor.estado.value.buscarPorLogin("s2")?.calidadEfectiva)
        assertNull(gestor.estado.value.avisoDegradacion)

        // Más adelante los tirones vuelven a bajarla a 480p y sí muestran aviso con el nombre
        val resultado = gestor.degradarPorTirones()
        assertEquals(
            ResultadoDegradacion.CalidadReducida(
                login = "s2",
                nuevaCalidad = CalidadSecundario.P480,
                aviso = "Bajamos la calidad de StreamerDos para que no se trabe",
            ),
            resultado,
        )
        assertEquals(
            "Bajamos la calidad de StreamerDos para que no se trabe",
            gestor.estado.value.avisoDegradacion,
        )
    }

    @Test
    fun chatEsDelPrincipalSiTieneElSonidoYTambienSiElMosaicoEstaSilenciado() {
        val gestor = GestorMosaico(canales(3))

        assertEquals("canal_1", gestor.estado.value.canalChat?.login)
        assertEquals("Canal 1", gestor.estado.value.canalChat?.nombreVisible)

        gestor.alternarSonido("canal_1")
        assertTrue(gestor.estado.value.silenciado)
        assertEquals("canal_1", gestor.estado.value.canalChat?.login)
    }

    @Test
    fun chatEsDelSecundarioConSonidoYVuelveAlPrincipalAlSilenciar() {
        val gestor = GestorMosaico(canales(3))

        gestor.alternarSonido("canal_2")
        assertEquals("canal_2", gestor.estado.value.canalChat?.login)

        gestor.alternarSonido("canal_2")
        assertEquals("canal_1", gestor.estado.value.canalChat?.login)
    }

    @Test
    fun chatCambiaAlCambiarElPrincipalSegunDondeEsteElSonido() {
        val gestor = GestorMosaico(canales(3))

        // Sonido en el principal: al intercambiar, el sonido y el chat pasan al nuevo principal.
        gestor.intercambiarConPrincipal("canal_2")
        assertEquals("canal_2", gestor.estado.value.canalChat?.login)

        // Silenciado: el chat sigue al principal, no al que tenía el sonido.
        gestor.alternarSonido("canal_2")
        gestor.intercambiarConPrincipal("canal_1")
        assertTrue(gestor.estado.value.silenciado)
        assertEquals("canal_1", gestor.estado.value.canalChat?.login)
    }

    @Test
    fun chatPasaAlPrincipalCuandoSeQuitaElDirectoConSonido() {
        val gestor = GestorMosaico(canales(3))
        gestor.alternarSonido("canal_3")
        assertEquals("canal_3", gestor.estado.value.canalChat?.login)

        gestor.actualizarPistasDisponibles("canal_3", listOf(
            PistaVideo(alto = 360, fps = 30f, bitrate = 800_000, indiceGrupo = 0, indicePista = 0),
        ))
        gestor.seleccionarCalidadSecundario("canal_3", CalidadSecundario.P360)
        val resultado = gestor.manejarFalloSecundario("canal_3")

        assertTrue(resultado is ResultadoDegradacion.Quitado)
        assertEquals("canal_1", gestor.estado.value.canalChat?.login)
    }

    @Test
    fun sinDirectosNoHayCanalDeChat() {
        assertNull(GestorMosaico(emptyList()).estado.value.canalChat)
    }

    @Test
    fun chatArrancaOcultoConLosAjustesPorDefecto() {
        val estado = GestorMosaico(canales(3)).estado.value

        assertFalse(estado.chatVisible)
        assertEquals(PosicionSecundarios.Abajo, estado.posicionSecundariosConChat)
        assertEquals(PosicionSecundarios.Derecha, estado.posicionEnUso)
    }

    @Test
    fun alternarChatCambiaLaVisibilidadYNoCierraElMenu() {
        val gestor = GestorMosaico(canales(3))
        gestor.abrirMenuOpciones("canal_2")

        assertTrue(gestor.alternarChat())
        assertTrue(gestor.estado.value.chatVisible)
        assertEquals("canal_2", gestor.estado.value.menuOpcionesLogin)

        assertFalse(gestor.alternarChat())
        assertFalse(gestor.estado.value.chatVisible)
        assertEquals("canal_2", gestor.estado.value.menuOpcionesLogin)
    }

    @Test
    fun posicionConChatEsAparteYLaOpcionCambiaLaQueEstaEnUso() {
        val gestor = GestorMosaico(
            canales(3),
            posicionInicial = PosicionSecundarios.Izquierda,
            posicionInicialConChat = PosicionSecundarios.Arriba,
        )

        // Sin chat rota la normal y deja la del chat intacta.
        assertEquals(PosicionSecundarios.Arriba, gestor.siguientePosicion())
        assertEquals(PosicionSecundarios.Arriba, gestor.estado.value.posicionSecundarios)
        assertEquals(PosicionSecundarios.Arriba, gestor.estado.value.posicionSecundariosConChat)

        gestor.alternarChat()
        assertEquals(PosicionSecundarios.Arriba, gestor.estado.value.posicionEnUso)
        assertEquals(PosicionSecundarios.Derecha, gestor.siguientePosicion())
        assertEquals(PosicionSecundarios.Derecha, gestor.estado.value.posicionEnUso)
        assertEquals(PosicionSecundarios.Arriba, gestor.estado.value.posicionSecundarios)

        // Al quitar el chat vuelve la otra.
        gestor.alternarChat()
        assertEquals(PosicionSecundarios.Arriba, gestor.estado.value.posicionEnUso)
        assertEquals(PosicionSecundarios.Derecha, gestor.estado.value.posicionSecundariosConChat)
    }

    @Test
    fun posicionYChatInicialesSeRespetan() {
        val estado = GestorMosaico(
            canales(2),
            chatVisibleInicial = true,
            posicionInicialConChat = PosicionSecundarios.Izquierda,
        ).estado.value

        assertTrue(estado.chatVisible)
        assertEquals(PosicionSecundarios.Izquierda, estado.posicionEnUso)
    }

    @Test
    fun agregarConUnoDosYTresDirectosAnadeAlFinalConCalidadInicialRecomendada() {
        val gestor = GestorMosaico(
            canalesIniciales = canales(1),
            calidadInicialSecundarios = CalidadSecundario.P360,
        )

        assertTrue(gestor.agregar(CanalMosaico("canal_2", "Canal 2")))
        assertEquals(listOf("canal_2"), gestor.estado.value.secundarios.map { it.login })
        assertEquals(CalidadSecundario.P360, gestor.estado.value.buscarPorLogin("canal_2")?.calidadSecundario)

        assertTrue(gestor.agregar(CanalMosaico("canal_3", "Canal 3")))
        assertEquals(listOf("canal_2", "canal_3"), gestor.estado.value.secundarios.map { it.login })
        assertEquals(CalidadSecundario.P360, gestor.estado.value.buscarPorLogin("canal_3")?.calidadSecundario)

        assertTrue(gestor.agregar(CanalMosaico("canal_4", "Canal 4")))
        val estadoFinal = gestor.estado.value
        assertEquals("canal_1", estadoFinal.principal?.login)
        assertEquals(listOf("canal_2", "canal_3", "canal_4"), estadoFinal.secundarios.map { it.login })
        assertTrue(estadoFinal.secundarios.all { !it.esPrincipal && it.calidadSecundario == CalidadSecundario.P360 })
        assertEquals(EstadoRecuadro.Cargando, estadoFinal.buscarPorLogin("canal_4")?.estado)

        // También usa la calidad inicial recomendada si llega después de iniciar el gestor.
        val gestorTardio = GestorMosaico(canales(2))
        gestorTardio.aplicarCalidadInicialRecomendada(CalidadSecundario.P360)
        assertTrue(gestorTardio.agregar(CanalMosaico("nuevo", "Nuevo")))
        assertEquals(CalidadSecundario.P360, gestorTardio.estado.value.buscarPorLogin("nuevo")?.calidadSecundario)
    }

    @Test
    fun agregarRechazaElQuintoRepetidosSinMayusculasYVacios() {
        val gestor = GestorMosaico(canales(2))
        val antes = gestor.estado.value

        assertFalse(gestor.agregar(CanalMosaico("", "Vacío")))
        assertFalse(gestor.agregar(CanalMosaico("   ", "Solo espacios")))
        assertFalse(gestor.agregar(CanalMosaico("CANAL_1", "Principal repetido")))
        assertFalse(gestor.agregar(CanalMosaico("Canal_2", "Secundario repetido")))
        assertFalse(gestor.agregar(CanalMosaico("  canal_2  ", "Con espacios")))
        assertEquals(antes, gestor.estado.value)

        assertTrue(gestor.agregar(CanalMosaico("canal_3", "Canal 3")))
        assertTrue(gestor.agregar(CanalMosaico("canal_4", "Canal 4")))
        val conCuatro = gestor.estado.value

        assertFalse(gestor.agregar(CanalMosaico("canal_5", "Quinto")))
        assertEquals(conCuatro, gestor.estado.value)
    }

    @Test
    fun agregarNoCambiaPrincipalNiSonidoYEnSilencioSigueEnSilencio() {
        // Sonido en secundario: se conserva en ese secundario y el nuevo entra sin sonido.
        val conSonidoSecundario = GestorMosaico(canales(2))
        conSonidoSecundario.darSonido("canal_2")

        assertTrue(conSonidoSecundario.agregar(CanalMosaico("canal_3", "Canal 3")))
        val estadoSonido = conSonidoSecundario.estado.value
        assertEquals("canal_1", estadoSonido.principal?.login)
        assertEquals("canal_2", estadoSonido.loginConSonido)
        assertEquals(1f, estadoSonido.buscarPorLogin("canal_2")?.volumen)
        assertEquals(0f, estadoSonido.buscarPorLogin("canal_1")?.volumen)
        assertEquals(0f, estadoSonido.buscarPorLogin("canal_3")?.volumen)
        assertFalse(requireNotNull(estadoSonido.buscarPorLogin("canal_3")).tieneSonido)

        // Todo silenciado: sigue en silencio al agregar.
        val silenciado = GestorMosaico(canales(2))
        silenciado.alternarSonido("canal_1")
        assertTrue(silenciado.estado.value.silenciado)

        assertTrue(silenciado.agregar(CanalMosaico("canal_3", "Canal 3")))
        val estadoSilencio = silenciado.estado.value
        assertEquals("canal_1", estadoSilencio.principal?.login)
        assertTrue(estadoSilencio.silenciado)
        assertNull(estadoSilencio.loginConSonido)
        assertTrue(estadoSilencio.todosLosRecuadros.all { it.volumen == 0f && !it.tieneSonido })
    }

    @Test
    fun agregarCierraPanelYMenus() {
        val gestor = GestorMosaico(canales(2))
        gestor.abrirMenuOpciones("canal_1")
        gestor.abrirSelectorCalidad("canal_1")
        assertTrue(gestor.estado.value.hayMenuAbierto)

        assertTrue(gestor.agregar(CanalMosaico("canal_3", "Canal 3")))
        val trasMenus = gestor.estado.value
        assertFalse(trasMenus.hayMenuAbierto)
        assertFalse(trasMenus.panelAgregarAbierto)
        assertNull(trasMenus.menuOpcionesLogin)
        assertNull(trasMenus.selectorCalidadLogin)

        assertTrue(gestor.abrirPanelAgregar())
        assertTrue(gestor.estado.value.panelAgregarAbierto)
        assertTrue(gestor.agregar(CanalMosaico("canal_4", "Canal 4")))
        val trasPanel = gestor.estado.value
        assertFalse(trasPanel.hayMenuAbierto)
        assertFalse(trasPanel.panelAgregarAbierto)
        assertNull(trasPanel.menuOpcionesLogin)
        assertNull(trasPanel.selectorCalidadLogin)
    }

    @Test
    fun abrirYCerrarPanelAgregarActualizaPanelAbiertoYHayMenuAbierto() {
        val gestor = GestorMosaico(canales(3))
        assertFalse(gestor.estado.value.panelAgregarAbierto)
        assertFalse(gestor.estado.value.hayMenuAbierto)

        gestor.abrirMenuOpciones("canal_2")
        assertTrue(gestor.abrirPanelAgregar())
        val abierto = gestor.estado.value
        assertTrue(abierto.panelAgregarAbierto)
        assertTrue(abierto.hayMenuAbierto)
        assertNull(abierto.menuOpcionesLogin)
        assertNull(abierto.selectorCalidadLogin)

        gestor.cerrarPanelAgregar()
        val cerrado = gestor.estado.value
        assertFalse(cerrado.panelAgregarAbierto)
        assertFalse(cerrado.hayMenuAbierto)

        // Con 4 directos no abre el panel.
        assertTrue(gestor.agregar(CanalMosaico("canal_4", "Canal 4")))
        assertFalse(gestor.abrirPanelAgregar())
        assertFalse(gestor.estado.value.panelAgregarAbierto)
        assertFalse(gestor.estado.value.hayMenuAbierto)
    }

    @Test
    fun quitarYVolverAAgregarElMismoCanalFunciona() {
        val gestor = GestorMosaico(canales(3))

        assertTrue(gestor.quitar("canal_2"))
        assertEquals(listOf("canal_3"), gestor.estado.value.secundarios.map { it.login })

        assertTrue(gestor.agregar(CanalMosaico("canal_2", "Canal 2")))
        assertEquals(listOf("canal_3", "canal_2"), gestor.estado.value.secundarios.map { it.login })
        assertEquals("canal_1", gestor.estado.value.principal?.login)

        // También si el quitado era el principal: vuelve como secundario al final.
        assertTrue(gestor.quitar("canal_1"))
        assertEquals("canal_3", gestor.estado.value.principal?.login)
        assertTrue(gestor.agregar(CanalMosaico("canal_1", "Canal 1")))
        assertEquals("canal_3", gestor.estado.value.principal?.login)
        assertEquals(listOf("canal_2", "canal_1"), gestor.estado.value.secundarios.map { it.login })
    }
}
