package com.implacavel.alarme.jogo

/**
 * Uma arma. [intervalo] é o tempo entre tiros; [municao] -1 é infinita; [velocidadeProjetil] 0 é tiro instantâneo (senão
 * o projétil voa nessa velocidade, em células por segundo); [area] > 0 explode no impacto; [magnetismo] é o cone de ajuda
 * na mira, em radianos. [melhorias] são as opções que o altar oferece para esta arma.
 */
class Arma(
    val id: String,
    val nome: String,
    val dano: Int,
    val intervalo: Double,
    val municao: Int = -1,
    val velocidadeProjetil: Double = 0.0,
    val area: Double = 0.0,
    val magnetismo: Double = 0.1,
    val melhorias: List<Melhoria> = emptyList(),
) {
    /** A arma na mão, de [SpritesDeArmas] pelo [id]. */
    val sprite: IntArray by lazy { SpritesDeArmas.todas.getValue(id) }
}

val PISTOLA = Arma(
    "pistola", "Pistol", dano = 1, intervalo = 0.25,
    melhorias = listOf(
        Melhoria("pistola-pesada", "Heavy rounds: +1 damage", "Slower fire") { it.danoExtra += 1; it.multIntervalo *= 1.3 },
        Melhoria("pistola-leve", "Quick trigger: faster fire", null) { it.multIntervalo *= 0.8 },
    ),
)

/** As armas que o altar pode dar (a Pistola já vem na mão). Uma fatia nova acrescenta uma linha. */
val ARMAS = listOf(PISTOLA)
