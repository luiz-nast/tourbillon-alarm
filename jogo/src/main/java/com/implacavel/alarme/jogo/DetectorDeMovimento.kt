package com.implacavel.alarme.jogo

import kotlin.math.hypot

/** Janela de tempo em que a distância andada é somada, em segundos. */
const val JANELA_S = 10.0

/** Distância mínima andada na janela, em células, para valer como "fazendo" (vários passos, não uma tremida). */
const val LIMIAR_CELULAS = 3.0

/** Quanto vale a distância andada de veículo no detector: andar de carro não vale como caminhar. */
const val ESCALA_DE_VEICULO = 1.0 / 3

/** Só conta distância quando o jogador se afasta da âncora mais que isto, em células: filtra tremida e vaivém curto. */
const val RAIO_ANCORA = 1.0

/**
 * Diz se o jogador está andando de verdade pelo mapa, para a escada de bipes. Virar no lugar não muda a posição, então
 * não conta. A cada vez que a posição sai do [raio] da âncora, soma-se o salto e a âncora vai para lá; só os saltos
 * dos últimos [janelaS] segundos valem. Andar em círculo grande conta; tremer ou ir e voltar um passinho, não.
 * Quem usa chama [reiniciar] quando o jogador volta do "morto" (o salto até o ponto seguro não é andar). A distância
 * de veículo entra com [escala] [ESCALA_DE_VEICULO] em [passo].
 */
class DetectorDeMovimento(
    private val janelaS: Double = JANELA_S,
    private val limiar: Double = LIMIAR_CELULAS,
    private val raio: Double = RAIO_ANCORA,
) {
    private class Salto(val t: Double, val distancia: Double)

    private val saltos = ArrayDeque<Salto>()
    private var agora = 0.0
    private var ancoraX = Double.NaN
    private var ancoraY = 0.0

    var fazendo = false
        private set

    /** Avança [dt] segundos com o jogador em (x, y) e devolve se está fazendo; [escala] pesa a distância deste passo. */
    fun passo(dt: Double, x: Double, y: Double, escala: Double = 1.0): Boolean {
        agora += dt
        if (ancoraX.isNaN()) { ancoraX = x; ancoraY = y }
        val salto = hypot(x - ancoraX, y - ancoraY)
        if (salto > raio) {
            saltos.addLast(Salto(agora, salto * escala))
            ancoraX = x
            ancoraY = y
        }
        while (saltos.isNotEmpty() && saltos.first().t < agora - janelaS) saltos.removeFirst()
        fazendo = saltos.sumOf { it.distancia } >= limiar
        return fazendo
    }

    /** Teleporte (entrar ou sair de um veículo): a âncora vai para (x, y) sem somar o salto, que não é andar. */
    fun ancorar(x: Double, y: Double) {
        ancoraX = x
        ancoraY = y
    }

    fun reiniciar() {
        saltos.clear()
        ancoraX = Double.NaN
        fazendo = false
    }
}
