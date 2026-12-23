package dev.purpura.tv.ui.reproductor

import dev.purpura.tv.datos.chat.AvisoChat
import dev.purpura.tv.datos.chat.ColorAnuncio
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.PlanSuscripcion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextosAvisoChatTest {

    private val textos = object : ProveedorTextosAviso {
        override fun plan(plan: PlanSuscripcion): String = when (plan) {
            PlanSuscripcion.PRIME -> "Prime"
            PlanSuscripcion.NIVEL_1 -> "Nivel 1"
            PlanSuscripcion.NIVEL_2 -> "Nivel 2"
            PlanSuscripcion.NIVEL_3 -> "Nivel 3"
        }

        override fun alguienAnonimo(): String = "Alguien anónimo"
        override fun suscripcionNueva(plan: String): String = "se suscribió con $plan"
        override fun suscripcionRenovada(plan: String, meses: Int): String =
            if (meses == 1) "renovó con $plan\u00A0· $meses mes" else "renovó con $plan\u00A0· $meses meses"

        override fun suscripcionRacha(mesesSeguidos: Int): String =
            if (mesesSeguidos == 1) "($mesesSeguidos seguido)" else "($mesesSeguidos seguidos)"

        override fun regaloIndividual(plan: String, destinatario: String): String =
            "regaló una suscripción $plan a $destinatario"

        override fun regaloUnoSinDestinatario(plan: String): String =
            "regaló una suscripción $plan"

        override fun regaloCantidad(cantidad: Int, plan: String): String =
            if (cantidad == 1) "regaló $cantidad suscripción $plan" else "regaló $cantidad suscripciones $plan"

        override fun rachaDirectos(directos: Int): String =
            if (directos == 1) {
                "lleva $directos directo seguido viendo el canal"
            } else {
                "lleva $directos directos seguidos viendo el canal"
            }

        override fun raid(espectadores: Int, espectadoresFormateados: String): String =
            if (espectadores == 1) {
                "llegó con una raid de $espectadoresFormateados persona"
            } else {
                "llegó con una raid de $espectadoresFormateados personas"
            }

        override fun anuncio(): String = "Anuncio"
        override fun duracion(duracion: DuracionSancion): String = when (duracion.unidad) {
            UnidadDuracion.SEGUNDOS -> "${duracion.cantidad} s"
            UnidadDuracion.MINUTOS -> "${duracion.cantidad} min"
            UnidadDuracion.HORAS -> "${duracion.cantidad} h"
            UnidadDuracion.DIAS -> if (duracion.cantidad == 1L) "1 día" else "${duracion.cantidad} días"
        }

        override fun timeout(duracion: String, usuario: String): String = "Timeout de $duracion a $usuario"
        override fun timeoutSinUsuario(duracion: String): String = "Timeout de $duracion"
        override fun ban(usuario: String): String = "Ban a $usuario"
        override fun banSinUsuario(): String = "Ban"
        override fun timeoutGrupo(usuario: String, otros: Int): String = "Timeout a $usuario y $otros más"
        override fun banGrupo(usuario: String, otros: Int): String = "Ban a $usuario y $otros más"
        override fun chatBorrado(): String = "Se borró el chat"
    }

    private fun mensajeBase(
        usuario: String = "Ana",
        login: String = usuario.lowercase(),
        aviso: AvisoChat,
    ) = MensajeChat(
        id = "id-1",
        usuario = usuario,
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        login = login,
        aviso = aviso,
    )

    @Test
    fun calcularDuracionSancionCubreTodasLasUnidadesYLímites() {
        assertEquals(DuracionSancion(1L, UnidadDuracion.SEGUNDOS), calcularDuracionSancion(0L))
        assertEquals(DuracionSancion(1L, UnidadDuracion.SEGUNDOS), calcularDuracionSancion(-10L))
        assertEquals(DuracionSancion(45L, UnidadDuracion.SEGUNDOS), calcularDuracionSancion(45L))
        assertEquals(DuracionSancion(59L, UnidadDuracion.SEGUNDOS), calcularDuracionSancion(59L))
        assertEquals(DuracionSancion(1L, UnidadDuracion.MINUTOS), calcularDuracionSancion(60L))
        assertEquals(DuracionSancion(10L, UnidadDuracion.MINUTOS), calcularDuracionSancion(600L))
        assertEquals(DuracionSancion(59L, UnidadDuracion.MINUTOS), calcularDuracionSancion(3_599L))
        assertEquals(DuracionSancion(1L, UnidadDuracion.HORAS), calcularDuracionSancion(3_600L))
        assertEquals(DuracionSancion(23L, UnidadDuracion.HORAS), calcularDuracionSancion(86_399L))
        assertEquals(DuracionSancion(1L, UnidadDuracion.DIAS), calcularDuracionSancion(86_400L))
        assertEquals(DuracionSancion(7L, UnidadDuracion.DIAS), calcularDuracionSancion(604_800L))
    }

    @Test
    fun suscripcionNuevaMuestraPlanSinMeses() {
        val prime = AvisoChat.Suscripcion(PlanSuscripcion.PRIME, meses = 1, mesesSeguidos = null)
        val nivel1 = AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 1, mesesSeguidos = null)

        val encPrime = resolverEncabezadoAviso(mensajeBase(aviso = prime), prime, textos)
        val encNivel1 = resolverEncabezadoAviso(mensajeBase(aviso = nivel1), nivel1, textos)

        assertEquals("Ana", encPrime.autorNegrita)
        assertEquals("se suscribió con Prime", encPrime.texto)
        assertEquals("se suscribió con Nivel 1", encNivel1.texto)
    }

    @Test
    fun renovacionMuestraMesesYRachaSiExiste() {
        val sinRacha = AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 14, mesesSeguidos = null)
        val conRacha = AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 14, mesesSeguidos = 3)
        val conRachaUno = AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_3, meses = 2, mesesSeguidos = 1)

        val textoSinRacha = resolverEncabezadoAviso(mensajeBase(aviso = sinRacha), sinRacha, textos).texto
        assertEquals("renovó con Nivel 1\u00A0· 14 meses", textoSinRacha)
        assertTrue(textoSinRacha.contains("\u00A0·"))
        assertFalse(textoSinRacha.contains(" ·"))

        assertEquals(
            "renovó con Nivel 1\u00A0· 14 meses (3 seguidos)",
            resolverEncabezadoAviso(mensajeBase(aviso = conRacha), conRacha, textos).texto,
        )
        assertEquals(
            "renovó con Nivel 3\u00A0· 2 meses (1 seguido)",
            resolverEncabezadoAviso(mensajeBase(aviso = conRachaUno), conRachaUno, textos).texto,
        )
    }

    @Test
    fun regaloIndividualYMultipleConYSinAnonimo() {
        val individual = AvisoChat.RegaloSuscripcion(
            plan = PlanSuscripcion.NIVEL_1,
            cantidad = 1,
            destinatario = "Luis",
            anonimo = false,
        )
        val encInd = resolverEncabezadoAviso(mensajeBase(aviso = individual), individual, textos)
        assertEquals("Ana", encInd.autorNegrita)
        assertFalse(encInd.esAutorAnonimo)
        assertEquals("regaló una suscripción Nivel 1 a Luis", encInd.texto)

        val multiple = AvisoChat.RegaloSuscripcion(
            plan = PlanSuscripcion.NIVEL_1,
            cantidad = 50,
            destinatario = null,
            anonimo = false,
        )
        val encMult = resolverEncabezadoAviso(mensajeBase(aviso = multiple), multiple, textos)
        assertEquals("Ana", encMult.autorNegrita)
        assertEquals("regaló 50 suscripciones Nivel 1", encMult.texto)

        val anonPorBandera = individual.copy(anonimo = true)
        val encAnonFlag = resolverEncabezadoAviso(mensajeBase(aviso = anonPorBandera), anonPorBandera, textos)
        assertEquals("Alguien anónimo", encAnonFlag.autorNegrita)
        assertTrue(encAnonFlag.esAutorAnonimo)
        assertEquals("regaló una suscripción Nivel 1 a Luis", encAnonFlag.texto)

        val anonPorLogin = multiple.copy(anonimo = false)
        val msgAnonLogin = mensajeBase(
            usuario = "AnAnonymousGifter",
            login = LOGIN_REGALADOR_ANONIMO,
            aviso = anonPorLogin,
        )
        val encAnonLogin = resolverEncabezadoAviso(msgAnonLogin, anonPorLogin, textos)
        assertEquals("Alguien anónimo", encAnonLogin.autorNegrita)
        assertTrue(encAnonLogin.esAutorAnonimo)
        assertEquals("regaló 50 suscripciones Nivel 1", encAnonLogin.texto)

        val unoSinDestinatario = AvisoChat.RegaloSuscripcion(
            plan = PlanSuscripcion.NIVEL_2,
            cantidad = 1,
            destinatario = null,
            anonimo = false,
        )
        assertEquals(
            "regaló una suscripción Nivel 2",
            resolverEncabezadoAviso(mensajeBase(aviso = unoSinDestinatario), unoSinDestinatario, textos).texto,
        )
    }

    @Test
    fun rachaRaidAnuncioSancionesChatBorradoYOtro() {
        val racha = AvisoChat.Racha(directos = 5)
        val encRacha = resolverEncabezadoAviso(mensajeBase(aviso = racha), racha, textos)
        assertEquals("Ana", encRacha.autorNegrita)
        assertEquals("lleva 5 directos seguidos viendo el canal", encRacha.texto)

        val rachaUno = AvisoChat.Racha(directos = 1)
        assertEquals(
            "lleva 1 directo seguido viendo el canal",
            resolverEncabezadoAviso(mensajeBase(aviso = rachaUno), rachaUno, textos).texto,
        )

        val raid = AvisoChat.Raid(espectadores = 1_234)
        val encRaid = resolverEncabezadoAviso(mensajeBase(aviso = raid), raid, textos)
        assertEquals("Ana", encRaid.autorNegrita)
        assertEquals("llegó con una raid de 1,234 personas", encRaid.texto)

        val raidUno = AvisoChat.Raid(espectadores = 1)
        assertEquals(
            "llegó con una raid de 1 persona",
            resolverEncabezadoAviso(mensajeBase(aviso = raidUno), raidUno, textos).texto,
        )

        val anuncio = AvisoChat.Anuncio(ColorAnuncio.AZUL)
        val encAnuncio = resolverEncabezadoAviso(mensajeBase(aviso = anuncio), anuncio, textos)
        assertNull(encAnuncio.autorNegrita)
        assertEquals("Anuncio", encAnuncio.texto)

        val timeoutMin = AvisoChat.Sancion(segundos = 600L)
        val encTimeout = resolverEncabezadoAviso(mensajeBase(aviso = timeoutMin), timeoutMin, textos)
        assertNull(encTimeout.autorNegrita)
        assertEquals("Timeout de 10 min a Ana", encTimeout.texto)

        val timeoutSeg = AvisoChat.Sancion(segundos = 30L)
        assertEquals(
            "Timeout de 30 s a Ana",
            resolverEncabezadoAviso(mensajeBase(aviso = timeoutSeg), timeoutSeg, textos).texto,
        )

        val timeoutHoras = AvisoChat.Sancion(segundos = 7_200L)
        assertEquals(
            "Timeout de 2 h a Ana",
            resolverEncabezadoAviso(mensajeBase(aviso = timeoutHoras), timeoutHoras, textos).texto,
        )

        val timeoutUnDia = AvisoChat.Sancion(segundos = 86_400L)
        assertEquals(
            "Timeout de 1 día a Ana",
            resolverEncabezadoAviso(mensajeBase(aviso = timeoutUnDia), timeoutUnDia, textos).texto,
        )

        val timeoutDias = AvisoChat.Sancion(segundos = 259_200L)
        assertEquals(
            "Timeout de 3 días a Ana",
            resolverEncabezadoAviso(mensajeBase(aviso = timeoutDias), timeoutDias, textos).texto,
        )

        val ban = AvisoChat.Sancion(segundos = null)
        assertEquals("Ban a Ana", resolverEncabezadoAviso(mensajeBase(aviso = ban), ban, textos).texto)

        val borrado = AvisoChat.ChatBorrado
        assertEquals(
            "Se borró el chat",
            resolverEncabezadoAviso(mensajeBase(usuario = "", aviso = borrado), borrado, textos).texto,
        )

        val otro = AvisoChat.Otro(textoTwitch = "  Ana compartió un hito  ")
        val encOtro = resolverEncabezadoAviso(mensajeBase(aviso = otro), otro, textos)
        assertNull(encOtro.autorNegrita)
        assertEquals("Ana compartió un hito", encOtro.texto)
    }

    @Test
    fun lasSancionesJuntasNombranALaUltimaPersonaYCuentanElResto() {
        fun texto(aviso: AvisoChat.Sancion, usuario: String = "troll") =
            resolverEncabezadoAviso(mensajeBase(usuario = usuario, aviso = aviso), aviso, textos).texto

        assertEquals("Ban a troll y 37 más", texto(AvisoChat.Sancion(segundos = null, otros = 37)))
        assertEquals("Timeout a troll y 5 más", texto(AvisoChat.Sancion(segundos = 600L, otros = 5)))
        assertEquals("Ban a troll", texto(AvisoChat.Sancion(segundos = null, otros = 0)))
        assertEquals("Ban", texto(AvisoChat.Sancion(segundos = null, otros = 3), usuario = ""))
    }
}
