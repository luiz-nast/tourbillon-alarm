package com.implacavel.alarme.jogo

/** O jogador: posição em células, ângulo em radianos (0 = leste, y cresce para baixo), vida, armas e melhorias. */
class Jogador(var x: Double, var y: Double) {
    var angulo = 0.0
    var vidaMax = 100
    var vida = 100.0
    var arma: Arma = PISTOLA
    val armas = mutableListOf(PISTOLA)
    /** A arma que estava na mão antes desta: o toque de trocar alterna entre as duas. */
    var anterior: Arma? = null
    val municao = mutableMapOf<String, Int>()
    val melhorias = mutableListOf<Melhoria>()
    var danoExtra = 0
    var multIntervalo = 1.0
    var multVelocidade = 1.0
    /** Raio, em células, em que os itens do chão voam até o jogador. */
    var ima = 2.0
    /** Vida devolvida a cada bicho morto. */
    var curaPorMorte = 0.0
    /** O que as melhorias de uma arma mudam, por chave `<arma>.<efeito>` (ex.: `escopeta.leque`); as armas leem com [extra]. */
    private val extras = mutableMapOf<String, Double>()

    fun extra(chave: String) = extras[chave] ?: 0.0

    fun somar(chave: String, valor: Double) { extras.merge(chave, valor, Double::plus) }
}
