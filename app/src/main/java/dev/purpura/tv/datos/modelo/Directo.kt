package dev.purpura.tv.datos.modelo

import androidx.compose.runtime.Immutable

@Immutable
data class Directo(
    val login: String,
    val nombreVisible: String,
    val titulo: String,
    val categoria: String,
    val espectadores: Int,
    val miniaturaUrl: String? = null,
    val idCanal: String? = null,
    val avatarUrl: String? = null,
    val etiquetas: List<String> = emptyList(),
    val idioma: String? = null,
    val idCategoria: String? = null,
    val esPartner: Boolean = false,
)
