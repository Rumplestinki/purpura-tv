package dev.purpura.tv.datos.portada

/**
 * Filas por tema, en el orden en que salen. Cada nombre es el de la categoría en Twitch, en inglés y
 * tal cual; uno que Twitch no conozca se ignora. Entre todos no deben pasar de 80: van en una sola
 * petición de 100 junto con las categorías del usuario.
 */
enum class TemaPortada(internal val nombres: List<String>) {
    CHARLA_E_IRL(
        listOf("Just Chatting", "IRL", "Travel & Outdoors", "Food & Drink"),
    ),
    SHOOTERS_EN_EQUIPO(
        listOf(
            "VALORANT",
            "Counter-Strike",
            "Overwatch",
            "Overwatch 2",
            "Apex Legends",
            "THE FINALS",
            "Marvel Rivals",
            "Tom Clancy's Rainbow Six Siege",
            "Tom Clancy's Rainbow Six Siege X",
            "Call of Duty: Warzone",
            "Battlefield 6",
            "Fortnite",
            "Team Fortress 2",
            "Halo Infinite",
            "PUBG: BATTLEGROUNDS",
        ),
    ),
    INDIE(
        listOf(
            "Hollow Knight",
            "Hollow Knight: Silksong",
            "Hades",
            "Hades II",
            "Stardew Valley",
            "Terraria",
            "Phasmophobia",
            "Lethal Company",
            "R.E.P.O.",
            "PEAK",
            "Celeste",
            "Cuphead",
            "Undertale",
            "DELTARUNE",
            "Among Us",
            "The Binding of Isaac: Repentance",
            "Don't Starve Together",
            "Overcooked! 2",
            "Project Zomboid",
            "Vampire Survivors",
            "Dead Cells",
            "The Forest",
        ),
    ),
    MOVIL(
        listOf(
            "Free Fire",
            "Clash Royale",
            "Brawl Stars",
            "Clash of Clans",
            "Pokémon GO",
            "Pokémon UNITE",
            "Pokémon Trading Card Game Pocket",
            "Mobile Legends: Bang Bang",
            "PUBG Mobile",
            "Call of Duty: Mobile",
            "Honor of Kings",
            "League of Legends: Wild Rift",
        ),
    ),
    MESA_Y_CARTAS(
        listOf(
            "Chess",
            "Poker",
            "Board Games",
            "Magic: The Gathering",
            "Hearthstone",
            "Yu-Gi-Oh! Master Duel",
            "Pokémon Trading Card Game",
            "Pokémon Trading Card Game Live",
            "Slay the Spire",
            "Slay the Spire II",
            "Balatro",
            "MARVEL SNAP",
            "Legends of Runeterra",
            "Tabletop Simulator",
            "UNO",
        ),
    ),
}
