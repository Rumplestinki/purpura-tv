package dev.purpura.tv.ui.categoria

import dev.purpura.tv.datos.helix.Categoria

internal const val EXTRA_ID_CATEGORIA = "id_categoria"
internal const val EXTRA_NOMBRE_CATEGORIA = "nombre_categoria"
internal const val EXTRA_CARATULA_CATEGORIA = "caratula_categoria"

/** Lo que viaja en el Intent. Android lo guarda, así que vale también si cierra la app por detrás. */
internal fun extrasDeCategoria(categoria: Categoria): Map<String, String?> = mapOf(
    EXTRA_ID_CATEGORIA to categoria.id,
    EXTRA_NOMBRE_CATEGORIA to categoria.nombre,
    EXTRA_CARATULA_CATEGORIA to categoria.caratulaUrl,
)

/** `null` si falta el id: sin él no hay nada que pedir. */
internal fun categoriaDeExtras(leer: (String) -> String?): Categoria? {
    val id = leer(EXTRA_ID_CATEGORIA)?.trim().orEmpty()
    if (id.isEmpty()) return null
    return Categoria(
        id = id,
        nombre = leer(EXTRA_NOMBRE_CATEGORIA)?.trim().orEmpty(),
        caratulaUrl = leer(EXTRA_CARATULA_CATEGORIA)?.takeIf { it.isNotBlank() },
    )
}
