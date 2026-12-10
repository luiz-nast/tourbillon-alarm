package com.implacavel.alarme.jogo

/** Um tipo de objeto do mapa (a legenda diz `objeto=<id>`). [aoQuebrar] roda quando a [vida] acaba. O sprite vem de [SpritesDeObjetos] pelo [id]. */
open class Objeto(val id: String, val vida: Int = 1) {
    val sprite: Sprite by lazy { SpritesDeObjetos.todas.getValue(id) }

    open fun aoQuebrar(p: Partida, o: ObjetoVivo) = Unit
}

class ObjetoVivo(val tipo: Objeto, override val x: Double, override val y: Double) : Alvo {
    override val raio = 0.4
    var vida = tipo.vida

    override fun levar(dano: Int, p: Partida, area: Boolean) {
        if (vida <= 0) return
        vida -= dano
        if (vida <= 0) p.quebrar(this)
    }
}

/** O barril explode em área (raio 2,5; dano 40), em cadeia com os vizinhos. */
val BARRIL = object : Objeto("barril") {
    override fun aoQuebrar(p: Partida, o: ObjetoVivo) = p.explodir(o.x, o.y, 2.5, 40)
}

/** Os objetos que a legenda do mapa pode pôr. Uma fatia nova acrescenta uma linha. */
val OBJETOS = listOf(BARRIL)

/** Um veículo: [velocidade] multiplica a do jogador, [duracao] em segundos, [atropela] mata o bicho que ele pega. Vira o [Mapa] `objeto=<id>`. */
class Veiculo(val id: String, val velocidade: Double, val duracao: Double, val atropela: Boolean = true) {
    val sprite: Sprite by lazy { SpritesDeObjetos.todas.getValue(id) }
}

/** Um veículo parado no mapa, esperando o jogador. */
class VeiculoNoMapa(val tipo: Veiculo, val x: Double, val y: Double)

/** O buggy anda sozinho para a frente (o arrasto escolhe o rumo) e dura 40 s. */
val BUGGY = Veiculo("buggy", velocidade = 2.0, duracao = 40.0)

/** Os veículos que a legenda do mapa pode pôr. Uma fatia nova acrescenta uma linha. */
val VEICULOS = listOf(BUGGY)
