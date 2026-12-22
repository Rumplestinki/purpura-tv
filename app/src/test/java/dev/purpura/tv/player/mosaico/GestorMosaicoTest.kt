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
    fun menuPrincipalSeAbreYCierraSinInterferirConSelectorDeCalidad() {
        val gestor = GestorMosaico(canales(3))

        assertFalse(gestor.estado.value.menuPrincipalAbierto)
        assertTrue(gestor.abrirMenuPrincipal())
        assertTrue(gestor.estado.value.menuPrincipalAbierto)
        assertNull(gestor.estado.value.selectorCalidadLogin)

        assertTrue(gestor.abrirSelectorCalidad("canal_2"))
        assertFalse(gestor.estado.value.menuPrincipalAbierto)
        assertEquals("canal_2", gestor.estado.value.selectorCalidadLogin)

        assertTrue(gestor.abrirMenuPrincipal())
        assertTrue(gestor.estado.value.menuPrincipalAbierto)
        assertNull(gestor.estado.value.selectorCalidadLogin)

        gestor.cerrarMenuPrincipal()
        assertFalse(gestor.estado.value.menuPrincipalAbierto)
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
}
