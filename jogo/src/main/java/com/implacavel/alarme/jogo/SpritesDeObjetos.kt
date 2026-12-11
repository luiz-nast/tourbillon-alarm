package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.disco
import com.implacavel.alarme.jogo.Pintura.elipse
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/** Sprites de objetos do mapa, itens, projétil e altar, por nome. Uma fatia nova acrescenta uma linha. */
object SpritesDeObjetos {
    val todas: Map<String, Sprite> = mapOf(
        "barril" to Sprite(
            gerar(L, L) { x, y ->
                val n = ruido(x, y, 8)
                val u = (x - 32) / 18.0
                val k = 1.0 - 0.45 * u * u + 0.4 * exp(-((u + 0.4) / 0.18).pow(2)) // borda escura, faixa de brilho perto do meio
                val tampa = ((x - 32) / 18.0).pow(2) + ((y - 14) / 5.0).pow(2)
                val perigo = y in 30..46 && abs(x - 32) <= (y - 30) * 0.55 + 1 // o triângulo amarelo
                when {
                    x !in 14..50 || y !in 9..62 -> 0
                    tampa <= 1 -> if (tampa > 0.7) cor(120, 120, 128) else cor(196 + n, 198 + n, 206 + n)
                    perigo -> if (abs(x - 32) <= 1 && y in 36..42 || abs(x - 32) <= 1 && y in 44..45) cor(40, 30, 20) else cor(250, 200, 30)
                    y % 16 in 0..2 -> cor((70 * k).toInt(), (70 * k).toInt(), (78 * k).toInt())
                    else -> cor((190 * k).toInt() + n, (46 * k).toInt() + n, (36 * k).toInt() + n)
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
                    cruz -> if (x in 28..30 || y in 30..31) cor(255, 255, 255) else cor(228, 240, 232) // a cruz branca
                    x + y < 44 -> cor(96, 214, 120) // brilho no canto de cima
                    else -> cor(34, 158 - y / 2, 74 - y / 4) // a caixa verde
                }
            },
            0.4, 0.4,
        ),
        "municao" to Sprite(gerar(L, L) { x, y -> if (x in 16..48 && y in 24..48) cor(230, 190, 60 + ruido(x, y, 10)) else 0 }, 0.4, 0.4),
        "projetil" to Sprite(gerar(L, L) { x, y -> if (disco(x, y, 32, 32, 14)) cor(255, 230, 120) else if (elipse(x, y, 32, 32, 24, 24)) cor(255, 140, 40, 160) else 0 }, 0.3, 0.3),
    ) + SpritesDeBichos.projeteis + SpritesDeMoveis.todas + SpritesDeFloresta.objetos + SpritesDeFornalha.todas + SpritesDeCidade.todas + SpritesDeGeleira.objetos + SpritesDeDeserto.objetos
}
