package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Sprites dos [MOVEIS] e dos efeitos de cenário (poeira, chama), desenhados por código numa tela de 64x64 (como o resto do jogo) e escalados para [L].
 * Cada forma leva luz de cima e da esquerda; a silhueta ganha um contorno escuro, para o móvel se ler de longe e na penumbra.
 * A figura enche a tela inteira: a tela é esticada para `larg` x `alt` células, com o pé no chão (embaixo).
 */
object SpritesDeMoveis {
    private const val N = 64
    private val CONTORNO = cor(28, 22, 26)

    private val MADEIRA = cor(176, 120, 68)
    private val MADEIRA_ESCURA = cor(116, 74, 44)
    private val METAL = cor(120, 126, 134)
    private val BRANCO = cor(238, 236, 228)
    private val VERDE = cor(70, 140, 70)

    private fun tom(c: Int, d: Int) = cor(((c shr 16) and 255) + d, ((c shr 8) and 255) + d, (c and 255) + d)

    private class Pincel {
        val px = IntArray(N * N)

        private fun por(x: Int, y: Int, c: Int, relevo: Int, t: Double, s: Double) {
            if (x !in 0 until N || y !in 0 until N) return
            px[y * N + x] = tom(c, (relevo * (0.5 - t) + relevo * 0.4 * (0.5 - s)).toInt() + ruido(x, y, 3, c))
        }

        /** Um retângulo de (x0, y0) a (x1, y1), inclusive, mais claro no alto e à esquerda. */
        fun ret(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, relevo: Int = 18) {
            for (y in y0..y1) for (x in x0..x1) por(x, y, c, relevo, (y - y0) / max(1, y1 - y0).toDouble(), (x - x0) / max(1, x1 - x0).toDouble())
        }

        fun elipse(cx: Int, cy: Int, rx: Int, ry: Int, c: Int, relevo: Int = 18) {
            for (y in cy - ry..cy + ry) for (x in cx - rx..cx + rx) {
                val u = (x - cx).toDouble() / rx
                val v = (y - cy).toDouble() / ry
                if (u * u + v * v <= 1) por(x, y, c, relevo, (y - cy + ry) / (2.0 * ry), (x - cx + rx) / (2.0 * rx))
            }
        }

        fun linha(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, espessura: Int = 1) {
            val n = max(abs(x1 - x0), abs(y1 - y0)).coerceAtLeast(1)
            for (i in 0..n) for (dy in 0 until espessura) for (dx in 0 until espessura) {
                val x = x0 + (x1 - x0) * i / n + dx
                val y = y0 + (y1 - y0) * i / n + dy
                if (x in 0 until N && y in 0 until N) px[y * N + x] = c
            }
        }

        /** Pinta pixel a pixel com [f] (cor 0 deixa como está). */
        fun cada(f: (Int, Int) -> Int) {
            for (y in 0 until N) for (x in 0 until N) f(x, y).let { if (it != 0) px[y * N + x] = it }
        }

        /** Põe o contorno (se [contorno]) e escala para [L]. */
        fun pronto(contorno: Boolean): IntArray {
            val c = IntArray(N * N) { i ->
                val x = i % N
                val y = i / N
                fun opaco(a: Int, b: Int) = a in 0 until N && b in 0 until N && px[b * N + a] != 0
                if (px[i] != 0) px[i] else if (contorno && (opaco(x + 1, y) || opaco(x - 1, y) || opaco(x, y + 1) || opaco(x, y - 1))) CONTORNO else 0
            }
            return IntArray(L * L) { c[(it / L * N / L) * N + it % L * N / L] }
        }
    }

    private fun desenhar(larg: Double, alt: Double, contorno: Boolean = true, f: Pincel.() -> Unit) = Sprite(Pincel().apply(f).pronto(contorno), larg, alt)

    private fun carro(corDaLataria: Int) = desenhar(1.5, 0.9) {
        elipse(18, 52, 9, 9, cor(32, 32, 36)); elipse(18, 52, 4, 4, METAL)
        elipse(48, 52, 9, 9, cor(32, 32, 36)); elipse(48, 52, 4, 4, METAL)
        ret(14, 10, 48, 32, corDaLataria, 24)
        ret(2, 28, 62, 50, corDaLataria, 24)
        ret(18, 14, 31, 28, cor(150, 198, 224), 30); ret(34, 14, 45, 28, cor(150, 198, 224), 30)
        linha(32, 12, 32, 30, tom(corDaLataria, -50), 2)
        ret(1, 46, 63, 51, cor(60, 60, 66)); ret(57, 34, 62, 40, cor(255, 236, 150)); ret(2, 34, 6, 40, cor(220, 40, 40))
        elipse(18, 52, 4, 4, METAL); elipse(48, 52, 4, 4, METAL)
    }

    /** Um pedaço de lousa: só a ponta [esq] ou [dir] leva moldura, para três pedaços lado a lado formarem um quadro-negro largo só. */
    private fun lousa(esq: Boolean, dir: Boolean) = desenhar(1.0, 1.4) {
        val x0 = if (esq) 2 else 0
        val x1 = if (dir) 61 else 63
        val verde = cor(30, 66, 52)
        ret(x0, 6, x1, 40, MADEIRA_ESCURA, 14)
        ret(if (esq) 5 else 0, 9, if (dir) 58 else 63, 37, verde, 14)
        val giz = cor(232, 232, 220)
        if (!esq) linha(0, 16, 22, 16, giz)
        if (esq) { linha(10, 16, 32, 16, giz); linha(10, 22, 46, 22, giz) }
        if (!dir && !esq) linha(8, 26, 40, 26, giz)
        if (dir) { linha(4, 20, 30, 20, giz); elipse(46, 29, 5, 4, verde, 0); linha(41, 29, 51, 29, cor(240, 200, 90)) }
        ret(x0 + 1, 38, x1 - 1, 41, cor(196, 196, 200), 10)
    }

    /** Uma bola de fogo no meio da tela, de raio [r], e a fumaça no fim (as bordas rasgadas pelo ruído). */
    private fun chama(r: Int, fumaca: Boolean) = desenhar(1.8, 1.8, contorno = false) {
        cada { x, y ->
            val d = hypot((x - 32).toDouble(), (y - 38) * 1.1)
            val borda = r + ruido(x, y, 3) + ruido(x / 3, y / 3, 4, 5)
            when {
                d > borda -> 0
                fumaca -> if (ruido(x, y, 6, 2) > 2) 0 else cor(84 + ruido(x, y, 8), 80, 78)
                d > borda * 0.72 -> cor(200, 56, 20)
                d > borda * 0.42 -> cor(250, 150, 30)
                else -> cor(255, 236, 160)
            }
        }
    }

    /** Uma nuvem de poeira de raio [r] com lascas de madeira. */
    private fun poeira(r: Int) = desenhar(0.9, 0.9, contorno = false) {
        cada { x, y ->
            val d = hypot((x - 32).toDouble(), (y - 44).toDouble())
            when {
                d < r + ruido(x, y, 3) -> if (ruido(x, y, 4, 7) > 2) cor(150, 120, 80) else cor(214, 200, 176)
                d < r * 2 && ruido(x, y, 9, 3) > 7 -> cor(116, 74, 44)
                else -> 0
            }
        }
    }

    val CHAMA = listOf(chama(10, false), chama(20, false), chama(27, false), chama(26, true))
    val CHAMA_GRANDE = CHAMA.map { Sprite(it.pixels, 3.4, 3.4) }
    val POEIRA = listOf(poeira(8), poeira(14), poeira(18))

    val todas: Map<String, Sprite> = mapOf(
        "mesa" to desenhar(1.0, 0.8) {
            ret(7, 31, 12, 62, MADEIRA_ESCURA); ret(51, 31, 56, 62, MADEIRA_ESCURA)
            ret(3, 26, 60, 32, MADEIRA_ESCURA, 10)
            ret(3, 16, 60, 26, cor(196, 144, 88), 22)
            ret(24, 16, 40, 26, cor(190, 60, 56), 14)
            elipse(14, 20, 7, 3, BRANCO); elipse(50, 20, 7, 3, BRANCO); elipse(32, 18, 4, 3, VERDE)
        },
        "escrivaninha" to desenhar(1.0, 0.8) {
            ret(5, 30, 10, 62, MADEIRA_ESCURA); ret(53, 30, 58, 62, MADEIRA_ESCURA)
            ret(36, 32, 56, 56, MADEIRA, 20); ret(40, 36, 52, 41, MADEIRA_ESCURA, 0); ret(40, 46, 52, 51, MADEIRA_ESCURA, 0)
            ret(3, 24, 60, 32, MADEIRA_ESCURA, 10)
            ret(3, 14, 60, 25, cor(150, 100, 62), 22)
            ret(8, 7, 14, 15, cor(190, 60, 56), 12); ret(14, 4, 21, 15, cor(60, 110, 170), 12); ret(21, 8, 27, 15, cor(226, 190, 80), 12)
            ret(34, 15, 46, 20, cor(240, 240, 232), 8); linha(36, 17, 44, 17, cor(110, 110, 120))
            ret(50, 4, 51, 15, cor(60, 62, 70)); elipse(51, 6, 7, 3, cor(240, 190, 70), 10); ret(46, 14, 56, 16, cor(60, 62, 70))
        },
        "criado-mudo" to desenhar(0.5, 0.55) {
            ret(8, 24, 56, 62, MADEIRA, 22)
            ret(12, 30, 52, 42, MADEIRA_ESCURA, 10); ret(28, 34, 36, 36, METAL, 0)
            ret(12, 46, 52, 58, MADEIRA_ESCURA, 10); ret(28, 50, 36, 52, METAL, 0)
            ret(6, 20, 58, 26, cor(196, 144, 88), 22)
            ret(30, 14, 34, 21, cor(60, 62, 70)); elipse(32, 10, 9, 8, cor(244, 214, 120), 12)
        },
        "mesa-professora" to desenhar(1.0, 0.8) {
            ret(6, 28, 11, 62, MADEIRA_ESCURA); ret(52, 28, 57, 62, MADEIRA_ESCURA)
            ret(14, 34, 49, 58, MADEIRA, 16); ret(18, 38, 45, 54, MADEIRA_ESCURA, 8); ret(28, 44, 36, 47, METAL, 0)
            ret(2, 20, 61, 30, cor(150, 100, 62), 22)
            ret(8, 12, 26, 21, cor(240, 240, 232), 8); linha(10, 15, 22, 15, cor(110, 110, 120)); linha(10, 18, 20, 18, cor(110, 110, 120))
            ret(32, 8, 40, 20, cor(60, 110, 170), 12); ret(33, 13, 39, 15, BRANCO, 0)
            elipse(50, 15, 5, 5, cor(210, 52, 48), 20); ret(50, 8, 51, 11, MADEIRA_ESCURA, 0)
        },
        "cadeira" to desenhar(0.55, 0.85) {
            ret(12, 40, 18, 62, MADEIRA_ESCURA); ret(46, 40, 52, 62, MADEIRA_ESCURA)
            ret(10, 32, 54, 41, MADEIRA)
            ret(14, 4, 50, 31, MADEIRA)
            for (x in listOf(24, 32, 40)) ret(x, 7, x + 1, 28, MADEIRA_ESCURA, 0)
        },
        "sofa" to desenhar(1.0, 0.8) {
            ret(6, 50, 12, 58, MADEIRA_ESCURA); ret(52, 50, 58, 58, MADEIRA_ESCURA)
            ret(6, 8, 58, 36, cor(64, 92, 156), 26)
            ret(8, 34, 56, 50, cor(84, 116, 184), 22)
            ret(31, 34, 32, 50, cor(44, 66, 116), 0); ret(31, 10, 32, 34, cor(44, 66, 116), 0)
            elipse(8, 36, 7, 14, cor(60, 86, 148), 26); elipse(56, 36, 7, 14, cor(60, 86, 148), 26)
            elipse(46, 32, 6, 6, cor(236, 196, 70))
        },
        "cama" to desenhar(1.0, 0.75) {
            ret(4, 56, 10, 62, MADEIRA_ESCURA); ret(54, 56, 60, 62, MADEIRA_ESCURA)
            ret(4, 6, 60, 28, MADEIRA_ESCURA, 20)
            ret(3, 28, 61, 58, BRANCO, 14)
            elipse(20, 30, 13, 5, cor(250, 250, 246), 10); elipse(44, 30, 13, 5, cor(250, 250, 246), 10)
            ret(3, 36, 61, 56, cor(84, 128, 176), 22)
            for (x in 8..56 step 12) ret(x, 36, x + 3, 56, cor(236, 200, 90), 6)
            ret(3, 54, 61, 58, MADEIRA, 10)
        },
        "estante" to desenhar(0.9, 1.5) {
            ret(4, 2, 59, 62, MADEIRA_ESCURA, 14)
            ret(7, 5, 56, 59, cor(58, 38, 28), 0)
            val livros = listOf(cor(190, 60, 56), cor(60, 110, 170), cor(226, 190, 80), cor(80, 150, 90), cor(150, 80, 170), cor(230, 230, 220))
            for ((i, topo) in listOf(5, 23, 41).withIndex()) {
                var x = 8
                var k = i * 5
                while (x < 55) {
                    val larg = 3 + ruido(k, i, 1, 2).let { it + 1 }
                    val alto = 11 + ruido(k, i, 3, 4)
                    ret(x, topo + 16 - alto, x + larg - 1, topo + 16, livros[(k * 7) % livros.size], 14)
                    x += larg
                    k++
                }
                ret(7, topo + 17, 56, topo + 18, MADEIRA, 8)
            }
        },
        "geladeira" to desenhar(0.7, 1.4) {
            ret(10, 2, 53, 62, cor(214, 220, 228), 22)
            ret(10, 22, 53, 23, cor(110, 116, 126), 0)
            ret(45, 7, 47, 17, METAL); ret(45, 27, 47, 45, METAL)
            ret(17, 30, 21, 34, cor(210, 60, 56)); ret(25, 38, 29, 42, cor(236, 196, 70)); ret(18, 12, 28, 15, cor(80, 160, 90))
            ret(12, 60, 20, 63, cor(60, 60, 66)); ret(43, 60, 51, 63, cor(60, 60, 66))
        },
        "fogao" to desenhar(0.8, 0.8) {
            ret(6, 4, 57, 14, cor(170, 176, 186), 20)
            ret(4, 20, 59, 62, cor(226, 226, 230), 20)
            ret(2, 14, 61, 22, cor(48, 48, 54), 12)
            elipse(16, 17, 7, 2, cor(18, 18, 22)); elipse(46, 17, 7, 2, cor(18, 18, 22))
            ret(10, 30, 53, 56, cor(38, 44, 56), 24); ret(14, 32, 49, 34, METAL, 8)
            for (x in listOf(14, 26, 38, 50)) elipse(x, 26, 2, 2, cor(60, 60, 66), 6)
        },
        "balcao-caixa" to desenhar(1.0, 0.9) {
            ret(3, 20, 60, 62, cor(132, 88, 54), 20)
            ret(7, 27, 28, 56, cor(156, 106, 64), 24); ret(36, 27, 57, 56, cor(156, 106, 64), 24)
            ret(1, 12, 62, 21, cor(232, 220, 196), 24)
            ret(40, 1, 56, 12, cor(96, 102, 110), 16); ret(43, 3, 53, 7, cor(120, 220, 140), 6)
        },
        "balcao-cozinha" to desenhar(1.0, 0.9) {
            ret(3, 22, 60, 62, cor(226, 222, 210), 20)
            ret(7, 29, 28, 56, cor(246, 242, 232), 20); ret(36, 29, 57, 56, cor(246, 242, 232), 20)
            ret(24, 40, 26, 44, METAL); ret(38, 40, 40, 44, METAL)
            ret(1, 14, 62, 23, cor(120, 126, 134), 24)
            ret(8, 17, 26, 21, cor(176, 182, 192), 10); ret(15, 8, 17, 17, METAL); ret(11, 7, 21, 9, METAL)
            elipse(46, 14, 5, 2, cor(236, 236, 230)); ret(41, 8, 51, 13, cor(210, 60, 56), 14)
        },
        "prateleira" to desenhar(1.0, 1.3) {
            ret(2, 2, 61, 63, cor(150, 156, 166), 16)
            val cores = listOf(cor(214, 60, 52), cor(236, 196, 72), cor(70, 150, 90), cor(70, 120, 190), cor(240, 240, 232), cor(226, 130, 50))
            for (nivel in 0..3) {
                val topo = 5 + nivel * 15
                val chao = topo + 12
                ret(4, topo, 59, chao, cor(86, 90, 100), 0)
                for (i in 0..6) {
                    val k = i * 3 + nivel * 5
                    val c = cores[k % cores.size]
                    val x = 6 + i * 7
                    when ((i + nivel) % 3) {
                        0 -> { elipse(x + 3, chao - 4, 3, 4, c, 24); ret(x, chao - 7, x + 6, chao - 6, tom(c, -40), 0); ret(x, chao - 3, x + 6, chao - 2, BRANCO, 0) } // lata
                        1 -> { ret(x + 1, chao - 6, x + 5, chao, c, 24); ret(x + 2, chao - 10, x + 4, chao - 6, c, 24); ret(x + 2, chao - 11, x + 4, chao - 10, tom(c, -50), 0) } // garrafa
                        else -> { ret(x, chao - 8, x + 6, chao, c, 20); ret(x, chao - 5, x + 6, chao - 3, cores[(k + 3) % cores.size], 0) } // caixa com rótulo
                    }
                }
                ret(3, chao + 1, 60, chao + 2, cor(190, 196, 204), 6)
            }
        },
        "carteira" to desenhar(0.7, 0.7) {
            ret(10, 26, 14, 62, METAL); ret(50, 26, 54, 62, METAL)
            ret(24, 42, 56, 48, cor(70, 110, 190), 16); ret(30, 48, 33, 62, METAL); ret(48, 48, 51, 62, METAL)
            ret(4, 14, 60, 26, cor(222, 178, 116), 24)
            ret(12, 8, 30, 14, cor(60, 120, 190), 14); ret(36, 10, 50, 14, BRANCO, 6)
        },
        "lousa" to lousa(esq = true, dir = true),
        "lousa-esq" to lousa(esq = true, dir = false),
        "lousa-meio" to lousa(esq = false, dir = false),
        "lousa-dir" to lousa(esq = false, dir = true),
        "planta" to desenhar(0.4, 0.7) {
            elipse(22, 28, 7, 13, VERDE); elipse(42, 28, 7, 13, tom(VERDE, -14)); elipse(32, 20, 7, 17, tom(VERDE, 12))
            ret(22, 44, 42, 62, cor(190, 100, 62), 22)
        },
        "bomba" to desenhar(0.6, 1.4) {
            ret(8, 56, 56, 62, cor(110, 114, 122))
            ret(14, 8, 50, 58, cor(206, 54, 48), 22)
            ret(10, 2, 54, 10, cor(60, 62, 70), 14)
            ret(20, 15, 44, 27, cor(26, 60, 44), 16); ret(22, 17, 36, 20, cor(130, 240, 150), 0)
            ret(18, 34, 46, 40, BRANCO, 10)
            linha(50, 30, 56, 38, cor(30, 30, 34), 3); linha(56, 38, 56, 50, cor(30, 30, 34), 3); ret(50, 26, 58, 32, METAL)
        },
        "lixeira" to desenhar(0.5, 0.7) {
            ret(14, 16, 50, 60, cor(96, 116, 122), 22)
            for (x in 20..44 step 6) ret(x, 20, x + 1, 56, cor(66, 82, 88), 0)
            ret(10, 10, 54, 18, cor(72, 88, 94), 16); ret(27, 5, 37, 10, cor(40, 44, 50))
        },
        "hidrante" to desenhar(0.4, 0.7) {
            ret(18, 54, 46, 62, cor(120, 110, 100))
            ret(22, 22, 42, 56, cor(206, 50, 44), 22)
            elipse(32, 22, 11, 10, cor(224, 66, 56), 22)
            ret(12, 32, 22, 40, cor(232, 196, 70), 14); ret(42, 32, 52, 40, cor(232, 196, 70), 14); ret(28, 8, 36, 12, cor(232, 196, 70))
        },
        "banco" to desenhar(1.0, 0.7) {
            ret(8, 34, 12, 62, cor(50, 56, 62)); ret(52, 34, 56, 62, cor(50, 56, 62))
            ret(2, 26, 62, 36, MADEIRA, 22)
            ret(3, 6, 61, 14, MADEIRA, 22); ret(3, 17, 61, 24, tom(MADEIRA, -10), 22)
            ret(2, 24, 6, 40, cor(50, 56, 62)); ret(58, 24, 62, 40, cor(50, 56, 62))
        },
        "poste" to desenhar(0.4, 2.2) {
            ret(24, 56, 40, 62, cor(60, 64, 72))
            ret(29, 12, 35, 58, cor(70, 76, 86), 24)
            ret(16, 8, 35, 12, cor(70, 76, 86), 24)
            elipse(17, 15, 8, 4, cor(255, 240, 160), 6); ret(10, 12, 24, 14, cor(255, 252, 214), 0)
        },
        "placa" to desenhar(0.5, 1.1) {
            ret(30, 28, 34, 62, METAL)
            elipse(32, 16, 15, 14, cor(206, 50, 44), 20); ret(21, 13, 43, 19, BRANCO, 10)
        },
        "caixa" to desenhar(0.6, 0.6) {
            ret(6, 10, 58, 60, MADEIRA, 22)
            linha(10, 14, 54, 56, MADEIRA_ESCURA, 4); linha(54, 14, 10, 56, MADEIRA_ESCURA, 4)
            ret(6, 10, 58, 15, MADEIRA_ESCURA, 8); ret(6, 55, 58, 60, MADEIRA_ESCURA, 8)
            ret(6, 10, 11, 60, MADEIRA_ESCURA, 8); ret(53, 10, 58, 60, MADEIRA_ESCURA, 8)
        },
        "bloco" to desenhar(0.9, 0.8) {
            ret(4, 24, 60, 62, cor(128, 132, 140), 26)
            ret(8, 10, 56, 24, cor(174, 178, 186), 20)
            linha(14, 32, 24, 44, cor(70, 72, 80), 2); linha(24, 44, 22, 56, cor(70, 72, 80), 2); linha(46, 28, 40, 40, cor(70, 72, 80), 2)
            ret(40, 44, 54, 56, cor(110, 114, 122), 10)
        },
        "fonte" to desenhar(1.2, 1.3) {
            elipse(32, 54, 29, 8, cor(150, 154, 164), 20); elipse(32, 53, 25, 5, cor(80, 160, 214), 12)
            ret(28, 28, 36, 52, cor(150, 154, 164), 20)
            elipse(32, 28, 13, 4, cor(150, 154, 164), 20); elipse(32, 27, 10, 2, cor(80, 160, 214), 8)
            ret(31, 6, 33, 26, cor(170, 224, 250), 0)
            for (dx in listOf(-8, 8)) { linha(32, 8, 32 + dx / 2, 12, cor(170, 224, 250), 2); linha(32 + dx / 2, 12, 32 + dx, 22, cor(170, 224, 250), 2) }
        },
        "arvore-praca" to desenhar(1.6, 2.6) {
            ret(27, 36, 37, 62, cor(110, 76, 48), 22)
            elipse(32, 22, 24, 17, cor(52, 120, 54), 22)
            elipse(18, 28, 14, 12, cor(46, 110, 50), 22); elipse(46, 28, 14, 12, cor(46, 110, 50), 22)
            elipse(32, 12, 17, 10, cor(76, 150, 70), 22); elipse(24, 16, 7, 5, cor(110, 180, 88), 10)
        },
        "altar-extra" to desenhar(0.8, 1.6) {
            ret(20, 44, 44, 62, cor(76, 72, 100), 20); ret(16, 58, 48, 63, cor(56, 52, 76))
            cada { x, y ->
                val meio = 28
                val metade = if (y < 28) (y - 12) * 9 / 16 else (44 - y) * 9 / 16
                if (y in 12..44 && abs(x - 32) <= metade) cor(90 + (32 - x) * 2 + (44 - y) * 2, 210 - (y - 12), 230 - abs(y - meio)) else 0
            }
            ret(31, 0, 33, 11, cor(210, 255, 250), 0)
        },
    ) + listOf(cor(190, 52, 48) to "carro-parado", cor(60, 112, 188) to "carro-parado-azul", cor(228, 188, 56) to "carro-parado-amarelo").associate { (c, id) -> id to carro(c) }
}
