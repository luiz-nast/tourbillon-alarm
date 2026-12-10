package com.implacavel.alarme.jogo

import kotlin.random.Random

/** Uma melhoria do altar. [custo], se houver, vem escrito na carta (ex.: "Slower fire"). [aplicar] muda o [Jogador]. */
class Melhoria(val id: String, val nome: String, val custo: String?, val aplicar: (Jogador) -> Unit)

/** Uma melhoria de arma: cada par `efeito to valor` soma em `<arma>.<efeito>` do [Jogador], que a [Arma] lê com `extra`. */
fun melhoria(arma: String, id: String, nome: String, custo: String?, vararg efeitos: Pair<String, Double>) =
    Melhoria("$arma-$id", nome, custo) { j -> efeitos.forEach { (efeito, valor) -> j.somar("$arma.$efeito", valor) } }

/** As melhorias gerais (a segunda opção do altar). Uma fatia nova acrescenta uma linha. */
val MELHORIAS_GERAIS = listOf(
    Melhoria("vida-mais", "Tough: +25% max health", null) { it.vidaMax = it.vidaMax * 5 / 4; it.vida = it.vidaMax.toDouble() },
    Melhoria("pe-leve", "Swift: +10% speed", null) { it.multVelocidade *= 1.1 },
    Melhoria("ima", "Magnet: pulls items from farther", null) { it.ima += 1.5 },
    Melhoria("vampiro", "Leech: heal 3 per kill", "Max health -15%") { it.curaPorMorte += 3; it.vidaMax = it.vidaMax * 85 / 100; it.vida = minOf(it.vida, it.vidaMax.toDouble()) },
    Melhoria("canhao", "Glass cannon: +25% damage, all guns", "Take 25% more damage") { it.multDano += 0.25; it.somar(VULNERAVEL, 0.25) },
)

/** Chave de [Jogador.extra]: quanto a mais de dano o jogador recebe. */
const val VULNERAVEL = "vulneravel"

/**
 * O caminho de evolução da partida: onde ficam os altares e o que cada um dá. Em 14% de N está um altar extra para a 2ª
 * arma chegar cedo (na partida de 70, na morte 10); depois vêm 20/40/60/80%. Os de índice 0, 2 e 4 dão uma arma nova; os de 1 e 3,
 * uma escolha entre duas melhorias (a da arma na mão e uma geral), e uma das duas sempre tem custo.
 */
object Progressao {
    private val PORCENTOS = listOf(14, 20, 40, 60, 80)
    private val DA_ARMA = listOf(true, false, true, false, true)

    /** As mortes de cada altar: [PORCENTOS] de [meta] arredondados para cima (em inteiros: o ponto flutuante erra 100 * 0,14), e sempre crescendo (com meta 10: 2, 3, 4, 6, 8). */
    fun limiares(meta: Int): List<Int> {
        var antes = 0
        return PORCENTOS.map { maxOf((meta * it + 99) / 100, antes + 1).also { n -> antes = n } }
    }

    /** A arma do altar [indice], ou null se ele dá melhorias (ou não há arma para dar). O 1º altar de arma sorteia as de tier 1; os outros, as de tier 2. */
    fun arma(jogador: Jogador, indice: Int, acaso: Random): Arma? {
        if (!DA_ARMA[indice]) return null
        val faltam = ARMAS.filter { it !in jogador.armas }
        val tier = if (DA_ARMA.take(indice).none { it }) 1 else 2
        return (faltam.filter { it.tier == tier }.ifEmpty { faltam }).randomOrNull(acaso)
    }

    /** As cartas: uma melhoria da arma na mão e uma geral (as que o jogador ainda não tem); se nenhuma tem custo, troca por uma que tenha. */
    fun cartas(jogador: Jogador, acaso: Random): List<Melhoria> {
        val daArma = jogador.arma.melhorias.filter { it !in jogador.melhorias }
        val gerais = MELHORIAS_GERAIS.filter { it !in jogador.melhorias }
        var a = daArma.randomOrNull(acaso)
        var g = gerais.randomOrNull(acaso)
        if (a?.custo == null && g?.custo == null) {
            val comCusto = (daArma.filter { it.custo != null }.map { it to true } + gerais.filter { it.custo != null }.map { it to false }).randomOrNull(acaso)
            if (comCusto != null) if (comCusto.second) a = comCusto.first else g = comCusto.first
        }
        return listOfNotNull(a, g)
    }
}
