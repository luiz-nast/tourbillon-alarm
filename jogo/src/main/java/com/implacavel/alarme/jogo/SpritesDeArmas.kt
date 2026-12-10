package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido

/** A arma na mão (L x L, vista de trás, cano para cima), por id da [Arma]. Uma fatia nova acrescenta uma linha. */
object SpritesDeArmas {
    val todas: Map<String, IntArray> = mapOf(
        "pistola" to gerar(L, L) { x, y ->
            val n = ruido(x, y, 6)
            when {
                x in 29..34 && y in 6..9 -> cor(30, 30, 34) // a massa de mira
                x in 26..37 && y in 10..38 -> cor(96 + n + (x - 26) * 3, 100 + n + (x - 26) * 3, 110 + n + (x - 26) * 3) // o cano e o ferrolho
                x in 28..36 && y in 38..63 -> cor(78 + n, 52 + n, 34 + n) // a empunhadura
                else -> 0
            }
        },
    )
}
