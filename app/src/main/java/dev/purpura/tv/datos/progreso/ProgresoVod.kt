package dev.purpura.tv.datos.progreso

import kotlinx.serialization.Serializable

@Serializable
data class ProgresoVod(
    val idVod: String,
    val titulo: String,
    val canal: String,
    val miniaturaUrl: String? = null,
    val posicionMs: Long,
    val duracionMs: Long,
    val actualizadoEn: Long,
)
