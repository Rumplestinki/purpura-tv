package dev.purpura.tv.ui.comun

import dev.purpura.tv.ui.buscar.AccionTarjetaCanal
import dev.purpura.tv.ui.buscar.decidirAccionCanalBusqueda
import dev.purpura.tv.ui.buscar.resolverAccionLargaCanal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DecisionTarjetaCanalTest {

    @Test
    fun okCortoEnDirectoSiempreAbreDirecto() {
        assertEquals(
            AccionTarjetaDirecto.ABRIR_DIRECTO,
            decidirAccionDirecto(idCanal = "123", tieneAccionLarga = true, esPulsacionLarga = false),
        )
        assertEquals(
            AccionTarjetaDirecto.ABRIR_DIRECTO,
            decidirAccionDirecto(idCanal = null, tieneAccionLarga = true, esPulsacionLarga = false),
        )
        assertEquals(
            AccionTarjetaDirecto.ABRIR_DIRECTO,
            decidirAccionDirecto(idCanal = "123", tieneAccionLarga = false, esPulsacionLarga = false),
        )
    }

    @Test
    fun okLargoEnDirectoSoloAbrePaginaSiHayIdYAccion() {
        assertEquals(
            AccionTarjetaDirecto.ABRIR_PAGINA_CANAL,
            decidirAccionDirecto(idCanal = "123", tieneAccionLarga = true, esPulsacionLarga = true),
        )
        assertEquals(
            AccionTarjetaDirecto.ABRIR_DIRECTO,
            decidirAccionDirecto(idCanal = null, tieneAccionLarga = true, esPulsacionLarga = true),
        )
        assertEquals(
            AccionTarjetaDirecto.ABRIR_DIRECTO,
            decidirAccionDirecto(idCanal = "", tieneAccionLarga = true, esPulsacionLarga = true),
        )
        assertEquals(
            AccionTarjetaDirecto.ABRIR_DIRECTO,
            decidirAccionDirecto(idCanal = "   ", tieneAccionLarga = true, esPulsacionLarga = true),
        )
        assertEquals(
            AccionTarjetaDirecto.ABRIR_DIRECTO,
            decidirAccionDirecto(idCanal = "123", tieneAccionLarga = false, esPulsacionLarga = true),
        )
    }

    @Test
    fun resolverAccionLargaDirectoDevuelveNullSinIdOSinCallback() {
        val accion = {}
        assertSame(accion, resolverAccionLargaDirecto(idCanal = "459331509", onMantenerOk = accion))
        assertNull(resolverAccionLargaDirecto(idCanal = null, onMantenerOk = accion))
        assertNull(resolverAccionLargaDirecto(idCanal = "", onMantenerOk = accion))
        assertNull(resolverAccionLargaDirecto(idCanal = "  ", onMantenerOk = accion))
        assertNull(resolverAccionLargaDirecto(idCanal = "459331509", onMantenerOk = null))
    }

    @Test
    fun buscarEnVivoDistingueCortoYLargoYDesconectadoSiempreAbrePagina() {
        assertEquals(
            AccionTarjetaCanal.ABRIR_DIRECTO,
            decidirAccionCanalBusqueda(enVivo = true, esPulsacionLarga = false),
        )
        assertEquals(
            AccionTarjetaCanal.ABRIR_PAGINA_CANAL,
            decidirAccionCanalBusqueda(enVivo = true, esPulsacionLarga = true),
        )
        assertEquals(
            AccionTarjetaCanal.ABRIR_PAGINA_CANAL,
            decidirAccionCanalBusqueda(enVivo = false, esPulsacionLarga = false),
        )
        assertEquals(
            AccionTarjetaCanal.ABRIR_PAGINA_CANAL,
            decidirAccionCanalBusqueda(enVivo = false, esPulsacionLarga = true),
        )
    }

    @Test
    fun resolverAccionLargaCanalDevuelveNullSinIdOSinCallback() {
        val accion = {}
        assertSame(accion, resolverAccionLargaCanal(idCanal = "83232866", onMantenerOk = accion))
        assertNull(resolverAccionLargaCanal(idCanal = "", onMantenerOk = accion))
        assertNull(resolverAccionLargaCanal(idCanal = "   ", onMantenerOk = accion))
        assertNull(resolverAccionLargaCanal(idCanal = "83232866", onMantenerOk = null))
    }
}
