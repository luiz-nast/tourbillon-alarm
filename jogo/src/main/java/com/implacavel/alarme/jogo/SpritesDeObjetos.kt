package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.disco
import com.implacavel.alarme.jogo.Pintura.elipse
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.abs

/** Sprites de objetos do mapa, itens, projétil e altar, por nome. Uma fatia nova acrescenta uma linha. */
object SpritesDeObjetos {
    val todas: Map<String, Sprite> = mapOf(
        "barril" to Sprite(
            gerar(L, L) { x, y ->
                val n = ruido(x, y, 8)
                when {
                    x !in 14..50 || y !in 10..62 -> 0
                    y % 16 in 0..2 -> cor(60, 60, 66)
                    else -> cor(190 + n - (x - 14) / 2, 50 + n, 40 + n)
                }
            },
            0.7, 0.8,
        ),
        "altar" to Sprite(
            gerar(L, L) { x, y ->
                val n = ruido(x, y, 8)
                val runa = (y == 46 || y == 54) && x in 29..35 && x % 2 == 0
                when {
                    abs(x - 32) <= 1 && y < 28 -> cor(255, 250, 210)
                    abs(x - 32) <= 3 && y < 28 -> cor(255, 214, 110)
                    abs(x - 32) + abs(y - 34) * 6 / 5 <= 9 -> cor(120 + (32 - x) * 4, 235 - (y - 25) * 4, 255 - abs(y - 34) * 5)
                    runa -> cor(255, 214, 110)
                    x in 24..40 && y in 44..60 -> cor(112 + n + (32 - x), 104 + n + (32 - x), 148 + n + (60 - y))
                    x in 18..46 && y in 58..63 -> cor(78, 74, 100)
                    else -> 0
                }
            },
            1.0, 3.2,
        ),
        "vida" to Sprite(
            gerar(L, L) { x, y ->
                val caixa = x in 12..52 && y in 14..54
                val miolo = x in 14..50 && y in 16..52
                val cruz = (x in 28..36 && y in 20..48) || (x in 18..46 && y in 30..38)
                when {
                    !caixa -> 0
                    !miolo -> cor(40, 20, 28) // contorno escuro
                    cruz -> if (x in 28..30 || y in 30..31) cor(255, 110, 116) else cor(214, 36, 52)
                    x + y < 44 -> cor(255, 255, 255) // brilho no canto de cima
                    else -> cor(236 - y / 2, 238 - y / 2, 244 - y / 2) // a caixinha clara
                }
            },
            0.4, 0.4,
        ),
        "municao" to Sprite(gerar(L, L) { x, y -> if (x in 16..48 && y in 24..48) cor(230, 190, 60 + ruido(x, y, 10)) else 0 }, 0.4, 0.4),
        "projetil" to Sprite(gerar(L, L) { x, y -> if (disco(x, y, 32, 32, 14)) cor(255, 230, 120) else if (elipse(x, y, 32, 32, 24, 24)) cor(255, 140, 40, 160) else 0 }, 0.3, 0.3),
    ) + SpritesDeBichos.projeteis + SpritesDeMoveis.todas
}
