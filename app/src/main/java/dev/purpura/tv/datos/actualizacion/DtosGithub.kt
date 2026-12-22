package dev.purpura.tv.datos.actualizacion

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ReleaseGithubDto(
    @SerialName("tag_name") val etiqueta: String? = null,
    val name: String? = null,
    val body: String? = null,
    @SerialName("published_at") val publicadoEn: String? = null,
    val assets: List<AssetGithubDto> = emptyList(),
)

@Serializable
internal data class AssetGithubDto(
    val name: String? = null,
    val size: Long? = null,
    @SerialName("browser_download_url") val urlDescarga: String? = null,
    val digest: String? = null,
)
