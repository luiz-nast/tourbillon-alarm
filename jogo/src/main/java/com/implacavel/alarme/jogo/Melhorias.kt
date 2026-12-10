package com.implacavel.alarme.jogo

/** Uma melhoria do altar. [custo], se houver, vem escrito na carta (ex.: "Slower fire"). [aplicar] muda o [Jogador]. */
class Melhoria(val id: String, val nome: String, val custo: String?, val aplicar: (Jogador) -> Unit)

/** As melhorias gerais (a segunda opção do altar). Uma fatia nova acrescenta uma linha. */
val MELHORIAS_GERAIS = listOf(
    Melhoria("vida-mais", "Tough: +25% max health", null) { it.vidaMax = it.vidaMax * 5 / 4; it.vida = it.vidaMax.toDouble() },
    Melhoria("pe-leve", "Swift: +10% speed", null) { it.multVelocidade *= 1.1 },
)
