package dev.purpura.tv.datos.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ParserAvisosTest {

    @Test
    fun parseaSubNuevoConPlanPrimeYNiveles() {
        val lineaPrime = "@badge-info=subscriber/1;badges=subscriber/0,premium/1;color=#9146FF;display-name=Ana;emotes=;id=un-sub-1;login=ana;msg-id=sub;msg-param-cumulative-months=1;msg-param-sub-plan=Prime;room-id=100;system-msg=Ana\\ssubscribed\\swith\\sPrime.;tmi-sent-ts=1700000001000 :tmi.twitch.tv USERNOTICE #canal"
        val lineaNivel2 = "@badges=subscriber/0;color=#00AAFF;display-name=Luis;emotes=;id=un-sub-2;login=luis;msg-id=sub;msg-param-sub-plan=2000;tmi-sent-ts=1700000002000 :tmi.twitch.tv USERNOTICE #canal :primer mes!"
        val lineaNivel3 = "@badges=subscriber/0;display-name=Eva;id=un-sub-3;login=eva;msg-id=sub;msg-param-sub-plan=3000;tmi-sent-ts=1700000003000 :tmi.twitch.tv USERNOTICE #canal"

        val subPrime = (ParserIrc.parsear(lineaPrime) as MensajeIrc.UserNotice).mensaje
        assertEquals("un-sub-1", subPrime.id)
        assertEquals("Ana", subPrime.usuario)
        assertEquals("ana", subPrime.login)
        assertEquals(listOf("subscriber/0", "premium/1"), subPrime.insignias)
        assertTrue(subPrime.segmentos.isEmpty())
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.PRIME, meses = 1, mesesSeguidos = null), subPrime.aviso)

        val subNivel2 = (ParserIrc.parsear(lineaNivel2) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_2, meses = 1, mesesSeguidos = null), subNivel2.aviso)
        assertEquals(listOf(Segmento.Texto("primer mes!")), subNivel2.segmentos)

        val subNivel3 = (ParserIrc.parsear(lineaNivel3) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_3, meses = 1, mesesSeguidos = null), subNivel3.aviso)
    }

    @Test
    fun parseaResubConYSinRachaCompartidaYConEmotes() {
        val conRacha = "@badge-info=subscriber/24;badges=subscriber/24;color=#FF00AA;display-name=Carlos;emotes=25:0-4;id=un-resub-1;login=carlos;msg-id=resub;msg-param-cumulative-months=24;msg-param-months=0;msg-param-should-share-streak=1;msg-param-streak-months=6;msg-param-sub-plan=1000;system-msg=Carlos\\ssubscribed\\sat\\sTier\\s1.;tmi-sent-ts=1700000004000 :tmi.twitch.tv USERNOTICE #canal :Kappa dos años ya"
        val sinCompartir = "@badges=subscriber/12;display-name=Marta;id=un-resub-2;login=marta;msg-id=resub;msg-param-cumulative-months=12;msg-param-should-share-streak=0;msg-param-streak-months=12;msg-param-sub-plan=1000;tmi-sent-ts=1700000005000 :tmi.twitch.tv USERNOTICE #canal"

        val msgConRacha = (ParserIrc.parsear(conRacha) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 24, mesesSeguidos = 6), msgConRacha.aviso)
        assertEquals(
            listOf(
                Segmento.Emote(
                    nombre = "Kappa",
                    url = "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/2.0",
                    origen = OrigenEmote.TWITCH,
                ),
                Segmento.Texto(" dos años ya"),
            ),
            msgConRacha.segmentos,
        )

        val msgSinCompartir = (ParserIrc.parsear(sinCompartir) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 12, mesesSeguidos = null), msgSinCompartir.aviso)
        assertTrue(msgSinCompartir.segmentos.isEmpty())
    }

    @Test
    fun parseaPrimePaidUpgradeGiftPaidUpgradeYAnonGiftPaidUpgrade() {
        val primeUpgrade = "@badges=subscriber/1;display-name=Pedro;id=un-upg-1;login=pedro;msg-id=primepaidupgrade;msg-param-sub-plan=2000;system-msg=Pedro\\sconverted\\sfrom\\sa\\sPrime\\ssub;tmi-sent-ts=1700000006000 :tmi.twitch.tv USERNOTICE #canal"
        val giftUpgrade = "@badges=subscriber/1;display-name=Sofia;id=un-upg-2;login=sofia;msg-id=giftpaidupgrade;msg-param-sender-login=regalador;msg-param-sender-name=Regalador;system-msg=Sofia\\sis\\scontinuing\\sthe\\sGift\\sSub;tmi-sent-ts=1700000007000 :tmi.twitch.tv USERNOTICE #canal"
        val anonGiftUpgrade = "@badges=subscriber/1;display-name=Elena;id=un-upg-3;login=elena;msg-id=anongiftpaidupgrade;system-msg=Elena\\sis\\scontinuing\\sthe\\sGift\\sSub;tmi-sent-ts=1700000008000 :tmi.twitch.tv USERNOTICE #canal :gracias"

        val r1 = (ParserIrc.parsear(primeUpgrade) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_2, meses = 1, mesesSeguidos = null), r1.aviso)

        val r2 = (ParserIrc.parsear(giftUpgrade) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 1, mesesSeguidos = null), r2.aviso)

        val r3 = (ParserIrc.parsear(anonGiftUpgrade) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 1, mesesSeguidos = null), r3.aviso)
        assertEquals(listOf(Segmento.Texto("gracias")), r3.segmentos)
    }

    @Test
    fun parseaSubGiftYAnonSubGiftConDestinatario() {
        val regalo = "@badges=sub-gifter/1;color=#00FF00;display-name=Donante;id=un-gift-1;login=donante;msg-id=subgift;msg-param-months=1;msg-param-recipient-display-name=ReceptorPro;msg-param-recipient-id=200;msg-param-recipient-user-name=receptorpro;msg-param-sub-plan=1000;tmi-sent-ts=1700000009000 :tmi.twitch.tv USERNOTICE #canal"
        val anonRegalo = "@badges=;display-name=AnAnonymousGifter;id=un-gift-2;login=ananonymousgifter;msg-id=anonsubgift;msg-param-recipient-user-name=lucia_tv;msg-param-sub-plan=3000;tmi-sent-ts=1700000010000 :tmi.twitch.tv USERNOTICE #canal"

        val n1 = ParserIrc.parsear(regalo) as MensajeIrc.UserNotice
        assertFalse(n1.esRegaloMultiple)
        assertEquals(
            AvisoChat.RegaloSuscripcion(
                plan = PlanSuscripcion.NIVEL_1,
                cantidad = 1,
                destinatario = "ReceptorPro",
                anonimo = false,
            ),
            n1.mensaje.aviso,
        )

        val n2 = ParserIrc.parsear(anonRegalo) as MensajeIrc.UserNotice
        assertFalse(n2.esRegaloMultiple)
        assertEquals(
            AvisoChat.RegaloSuscripcion(
                plan = PlanSuscripcion.NIVEL_3,
                cantidad = 1,
                destinatario = "lucia_tv",
                anonimo = true,
            ),
            n2.mensaje.aviso,
        )
    }

    @Test
    fun parseaSubMysteryGiftYAnonSubMysteryGiftSinDestinatario() {
        val multiple = "@badges=sub-gifter/50;display-name=Generoso;id=un-mg-1;login=generoso;msg-id=submysterygift;msg-param-community-gift-id=cg-500;msg-param-mass-gift-count=50;msg-param-sub-plan=1000;tmi-sent-ts=1700000011000 :tmi.twitch.tv USERNOTICE #canal"
        val anonMultiple = "@badges=;display-name=AnAnonymousGifter;id=un-mg-2;login=ananonymousgifter;msg-id=anonsubmysterygift;msg-param-community-gift-id=cg-501;msg-param-mass-gift-count=5;msg-param-sub-plan=2000;tmi-sent-ts=1700000012000 :tmi.twitch.tv USERNOTICE #canal"

        val n1 = ParserIrc.parsear(multiple) as MensajeIrc.UserNotice
        assertTrue(n1.esRegaloMultiple)
        assertEquals("cg-500", n1.idRegaloMultiple)
        assertEquals(
            AvisoChat.RegaloSuscripcion(
                plan = PlanSuscripcion.NIVEL_1,
                cantidad = 50,
                destinatario = null,
                anonimo = false,
            ),
            n1.mensaje.aviso,
        )

        val n2 = ParserIrc.parsear(anonMultiple) as MensajeIrc.UserNotice
        assertTrue(n2.esRegaloMultiple)
        assertEquals("cg-501", n2.idRegaloMultiple)
        assertEquals(
            AvisoChat.RegaloSuscripcion(
                plan = PlanSuscripcion.NIVEL_2,
                cantidad = 5,
                destinatario = null,
                anonimo = true,
            ),
            n2.mensaje.aviso,
        )
    }

    @Test
    fun filtroRegalosMultiplesSuprimeSubGiftsDelMismoCommunityGiftIdPeroDejaSueltos() {
        val filtro = FiltroRegalosMultiples()
        val mystery = ParserIrc.parsear(
            "@id=mg-1;login=generoso;display-name=Generoso;msg-id=submysterygift;msg-param-community-gift-id=grupo-99;msg-param-mass-gift-count=3;msg-param-sub-plan=1000 :tmi.twitch.tv USERNOTICE #canal",
        ) as MensajeIrc.UserNotice
        val gift1 = ParserIrc.parsear(
            "@id=sg-1;login=generoso;display-name=Generoso;msg-id=subgift;msg-param-community-gift-id=grupo-99;msg-param-recipient-display-name=U1;msg-param-sub-plan=1000 :tmi.twitch.tv USERNOTICE #canal",
        ) as MensajeIrc.UserNotice
        val gift2 = ParserIrc.parsear(
            "@id=sg-2;login=generoso;display-name=Generoso;msg-id=anonsubgift;msg-param-community-gift-id=grupo-99;msg-param-recipient-display-name=U2;msg-param-sub-plan=1000 :tmi.twitch.tv USERNOTICE #canal",
        ) as MensajeIrc.UserNotice
        val giftIndependiente = ParserIrc.parsear(
            "@id=sg-3;login=otro;display-name=Otro;msg-id=subgift;msg-param-recipient-display-name=U3;msg-param-sub-plan=1000 :tmi.twitch.tv USERNOTICE #canal",
        ) as MensajeIrc.UserNotice
        val giftOtroGrupo = ParserIrc.parsear(
            "@id=sg-4;login=otro;display-name=Otro;msg-id=subgift;msg-param-community-gift-id=grupo-otro;msg-param-recipient-display-name=U4;msg-param-sub-plan=1000 :tmi.twitch.tv USERNOTICE #canal",
        ) as MensajeIrc.UserNotice

        assertTrue(filtro.debeEmitir(mystery))
        assertFalse(filtro.debeEmitir(gift1))
        assertFalse(filtro.debeEmitir(gift2))
        assertTrue(filtro.debeEmitir(giftIndependiente))
        assertTrue(filtro.debeEmitir(giftOtroGrupo))
    }

    @Test
    fun parseaViewerMilestoneWatchStreakYOtraCategoria() {
        val racha = "@badges=subscriber/6;color=#1E90FF;display-name=Fiel;emotes=;id=un-vm-1;login=fiel;msg-id=viewermilestone;msg-param-category=watch-streak;msg-param-copoReward=450;msg-param-value=7;system-msg=Fiel\\swatched\\s7\\sconsecutive\\sstreams!;tmi-sent-ts=1700000013000 :tmi.twitch.tv USERNOTICE #canal :aquí seguimos!"
        val otraCategoria = "@id=un-vm-2;login=fiel;display-name=Fiel;msg-id=viewermilestone;msg-param-category=otra-cosa;system-msg=Hito\\sdesconocido :tmi.twitch.tv USERNOTICE #canal"

        val n1 = (ParserIrc.parsear(racha) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Racha(directos = 7), n1.aviso)
        assertEquals(listOf(Segmento.Texto("aquí seguimos!")), n1.segmentos)

        val n2 = (ParserIrc.parsear(otraCategoria) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Otro("Hito desconocido"), n2.aviso)
    }

    @Test
    fun parseaRaidYRespaldoDeNombreEnParametrosDeRaid() {
        val raid = "@badges=;color=#FF4500;display-name=AmigoTV;id=un-raid-1;login=amigotv;msg-id=raid;msg-param-displayName=AmigoTV;msg-param-login=amigotv;msg-param-viewerCount=1234;system-msg=1234\\sraiders\\sfrom\\sAmigoTV\\shave\\sjoined!;tmi-sent-ts=1700000014000 :tmi.twitch.tv USERNOTICE #canal"
        val raidSinDisplayName = "@id=un-raid-2;msg-id=raid;msg-param-displayName=OtroStreamer;msg-param-login=otrostreamer;msg-param-viewerCount=42 :tmi.twitch.tv USERNOTICE #canal"

        val n1 = (ParserIrc.parsear(raid) as MensajeIrc.UserNotice).mensaje
        assertEquals("AmigoTV", n1.usuario)
        assertEquals("amigotv", n1.login)
        assertEquals(AvisoChat.Raid(espectadores = 1234), n1.aviso)

        val n2 = (ParserIrc.parsear(raidSinDisplayName) as MensajeIrc.UserNotice).mensaje
        assertEquals("OtroStreamer", n2.usuario)
        assertEquals("otrostreamer", n2.login)
        assertEquals(AvisoChat.Raid(espectadores = 42), n2.aviso)
    }

    @Test
    fun parseaAnnouncementConTodosLosColores() {
        val casos = listOf(
            "PRIMARY" to ColorAnuncio.PRINCIPAL,
            "BLUE" to ColorAnuncio.AZUL,
            "GREEN" to ColorAnuncio.VERDE,
            "ORANGE" to ColorAnuncio.NARANJA,
            "PURPLE" to ColorAnuncio.MORADO,
            "DESCONOCIDO" to ColorAnuncio.PRINCIPAL,
        )

        for ((raw, esperado) in casos) {
            val linea = "@badges=moderator/1;display-name=Mod;id=ann-$raw;login=mod;msg-id=announcement;msg-param-color=$raw;system-msg= :tmi.twitch.tv USERNOTICE #canal :Aviso importante"
            val msg = (ParserIrc.parsear(linea) as MensajeIrc.UserNotice).mensaje
            assertEquals("Color esperado para $raw", AvisoChat.Anuncio(esperado), msg.aviso)
            assertEquals(listOf(Segmento.Texto("Aviso importante")), msg.segmentos)
        }
    }

    @Test
    fun parseaOtroConSystemMsgEIgnoraSharedChatNoticeYEventosSinTexto() {
        val otro = "@id=un-otro-1;login=usuario;display-name=Usuario;msg-id=bitsbadgetier;system-msg=Usuario\\sha\\sconseguido\\suna\\sinsignia\\sde\\sbits :tmi.twitch.tv USERNOTICE #canal"
        val shared = "@id=un-shared-1;login=usuario;display-name=Usuario;msg-id=sharedchatnotice;system-msg=Aviso\\scompartido :tmi.twitch.tv USERNOTICE #canal :hola"
        val sinTexto = "@id=un-vacio-1;login=usuario;msg-id=desconocido;system-msg= :tmi.twitch.tv USERNOTICE #canal"
        val sinSystemMsg = "@id=un-vacio-2;login=usuario;msg-id=desconocido :tmi.twitch.tv USERNOTICE #canal"

        val msgOtro = (ParserIrc.parsear(otro) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Otro("Usuario ha conseguido una insignia de bits"), msgOtro.aviso)

        assertNull(ParserIrc.parsear(shared))
        assertNull(ParserIrc.parsear(sinTexto))
        assertNull(ParserIrc.parsear(sinSystemMsg))
    }

    @Test
    fun numerosAusentesORarosNuncaRompen() {
        val resubRaro = "@id=raro-1;login=u1;display-name=U1;msg-id=resub;msg-param-cumulative-months=abc;msg-param-streak-months=-5;msg-param-should-share-streak=1;msg-param-sub-plan=desconocido :tmi.twitch.tv USERNOTICE #canal"
        val resubOverflow = "@id=raro-2;login=u1;display-name=U1;msg-id=resub;msg-param-cumulative-months=999999999999999 :tmi.twitch.tv USERNOTICE #canal"
        val mysteryCero = "@id=raro-3;login=u1;display-name=U1;msg-id=submysterygift;msg-param-mass-gift-count=0;msg-param-sub-plan=1000 :tmi.twitch.tv USERNOTICE #canal"
        val mysteryTexto = "@id=raro-4;login=u1;display-name=U1;msg-id=submysterygift;msg-param-mass-gift-count=muchos :tmi.twitch.tv USERNOTICE #canal"
        val rachaSinValor = "@id=raro-5;login=u1;display-name=U1;msg-id=viewermilestone;msg-param-category=watch-streak :tmi.twitch.tv USERNOTICE #canal"
        val rachaNegativa = "@id=raro-6;login=u1;display-name=U1;msg-id=viewermilestone;msg-param-category=watch-streak;msg-param-value=-3 :tmi.twitch.tv USERNOTICE #canal"
        val raidSinEspectadores = "@id=raro-7;login=u1;display-name=U1;msg-id=raid;msg-param-viewerCount=no-es-numero :tmi.twitch.tv USERNOTICE #canal"
        val raidCero = "@id=raro-8;login=u1;display-name=U1;msg-id=raid;msg-param-viewerCount=0 :tmi.twitch.tv USERNOTICE #canal"

        val m1 = (ParserIrc.parsear(resubRaro) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 1, mesesSeguidos = null), m1.aviso)

        val m2 = (ParserIrc.parsear(resubOverflow) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, meses = 1, mesesSeguidos = null), m2.aviso)

        val m3 = (ParserIrc.parsear(mysteryCero) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.RegaloSuscripcion(PlanSuscripcion.NIVEL_1, cantidad = 1, destinatario = null, anonimo = false), m3.aviso)

        val m4 = (ParserIrc.parsear(mysteryTexto) as MensajeIrc.UserNotice).mensaje
        assertEquals(AvisoChat.RegaloSuscripcion(PlanSuscripcion.NIVEL_1, cantidad = 1, destinatario = null, anonimo = false), m4.aviso)

        assertNull(ParserIrc.parsear(rachaSinValor))
        assertNull(ParserIrc.parsear(rachaNegativa))
        assertNull(ParserIrc.parsear(raidSinEspectadores))
        assertNull(ParserIrc.parsear(raidCero))
    }

    @Test
    fun parseaClearChatTimeoutBanYChatBorradoConIdsEstablesYUnicos() {
        val lineaTimeout = "@ban-duration=600;room-id=123;target-user-id=456;tmi-sent-ts=1700000100000 :tmi.twitch.tv CLEARCHAT #canal :troll1"
        val lineaBan = "@room-id=123;target-user-id=456;tmi-sent-ts=1700000200000 :tmi.twitch.tv CLEARCHAT #canal :troll1"
        val lineaBorrado = "@room-id=123;tmi-sent-ts=1700000300000 :tmi.twitch.tv CLEARCHAT #canal"
        val lineaConId = "@id=cc-explicito;ban-duration=30;tmi-sent-ts=1700000400000 :tmi.twitch.tv CLEARCHAT #canal :troll2"
        val lineaDuracionRara = "@ban-duration=abc;tmi-sent-ts=1700000500000 :tmi.twitch.tv CLEARCHAT #canal :troll3"

        val ccTimeout1 = ParserIrc.parsear(lineaTimeout) as MensajeIrc.ClearChat
        val ccTimeout2 = ParserIrc.parsear(lineaTimeout) as MensajeIrc.ClearChat
        val ccBan = ParserIrc.parsear(lineaBan) as MensajeIrc.ClearChat
        val ccBorrado = ParserIrc.parsear(lineaBorrado) as MensajeIrc.ClearChat
        val ccConId = ParserIrc.parsear(lineaConId) as MensajeIrc.ClearChat
        val ccRara = ParserIrc.parsear(lineaDuracionRara) as MensajeIrc.ClearChat

        val msgTimeout = ccTimeout1.aMensajeAviso()
        assertEquals("troll1", msgTimeout.usuario)
        assertEquals("troll1", msgTimeout.login)
        assertEquals(AvisoChat.Sancion(segundos = 600L), msgTimeout.aviso)
        assertTrue(msgTimeout.id.isNotBlank())
        assertEquals(msgTimeout.id, ccTimeout2.aMensajeAviso().id)

        val msgBan = ccBan.aMensajeAviso()
        assertEquals("troll1", msgBan.usuario)
        assertEquals(AvisoChat.Sancion(segundos = null), msgBan.aviso)
        assertNotEquals(msgTimeout.id, msgBan.id)

        val msgBorrado = ccBorrado.aMensajeAviso()
        assertEquals("", msgBorrado.usuario)
        assertEquals(AvisoChat.ChatBorrado, msgBorrado.aviso)
        assertNotEquals(msgBan.id, msgBorrado.id)

        val msgConId = ccConId.aMensajeAviso()
        assertEquals("cc-explicito", msgConId.id)
        assertEquals(AvisoChat.Sancion(segundos = 30L), msgConId.aviso)

        val msgRara = ccRara.aMensajeAviso()
        assertNotNull(msgRara)
        assertEquals(AvisoChat.Sancion(segundos = null), msgRara.aviso)
    }

    private fun avisoRegalo(tipo: String, grupo: String) = ParserIrc.parsear(
        "@id=$tipo-$grupo;login=generoso;display-name=Generoso;msg-id=$tipo;msg-param-community-gift-id=$grupo;msg-param-mass-gift-count=3;msg-param-sub-plan=1000 :tmi.twitch.tv USERNOTICE #canal",
    ) as MensajeIrc.UserNotice

    @Test
    fun repetirUnGrupoYaVistoNoOlvidaLosDemas() {
        val filtro = FiltroRegalosMultiples(capacidad = 2)
        filtro.debeEmitir(avisoRegalo("submysterygift", "g1"))
        filtro.debeEmitir(avisoRegalo("submysterygift", "g2"))

        // El historial y el directo pueden traer el mismo aviso
        filtro.debeEmitir(avisoRegalo("submysterygift", "g2"))

        assertFalse(filtro.debeEmitir(avisoRegalo("subgift", "g1")))
        assertFalse(filtro.debeEmitir(avisoRegalo("subgift", "g2")))
    }

    @Test
    fun elFiltroDeRegalosAguantaVariosHilosALaVez() {
        val filtro = FiltroRegalosMultiples(capacidad = 50)
        val hilos = Executors.newFixedThreadPool(8)
        try {
            val tareas = List(8) { hilo ->
                hilos.submit {
                    repeat(500) { i ->
                        filtro.debeEmitir(avisoRegalo("submysterygift", "h$hilo-$i"))
                        filtro.debeEmitir(avisoRegalo("subgift", "h$hilo-$i"))
                    }
                }
            }
            tareas.forEach { it.get(20, TimeUnit.SECONDS) }
        } finally {
            hilos.shutdownNow()
        }

        filtro.debeEmitir(avisoRegalo("submysterygift", "ultimo"))
        assertFalse(filtro.debeEmitir(avisoRegalo("subgift", "ultimo")))
    }
}
