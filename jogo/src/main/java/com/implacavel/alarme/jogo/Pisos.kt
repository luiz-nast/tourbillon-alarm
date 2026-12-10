package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido

/** Texturas de piso por nome, o que a legenda do mapa chama em `piso=`. Uma fatia nova acrescenta uma linha. */
object Pisos {
    val todas: Map<String, IntArray> = mapOf(
        "grama" to gerar(L, L) { x, y ->
            val n = ruido(x, y, 12)
            if (ruido(x / 2, y / 2, 20, 3) > 12) cor(52 + n, 112 + n, 40 + n) else cor(74 + n, 140 + n, 56 + n)
        },
        "terra" to gerar(L, L) { x, y -> val n = ruido(x, y, 12); cor(138 + n, 104 + n, 70 + n) },
        "caminho" to gerar(L, L) { x, y ->
            val pedra = ruido(x / 6, y / 6, 20, 9)
            val n = ruido(x, y, 8)
            if ((x % 6 == 0 || y % 6 == 0) && pedra > -5) cor(120, 108, 92) else cor(196 + pedra + n, 182 + pedra + n, 152 + pedra + n)
        },
        "lava" to gerar(L, L) { x, y ->
            val brilho = ruido(x / 4, y / 4, 60, 2)
            val n = ruido(x, y, 10)
            cor(220 + brilho / 2 + n, 90 + brilho + n, 20 + n)
        },
    ) + Predios.pisos
}
