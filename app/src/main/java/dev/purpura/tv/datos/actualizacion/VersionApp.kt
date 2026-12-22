package dev.purpura.tv.datos.actualizacion

/** Versión `N.N.N`; se compara numéricamente (0.10.0 es mayor que 0.9.1). */
data class VersionApp(
    val mayor: Int,
    val menor: Int,
    val parche: Int,
) : Comparable<VersionApp> {

    override fun compareTo(other: VersionApp): Int = compareValuesBy(
        this,
        other,
        VersionApp::mayor,
        VersionApp::menor,
        VersionApp::parche,
    )

    override fun toString(): String = "$mayor.$menor.$parche"

    companion object {
        private val PATRON = Regex("""v?(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

        /** Acepta una `v` delante; devuelve `null` con cualquier otra forma. */
        fun analizar(texto: String?): VersionApp? {
            val coincidencia = PATRON.matchEntire(texto?.trim().orEmpty()) ?: return null
            val (mayor, menor, parche) = coincidencia.destructured
            return VersionApp(mayor.toInt(), menor.toInt(), parche.toInt())
        }
    }
}
