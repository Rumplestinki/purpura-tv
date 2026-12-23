package dev.purpura.tv.datos.chat

/**
 * Decide si un mensaje te menciona. Función pura, sin expresiones regulares ni asignaciones:
 * se llama una sola vez por mensaje, al llegar, nunca al dibujar.
 */
object Menciones {

    /**
     * @param miLogin login de la cuenta conectada; vacío o nulo = sin sesión, nada se resalta.
     * @param loginAutor login (en minúsculas) de quien escribe; tus propios mensajes no cuentan.
     * @param texto cuerpo del mensaje.
     * @param loginRespondido valor de `reply-parent-user-login`, si el mensaje es una respuesta.
     */
    fun teMenciona(
        miLogin: String?,
        loginAutor: String,
        texto: String,
        loginRespondido: String?,
    ): Boolean {
        val yo = miLogin?.trim().orEmpty()
        if (yo.isEmpty()) return false
        if (loginAutor.equals(yo, ignoreCase = true)) return false
        if (loginRespondido != null && loginRespondido.trim().equals(yo, ignoreCase = true)) return true
        return contienePalabra(texto, yo)
    }

    /** `@rumple`, `Rumple,` o `hola rumple!` sí; `rumplestinki10` no es `rumplestinki`. */
    internal fun contienePalabra(texto: String, palabra: String): Boolean {
        var desde = 0
        while (true) {
            val i = texto.indexOf(palabra, startIndex = desde, ignoreCase = true)
            if (i < 0) return false
            val fin = i + palabra.length
            val limpioAntes = i == 0 || !esCaracterDeLogin(texto[i - 1])
            val limpioDespues = fin >= texto.length || !esCaracterDeLogin(texto[fin])
            if (limpioAntes && limpioDespues) return true
            desde = i + 1
        }
    }

    // Los logins de Twitch son letras, dígitos y guion bajo
    private fun esCaracterDeLogin(c: Char): Boolean = c == '_' || c.isLetterOrDigit()
}
