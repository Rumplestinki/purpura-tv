package dev.purpura.tv.ui.siguiendo

// temporal, se reemplaza por Helix

import dev.purpura.tv.datos.modelo.Directo

object DirectosDeEjemplo {
    val enVivoAhora: List<Directo> = listOf(
        Directo(
            login = "chess",
            nombreVisible = "Chess",
            titulo = "Torneo internacional de ajedrez en directo con análisis",
            categoria = "Ajedrez",
            espectadores = 18_400,
        ),
        Directo(
            login = "ibai",
            nombreVisible = "Ibai",
            titulo = "Charlando y viendo anuncios de la semana con el chat",
            categoria = "Charlando",
            espectadores = 42_500,
        ),
        Directo(
            login = "illojuan",
            nombreVisible = "IlloJuan",
            titulo = "Maratón retro de aventuras clásicas sin guías",
            categoria = "Juegos retro",
            espectadores = 28_400,
        ),
        Directo(
            login = "midudev",
            nombreVisible = "Midudev",
            titulo = "Construyendo una app desde cero en directo",
            categoria = "Desarrollo de software",
            espectadores = 4_850,
        ),
        Directo(
            login = "auronplay",
            nombreVisible = "AuronPlay",
            titulo = "Tarde tranquila de historias y partidas con amigos",
            categoria = "Charlando",
            espectadores = 61_200,
        ),
        Directo(
            login = "elxokas",
            nombreVisible = "ElXokas",
            titulo = "Subiendo rango sin perder la calma ni un segundo",
            categoria = "World of Warcraft",
            espectadores = 15_000,
        ),
    )

    val recomendados: List<Directo> = listOf(
        Directo(
            login = "rivers_gg",
            nombreVisible = "Rivers",
            titulo = "Torneo comunitario con premios para los seguidores",
            categoria = "Eventos especiales",
            espectadores = 19_300,
        ),
        Directo(
            login = "spreen",
            nombreVisible = "Spreen",
            titulo = "Desafío extremo en supervivencia con la comunidad",
            categoria = "Minecraft",
            espectadores = 34_700,
        ),
        Directo(
            login = "cristinini",
            nombreVisible = "Cristinini",
            titulo = "Noche de rol y misterio en el servidor nuevo",
            categoria = "Grand Theft Auto V",
            espectadores = 7_600,
        ),
        Directo(
            login = "baitybait",
            nombreVisible = "BaityBait",
            titulo = "Analizando noticias de la industria y juegos indies",
            categoria = "Charlando",
            espectadores = 6_150,
        ),
        Directo(
            login = "silithur",
            nombreVisible = "Silithur",
            titulo = "Probando lanzamientos cooperativos de esta semana",
            categoria = "Variedad",
            espectadores = 950,
        ),
    )
}
