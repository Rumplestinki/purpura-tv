package dev.purpura.tv.datos.modelo

data class Directo(
    val login: String,
    val nombreVisible: String,
    val titulo: String,
    val categoria: String,
    val espectadores: Int,
    val miniaturaUrl: String? = null,
    val idCanal: String? = null,
)
