package dev.purpura.tv.datos.avisos

class ContadorPrimerPlano(
    private val alEntrarEnPrimerPlano: () -> Unit,
    private val alSalirDePrimerPlano: () -> Unit,
) {
    private var actividadesIniciadas: Int = 0

    val enPrimerPlano: Boolean
        get() = actividadesIniciadas > 0

    fun alIniciarActividad() {
        val antes = actividadesIniciadas
        actividadesIniciadas++
        if (antes == 0) {
            alEntrarEnPrimerPlano()
        }
    }

    fun alDetenerActividad() {
        if (actividadesIniciadas == 0) return
        actividadesIniciadas--
        if (actividadesIniciadas == 0) {
            alSalirDePrimerPlano()
        }
    }
}
