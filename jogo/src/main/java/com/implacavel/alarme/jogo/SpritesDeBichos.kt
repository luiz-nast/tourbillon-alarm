package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.disco
import com.implacavel.alarme.jogo.Pintura.elipse
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido

/** Os quadros de andar (dois) de cada bicho, por id do [TipoDeBicho]. Uma fatia nova acrescenta uma linha. */
object SpritesDeBichos {
    /** Bicho de frente: corpo oval, cabeça, orelhas, olhos e duas pernas que se alternam em [quadro] (0 ou 1). */
    private fun bicho(r: Int, g: Int, b: Int, quadro: Int) = gerar(L, L) { x, y ->
        val n = ruido(x, y, 8)
        val levantada = if (quadro == 0) 0 else 5
        val perna = elipse(x, y, 24, 58 - levantada, 5, 6) || elipse(x, y, 40, 53 + levantada, 5, 6)
        val orelha = { cx: Int -> (x - cx).let { it in -4..4 && y in 6..14 && (y - 6) * 5 >= kotlin.math.abs(it) * 4 } }
        when {
            disco(x, y, 27, 21, 3) || disco(x, y, 37, 21, 3) -> if (disco(x, y, 28, 22, 1) || disco(x, y, 38, 22, 1)) cor(20, 20, 30) else cor(255, 255, 240)
            elipse(x, y, 32, 25, 12, 11) -> cor(r + n, g + n, b + n)
            orelha(22) || orelha(42) -> cor(r * 3 / 4, g * 3 / 4, b * 3 / 4)
            elipse(x, y, 32, 42, 15, 14) -> if (y > 40 && x in 24..40) cor(r / 2 + 120, g / 2 + 120, b / 2 + 120) else cor(r + n, g + n, b + n)
            perna -> cor(r / 2, g / 2, b / 2)
            else -> 0
        }
    }

    private fun quadros(r: Int, g: Int, b: Int, larg: Double, alt: Double) = List(2) { Sprite(bicho(r, g, b, it), larg, alt) }

    val todas: Map<String, List<Sprite>> = mapOf(
        "rastejo" to quadros(222, 120, 40, 0.8, 0.9),
        "chefe" to quadros(150, 30, 60, 1.8, 2.0),
    )
}
