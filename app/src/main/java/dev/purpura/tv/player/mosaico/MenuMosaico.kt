package dev.purpura.tv.player.mosaico

enum class GrupoMenuMosaico { ESTE_DIRECTO, TODO_EL_MOSAICO }

/** Botones del menú, en el orden de la barra. */
enum class BotonMenuMosaico(val grupo: GrupoMenuMosaico) {
    REINTENTAR(GrupoMenuMosaico.ESTE_DIRECTO),
    SONIDO(GrupoMenuMosaico.ESTE_DIRECTO),
    CALIDAD(GrupoMenuMosaico.ESTE_DIRECTO),
    HACER_PRINCIPAL(GrupoMenuMosaico.ESTE_DIRECTO),
    QUITAR(GrupoMenuMosaico.ESTE_DIRECTO),
    CALIDAD_DEMAS(GrupoMenuMosaico.TODO_EL_MOSAICO),
    POSICION(GrupoMenuMosaico.TODO_EL_MOSAICO),
    CHAT(GrupoMenuMosaico.TODO_EL_MOSAICO),
    AGREGAR(GrupoMenuMosaico.TODO_EL_MOSAICO),
}

/** Botones que salen al abrir el menú del recuadro [login]. */
fun EstadoMosaico.botonesMenu(login: String): List<BotonMenuMosaico> {
    val recuadro = buscarPorLogin(login) ?: return emptyList()
    return BotonMenuMosaico.entries.filter { boton ->
        when (boton) {
            BotonMenuMosaico.REINTENTAR -> recuadro.estaCaido
            BotonMenuMosaico.HACER_PRINCIPAL -> !recuadro.esPrincipal
            BotonMenuMosaico.CALIDAD_DEMAS -> recuadro.esPrincipal && secundarios.isNotEmpty()
            // Con un solo directo no hay nada que colocar.
            BotonMenuMosaico.POSICION -> secundarios.isNotEmpty()
            BotonMenuMosaico.SONIDO,
            BotonMenuMosaico.CALIDAD,
            BotonMenuMosaico.QUITAR,
            BotonMenuMosaico.CHAT,
            BotonMenuMosaico.AGREGAR,
            -> true
        }
    }
}

fun EstadoMosaico.botonInicialMenu(login: String): BotonMenuMosaico =
    if (buscarPorLogin(login)?.estaCaido == true) BotonMenuMosaico.REINTENTAR else BotonMenuMosaico.CALIDAD

/** El mismo [boton] mientras siga en el menú de [login]; si desaparece, el foco va a Calidad. */
fun EstadoMosaico.botonConFoco(login: String, boton: BotonMenuMosaico): BotonMenuMosaico =
    if (boton in botonesMenu(login)) boton else BotonMenuMosaico.CALIDAD

/** Recuadros a los que afecta [boton] con el menú de [login] abierto: son los que se marcan. */
fun EstadoMosaico.recuadrosMarcados(login: String, boton: BotonMenuMosaico): List<String> = when (boton) {
    BotonMenuMosaico.CALIDAD_DEMAS,
    BotonMenuMosaico.POSICION,
    -> secundarios.map { it.login }

    BotonMenuMosaico.CHAT,
    BotonMenuMosaico.AGREGAR,
    -> emptyList()

    BotonMenuMosaico.REINTENTAR,
    BotonMenuMosaico.SONIDO,
    BotonMenuMosaico.CALIDAD,
    BotonMenuMosaico.HACER_PRINCIPAL,
    BotonMenuMosaico.QUITAR,
    -> listOfNotNull(buscarPorLogin(login)?.login)
}

/** Botón cuya tira de calidades está abierta, si hay alguna. */
val EstadoMosaico.botonConTiraAbierta: BotonMenuMosaico?
    get() = when {
        selectorCalidadLogin == null -> null
        selectorParaLosDemas -> BotonMenuMosaico.CALIDAD_DEMAS
        else -> BotonMenuMosaico.CALIDAD
    }
