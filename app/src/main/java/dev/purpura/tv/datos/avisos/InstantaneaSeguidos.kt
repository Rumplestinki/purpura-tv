package dev.purpura.tv.datos.avisos

import dev.purpura.tv.datos.modelo.Directo

data class InstantaneaSeguidos(
    val userId: String,
    val enVivo: List<Directo>,
    val tomadaEnMs: Long,
)
