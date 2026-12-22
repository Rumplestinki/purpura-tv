package dev.purpura.tv.ui.ajustes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import kotlin.math.ceil
import kotlin.math.floor

class MatrizQr(
    val tamano: Int,
    private val modulos: BooleanArray,
) {
    init {
        require(tamano > 0) { "El tamaño de la matriz QR debe ser positivo" }
        require(modulos.size == tamano * tamano) {
            "La cantidad de módulos debe coincidir con tamano * tamano"
        }
    }

    operator fun get(x: Int, y: Int): Boolean = modulos[y * tamano + x]

    fun totalActivos(): Int = modulos.count { it }
}

fun generarMatrizQr(
    contenido: String,
    tamanoMinimo: Int = 0,
    margenModulos: Int = MARGEN_QUIET_ZONE_DEFECTO,
): MatrizQr {
    require(contenido.isNotBlank()) { "El contenido del código QR no puede estar vacío" }
    require(tamanoMinimo >= 0) { "El tamaño mínimo no puede ser negativo" }
    require(margenModulos >= 0) { "El margen de módulos no puede ser negativo" }

    val pistas = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to margenModulos,
    )
    val bitMatrix = QRCodeWriter().encode(
        contenido,
        BarcodeFormat.QR_CODE,
        tamanoMinimo,
        tamanoMinimo,
        pistas,
    )
    val ancho = bitMatrix.width
    val alto = bitMatrix.height
    check(ancho == alto) { "La matriz QR debe ser cuadrada ($ancho x $alto)" }

    val modulos = BooleanArray(ancho * alto) { indice ->
        val x = indice % ancho
        val y = indice / ancho
        bitMatrix.get(x, y)
    }
    return MatrizQr(tamano = ancho, modulos = modulos)
}

@Composable
fun CodigoQr(
    contenido: String,
    modifier: Modifier = Modifier,
    tamano: Dp = LocalDimensionesPantalla.current.tamanoQr,
    descripcion: String = stringResource(R.string.sesion_qr_descripcion),
) {
    val matriz = remember(contenido) {
        generarMatrizQr(contenido)
    }

    Box(
        modifier = modifier
            .size(tamano)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(12.dp)
            .semantics {
                contentDescription = descripcion
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val lado = size.minDimension
            val origenX = (size.width - lado) / 2f
            val origenY = (size.height - lado) / 2f
            val paso = lado / matriz.tamano

            drawRect(color = Color.White)

            for (y in 0 until matriz.tamano) {
                val y0 = floor(origenY + y * paso)
                val y1 = ceil(origenY + (y + 1) * paso)
                for (x in 0 until matriz.tamano) {
                    if (matriz[x, y]) {
                        val x0 = floor(origenX + x * paso)
                        val x1 = ceil(origenX + (x + 1) * paso)
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(x0, y0),
                            size = Size(x1 - x0, y1 - y0),
                        )
                    }
                }
            }
        }
    }
}

internal const val MARGEN_QUIET_ZONE_DEFECTO = 4
