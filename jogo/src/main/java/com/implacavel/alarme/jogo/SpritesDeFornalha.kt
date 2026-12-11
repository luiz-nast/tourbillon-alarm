package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Os sprites de objeto do tema Fornalha: barril de magma, pilar e estátua de obsidiana, ossos, caldeirão, bigorna, forno, vagonete,
 * braseiro, gêiser, rochas, lingotes e cristal de brasa. Cada forma leva luz de cima e da esquerda e um contorno escuro. O que
 * **brilha** (magma, brasa, olhos) sai com o alfa [Render.BRASA]: o render o pinta sem luz nem névoa.
 */
object SpritesDeFornalha {
    private val CONTORNO = cor(20, 14, 20)
    private val FERRO = cor(66, 60, 70)
    private val FERRO_CLARO = cor(104, 98, 108)
    private val FERRUGEM = cor(122, 62, 40)
    private val OBSIDIANA = cor(34, 28, 46)
    private val MADEIRA = cor(112, 74, 46)
    private val BRASA = cor(255, 138, 32)
    private val OURO = cor(255, 208, 84)
    private val OSSO = cor(220, 210, 184)

    /** Laranja de ferro em brasa (o que a tela do pincel pintou com ruído de 3 em cada canal). */
    private fun quente(c: Int) = (c shr 16) and 255 > 235 && (c shr 8) and 255 in 90..190 && c and 255 < 110

    /** Uma tela de [L] x [L] onde se pinta forma por forma, de trás para a frente. */
    private class Tela {
        val px = IntArray(L * L)

        private fun por(x: Int, y: Int, c: Int, luz: Int) {
            if (x in 0 until L && y in 0 until L) px[y * L + x] = tom(c, luz + ruido(x, y, 3, c))
        }

        /** Retângulo mais claro à esquerda e em cima ([relevo] é o contraste). */
        fun ret(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, relevo: Int = 26) {
            for (y in y0..y1) for (x in x0..x1) {
                val u = (x - x0) / max(1.0, (x1 - x0).toDouble())
                val v = (y - y0) / max(1.0, (y1 - y0).toDouble())
                por(x, y, c, (relevo * (0.3 - u * 0.5 - v * 0.3)).toInt())
            }
        }

        /** Cilindro em pé: sombreado em curva de lado a lado. */
        fun cilindro(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, relevo: Int = 40) {
            for (y in y0..y1) for (x in x0..x1) {
                val u = ((x - x0) / max(1.0, (x1 - x0).toDouble())) * 2 - 1
                por(x, y, c, (relevo * (0.35 - u * 0.9 - u * u * 0.3)).toInt())
            }
        }

        fun elipse(cx: Int, cy: Int, rx: Int, ry: Int, c: Int, relevo: Int = 30) {
            for (y in cy - ry..cy + ry) for (x in cx - rx..cx + rx) {
                val u = (x - cx).toDouble() / rx
                val v = (y - cy).toDouble() / ry
                if (u * u + v * v <= 1) por(x, y, c, (relevo * (-0.3 * u - 0.5 * v)).toInt())
            }
        }

        fun poligono(vararg v: Int, c: Int, relevo: Int = 24) {
            val n = v.size / 2
            val xs = IntArray(n) { v[2 * it] }
            val ys = IntArray(n) { v[2 * it + 1] }
            val cx = xs.average()
            val cy = ys.average()
            for (y in ys.min()..ys.max()) for (x in xs.min()..xs.max()) {
                var dentro = false
                var j = n - 1
                for (i in 0 until n) {
                    if ((ys[i] > y) != (ys[j] > y) && x < (xs[j] - xs[i]) * (y - ys[i]) / (ys[j] - ys[i]).toDouble() + xs[i]) dentro = !dentro
                    j = i
                }
                if (dentro) por(x, y, c, (relevo * ((cx - x) * 0.05 + (cy - y) * 0.035)).toInt().coerceIn(-relevo, relevo))
            }
        }

        fun linha(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, espessura: Int = 1) {
            val n = max(abs(x1 - x0), abs(y1 - y0)).coerceAtLeast(1)
            for (i in 0..n) for (dy in 0 until espessura) for (dx in 0 until espessura) {
                val x = x0 + (x1 - x0) * i / n + dx
                val y = y0 + (y1 - y0) * i / n + dy
                if (x in 0 until L && y in 0 until L) px[y * L + x] = c
            }
        }

        /** Marca como brilho os pixels que [qual] diz que brilham (cor sem alfa): o render os pinta sem luz nem névoa. */
        fun brilhar(qual: (Int) -> Boolean) {
            for (i in px.indices) if (px[i] ushr 24 != 0 && qual(px[i] and 0xFFFFFF)) px[i] = (px[i] and 0xFFFFFF) or (Render.BRASA shl 24)
        }

        /** Um ponto ou traço de fogo, já brilhando. */
        fun fogo(x0: Int, y0: Int, x1: Int, y1: Int, c: Int = BRASA, espessura: Int = 2) = linha(x0, y0, x1, y1, (c and 0xFFFFFF) or (Render.BRASA shl 24), espessura)

        fun fogoElipse(cx: Int, cy: Int, rx: Int, ry: Int, c: Int = BRASA) {
            for (y in cy - ry..cy + ry) for (x in cx - rx..cx + rx) {
                val u = (x - cx).toDouble() / rx
                val v = (y - cy).toDouble() / ry
                if (u * u + v * v <= 1 && x in 0 until L && y in 0 until L) {
                    val quente = 1 - (u * u + v * v)
                    px[y * L + x] = (Render.BRASA shl 24) or (if (quente > 0.55) OURO else c and 0xFFFFFF)
                }
            }
        }

        /** O contorno escuro em volta da silhueta (sem apagar o brilho). */
        fun pronto(): IntArray {
            val c = px.copyOf()
            fun opaco(x: Int, y: Int) = x in 0 until L && y in 0 until L && px[y * L + x] != 0
            for (i in px.indices) if (px[i] == 0 && (opaco(i % L + 1, i / L) || opaco(i % L - 1, i / L) || opaco(i % L, i / L + 1) || opaco(i % L, i / L - 1))) c[i] = CONTORNO
            return c
        }
    }

    private fun desenhar(larg: Double, alt: Double, f: Tela.() -> Unit) = Sprite(Tela().apply(f).pronto(), larg, alt)

    private fun barrilDeMagma() = desenhar(0.7, 0.85) {
        cilindro(14, 12, 50, 60, FERRO)
        elipse(32, 12, 18, 6, tom(FERRO, 20))
        elipse(32, 12, 14, 4, tom(FERRUGEM, -20))
        fogoElipse(32, 12, 12, 3)
        for (y in listOf(20, 36, 52)) ret(14, y, 50, y + 3, FERRUGEM, 20)
        fogo(24, 22, 30, 34, espessura = 2); fogo(30, 34, 26, 46, espessura = 2); fogo(40, 26, 44, 40); fogo(44, 40, 40, 54, OURO, 1)
        for (x in listOf(17, 46)) for (y in listOf(21, 37, 53)) px[y * L + x] = tom(FERRUGEM, 40)
    }

    private fun pilarDeObsidiana() = desenhar(0.9, 2.4) {
        poligono(26, 4, 38, 4, 42, 12, 22, 12, c = OBSIDIANA, relevo = 30) // a ponta lascada
        ret(20, 12, 44, 50, OBSIDIANA, 40)
        ret(14, 50, 50, 59, tom(OBSIDIANA, 12), 30)
        ret(16, 8, 48, 13, tom(OBSIDIANA, 10), 30)
        ret(20, 12, 24, 50, tom(OBSIDIANA, 38), 10) // a faceta de luz
        fogo(34, 14, 30, 24, espessura = 2); fogo(30, 24, 36, 34); fogo(36, 34, 32, 46, OURO, 1); fogo(30, 24, 38, 18, BRASA, 1)
        fogo(18, 54, 46, 54, tom(BRASA, -50), 1)
    }

    private fun ossos() = desenhar(0.8, 0.5) {
        elipse(30, 46, 18, 8, tom(cor(60, 52, 58), 0), 6)
        elipse(22, 38, 9, 8, OSSO) // o crânio
        ret(18, 43, 27, 48, OSSO, 14)
        for (x in listOf(20, 25)) ret(x, 44, x + 1, 47, cor(40, 30, 36), 0)
        ret(19, 36, 22, 40, cor(34, 26, 32), 0); ret(24, 36, 27, 40, cor(34, 26, 32), 0)
        linha(30, 50, 56, 36, OSSO, 3); elipse(57, 35, 3, 3, OSSO); elipse(29, 51, 3, 3, OSSO)
        for (i in 0 until 4) linha(34 + i * 5, 46, 38 + i * 5, 56, tom(OSSO, -14), 2)
        linha(10, 56, 36, 58, OSSO, 3)
    }

    private fun caldeirao() = desenhar(1.0, 1.0) {
        for (x in listOf(16, 44)) ret(x, 50, x + 4, 62, FERRO, 20) // as pernas
        fogo(22, 58, 42, 58, tom(BRASA, -30), 2)
        elipse(32, 40, 26, 20, FERRO, 44)
        ret(8, 28, 56, 33, FERRO_CLARO, 30) // o aro
        elipse(32, 30, 25, 7, tom(FERRO, -8), 20)
        fogoElipse(32, 30, 21, 5)
        elipse(32, 29, 9, 2, OURO)
        for (x in listOf(4, 58)) elipse(x, 38, 3, 6, FERRO, 20) // as alças
        fogo(18, 33, 17, 44, BRASA, 2); fogo(44, 33, 47, 40, OURO, 1)
    }

    private fun bigorna() = desenhar(0.8, 0.7) {
        ret(18, 40, 46, 62, MADEIRA, 34) // o cepo
        elipse(32, 40, 14, 3, tom(MADEIRA, 20), 10)
        poligono(6, 24, 58, 24, 52, 30, 40, 34, 38, 42, 44, 42, 46, 46, 18, 46, 20, 42, 26, 42, 24, 34, 12, 30, c = FERRO, relevo = 40)
        ret(8, 24, 56, 27, FERRO_CLARO, 20)
        poligono(10, 24, 2, 28, 12, 30, c = FERRO, relevo = 30) // a ponta
        ret(18, 17, 40, 23, cor(255, 120, 40), 10)
        brilhar(::quente)
    }

    private fun forno() = desenhar(1.3, 1.6) {
        ret(4, 14, 60, 62, cor(104, 54, 44), 36)
        for (y in 18..58 step 8) for (x in 4..60) px[y * L + x] = cor(36, 24, 26)
        for (y in 14..58 step 8) for (x in (if ((y / 8) % 2 == 0) 8 else 14)..60 step 12) for (k in 0 until 8) if (y + k < 62) px[(y + k) * L + x] = cor(36, 24, 26)
        ret(24, 2, 40, 14, cor(86, 48, 40), 30) // a chaminé
        ret(22, 1, 42, 4, FERRO, 20)
        poligono(14, 62, 14, 40, 22, 30, 42, 30, 50, 40, 50, 62, c = cor(20, 10, 12), relevo = 6) // a boca em arco
        fogoElipse(32, 50, 14, 11)
        poligono(18, 62, 18, 44, 24, 36, 40, 36, 46, 44, 46, 62, c = cor(255, 138, 32), relevo = 0)
        brilhar(::quente)
        fogoElipse(32, 54, 8, 7, OURO)
        ret(10, 26, 54, 29, FERRO, 20) // a viga sobre a boca
    }

    private fun vagonete() = desenhar(1.0, 0.8) {
        for (x in listOf(14, 44)) { elipse(x, 56, 7, 7, FERRO, 40); elipse(x, 56, 3, 3, FERRO_CLARO, 10) }
        poligono(4, 20, 60, 20, 54, 52, 10, 52, c = cor(96, 70, 52), relevo = 44)
        ret(2, 17, 62, 22, FERRUGEM, 30)
        for (x in listOf(16, 32, 48)) ret(x, 24, x + 2, 50, tom(FERRUGEM, -24), 10) // as tábuas
        for (i in 0 until 7) elipse(10 + i * 7, 14 - (i % 2) * 3, 6, 5, cor(104 + i % 3 * 12, 96, 100), 30) // o minério
        for (x in listOf(17, 33, 47)) fogo(x, 10, x + 1, 11, OURO, 2) // pepitas quentes
    }

    private fun braseiro() = desenhar(0.6, 1.0) {
        ret(30, 30, 33, 58, FERRO, 10) // a haste
        linha(32, 50, 16, 62, FERRO, 3); linha(32, 50, 48, 62, FERRO, 3); linha(32, 50, 32, 62, FERRO, 3)
        poligono(12, 28, 52, 28, 44, 40, 20, 40, c = FERRO, relevo = 40)
        fogoElipse(32, 22, 14, 10, cor(255, 96, 18))
        fogoElipse(30, 16, 8, 12, BRASA)
        fogoElipse(34, 10, 4, 8, OURO)
        fogo(14, 28, 50, 28, tom(BRASA, -40), 2)
    }

    /** Um cone baixo de basalto com manchas de enxofre, a boca em brasa e a coluna de vapor saindo dela. */
    private fun geiser() = desenhar(1.0, 2.4) {
        elipse(32, 57, 25, 6, cor(40, 32, 36), 10)
        poligono(6, 58, 20, 42, 44, 42, 58, 58, c = cor(74, 64, 70), relevo = 44)
        for (y in 43..57) for (x in 8..56) if (px[y * L + x] != 0 && ruido(x / 3, y / 2, 10, 9) > 5 && ruido(x, y, 10, 4) > -6) px[y * L + x] = tom(cor(206, 182, 60), ruido(x, y, 14, 6)) // o enxofre: manchas pequenas e tortas, não bolinhas
        fogoElipse(32, 41, 11, 3)
        // A coluna de vapor: tons claros contínuos (o render não mistura transparência), mais larga no alto, com a borda roída
        for (y in 2..38) {
            val meio = 32 + sin(y * 0.22) * 4
            val meia = 4 + (38 - y) * 0.25
            for (x in (meio - meia).toInt()..(meio + meia).toInt()) {
                val borda = abs(x - meio) > meia - 1.5
                if (borda && ruido(x, y, 10, 5) > 0) continue
                px[y * L + x] = if (y > 28) cor(236, 224, 150) else if (abs(x - meio) < meia * 0.45) cor(252, 250, 244) else cor(224, 220, 216)
            }
        }
    }

    private fun rocha(grande: Boolean) = desenhar(if (grande) 1.1 else 0.6, if (grande) 1.0 else 0.5) {
        poligono(6, 60, 10, 32, 24, 12, 44, 8, 56, 28, 58, 60, c = cor(70, 64, 76), relevo = 50)
        poligono(24, 12, 44, 8, 40, 30, 28, 32, c = cor(100, 94, 106), relevo = 30)
        linha(40, 30, 38, 60, cor(40, 34, 46), 2)
        if (grande) { fogo(18, 34, 22, 46, BRASA, 2); fogo(22, 46, 18, 58, tom(BRASA, -50), 2) }
    }

    private fun lingotes() = desenhar(0.7, 0.5) {
        for ((x, y) in listOf(6 to 44, 28 to 44, 17 to 30, 39 to 30, 28 to 16)) {
            poligono(x, y + 12, x + 8, y, x + 26, y, x + 22, y + 12, c = cor(176, 118, 70), relevo = 36)
            ret(x + 8, y, x + 25, y + 2, cor(255, 190, 110), 10)
        }
        fogo(22, 30, 24, 32, OURO, 2); fogo(44, 44, 46, 46, OURO, 2)
    }

    private fun estatua() = desenhar(0.9, 2.0) {
        val pedra = cor(88, 76, 104) // mais clara que a obsidiana: preto sobre preto some contra o templo
        ret(14, 54, 50, 62, tom(pedra, 6), 30) // o pedestal
        poligono(18, 56, 20, 22, 26, 10, 38, 10, 44, 22, 46, 56, c = pedra, relevo = 44) // o manto com capuz
        fogo(18, 56, 20, 22, BRASA, 3); fogo(20, 22, 26, 10, BRASA, 3); fogo(26, 10, 38, 10, tom(BRASA, -30), 3) // a borda de brasa que desenha a silhueta
        elipse(32, 20, 8, 9, cor(14, 10, 20), 0) // o rosto na sombra
        fogo(27, 20, 29, 20, BRASA, 2); fogo(35, 20, 37, 20, BRASA, 2) // os olhos
        for (x in listOf(24, 32, 40)) linha(x, 30, x - 1, 54, tom(pedra, -22), 1)
        poligono(20, 30, 8, 44, 14, 48, 26, 38, c = pedra, relevo = 30)
        poligono(44, 30, 56, 44, 50, 48, 38, 38, c = pedra, relevo = 30)
        fogo(32, 34, 32, 46, tom(BRASA, -30), 1) // o fio de brasa no peito
    }

    private fun cristalDeBrasa() = desenhar(0.7, 0.9) {
        for ((x, alt, giro) in listOf(Triple(20, 34, -6), Triple(34, 50, 0), Triple(46, 28, 8))) {
            poligono(x - 7, 60, x - 4 + giro / 2, 60 - alt, x + giro, 60 - alt - 8, x + 4 + giro / 2, 60 - alt, x + 7, 60, c = cor(210, 80, 28), relevo = 50)
        }
        brilhar { true }
        ret(8, 58, 56, 62, cor(50, 42, 52), 20)
    }

    val todas: Map<String, Sprite> = mapOf(
        "barril-magma" to barrilDeMagma(),
        "pilar-obsidiana" to pilarDeObsidiana(),
        "ossos" to ossos(),
        "caldeirao" to caldeirao(),
        "bigorna" to bigorna(),
        "forno" to forno(),
        "vagonete" to vagonete(),
        "braseiro" to braseiro(),
        "geiser" to geiser(),
        "rocha" to rocha(grande = true),
        "rocha-pequena" to rocha(grande = false),
        "lingotes" to lingotes(),
        "estatua-obsidiana" to estatua(),
        "cristal-brasa" to cristalDeBrasa(),
    )
}
