package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.T
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.abs
import kotlin.math.hypot

/**
 * As peças dos prédios: fachada de cada tipo (casa de tijolo e de madeira, mercado, escola, escritório, posto, cabana, iglu,
 * templo), paredes internas, portas, cercas e pisos e forros de cada cômodo. Entram em [Paredes] e [Pisos] pelo nome.
 * Todas se repetem a cada 32 pontos na vertical (a parede de 1,5 mostra a textura uma vez e meia) e a cada célula na horizontal:
 * por isso não têm rodapé nem beiral, só padrão. Desenhadas em 64 pontos e ampliadas para [T].
 */
object Predios {
    private fun tex(f: (Int, Int) -> Int) = gerar(T, T) { x, y -> f(x * 64 / T, y * 64 / T) }

    /** Cor de [base] com [d] somado (e o ruído fino da textura). */
    private fun tom(base: Int, d: Int, x: Int = 0, y: Int = 0) = cor(((base shr 16) and 255) + d + ruido(x, y, 5), ((base shr 8) and 255) + d + ruido(x, y, 5, 1), (base and 255) + d + ruido(x, y, 5, 2))

    /** Tijolos de [bw] x [bh] em fiadas desencontradas: devolve o tom do tijolo em (x, y), ou null na junta. */
    private fun fiada(x: Int, y: Int, bw: Int, bh: Int, sal: Int): Int? {
        val fila = y / bh
        val xx = x + if (fila % 2 == 0) 0 else bw / 2
        if (y % bh == 0 || xx % bw == 0) return null
        return ruido(fila, xx / bw, 14, sal)
    }

    private fun tijolo(base: Int, junta: Int, bw: Int, bh: Int, sal: Int) = tex { x, y ->
        val t = fiada(x, y, bw, bh, sal)
        if (t == null) tom(junta, 0, x, y) else tom(base, t - (if (y % bh == bh - 1) 14 else 0), x, y)
    }

    private fun vidro(topo: Int, x: Int, y: Int) = tom(topo, ((x + y) % 32).let { if (it < 8) 44 else 0 } - y % 16, x, y)

    /** A rachadura de [base]: um raio escuro com um fio de luz no meio, para o segredo se ler de longe. */
    private fun rachada(base: IntArray): IntArray {
        val marca = IntArray(64 * 64)
        fun risca(caminho: List<Pair<Int, Int>>) = caminho.zipWithNext().forEach { (a, b) ->
            val n = maxOf(abs(b.first - a.first), abs(b.second - a.second))
            for (i in 0..n) for (dx in -2..2) {
                val x = (a.first + (b.first - a.first) * i / n + dx).coerceIn(0, 63)
                marca[(a.second + (b.second - a.second) * i / n) * 64 + x] = when (abs(dx)) { 0 -> cor(255, 214, 120); 1 -> cor(34, 26, 26); else -> cor(90, 80, 74) }
            }
        }
        risca(listOf(32 to 0, 28 to 12, 37 to 24, 30 to 34, 38 to 46, 33 to 58, 34 to 63))
        risca(listOf(30 to 34, 19 to 41, 12 to 54))
        risca(listOf(37 to 24, 48 to 29, 56 to 40))
        return tex { x, y -> marca[y * 64 + x].takeIf { it != 0 } ?: base[(y * T / 64) * T + x * T / 64] }
    }

    private val tijoloDaCasa = tijolo(cor(172, 80, 58), cor(208, 198, 182), 16, 8, 1)
    private val pedraDoTemplo = tex { x, y ->
        val bloco = ruido(x / 32, y / 16, 14, 3)
        val g = y % 32 - 20
        val glifo = g in 0..7 && when (x / 16 % 3) {
            0 -> abs(hypot((x % 16 - 8).toDouble(), (g - 4).toDouble()) - 3) < 1
            1 -> abs(g - (abs(x % 8 - 4) + 2)) < 1
            else -> abs(x % 16 - 8) + abs(g - 4) * 2 in 5..6 || (x % 16 == 8 && g == 4)
        }
        when {
            glifo -> cor(40, 156, 154)
            y % 16 == 0 || x % 32 == if ((y / 16) % 2 == 0) 0 else 16 -> cor(124, 90, 54)
            else -> tom(cor(216, 180, 120), bloco, x, y)
        }
    }
    private val blocosDeGelo = tex { x, y ->
        val t = fiada(x, y, 16, 8, 2)
        when {
            t == null -> tom(cor(150, 186, 216), 0, x, y)
            ruido(x, y, 40, 8) > 34 -> cor(255, 255, 255)
            else -> tom(cor(214, 232, 246), t / 2 - (if (y % 8 == 7) 22 else 0), x, y)
        }
    }

    val paredes: Map<String, IntArray> = mapOf(
        "casa-tijolo" to tijoloDaCasa,
        "casa-madeira" to tex { x, y -> if (y % 8 == 0) tom(cor(110, 88, 52), 0, x, y) else tom(cor(226, 204, 146), ruido(x / 6, y, 8, 4) - (if (y % 8 == 1) -10 else 0), x, y) },
        "mercado" to tex { x, y -> tom(if (x / 8 % 2 == 0) cor(204, 52, 48) else cor(242, 238, 228), -(x % 8 / 6) * 24 - (if (y % 16 > 13) 14 else 0), x, y) },
        "escola" to tex { x, y ->
            val faixa = y % 32 in 12..18
            when {
                x % 32 == 0 -> tom(cor(168, 140, 80), 0, x, y)
                faixa -> tom(cor(70, 120, 190), if (y % 32 == 12) 24 else 0, x, y)
                else -> tom(cor(238, 214, 142), ruido(x / 4, y / 4, 6, 3), x, y)
            }
        },
        "escritorio" to tex { x, y ->
            if (x % 16 == 0 || y % 16 == 0) tom(cor(74, 80, 90), 0, x, y) else vidro(cor(50, 100, 128), x, y).let { tom(it, ruido(x / 16, y / 16, 10, 6)) }
        },
        "posto" to tex { x, y ->
            val v = y % 32
            when {
                v in 8..19 -> tom(cor(206, 44, 38), 0, x, y)
                v in 22..24 -> tom(cor(40, 90, 170), 0, x, y)
                else -> tom(cor(238, 236, 228), ruido(x / 8, y / 8, 4, 2), x, y)
            }
        },
        "cabana" to tex { x, y ->
            val v = y % 16
            tom(cor(138, 92, 54), 26 - abs(v - 8) * 6 + ruido(x / 2, y, 8, 3) - (if (v == 0) 34 else 0), x, y)
        },
        "iglu" to blocosDeGelo,
        "templo" to pedraDoTemplo,
        "interna-bege" to tex { x, y -> tom(cor(234, 224, 202), ruido(x / 2, y / 8, 4, 1), x, y) },
        "interna-verde" to tex { x, y -> if (y % 32 in 14..16) tom(cor(152, 112, 72), 0, x, y) else tom(cor(176, 206, 178), ruido(x / 2, y / 8, 4, 1), x, y) },
        "interna-azulejo" to tex { x, y ->
            val borda = y % 32 in 16..23
            if (x % 8 == 0 || y % 8 == 0) tom(cor(168, 184, 192), 0, x, y)
            else tom(if (borda) cor(60, 120, 172) else cor(240, 244, 246), if (x % 8 == 1 || y % 8 == 1) 8 else 0, x, y)
        },
        "porta-interna" to tex { x, y ->
            val v = y % 32
            val quadro = x in 8..55 && v in 4..27
            when {
                x < 3 || x > 60 -> tom(cor(96, 62, 38), 0, x, y)
                quadro && (x < 10 || v < 6) -> tom(cor(190, 134, 86), 18, x, y)
                quadro && (x > 53 || v > 25) -> tom(cor(126, 82, 50), 0, x, y)
                else -> tom(cor(158, 106, 66), ruido(x / 3, y, 6, 1), x, y)
            }
        },
        "porta-casa" to tex { x, y ->
            when {
                x < 4 || x > 59 -> tom(cor(220, 214, 200), 0, x, y)
                x % 12 == 0 -> tom(cor(22, 56, 66), 0, x, y)
                (x % 12 == 6) && y % 16 == 8 -> cor(236, 200, 100)
                else -> tom(cor(44, 96, 110), ruido(x / 3, y, 6, 1), x, y)
            }
        },
        "porta-vidro" to tex { x, y ->
            when {
                x < 3 || x > 60 || x in 30..33 -> tom(cor(150, 156, 166), 0, x, y)
                y % 32 in 15..17 -> tom(cor(196, 200, 208), 0, x, y)
                else -> vidro(cor(126, 186, 214), x, y)
            }
        },
        "cerca" to tex { x, y -> if (x % 8 == 0) tom(cor(70, 64, 52), 0, x, y) else tom(cor(240, 238, 230), if (y % 32 in 6..8) -22 else 0, x, y) },
        "sebe" to tex { x, y -> tom(cor(54, 124, 54), ruido(x / 2, y / 2, 22, 5) + ruido(x, y, 10), x, y) },
        "rachada-pedra" to rachada(tex { x, y -> tom(cor(126, 128, 132), ruido(x / 16, y / 16, 10, 2) - (if (x % 16 == 0 || y % 16 == 0) 60 else 0), x, y) }),
        "rachada-tijolo" to rachada(tijoloDaCasa),
        "rachada-templo" to rachada(pedraDoTemplo),
        "rachada-gelo" to rachada(blocosDeGelo),
    )

    private fun ladrilho(x: Int, y: Int, lado: Int, a: Int, b: Int, junta: Int, sal: Int) =
        if (x % lado == 0 || y % lado == 0) tom(junta, 0, x, y) else tom(if ((x / lado + y / lado) % 2 == 0) a else b, ruido(x / lado, y / lado, 5, sal), x, y)

    val pisos: Map<String, IntArray> = mapOf(
        "taco" to tex { x, y ->
            val fila = y / 8
            val xx = (x + fila % 2 * 16) % 32
            if (y % 8 == 0 || xx == 0) tom(cor(92, 58, 34), 0, x, y) else tom(cor(168, 116, 68), ruido(fila, (x + fila % 2 * 16) / 32, 16, 1) + ruido(x / 4, y, 5), x, y)
        },
        "tapete" to tex { x, y ->
            val d = abs(x % 32 - 16) + abs(y % 32 - 16)
            tom(when { d < 3 -> cor(226, 204, 150); d in 12..13 -> cor(206, 180, 130); d < 17 -> cor(138, 48, 58); else -> cor(52, 66, 112) }, 0, x, y)
        },
        "ceramica" to tex { x, y -> ladrilho(x, y, 16, cor(224, 210, 182), cor(206, 186, 154), cor(150, 140, 118), 3) },
        "carpete" to tex { x, y -> tom(cor(88, 108, 150), ruido(x, y, 12, 4), x, y) },
        "mercado-piso" to tex { x, y -> ladrilho(x, y, 16, cor(238, 238, 234), cor(190, 196, 202), cor(224, 224, 220), 5) },
        "escola-piso" to tex { x, y -> if (y % 32 == 0 || x % 32 == 0) tom(cor(130, 144, 110), 0, x, y) else tom(cor(184, 198, 156), if (ruido(x, y, 9, 6) > 7) -22 else ruido(x / 4, y / 4, 4), x, y) },
        "escritorio-piso" to tex { x, y -> if (y % 32 == 0 || x % 32 == 0) tom(cor(98, 102, 112), 0, x, y) else tom(cor(134, 138, 148), ruido(x, y, 10, 7), x, y) },
        "laje-posto" to tex { x, y ->
            val mancha = ruido(x / 8, y / 8, 30, 8) > 24
            if (y % 32 == 0 || x % 32 == 0) tom(cor(98, 98, 96), 0, x, y) else tom(if (mancha) cor(92, 90, 92) else cor(156, 156, 152), ruido(x, y, 7), x, y)
        },
        "rua" to tex { x, y -> tom(cor(70, 72, 78), ruido(x, y, 9, 9), x, y) },
        "rua-faixa-h" to tex { x, y -> if (y in 30..33 && x % 32 < 18) cor(240, 236, 214) else tom(cor(70, 72, 78), ruido(x, y, 9, 9), x, y) },
        "faixa-pedestre" to tex { x, y -> if (x % 16 in 3..11) tom(cor(238, 236, 226), ruido(x, y, 10, 3), x, y) else tom(cor(70, 72, 78), ruido(x, y, 9, 9), x, y) },
        "passeio" to tex { x, y -> if (x % 32 == 0 || y % 32 == 0) tom(cor(136, 134, 128), 0, x, y) else tom(cor(194, 192, 184), ruido(x / 8, y / 8, 5, 4), x, y) },
        "tabua" to tex { x, y -> if (x % 16 == 0) tom(cor(70, 46, 28), 0, x, y) else tom(cor(134, 92, 56), ruido(x / 16, y / 32, 14, 3) + ruido(x, y / 6, 6, 2), x, y) },
        "neve-batida" to tex { x, y -> tom(cor(226, 236, 246), ruido(x / 3, y / 3, 6, 5), x, y) },
        "laje-templo" to tex { x, y -> if (x % 32 == 0 || y % 32 == 0) tom(cor(124, 92, 56), 0, x, y) else tom(cor(206, 170, 112), ruido(x / 32, y / 32, 12, 4) + ruido(x / 2, y / 2, 6), x, y) },
        "forro-gesso" to tex { x, y -> if (x % 32 == 0 || y % 32 == 0) tom(cor(196, 194, 188), 0, x, y) else tom(cor(240, 238, 232), ruido(x, y, 3, 2), x, y) },
        "forro-madeira" to tex { x, y -> if (y % 8 == 0) tom(cor(88, 56, 32), 0, x, y) else tom(cor(146, 100, 60), ruido(x / 8, y, 8, 5), x, y) },
        "forro-luz" to tex { x, y ->
            when {
                x in 10..53 && y in 20..43 -> cor(255, 252, 226)
                x % 32 == 0 || y % 32 == 0 || x % 32 == 31 || y % 32 == 31 -> tom(cor(148, 150, 156), 0, x, y) // a junta de dois lados: ladrilha
                else -> tom(cor(204, 206, 210), ruido(x, y, 3, 2), x, y)
            }
        },
    )
}
