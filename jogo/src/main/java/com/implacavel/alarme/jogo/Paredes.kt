package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.sin

/** Texturas de parede por nome, o que a legenda do mapa chama em `parede=`. Uma fatia nova acrescenta uma linha. */
object Paredes {
    val todas: Map<String, IntArray> = mapOf(
        "pedra" to gerar(L, L) { x, y ->
            val bloco = (x / 16) * 7 + (y / 16) * 13
            val tom = ruido(bloco, bloco, 16)
            val musgo = ruido(x / 3, y / 3, 30, 5) > 14 && y > 40
            val n = ruido(x, y, 8)
            when {
                x % 16 == 0 || y % 16 == 0 -> cor(54, 56, 58)
                musgo -> cor(70 + n, 118 + n, 60 + n)
                else -> cor(122 + tom + n, 126 + tom + n, 128 + tom + n)
            }
        },
        "tijolo" to gerar(L, L) { x, y ->
            val n = ruido(x, y, 14)
            val junta = y % 8 == 0 || (x + if ((y / 8) % 2 == 0) 0 else 16) % 32 == 0
            if (junta) cor(70 + n / 2, 64 + n / 2, 60 + n / 2) else cor(168 + n, 74 + n, 52 + n)
        },
        "madeira" to gerar(L, L) { x, y ->
            val tabua = x / 8
            val veio = ruido(x, y / 6, 10, tabua) + (sin(y * 0.3 + tabua * 2) * 5).toInt()
            if (x % 8 == 0) cor(60, 38, 24) else cor(150 + veio, 104 + veio, 66 + veio)
        },
        "porta" to gerar(L, L) { x, y ->
            val n = ruido(x, y, 7)
            when {
                (x - 50) * (x - 50) + (y - 34) * (y - 34) <= 12 -> cor(236, 200, 80)
                x < 3 || x > 60 || y < 3 || y > 60 -> cor(54, 30, 18)
                y % 21 in 3..5 -> cor(48 + n, 46 + n, 52 + n)
                x % 10 == 0 -> cor(70, 40, 24)
                else -> cor(112 + n, 66 + n, 38 + n)
            }
        },
    ) + Predios.paredes
}
