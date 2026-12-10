package com.implacavel.alarme.jogo

/** O jogador: posição em células, ângulo em radianos (0 = leste, y cresce para baixo), vida, armas e melhorias. */
class Jogador(var x: Double, var y: Double) {
    var angulo = 0.0
    var vidaMax = 100
    var vida = 100.0
    var arma: Arma = PISTOLA
    val armas = mutableListOf(PISTOLA)
    val municao = mutableMapOf<String, Int>()
    val melhorias = mutableListOf<Melhoria>()
    var danoExtra = 0
    var multIntervalo = 1.0
    var multVelocidade = 1.0
    /** Raio, em células, em que os itens do chão voam até o jogador. */
    var ima = 2.0
}
