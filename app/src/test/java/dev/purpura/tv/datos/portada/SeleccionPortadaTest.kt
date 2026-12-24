package dev.purpura.tv.datos.portada

import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.modelo.Directo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeleccionPortadaTest {

    private val todo = PlanFila(MotivoFila.EnTendencia, acepta = { true })
    private fun deCategoria(id: String) = PlanFila(MotivoFila.DeCategoria(categoria(id)), setOf(id))

    private fun componer(
        bolsa: List<Directo>,
        vararg planes: PlanFila,
        excluidos: Set<String> = emptySet(),
        delCarrusel: Set<String> = emptySet(),
    ) = componerFilas(ordenarBolsa(bolsa), planes.toList(), "es", excluidos, delCarrusel)

    @Test
    fun unCanalSaleSoloEnLaPrimeraFilaQueLoAcepta() {
        val filas = componer(directos("a", 6, "1") + directos("b", 6, "2"), deCategoria("1"), todo)

        assertEquals(directos("a", 6).map { it.login }, filas[0].logins)
        assertEquals(directos("b", 6).map { it.login }, filas[1].logins)
    }

    @Test
    fun losSeguidosNoSalenAunqueCambienLasMayusculas() {
        val bolsa = directos("a", 5) + directo("Seguido", espectadores = 9_000)

        assertEquals(5, componer(bolsa, todo, excluidos = setOf("seguido")).single().directos.size)
    }

    @Test
    fun laFilaCortaNoSaleNiGastaCanales() {
        val filas = componer(directos("a", 3, "1") + directos("b", 1, "2"), deCategoria("1"), todo)

        assertEquals(listOf("tendencia"), filas.map { it.id })
        assertEquals(4, filas.single().directos.size)
    }

    @Test
    fun unCanalDelCarruselNoSaleEnLasFilas() {
        val filas = componer(directos("a", 6, "1"), todo, delCarrusel = setOf("a-1", "a-2"))

        assertEquals(listOf("a-3", "a-4", "a-5", "a-6"), filas.single().logins)
    }

    @Test
    fun siSinElCarruselLaFilaNoLlegaAlMinimoSeCompletaAlFinalConLoJusto() {
        val filas = componer(directos("a", 6, "1"), todo, delCarrusel = setOf("a-1", "a-2", "a-3"))
        assertEquals(listOf("a-4", "a-5", "a-6", "a-1"), filas.single().logins)

        assertTrue(componer(directos("a", 3, "1"), todo, delCarrusel = setOf("a-1")).isEmpty())
    }

    @Test
    fun loConservadoTampocoRepiteElCarruselNuevo() {
        val previa = Portada(filas = listOf(fila("1", "a"), fila("2", "b", cuantos = 4)))
        val nueva = Portada(destacados = directos("a", 1) + directos("b", 1))

        val portada = fusionarPortadas(previa, nueva, conservar = true, seguidos = emptySet())

        assertEquals(listOf("a-2", "a-3", "a-4", "a-5", "a-6"), portada.filas[0].logins)
        assertEquals(listOf("b-2", "b-3", "b-4", "b-1"), portada.filas[1].logins)
    }

    @Test
    fun comoMuchoVeintePorFila() {
        assertEquals(20, componer(directos("a", 50), todo).single().directos.size)
    }

    @Test
    fun conPocoEnTuIdiomaSeCompletaAlFinalConLoDemas() {
        val filas = componer(directos("es", 3, desde = 50) + directos("en", 30, desde = 9_000, idioma = "en"), todo)

        assertEquals(listOf("es-1", "es-2", "es-3", "en-1"), filas.single().logins.take(4))
        assertEquals(20, filas.single().directos.size)
    }

    @Test
    fun conBastanteEnTuIdiomaNoSeMezclaNada() {
        val filas = componer(directos("es", 10, desde = 50) + directos("en", 30, idioma = "en"), todo)

        assertTrue(filas.single().directos.all { it.idioma == "es" })
    }

    @Test
    fun laFilaDeTuIdiomaNuncaSeCompletaConOtros() {
        val plan = PlanFila(MotivoFila.EnTuIdioma("es"), soloIdioma = true, acepta = { true })

        assertTrue(componer(directos("es", 3) + directos("en", 30, idioma = "en"), plan).isEmpty())
    }

    @Test
    fun alternarNoDejaQueUnaCategoriaLleneLaFila() {
        val bolsa = ordenarBolsa(directos("a", 3, "1", desde = 900) + directos("b", 2, "2", desde = 100))

        assertEquals(listOf("a-1", "b-1", "a-2", "b-2", "a-3"), alternarPorCategoria(bolsa).map { it.login })
    }

    @Test
    fun losDestacadosSonDeTusCategoriasYDosPorCategoria() {
        val bolsa = ordenarBolsa(
            directos("ajeno", 5, "9", desde = 9_000) +
                directos("a", 5, "1") + directos("b", 5, "2") + directos("c", 5, "3") +
                directos("en", 5, "1", desde = 99_000, idioma = "en"),
        )

        val destacados = elegirDestacados(bolsa, setOf("1", "2", "3"), "es", excluidos = setOf("a-1"))

        assertEquals(setOf("a-2", "a-3", "b-1", "b-2", "c-1", "c-2"), destacados.map { it.login }.toSet())
    }

    @Test
    fun lasCategoriasFrecuentesVanPorCanalesYLuegoPorEspectadores() {
        val seguidos = directos("a", 1, "1", desde = 100) + directos("b", 2, "2", desde = 50) +
            directos("c", 1, "3", desde = 5_000) + directo("sin").copy(idCategoria = null)

        assertEquals(listOf("2", "3", "1"), categoriasFrecuentes(seguidos).map { it.id })
    }

    @Test
    fun lasFilasDeCategoriaSeConservanMientrasSeanTuyas() {
        val elegidas = elegirCategoriasConFila(
            previas = listOf(categoria("8"), categoria("3")),
            mias = listOf(categoria("1"), categoria("2"), categoria("3")),
            masVistas = listOf(categoria("9")),
            maximo = 3,
        )

        assertEquals(listOf("3", "1", "2"), elegidas.map { it.id })
    }

    @Test
    fun intercalarSeparaLasDeCategoria() {
        assertEquals(listOf("a", "1", "b", "2", "c", "3", "4"), intercalar(listOf("a", "b", "c"), listOf("1", "2", "3", "4")))
        assertEquals(listOf("a", "1", "b"), intercalar(listOf("a", "b"), listOf("1")))
        assertEquals(listOf("1"), intercalar(emptyList(), listOf("1")))
    }

    @Test
    fun reconoceLasEtiquetasDeDrops() {
        for (etiqueta in listOf("DropsActivados", "DropsEnabled", "Drops", "drop", "DROPSON", "DropsAtivados")) {
            assertTrue(etiqueta, tieneDrops(directo("a", etiquetas = listOf("Español", etiqueta))))
        }
        for (etiqueta in listOf("NoDrops", "DropsOff", "DropsDesactivados", "Raindrops", "Dropshot")) {
            assertFalse(etiqueta, tieneDrops(directo("a", etiquetas = listOf(etiqueta))))
        }
    }

    @Test
    fun losClipsVanPorVistasConTuIdiomaDelanteYUnoPorCanal() {
        val clips = listOf(
            clip("en", "1", 9_000, idioma = "en"),
            clip("es-poco", "2", 5),
            clip("es-mucho", "3", 50),
            clip("repetido", "3", 40),
            clip("seguido", "4", 80),
            clip("sin-perfil", "5", 70),
        )
        val perfiles = listOf("1", "2", "3", "4").associateWith { PerfilBreve("canal-$it", "foto-$it", true) }

        val elegidos = elegirClips(clips, perfiles, "es", excluidos = setOf("canal-4"))

        assertEquals(listOf("es-mucho", "es-poco", "en"), elegidos.map { it.clip.id })
        assertEquals("canal-3", elegidos.first().loginCanal)
        assertEquals("foto-3", elegidos.first().avatarUrl)
    }

    @Test
    fun alFusionarCadaFilaSigueEnSuSitioYLasNuevasVanAlFinal() {
        val previa = Portada(filas = listOf(fila("1", "a"), fila("2", "b"), fila("3", "c")))
        val nueva = Portada(filas = listOf(fila("4", "d"), fila("3", "e"), fila("1", "f")))

        val portada = fusionarPortadas(previa, nueva, conservar = false, seguidos = emptySet())

        assertEquals(listOf("categoria-1", "categoria-3", "categoria-4"), portada.filas.map { it.id })
        assertEquals("f-1", portada.filas.first().logins.first())
    }

    @Test
    fun conFallosSeConservaLoAnteriorSinRepetirCanales() {
        val previa = Portada(filas = listOf(fila("1", "a"), fila("2", "b"), fila("3", "c", cuantos = 4)))
        val nueva = Portada(filas = listOf(FilaPortada.DeDirectos(fila("1", "x").motivo, directos("b", 1) + directos("c", 1))))

        val portada = fusionarPortadas(previa, nueva, conservar = true, seguidos = setOf("b-2"))

        // La 3 se queda con tres canales y ya no sale.
        assertEquals(listOf("categoria-1", "categoria-2"), portada.filas.map { it.id })
        assertEquals(listOf("b-3", "b-4", "b-5", "b-6"), portada.filas.last().logins)
    }

    @Test
    fun losNombresDeLosTemasCabenEnUnaPeticion() {
        val nombres = TemaPortada.entries.flatMap { it.nombres }

        assertTrue(nombres.size <= 80)
        assertEquals(nombres.size, nombres.map(::normalizarEtiqueta).toSet().size)
    }

    private fun fila(id: String, prefijo: String, cuantos: Int = 6) =
        FilaPortada.DeDirectos(MotivoFila.DeCategoria(categoria(id)), directos(prefijo, cuantos))
}
