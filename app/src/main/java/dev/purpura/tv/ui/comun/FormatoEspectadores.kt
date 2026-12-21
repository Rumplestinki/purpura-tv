package dev.purpura.tv.ui.comun

fun formatearEspectadores(espectadores: Int): String {
    val cantidad = espectadores.coerceAtLeast(0)
    if (cantidad < 1_000) return cantidad.toString()

    if (cantidad < 1_000_000) {
        val decimasMil = (cantidad + 50) / 100
        if (decimasMil >= 10_000) return "1 M"
        return "${formatearDecimas(decimasMil)} mil"
    }

    val decimasMillon = (cantidad.toLong() + 50_000L) / 100_000L
    return "${formatearDecimas(decimasMillon.toInt())} M"
}

private fun formatearDecimas(decimas: Int): String {
    val entero = decimas / 10
    val fraccion = decimas % 10
    return if (fraccion == 0) {
        entero.toString()
    } else {
        "$entero,$fraccion"
    }
}
