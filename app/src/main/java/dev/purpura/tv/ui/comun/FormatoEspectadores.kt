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

/**
 * Cantidad completa como en Twitch: hasta 9999 sin separador (`8007`) y desde 10.000 con punto
 * (`14.329`). No depende del idioma del aparato. Los negativos cuentan como 0.
 */
fun formatearEspectadoresCompleto(espectadores: Int): String {
    val digitos = espectadores.coerceAtLeast(0).toString()
    if (digitos.length <= 4) return digitos
    return buildString {
        digitos.forEachIndexed { i, digito ->
            if (i > 0 && (digitos.length - i) % 3 == 0) append('.')
            append(digito)
        }
    }
}
