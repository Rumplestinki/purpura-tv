package dev.purpura.tv.ui.reproductor

import android.content.res.Resources
import androidx.compose.runtime.Immutable
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.AvisoChat
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.PlanSuscripcion

internal const val LOGIN_REGALADOR_ANONIMO = "ananonymousgifter"
private const val SEGUNDOS_POR_MINUTO = 60L
private const val SEGUNDOS_POR_HORA = 3_600L
private const val SEGUNDOS_POR_DIA = 86_400L

internal enum class UnidadDuracion {
    SEGUNDOS,
    MINUTOS,
    HORAS,
    DIAS,
}

@Immutable
internal data class DuracionSancion(
    val cantidad: Long,
    val unidad: UnidadDuracion,
)

@Immutable
internal data class EncabezadoAvisoChat(
    val autorNegrita: String?,
    val esAutorAnonimo: Boolean,
    val texto: String,
)

internal fun calcularDuracionSancion(segundos: Long): DuracionSancion {
    val seguros = segundos.coerceAtLeast(1L)
    return when {
        seguros < SEGUNDOS_POR_MINUTO -> DuracionSancion(seguros, UnidadDuracion.SEGUNDOS)
        seguros < SEGUNDOS_POR_HORA -> DuracionSancion(seguros / SEGUNDOS_POR_MINUTO, UnidadDuracion.MINUTOS)
        seguros < SEGUNDOS_POR_DIA -> DuracionSancion(seguros / SEGUNDOS_POR_HORA, UnidadDuracion.HORAS)
        else -> DuracionSancion(seguros / SEGUNDOS_POR_DIA, UnidadDuracion.DIAS)
    }
}

internal fun esRegaladorAnonimo(
    aviso: AvisoChat.RegaloSuscripcion,
    login: String,
    usuario: String,
): Boolean = aviso.anonimo ||
    login.trim().equals(LOGIN_REGALADOR_ANONIMO, ignoreCase = true) ||
    usuario.trim().equals(LOGIN_REGALADOR_ANONIMO, ignoreCase = true)

internal interface ProveedorTextosAviso {
    fun plan(plan: PlanSuscripcion): String
    fun alguienAnonimo(): String
    fun suscripcionNueva(plan: String): String
    fun suscripcionRenovada(plan: String, meses: Int): String
    fun suscripcionRacha(mesesSeguidos: Int): String
    fun regaloIndividual(plan: String, destinatario: String): String
    fun regaloUnoSinDestinatario(plan: String): String
    fun regaloCantidad(cantidad: Int, plan: String): String
    fun rachaDirectos(directos: Int): String
    fun raid(espectadores: Int, espectadoresFormateados: String): String
    fun anuncio(): String
    fun duracion(duracion: DuracionSancion): String
    fun timeout(duracion: String, usuario: String): String
    fun timeoutSinUsuario(duracion: String): String
    fun ban(usuario: String): String
    fun banSinUsuario(): String
    fun timeoutGrupo(usuario: String, otros: Int): String
    fun banGrupo(usuario: String, otros: Int): String
    fun chatBorrado(): String
}

internal class RecursosAvisoChat(
    private val resources: Resources,
) : ProveedorTextosAviso {

    override fun plan(plan: PlanSuscripcion): String = when (plan) {
        PlanSuscripcion.PRIME -> resources.getString(R.string.chat_plan_prime)
        PlanSuscripcion.NIVEL_1 -> resources.getString(R.string.chat_plan_nivel_1)
        PlanSuscripcion.NIVEL_2 -> resources.getString(R.string.chat_plan_nivel_2)
        PlanSuscripcion.NIVEL_3 -> resources.getString(R.string.chat_plan_nivel_3)
    }

    override fun alguienAnonimo(): String = resources.getString(R.string.chat_aviso_alguien_anonimo)

    override fun suscripcionNueva(plan: String): String =
        resources.getString(R.string.chat_aviso_sub_nueva, plan)

    override fun suscripcionRenovada(plan: String, meses: Int): String =
        resources.getQuantityString(R.plurals.chat_aviso_sub_renovo, meses, plan, meses)

    override fun suscripcionRacha(mesesSeguidos: Int): String =
        resources.getQuantityString(R.plurals.chat_aviso_sub_racha, mesesSeguidos, mesesSeguidos)

    override fun regaloIndividual(plan: String, destinatario: String): String =
        resources.getString(R.string.chat_aviso_regalo_individual, plan, destinatario)

    override fun regaloUnoSinDestinatario(plan: String): String =
        resources.getString(R.string.chat_aviso_regalo_uno, plan)

    override fun regaloCantidad(cantidad: Int, plan: String): String =
        resources.getQuantityString(R.plurals.chat_aviso_regalo_cantidad, cantidad, cantidad, plan)

    override fun rachaDirectos(directos: Int): String =
        resources.getQuantityString(R.plurals.chat_aviso_racha, directos, directos)

    override fun raid(espectadores: Int, espectadoresFormateados: String): String =
        resources.getQuantityString(R.plurals.chat_aviso_raid, espectadores, espectadoresFormateados)

    override fun anuncio(): String = resources.getString(R.string.chat_aviso_anuncio)

    override fun duracion(duracion: DuracionSancion): String = when (duracion.unidad) {
        UnidadDuracion.SEGUNDOS -> resources.getString(R.string.chat_duracion_segundos, duracion.cantidad)
        UnidadDuracion.MINUTOS -> resources.getString(R.string.chat_duracion_minutos, duracion.cantidad)
        UnidadDuracion.HORAS -> resources.getString(R.string.chat_duracion_horas, duracion.cantidad)
        UnidadDuracion.DIAS -> {
            val cantidadInt = duracion.cantidad.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            resources.getQuantityString(R.plurals.chat_duracion_dias, cantidadInt, duracion.cantidad)
        }
    }

    override fun timeout(duracion: String, usuario: String): String =
        resources.getString(R.string.chat_aviso_timeout, duracion, usuario)

    override fun timeoutSinUsuario(duracion: String): String =
        resources.getString(R.string.chat_aviso_timeout_sin_usuario, duracion)

    override fun ban(usuario: String): String =
        resources.getString(R.string.chat_aviso_ban, usuario)

    override fun banSinUsuario(): String =
        resources.getString(R.string.chat_aviso_ban_sin_usuario)

    override fun timeoutGrupo(usuario: String, otros: Int): String =
        resources.getQuantityString(R.plurals.chat_aviso_timeout_grupo, otros, usuario, otros)

    override fun banGrupo(usuario: String, otros: Int): String =
        resources.getQuantityString(R.plurals.chat_aviso_ban_grupo, otros, usuario, otros)

    override fun chatBorrado(): String =
        resources.getString(R.string.chat_aviso_chat_borrado)
}

internal fun resolverEncabezadoAviso(
    mensaje: MensajeChat,
    aviso: AvisoChat,
    textos: ProveedorTextosAviso,
): EncabezadoAvisoChat = when (aviso) {
    is AvisoChat.Suscripcion -> {
        val planTexto = textos.plan(aviso.plan)
        val meses = aviso.meses.coerceAtLeast(1)
        val texto = if (meses <= 1) {
            textos.suscripcionNueva(planTexto)
        } else {
            val base = textos.suscripcionRenovada(planTexto, meses).replace(" ·", "\u00A0·")
            val racha = aviso.mesesSeguidos
            if (racha != null && racha > 0) {
                "$base ${textos.suscripcionRacha(racha)}"
            } else {
                base
            }
        }
        EncabezadoAvisoChat(
            autorNegrita = mensaje.usuario.trim().takeIf { it.isNotEmpty() },
            esAutorAnonimo = false,
            texto = texto,
        )
    }

    is AvisoChat.RegaloSuscripcion -> {
        val planTexto = textos.plan(aviso.plan)
        val anonimo = esRegaladorAnonimo(aviso, mensaje.login, mensaje.usuario)
        val autor = if (anonimo) {
            textos.alguienAnonimo()
        } else {
            mensaje.usuario.trim().takeIf { it.isNotEmpty() } ?: textos.alguienAnonimo()
        }
        val esAnonimoEfectivo = anonimo || mensaje.usuario.isBlank()
        val destinatario = aviso.destinatario?.trim()?.takeIf { it.isNotEmpty() }
        val cantidad = aviso.cantidad.coerceAtLeast(1)
        val texto = when {
            cantidad <= 1 && destinatario != null -> textos.regaloIndividual(planTexto, destinatario)
            cantidad <= 1 -> textos.regaloUnoSinDestinatario(planTexto)
            else -> textos.regaloCantidad(cantidad, planTexto)
        }
        EncabezadoAvisoChat(
            autorNegrita = autor,
            esAutorAnonimo = esAnonimoEfectivo,
            texto = texto,
        )
    }

    is AvisoChat.Racha -> {
        val directos = aviso.directos.coerceAtLeast(1)
        EncabezadoAvisoChat(
            autorNegrita = mensaje.usuario.trim().takeIf { it.isNotEmpty() },
            esAutorAnonimo = false,
            texto = textos.rachaDirectos(directos),
        )
    }

    is AvisoChat.Raid -> {
        val espectadores = aviso.espectadores.coerceAtLeast(0)
        val formateados = formatearEspectadoresCompletos(espectadores)
        EncabezadoAvisoChat(
            autorNegrita = mensaje.usuario.trim().takeIf { it.isNotEmpty() },
            esAutorAnonimo = false,
            texto = textos.raid(espectadores, formateados),
        )
    }

    is AvisoChat.Anuncio -> EncabezadoAvisoChat(
        autorNegrita = null,
        esAutorAnonimo = false,
        texto = textos.anuncio(),
    )

    is AvisoChat.Sancion -> {
        val objetivo = mensaje.usuario.trim().ifEmpty { mensaje.login.trim() }
        val segundos = aviso.segundos?.takeIf { it > 0L }
        val esGrupo = aviso.otros > 0 && objetivo.isNotEmpty()
        val texto = if (esGrupo && segundos != null) {
            textos.timeoutGrupo(objetivo, aviso.otros)
        } else if (esGrupo) {
            textos.banGrupo(objetivo, aviso.otros)
        } else if (segundos != null) {
            val duracionTexto = textos.duracion(calcularDuracionSancion(segundos))
            if (objetivo.isNotEmpty()) {
                textos.timeout(duracionTexto, objetivo)
            } else {
                textos.timeoutSinUsuario(duracionTexto)
            }
        } else {
            if (objetivo.isNotEmpty()) {
                textos.ban(objetivo)
            } else {
                textos.banSinUsuario()
            }
        }
        EncabezadoAvisoChat(
            autorNegrita = null,
            esAutorAnonimo = false,
            texto = texto,
        )
    }

    AvisoChat.ChatBorrado -> EncabezadoAvisoChat(
        autorNegrita = null,
        esAutorAnonimo = false,
        texto = textos.chatBorrado(),
    )

    is AvisoChat.Otro -> EncabezadoAvisoChat(
        autorNegrita = null,
        esAutorAnonimo = false,
        texto = aviso.textoTwitch.trim(),
    )
}
