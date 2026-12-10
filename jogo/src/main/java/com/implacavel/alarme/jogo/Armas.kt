package com.implacavel.alarme.jogo

import kotlin.math.cos
import kotlin.math.sin

/**
 * Uma arma. [intervalo] é o tempo entre tiros; [municao] -1 é infinita; [velocidadeProjetil] 0 é tiro instantâneo (senão
 * o projétil voa nessa velocidade, em células por segundo); [area] > 0 explode no impacto; [magnetismo] é o cone de ajuda
 * na mira, em radianos. [melhorias] são as opções que o altar oferece para esta arma. Uma arma com outro jeito de atirar
 * (leque, perfurar, corrente) herda e troca [disparar].
 */
open class Arma(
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

    /** O tiro, com [dano] já somado às melhorias: um projétil lento, ou o alvo na mira (com [area], explode nele). */
    open fun disparar(p: Partida, dano: Int) {
        val j = p.jogador
        if (velocidadeProjetil > 0) {
            p.projeteis += Projetil(j.x, j.y, cos(j.angulo) * velocidadeProjetil, sin(j.angulo) * velocidadeProjetil, dano, area, id)
        } else p.alvoNaMira(this)?.let {
            p.acertar(it)
            if (area > 0) p.explodir(it.x, it.y, area, dano) else it.levar(dano, p)
        } ?: p.baterNaMira()
    }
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
