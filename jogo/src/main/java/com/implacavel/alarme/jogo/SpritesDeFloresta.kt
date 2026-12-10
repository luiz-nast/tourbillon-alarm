package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.hypot

/**
 * Os sprites da Floresta: as árvores (três tipos, cada um em dois tamanhos), o marco (a árvore vermelha gigante), moitas, pedras,
 * cogumelos que brilham, as peças da serraria, do acampamento, do píer e da torre, e a pele dos bichos do tema. Tudo pintado com o
 * [Pincel], em coordenadas do mundo (células, `v` = 0 no alto), para a figura não sair esticada quando o sprite é alto.
 */
object SpritesDeFloresta {
    /** Uma tela do [Pincel] de [larg] x [alt] células: converte o mundo em pixels e pinta. */
    private class Mundo(val larg: Double, val alt: Double, val lado: Int = Pintura.L) {
        val p = Pincel(lado)
        fun x(u: Double) = lado / 2.0 + u / larg * lado
        fun y(v: Double) = v / alt * lado
        private fun rx(d: Double) = d / larg * lado
        private fun ry(d: Double) = d / alt * lado

        fun elipse(u: Double, v: Double, ru: Double, rv: Double) = Forma.elipse(x(u), y(v), rx(ru), ry(rv))
        fun disco(u: Double, v: Double, r: Double) = elipse(u, v, r, r)
        /** Um segmento grosso: [r1] e [r2] são a meia largura nas pontas, em células. */
        fun capsula(au: Double, av: Double, bu: Double, bv: Double, r1: Double, r2: Double = r1) = Forma.capsula(x(au), y(av), x(bu), y(bv), rx(r1), rx(r2))
        fun poligono(vararg uv: Double) = Forma.poligono(*DoubleArray(uv.size) { if (it % 2 == 0) x(uv[it]) else y(uv[it]) })

        fun pintar(f: Forma, cor: Int, liso: Boolean = false, borda: Boolean = !liso) = p.pintar(f, cor, liso, borda)

        /** Salpica a luz: um pixel em cada dez fica mais claro ou mais escuro (folha, casca, pedra). */
        fun salpicar(sal: Int, forca: Int = 22): Mundo {
            for (i in p.pixels.indices) {
                val c = p.pixels[i]
                if (c ushr 24 == 0) continue
                val n = ruido(i % lado, i / lado, 100, sal)
                if (n > 80) p.pixels[i] = tom(c, forca) else if (n < -80) p.pixels[i] = tom(c, -forca)
            }
            return this
        }

        /** O brilho de algo que acende: pontos [c] esparsos em volta de (u, v), mais ralos com a distância. */
        fun halo(u: Double, v: Double, r: Double, c: Int, sal: Int = 5): Mundo {
            val cx = x(u)
            val cy = y(v)
            val rp = rx(r)
            for (py in 0 until lado) for (px in 0 until lado) {
                if (p.pixels[py * lado + px] != 0 || ((px * 73856093) xor (py * 19349663)) and 1 != 0) continue
                val d = hypot(px + 0.5 - cx, (py + 0.5 - cy) * larg / alt) / rp
                if (d < 1 && ruido(px, py, 100, sal) < (1 - d) * 230 - 90) p.pixels[py * lado + px] = c or (0xFF shl 24)
            }
            return this
        }

        fun sombra(u: Double, v: Double, ru: Double, rv: Double): Mundo { p.sombra(x(u), y(v), rx(ru), ry(rv)); return this }
        fun sprite() = Sprite(p.pixels, larg, alt)
    }

    private fun mundo(larg: Double, alt: Double, lado: Int = Pintura.L, desenho: Mundo.() -> Unit) = Mundo(larg, alt, lado).apply(desenho).sprite()

    // ---- árvores

    /** Copas: um monte de discos de folha, do fundo (escuro) para a frente (claro), com a luz vindo de cima à esquerda. */
    private fun Mundo.copas(cor: Int, vararg d: Double) {
        for (i in d.indices step 3) pintar(disco(d[i], d[i + 1], d[i + 2]), cor)
    }

    private val pinheiro = mundo(2.2, 4.4, 128) {
        pintar(poligono(-0.12, 3.2, 0.12, 3.2, 0.17, 4.1, 0.34, 4.38, -0.34, 4.38, -0.17, 4.1), 0x5A3C26)
        for (i in 0 until 6) {
            val topo = 0.08 + i * 0.54
            val base = topo + 0.98
            val meia = 0.3 + i * 0.15
            val pontos = ArrayList<Double>()
            for (k in 0..6) { val t = k / 6.0; pontos += -meia * t - (if (k % 2 == 1) 0.09 else 0.0); pontos += topo + (base - topo) * t }
            for (k in 1..6) { pontos += -meia + 2 * meia * k / 6; pontos += base - (if (k % 2 == 1) 0.14 else 0.0) }
            for (k in 5 downTo 0) { val t = k / 6.0; pontos += meia * t + (if (k % 2 == 1) 0.09 else 0.0); pontos += topo + (base - topo) * t }
            pintar(poligono(*pontos.toDoubleArray()), if (i % 2 == 0) 0x2A6A3E else 0x336F3A)
        }
        salpicar(31)
    }

    private val carvalho = mundo(3.4, 3.8, 128) {
        pintar(poligono(-0.2, 1.8, 0.2, 1.8, 0.28, 3.4, 0.55, 3.76, -0.55, 3.76, -0.28, 3.4), 0x6B4A2B)
        pintar(capsula(-0.05, 2.3, -0.75, 1.5, 0.11, 0.07), 0x6B4A2B)
        pintar(capsula(0.05, 2.2, 0.75, 1.4, 0.11, 0.07), 0x6B4A2B)
        copas(0x234F2C, 0.0, 1.4, 1.2, -0.85, 1.7, 0.8, 0.85, 1.7, 0.8, -0.6, 0.8, 0.7, 0.6, 0.8, 0.7)
        copas(0x3A7C3C, -0.7, 1.4, 0.65, 0.75, 1.45, 0.65, 0.0, 0.95, 0.7, 0.0, 1.9, 0.6, -1.2, 1.9, 0.45, 1.2, 1.9, 0.45)
        copas(0x5C9A48, -0.45, 0.75, 0.4, 0.5, 0.8, 0.38, -0.1, 1.4, 0.5, 0.8, 1.2, 0.35, -0.85, 1.2, 0.35)
        salpicar(32)
    }

    private val betula = mundo(1.8, 3.4, 128) {
        pintar(capsula(0.0, 1.0, 0.05, 3.36, 0.07, 0.1), 0xE6E2D2)
        for (v in listOf(1.5, 1.95, 2.4, 2.8, 3.15)) pintar(poligono(-0.07, v, 0.12, v + 0.02, 0.1, v + 0.1, -0.06, v + 0.07), 0x2A2622, liso = true)
        pintar(capsula(0.0, 1.6, -0.45, 0.95, 0.04), 0xE6E2D2)
        pintar(capsula(0.03, 1.4, 0.4, 0.8, 0.04), 0xE6E2D2)
        copas(0x4E8A44, 0.0, 0.7, 0.5, -0.45, 1.0, 0.38, 0.45, 0.95, 0.38, -0.25, 0.5, 0.34, 0.3, 0.5, 0.34)
        copas(0x7DB65A, -0.1, 0.8, 0.36, -0.5, 1.05, 0.26, 0.5, 1.0, 0.26, 0.0, 0.4, 0.26, -0.3, 0.55, 0.24)
        copas(0xA6D46C, -0.2, 0.6, 0.18, 0.25, 0.9, 0.17, -0.55, 0.95, 0.14)
        salpicar(33)
    }

    /**
     * O marco: a árvore vermelha gigante, baixa e larga para a copa inteira caber no quadro de longe (a câmera não olha para cima): tronco curto
     * com raízes e uma copa de carmim, vermelho vivo, laranja e ouro, que fura a névoa verde.
     */
    /** As copas do marco, descidas [DESCIDA_DA_COPA] células: nenhum disco passa do alto da tela do sprite (ficaria cortado reto). */
    private fun Mundo.copasBaixas(cor: Int, vararg d: Double) = copas(cor, *DoubleArray(d.size) { if (it % 3 == 1) d[it] + DESCIDA_DA_COPA else d[it] })

    private const val DESCIDA_DA_COPA = 1.2

    private val arvoreGigante = mundo(24.0, 11.0, 256) {
        pintar(poligono(-1.3, 6.0, 1.3, 6.0, 1.5, 9.4, 2.4, 10.2, 3.8, 10.96, -3.8, 10.96, -2.4, 10.2, -1.5, 9.4), 0x9A3B24)
        for (r in listOf(-0.9, -0.3, 0.4, 1.0)) pintar(capsula(r, 7.0, r * 1.6, 10.9, 0.06, 0.1), 0x5A2A22, liso = true)
        pintar(capsula(-1.0, 6.6, -5.0, 4.4, 0.45, 0.2), 0x7C3428)
        pintar(capsula(1.0, 6.6, 5.0, 4.4, 0.45, 0.2), 0x7C3428)
        copasBaixas(0x7A1226, 0.0, 3.6, 4.2, -6.0, 4.6, 3.4, 6.0, 4.6, 3.4, -9.0, 5.4, 2.4, 9.0, 5.4, 2.4, -3.5, 2.2, 3.0, 3.5, 2.2, 3.0, 0.0, 1.5, 2.6, -7.5, 3.0, 2.4, 7.5, 3.0, 2.4)
        copasBaixas(0xD02024, -3.6, 3.6, 2.8, 3.6, 3.4, 2.8, 0.0, 2.6, 3.0, -7.0, 4.4, 2.2, 7.0, 4.2, 2.2, -9.0, 5.2, 1.5, 9.0, 5.0, 1.5, -5.4, 5.6, 1.8, 5.4, 5.4, 1.8, 0.0, 5.4, 2.0)
        copasBaixas(0xF2641C, -3.0, 2.6, 1.7, 3.4, 2.4, 1.7, 0.0, 1.6, 1.6, -6.0, 3.8, 1.3, 6.2, 3.6, 1.3, -1.5, 4.4, 1.3, 2.0, 4.6, 1.2, -8.0, 4.8, 0.9, 8.0, 4.8, 0.9)
        copasBaixas(0xFFB42E, -2.4, 1.8, 0.9, 2.6, 1.5, 0.9, 0.0, 1.0, 0.8, -5.0, 3.0, 0.7, 5.2, 2.8, 0.7, -3.0, 4.0, 0.6)
        salpicar(34, 26)
        salpicar(35, 14)
    }

    // ---- terreno

    private val moita = mundo(1.7, 1.0) {
        sombra(0.0, 0.97, 0.78, 0.07)
        copas(0x2A6A38, -0.55, 0.68, 0.34, 0.55, 0.68, 0.34, 0.0, 0.58, 0.42)
        copas(0x3E8442, -0.28, 0.42, 0.3, 0.3, 0.45, 0.3, -0.6, 0.78, 0.22, 0.6, 0.78, 0.22)
        copas(0x62A653, 0.0, 0.28, 0.26, -0.45, 0.6, 0.15, 0.4, 0.55, 0.15)
        for ((u, v) in listOf(-0.3 to 0.5, 0.25 to 0.62, 0.05 to 0.36, 0.45 to 0.42)) pintar(disco(u, v, 0.055), 0xD8343C, liso = true)
        salpicar(36, 18)
    }

    private val samambaia = mundo(1.1, 0.7) {
        sombra(0.0, 0.66, 0.4, 0.04)
        for ((fim, v) in listOf(-0.55 to 0.14, -0.3 to 0.02, 0.0 to -0.02, 0.32 to 0.04, 0.58 to 0.16)) {
            pintar(capsula(0.0, 0.66, fim * 0.5, 0.3 + v + 0.1, 0.05, 0.02), 0x3F8A44, liso = true)
            for (t in 1..4) {
                val u = fim * 0.5 * t / 4.5
                val vv = 0.66 - (0.66 - (0.3 + v + 0.1)) * t / 4.5
                pintar(capsula(u, vv, u - 0.12, vv + 0.05, 0.03, 0.01), 0x56A84E, liso = true)
                pintar(capsula(u, vv, u + 0.12, vv + 0.05, 0.03, 0.01), 0x56A84E, liso = true)
            }
        }
    }

    private val tronco = mundo(2.1, 0.75) {
        sombra(0.0, 0.7, 0.95, 0.06)
        pintar(capsula(-0.9, 0.46, 0.8, 0.42, 0.26, 0.26), 0x6B4A2B)
        pintar(capsula(-0.6, 0.3, 0.6, 0.26, 0.05, 0.05), 0x8C6440, liso = true)
        pintar(disco(0.82, 0.42, 0.24), 0xC8A06A)
        pintar(disco(0.82, 0.42, 0.15), 0xB48650, liso = true)
        pintar(disco(0.82, 0.42, 0.06), 0xC8A06A, liso = true)
        pintar(elipse(-0.2, 0.24, 0.35, 0.07), 0x4E8A3E, liso = true)
        pintar(capsula(-0.5, 0.2, -0.6, 0.06, 0.05, 0.03), 0x5A3C26)
        salpicar(37)
    }

    private val toco = mundo(0.9, 0.65) {
        sombra(0.0, 0.62, 0.42, 0.05)
        pintar(poligono(-0.32, 0.22, 0.32, 0.22, 0.38, 0.6, -0.38, 0.6), 0x6B4A2B)
        pintar(elipse(0.0, 0.22, 0.32, 0.11), 0xC8A06A)
        pintar(elipse(0.0, 0.22, 0.2, 0.07), 0xB48650, liso = true)
        pintar(elipse(0.0, 0.22, 0.08, 0.03), 0xC8A06A, liso = true)
        pintar(elipse(-0.22, 0.4, 0.09, 0.07), 0x4E8A3E, liso = true)
        salpicar(38)
    }

    private val pedraGrande = mundo(1.5, 1.15) {
        sombra(0.0, 1.1, 0.7, 0.07)
        pintar(poligono(-0.65, 1.05, -0.7, 0.55, -0.35, 0.2, 0.15, 0.1, 0.6, 0.4, 0.7, 1.05), 0x7A7E82)
        pintar(poligono(-0.3, 0.3, 0.1, 0.2, 0.35, 0.42, -0.1, 0.55), 0xA2A6A8, borda = false)
        pintar(elipse(-0.22, 0.2, 0.3, 0.1), 0x4E8A3E, liso = true)
        pintar(elipse(0.42, 0.52, 0.12, 0.06), 0x4E8A3E, liso = true)
        salpicar(39)
    }

    private val pedraMusgosa = mundo(1.1, 0.75) {
        sombra(0.0, 0.72, 0.5, 0.06)
        pintar(elipse(0.0, 0.46, 0.5, 0.26), 0x707478)
        pintar(elipse(-0.08, 0.32, 0.38, 0.17), 0x5E9A4C)
        pintar(elipse(-0.14, 0.27, 0.2, 0.08), 0x7CB85A, liso = true)
        salpicar(40)
    }

    private val raiz = mundo(1.8, 1.0) {
        sombra(0.0, 0.96, 0.8, 0.06)
        pintar(capsula(-0.7, 0.95, -0.35, 0.4, 0.22, 0.18), 0x7C3428)
        pintar(capsula(-0.35, 0.4, 0.3, 0.42, 0.2, 0.2), 0x7C3428)
        pintar(capsula(0.3, 0.42, 0.72, 0.95, 0.2, 0.22), 0x7C3428)
        pintar(elipse(-0.1, 0.34, 0.3, 0.07), 0x4E8A3E, liso = true)
        salpicar(41)
    }

    // ---- o que brilha

    private val cogumelo = mundo(1.0, 0.75) {
        for ((u, v, r) in listOf(Triple(-0.28, 0.42, 0.2), Triple(0.26, 0.38, 0.17), Triple(0.0, 0.3, 0.26))) {
            pintar(capsula(u, v + 0.05, u, 0.7, 0.05, 0.06), 0xE8E4D0)
            pintar(elipse(u, v, r, r * 0.62), if (r > 0.2) 0x30CDB6 else 0x58E8D0)
            pintar(disco(u - r * 0.35, v - r * 0.2, r * 0.13), 0xF4FFF8, liso = true)
            pintar(disco(u + r * 0.3, v - r * 0.05, r * 0.1), 0xF4FFF8, liso = true)
        }
        halo(0.0, 0.4, 0.55, 0x2A9C94)
    }

    private val cogumeloGigante = mundo(2.0, 2.5) {
        pintar(capsula(0.0, 1.0, 0.02, 2.45, 0.2, 0.3), 0xE8E4D0)
        pintar(elipse(0.0, 0.95, 0.95, 0.38), 0x1C7E78)
        pintar(elipse(0.0, 0.7, 0.92, 0.55), 0x30CDB6)
        pintar(disco(-0.4, 0.5, 0.11), 0xF4FFF8, liso = true)
        pintar(disco(0.3, 0.38, 0.14), 0xF4FFF8, liso = true)
        pintar(disco(0.55, 0.78, 0.09), 0xF4FFF8, liso = true)
        pintar(disco(-0.1, 0.8, 0.08), 0xF4FFF8, liso = true)
        halo(0.0, 0.8, 1.2, 0x2A9C94)
    }

    // ---- serraria

    private fun Mundo.torasEmPe(u: Double, v: Double, r: Double) {
        pintar(disco(u, v, r), 0x6B4A2B)
        pintar(disco(u, v, r * 0.78), 0xD2A870, liso = true)
        pintar(disco(u, v, r * 0.5), 0xB88650, liso = true)
        pintar(disco(u, v, r * 0.2), 0xD2A870, liso = true)
    }

    private val toras = mundo(1.9, 1.15) {
        sombra(0.0, 1.1, 0.9, 0.07)
        for (u in listOf(-0.66, -0.22, 0.22, 0.66)) torasEmPe(u, 0.88, 0.23)
        for (u in listOf(-0.44, 0.0, 0.44)) torasEmPe(u, 0.54, 0.23)
        for (u in listOf(-0.22, 0.22)) torasEmPe(u, 0.22, 0.2)
    }

    private val pranchas = mundo(1.7, 1.05) {
        sombra(0.0, 1.02, 0.8, 0.06)
        for (i in 0 until 5) {
            val v = 0.9 - i * 0.14
            val d = if (i % 2 == 0) 0.0 else 0.06
            pintar(poligono(-0.75 + d, v - 0.12, 0.75 + d, v - 0.12, 0.75 + d, v, -0.75 + d, v), if (i % 2 == 0) 0xC9A36B else 0xB88F58)
        }
        pintar(capsula(-0.6, 0.12, 0.6, 0.15, 0.04), 0x5A3C26, liso = true)
        salpicar(42)
    }

    private val serra = mundo(2.3, 1.3) {
        sombra(0.0, 1.26, 1.0, 0.06)
        for (u in listOf(-0.95, 0.95)) pintar(poligono(u - 0.12, 0.7, u + 0.12, 0.7, u + 0.16, 1.24, u - 0.16, 1.24), 0x6B4A2B)
        pintar(poligono(-1.15, 0.6, 1.15, 0.6, 1.0, 0.82, -1.0, 0.82), 0xA06C3C)
        pintar(poligono(-1.15, 0.6, 1.15, 0.6, 1.1, 0.67, -1.1, 0.67), 0xC89258, borda = false)
        pintar(capsula(-0.7, 0.5, 0.2, 0.52, 0.17, 0.17), 0x7C5632)
        pintar(disco(0.0, 0.46, 0.44), 0xB8C0C8)
        pintar(disco(0.0, 0.46, 0.34), 0xD8DEE4, liso = true)
        pintar(disco(0.0, 0.46, 0.06), 0x50565C, liso = true)
        for (k in 0 until 12) {
            val a = k * Math.PI / 6
            pintar(disco(Math.cos(a) * 0.44, 0.46 + Math.sin(a) * 0.44, 0.045), 0x50565C, liso = true)
        }
        pintar(disco(0.75, 0.46, 0.16), 0xD0A870)
    }

    // ---- acampamento, píer, poço

    private val barraca = mundo(2.5, 1.8) {
        sombra(0.0, 1.76, 1.15, 0.06)
        pintar(poligono(-1.15, 1.7, 0.0, 0.1, 0.0, 1.7), 0x82A068)
        pintar(poligono(0.0, 0.1, 1.15, 1.7, 0.0, 1.7), 0x587848)
        pintar(poligono(-0.36, 1.7, 0.0, 0.8, 0.36, 1.7), 0x1A1A14, liso = true)
        pintar(capsula(0.0, 0.1, 0.0, 1.7, 0.03), 0x3E5236, liso = true)
        pintar(capsula(-1.15, 1.7, -1.6, 1.74, 0.03), 0xD8C8A0, liso = true)
        pintar(capsula(1.15, 1.7, 1.6, 1.74, 0.03), 0xD8C8A0, liso = true)
        pintar(poligono(-0.7, 0.9, -0.5, 0.75, -0.55, 1.1), 0x5E7A48, liso = true)
        salpicar(43, 14)
    }

    private val fogueira = mundo(1.1, 0.95) {
        sombra(0.0, 0.9, 0.5, 0.05)
        for (k in 0 until 9) {
            val a = k * Math.PI * 2 / 9
            pintar(disco(Math.cos(a) * 0.4, 0.74 + Math.sin(a) * 0.12, 0.1), 0x84888C)
        }
        pintar(capsula(-0.34, 0.8, 0.3, 0.66, 0.07), 0x4A3220)
        pintar(capsula(0.34, 0.8, -0.3, 0.66, 0.07), 0x3A2818)
        pintar(poligono(-0.22, 0.68, -0.1, 0.34, -0.02, 0.5, 0.06, 0.04, 0.16, 0.4, 0.26, 0.3, 0.24, 0.68), 0xF08A1E)
        pintar(poligono(-0.12, 0.66, -0.04, 0.42, 0.04, 0.2, 0.12, 0.46, 0.16, 0.66), 0xFFC83A, liso = true)
        pintar(poligono(-0.04, 0.64, 0.02, 0.44, 0.1, 0.64), 0xFFF0A0, liso = true)
        halo(0.0, 0.5, 0.7, 0xB8581E)
    }

    private val carroca = mundo(2.9, 1.7) {
        sombra(0.0, 1.66, 1.3, 0.06)
        for (i in 0 until 4) pintar(capsula(-1.05 + i * 0.7, 0.8, -0.75 + i * 0.7 + 0.1, 0.18 - (if (i == 3) 0.0 else 0.06 * i), 0.04), 0x4A3220, liso = true)
        pintar(poligono(-1.3, 0.8, 1.3, 0.8, 1.2, 1.3, -1.2, 1.3), 0x8C5E34)
        for (v in listOf(0.98, 1.14)) pintar(capsula(-1.2, v, 1.25, v, 0.02), 0x5A3C26, liso = true)
        pintar(poligono(-1.0, 0.8, -0.2, 0.2, 0.2, 0.25, -0.4, 0.8), 0xD8CCA8)
        pintar(poligono(-0.9, 0.72, -0.7, 0.45, -0.55, 0.7), 0xB0A482, liso = true)
        pintar(disco(-0.75, 1.2, 0.42), 0x4A3220)
        pintar(disco(-0.75, 1.2, 0.34), 0x8C5E34, liso = true)
        for (k in 0 until 4) { val a = k * Math.PI / 4; pintar(capsula(-0.75 + Math.cos(a) * 0.36, 1.2 + Math.sin(a) * 0.36, -0.75 - Math.cos(a) * 0.36, 1.2 - Math.sin(a) * 0.36, 0.025), 0x4A3220, liso = true) }
        pintar(disco(-0.75, 1.2, 0.07), 0x2A1E14, liso = true)
        pintar(capsula(0.7, 1.4, 1.5, 1.52, 0.06, 0.06), 0x6B4A2B)
        salpicar(44, 16)
    }

    private val poco = mundo(1.3, 1.4) {
        sombra(0.0, 1.35, 0.6, 0.06)
        for (u in listOf(-0.5, 0.5)) pintar(capsula(u, 0.3, u, 1.0, 0.06), 0x6B4A2B)
        pintar(poligono(-0.65, 0.3, 0.0, 0.0, 0.65, 0.3), 0x6A4630)
        pintar(capsula(-0.5, 0.36, 0.5, 0.36, 0.04), 0x5A3C26)
        pintar(capsula(0.0, 0.38, 0.0, 0.72, 0.018), 0xD8C8A0, liso = true)
        pintar(poligono(-0.1, 0.72, 0.1, 0.72, 0.08, 0.88, -0.08, 0.88), 0x8C5E34)
        pintar(poligono(-0.55, 0.95, 0.55, 0.95, 0.6, 1.3, -0.6, 1.3), 0x8A8E90)
        pintar(elipse(0.0, 0.95, 0.55, 0.1), 0x30586C)
        for (u in listOf(-0.3, 0.1, 0.4)) pintar(capsula(u, 1.0, u, 1.28, 0.012), 0x5A5E60, liso = true)
        salpicar(45)
    }

    private val barco = mundo(2.5, 1.0) {
        sombra(0.0, 0.92, 1.0, 0.06)
        pintar(poligono(-1.2, 0.35, 1.2, 0.3, 0.85, 0.82, -0.88, 0.85), 0x7A4E2E)
        pintar(poligono(-1.2, 0.35, 1.2, 0.3, 1.15, 0.45, -1.15, 0.5), 0x4A3220, borda = false)
        pintar(poligono(-1.05, 0.55, 1.05, 0.52, 0.98, 0.62, -1.0, 0.65), 0xD8DCE0, liso = true)
        pintar(capsula(-0.3, 0.4, 0.5, 0.18, 0.025), 0xC8A06A, liso = true)
        pintar(poligono(0.4, 0.1, 0.6, 0.2, 0.5, 0.26), 0xC8A06A, liso = true)
        salpicar(46, 14)
    }

    private val junco = mundo(1.0, 1.5) {
        for ((u, topo, torto) in listOf(Triple(-0.25, 0.5, -0.06), Triple(0.0, 0.2, 0.0), Triple(0.22, 0.4, 0.07), Triple(0.08, 0.7, 0.04), Triple(-0.1, 0.34, -0.04))) {
            pintar(capsula(u * 0.5, 1.45, u + torto, topo, 0.025, 0.018), 0x6A9A44, liso = true)
            pintar(capsula(u + torto, topo, u + torto, topo + 0.2, 0.055, 0.055), 0x5A3C26)
        }
    }

    private val lampiao = mundo(0.6, 2.5) {
        sombra(0.0, 2.46, 0.2, 0.03)
        pintar(capsula(0.0, 0.9, 0.0, 2.45, 0.035), 0x3E2A1C)
        pintar(capsula(0.0, 0.9, 0.16, 0.9, 0.03), 0x3E2A1C, liso = true)
        pintar(poligono(0.08, 0.92, 0.24, 0.92, 0.25, 1.15, 0.07, 1.15), 0xFFD070, liso = true)
        pintar(poligono(0.06, 0.92, 0.26, 0.92, 0.16, 0.8), 0x3E2A1C)
        halo(0.16, 1.05, 0.28, 0xB8803A)
    }

    private val lareira = mundo(1.7, 1.8) {
        pintar(poligono(-0.8, 1.76, -0.8, 0.5, -0.3, 0.1, 0.3, 0.1, 0.8, 0.5, 0.8, 1.76), 0x8A8E90)
        pintar(poligono(-0.45, 1.76, -0.45, 1.0, 0.0, 0.8, 0.45, 1.0, 0.45, 1.76), 0x1E1A16, liso = true)
        pintar(poligono(-0.3, 1.74, -0.14, 1.3, 0.0, 1.5, 0.12, 1.2, 0.3, 1.74), 0xF08A1E, liso = true)
        pintar(poligono(-0.14, 1.72, 0.0, 1.45, 0.12, 1.72), 0xFFD060, liso = true)
        pintar(capsula(-0.7, 0.4, 0.7, 0.4, 0.05), 0x6B4A2B)
        for (i in 0 until 3) pintar(capsula(-0.75, 0.7 + i * 0.3, 0.75, 0.7 + i * 0.3, 0.012), 0x5A5E60, liso = true)
        halo(0.0, 1.4, 0.9, 0xA84A1E)
        salpicar(47)
    }

    /** A torre de vigia: quatro pernas, cabana no alto com a luz acesa, teto de tábuas e uma bandeira vermelha. */
    private val torre = mundo(4.6, 9.0, 128) {
        sombra(0.0, 8.95, 2.0, 0.1)
        for ((pe, topo) in listOf(-1.7 to -1.05, 1.7 to 1.05)) {
            pintar(capsula(pe * 0.9, 8.9, topo * 0.95, 3.7, 0.11, 0.08), 0x5A3C26)
            pintar(capsula(pe * 0.6, 8.7, topo * 0.7, 3.7, 0.09, 0.07), 0x3E2A1C)
        }
        for (v in listOf(5.2, 6.9)) { pintar(capsula(-1.45 + (v - 5.2) * -0.02, v + 1.5, 1.4, v - 0.1, 0.05), 0x6B4A2B); pintar(capsula(1.45, v + 1.5, -1.4, v - 0.1, 0.05), 0x6B4A2B) }
        for ((i, v) in listOf(5.2, 6.9, 8.4).withIndex()) pintar(capsula(-1.55 + i * 0.1, v, 1.55 - i * 0.1, v, 0.06), 0x6B4A2B)
        for (u in listOf(-0.35, 0.35)) pintar(capsula(u, 8.9, u * 0.9, 3.8, 0.04), 0xB88F58, liso = true)
        for (k in 0 until 14) pintar(capsula(-0.35, 8.7 - k * 0.35, 0.35, 8.7 - k * 0.35, 0.02), 0xB88F58, liso = true)
        pintar(poligono(-1.7, 3.55, 1.7, 3.55, 1.6, 3.95, -1.6, 3.95), 0x8C5E34)
        pintar(poligono(-1.15, 1.85, 1.15, 1.85, 1.15, 3.55, -1.15, 3.55), 0xA5794A)
        for (v in listOf(2.2, 2.55, 2.9, 3.25)) pintar(capsula(-1.12, v, 1.12, v, 0.012), 0x6B4A2B, liso = true)
        pintar(poligono(-0.6, 2.25, 0.6, 2.25, 0.6, 2.95, -0.6, 2.95), 0xFFD070, liso = true)
        pintar(capsula(0.0, 2.25, 0.0, 2.95, 0.025), 0x3E2A1C, liso = true)
        pintar(capsula(-0.6, 2.6, 0.6, 2.6, 0.025), 0x3E2A1C, liso = true)
        pintar(poligono(-1.6, 1.9, 0.0, 0.45, 1.6, 1.9), 0x6A4630)
        pintar(poligono(-1.6, 1.9, 0.0, 0.45, 0.0, 1.9), 0x84583C, borda = false)
        pintar(capsula(0.0, 0.5, 0.0, -0.0, 0.03), 0x3E2A1C, liso = true)
        pintar(poligono(0.03, 0.12, 0.7, 0.24, 0.03, 0.4), 0xC0302A, liso = true)
        for (u in listOf(-1.6, -0.8, 0.8, 1.6)) pintar(capsula(u, 3.2, u, 3.58, 0.03), 0x5A3C26, liso = true)
        halo(0.0, 2.6, 1.6, 0xB8803A)
        salpicar(48, 16)
    }

    /** As árvores em dois tamanhos cada, o marco e o resto, por id (o mesmo do [OBJETOS_DA_FLORESTA]). */
    val objetos: Map<String, Sprite> = mapOf(
        "pinheiro" to pinheiro,
        "pinheiro-alto" to Sprite(pinheiro.pixels, 2.7, 6.6),
        "carvalho" to carvalho,
        "carvalho-velho" to Sprite(carvalho.pixels, 4.8, 5.4),
        "betula" to betula,
        "betula-nova" to Sprite(betula.pixels, 1.3, 2.3),
        "arvore-gigante" to arvoreGigante,
        "moita" to moita,
        "samambaia" to samambaia,
        "tronco" to tronco,
        "toco" to toco,
        "raiz" to raiz,
        "pedra-grande" to pedraGrande,
        "pedra-musgosa" to pedraMusgosa,
        "cogumelo" to cogumelo,
        "cogumelo-gigante" to cogumeloGigante,
        "toras" to toras,
        "pranchas" to pranchas,
        "serra" to serra,
        "barraca" to barraca,
        "fogueira" to fogueira,
        "carroca" to carroca,
        "poco" to poco,
        "barco" to barco,
        "junco" to junco,
        "lampiao" to lampiao,
        "lareira" to lareira,
        "torre-de-vigia" to torre,
    )
}

/** A pele dos bichos da Floresta: o desenho de sempre com a paleta do tema (marrom, ferrugem, crepúsculo, esporo e casca). Fora do [SpritesDeFloresta] para não começar um ciclo com [SpritesDeBichos]. */
object PelesDaFloresta {
    val quadros: Map<String, Quadros> = mapOf(
        "rastejo-floresta" to Quadros(0.9, 0.85, DesenhosDeBichos.rastejo(Paleta(0x8C5A2C, 0xE8C88A, 0xF6EBCB, 0xFFE03A))),
        "ligeiro-floresta" to Quadros(0.8, 0.8, DesenhosDeBichos.ligeiro(Paleta(0xD2481E, 0xF8D8B0, 0xFFF0D8, 0x7CFF4A))),
        "bolha-floresta" to Quadros(0.85, 0.85, DesenhosDeBichos.bolha(Paleta(0xD8C83C, 0xFFF4A0, 0x5C4A1C, 0x201810)), DesenhosDeBichos.estouroDaBolha()),
        "espreita-floresta" to Quadros(0.8, 1.05, DesenhosDeBichos.espreita(Paleta(0x4A3A6E, 0x9A8CC0, 0xE0D8F0, 0xD8FF40))),
        "chefe-floresta" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(Paleta(0x5E3C26, 0x8CC24E, 0xE6D6A0, 0xFF5A2A))),
    )
}
