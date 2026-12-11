package com.implacavel.alarme.jogo

/**
 * Um tipo de objeto do mapa (a legenda diz `objeto=<id>`). [vida] 0 é cenário (não leva tiro); acima disso ele quebra e roda
 * [aoQuebrar]. [barra] barra o corpo e o tiro lento, mas nunca a vista nem o tiro instantâneo (é cobertura); [toca] roda
 * [aoTocar] quando o jogador chega perto. O [marco] (a árvore gigante, o vulcão) se vê além do alcance da névoa; só as paredes que o raio alcançou o cobrem. O sprite vem de [SpritesDeObjetos] pelo [id].
 */
open class Objeto(val id: String, val vida: Int = 0, val barra: Boolean = false, val toca: Boolean = false, val marco: Boolean = false) {
    val sprite: Sprite by lazy { SpritesDeObjetos.todas.getValue(id) }

    open fun aoQuebrar(p: Partida, o: ObjetoVivo) = Unit

    open fun aoTocar(p: Partida, o: ObjetoVivo) = Unit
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
val BARRIL = Explosivo("barril", vida = 1, barra = false, raio = 2.5, dano = 40)

/** Os objetos que a legenda do mapa pode pôr. Uma fatia nova acrescenta uma linha. */
val OBJETOS = listOf(BARRIL) + OBJETOS_DA_FLORESTA + OBJETOS_DE_FORNALHA + OBJETOS_DA_CIDADE + OBJETOS_DE_GELEIRA + OBJETOS_DO_DESERTO
