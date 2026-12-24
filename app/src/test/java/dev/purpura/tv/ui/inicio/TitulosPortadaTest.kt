package dev.purpura.tv.ui.inicio

import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.portada.MotivoFila
import dev.purpura.tv.datos.portada.TemaPortada
import dev.purpura.tv.datos.portada.etiquetasDePais
import dev.purpura.tv.ui.comun.TituloFila
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TitulosPortadaTest {

    @Test
    fun `lo que va entre corchetes es la parte resaltada`() {
        assertEquals(
            TituloFila("", "Canales en vivo", "que podrían gustarte"),
            partirTitulo("[Canales en vivo] que podrían gustarte", ""),
        )
        assertEquals(TituloFila("Canales de", "Minecraft"), partirTitulo("Canales de [%1\$s]", "Minecraft"))
        assertEquals(TituloFila("Sin marcas"), partirTitulo("Sin marcas", ""))
    }

    @Test
    fun `un nombre con corchetes o signos no rompe el titulo`() {
        assertEquals(TituloFila("Canales de", "A]B[ \$1"), partirTitulo("Canales de [%1\$s]", "A]B[ \$1"))
    }

    @Test
    fun `cada pais con etiquetas tiene su titulo y los demas salen como tu idioma`() {
        val letras = 'A'..'Z'
        val paises = letras.flatMap { a -> letras.map { b -> "$a$b" } }
        val conTabla = paises.filter { etiquetasDePais(it).isNotEmpty() }
        val titulos = conTabla.map { textoTituloDe(MotivoFila.DeTuPais(it)).plantilla }

        titulos.forEach { assertNotEquals(R.string.inicio_fila_en_tu_idioma, it) }
        assertEquals(conTabla.size, titulos.toSet().size)
        assertEquals(R.string.inicio_fila_en_tu_idioma, textoTituloDe(MotivoFila.DeTuPais("JP")).plantilla)
        assertEquals(R.string.inicio_fila_pais_mx, textoTituloDe(MotivoFila.DeTuPais("MX")).plantilla)
    }

    @Test
    fun `cada motivo tiene un titulo distinto`() {
        val motivos = listOf(
            MotivoFila.PodrianGustarte,
            MotivoFila.EnTuIdioma("es"),
            MotivoFila.CategoriasParaTi,
            MotivoFila.Drops,
            MotivoFila.DeCategoria(Categoria("1", "Minecraft", null)),
            MotivoFila.EnTendencia,
            MotivoFila.ClipsPopulares,
        ) + TemaPortada.entries.map { MotivoFila.DeTema(it) }
        assertEquals(motivos.size, motivos.map { textoTituloDe(it).plantilla }.toSet().size)
    }
}
