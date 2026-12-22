package dev.purpura.tv.datos.chat

import java.util.Locale

object BotsConocidos {

    private const val INSIGNIA_BOT = "bot-badge"

    val logins: Set<String> = setOf(
        "nightbot",
        "streamelements",
        "streamlabs",
        "moobot",
        "fossabot",
        "wizebot",
        "botrixoficial",
        "sery_bot",
        "soundalerts",
        "tangiabot",
        "pokemoncommunitygame",
        "restreambot",
        "own3d",
        "kofistreambot",
    )

    fun esBot(login: String, insignias: List<String>): Boolean {
        if (insignias.any { it.substringBefore('/').equals(INSIGNIA_BOT, ignoreCase = true) }) {
            return true
        }
        val limpio = login.trim().lowercase(Locale.ROOT)
        return limpio.isNotEmpty() && limpio in logins
    }
}
