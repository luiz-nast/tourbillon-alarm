package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A cor de um ponto do sólido: (x, y, z) locais e a normal local (nx, ny, nz). */
private typealias Material = (Double, Double, Double, Double, Double, Double) -> Int

/**
 * Os veículos vistos de fora, 8 ângulos cada (0 = de trás, 2 = de lado com o nariz à direita, 4 = de frente, 6 = nariz à
 * esquerda, os ímpares são as diagonais). Cada um é um modelo de sólidos (caixas cortadas, rodas, barras) em coordenadas
 * locais x = nariz, y = esquerda, z = cima, que um traçador de raios minúsculo fotografa de lado, de 8 direções, com luz,
 * brilho, bordas escuras e 2x2 amostras por pixel. Sem imagem pronta: tudo sai de código.
 */
object SpritesDeVeiculos {
    /** Os 8 sprites do veículo [id] (o [Veiculo] guarda o resultado: fotografar custa uns 400 ms). Um veículo novo acrescenta uma linha. */
    fun de(id: String): List<Sprite> = when (id) {
        "carro" -> fotografar(modeloDoCarro(), 2.2, 0.82)
        "buggy" -> fotografar(modeloDoBuggy(), 2.0, 0.95, separar = true, ambiente = 0.76)
        else -> error("veículo '$id' sem sprites")
    }

    // ---- o traçador

    /** Um sólido: [bater] devolve a distância em que o raio (o + t d) entra e põe a normal em [n], ou NaN. [brilho] é o reflexo (0 = fosco). */
    private abstract class Forma(val material: Material, val brilho: Double) {
        abstract fun bater(o: DoubleArray, d: DoubleArray, n: DoubleArray): Double
    }

    /** Interseção de semiespaços (a·x + b·y + c·z <= d): caixa, cunha, barra. */
    private class Solido(val planos: List<DoubleArray>, material: Material, brilho: Double) : Forma(material, brilho) {
        override fun bater(o: DoubleArray, d: DoubleArray, n: DoubleArray): Double {
            var entra = -1e9
            var sai = 1e9
            var entrou = -1
            for ((i, p) in planos.withIndex()) {
                val den = p[0] * d[0] + p[1] * d[1] + p[2] * d[2]
                val resta = p[3] - (p[0] * o[0] + p[1] * o[1] + p[2] * o[2])
                if (abs(den) < 1e-9) { if (resta < 0) return Double.NaN else continue }
                val t = resta / den
                if (den < 0) { if (t > entra) { entra = t; entrou = i } } else if (t < sai) sai = t
                if (entra > sai) return Double.NaN
            }
            if (entrou < 0) return Double.NaN
            n[0] = planos[entrou][0]; n[1] = planos[entrou][1]; n[2] = planos[entrou][2]
            return entra
        }
    }

    /** Um cilindro com o eixo no y (roda): o círculo no plano x-z, de y0 a y1. */
    private class Roda(val cx: Double, val cz: Double, val r: Double, val y0: Double, val y1: Double, material: Material, brilho: Double = 0.0) : Forma(material, brilho) {
        override fun bater(o: DoubleArray, d: DoubleArray, n: DoubleArray): Double {
            val a = d[0] * d[0] + d[2] * d[2]
            val b = 2 * ((o[0] - cx) * d[0] + (o[2] - cz) * d[2])
            val c = (o[0] - cx).pow(2) + (o[2] - cz).pow(2) - r * r
            var t1 = -1e9
            var t2 = 1e9
            if (a < 1e-9) { if (c > 0) return Double.NaN } else {
                val disc = b * b - 4 * a * c
                if (disc < 0) return Double.NaN
                t1 = (-b - sqrt(disc)) / (2 * a)
                t2 = (-b + sqrt(disc)) / (2 * a)
            }
            val ty0 = (y0 - o[1]) / d[1]
            val ty1 = (y1 - o[1]) / d[1]
            val entraY = minOf(ty0, ty1)
            val entra = max(t1, entraY)
            if (entra > minOf(t2, max(ty0, ty1))) return Double.NaN
            if (entra == entraY) { n[0] = 0.0; n[1] = if (d[1] > 0) -1.0 else 1.0; n[2] = 0.0 } else {
                n[0] = (o[0] + entra * d[0] - cx) / r; n[1] = 0.0; n[2] = (o[2] + entra * d[2] - cz) / r
            }
            return entra
        }
    }

    private fun caixa(x0: Double, x1: Double, y0: Double, y1: Double, z0: Double, z1: Double, material: Material, brilho: Double = 0.3, cortes: List<DoubleArray> = emptyList()) =
        Solido(
            listOf(doubleArrayOf(1.0, 0.0, 0.0, x1), doubleArrayOf(-1.0, 0.0, 0.0, -x0), doubleArrayOf(0.0, 1.0, 0.0, y1), doubleArrayOf(0.0, -1.0, 0.0, -y0),
                doubleArrayOf(0.0, 0.0, 1.0, z1), doubleArrayOf(0.0, 0.0, -1.0, -z0)) + cortes,
            material, brilho,
        )

    /** Tira da caixa tudo que está além da reta (x0, z0)-(x1, z1) do perfil, do lado contrário ao ponto de dentro (dx, dz). */
    private fun corte(x0: Double, z0: Double, x1: Double, z1: Double, dx: Double, dz: Double): DoubleArray {
        val nx = -(z1 - z0)
        val nz = x1 - x0
        val k = hypot(nx, nz) * if (nx * (dx - x0) + nz * (dz - z0) > 0) -1 else 1
        return doubleArrayOf(nx / k, 0.0, nz / k, (nx * x0 + nz * z0) / k)
    }

    /** Uma barra fina (seção quadrada de [esp]) de (x0, z0) a (x1, z1), de y0 a y1: o tubo da gaiola. */
    private fun barra(x0: Double, z0: Double, x1: Double, z1: Double, esp: Double, y0: Double, y1: Double, material: Material): Solido {
        val len = hypot(x1 - x0, z1 - z0)
        val ux = (x1 - x0) / len
        val uz = (z1 - z0) / len
        return Solido(
            listOf(
                doubleArrayOf(-uz, 0.0, ux, -uz * x0 + ux * z0 + esp), doubleArrayOf(uz, 0.0, -ux, uz * x0 - ux * z0 + esp),
                doubleArrayOf(ux, 0.0, uz, ux * x1 + uz * z1), doubleArrayOf(-ux, 0.0, -uz, -(ux * x0 + uz * z0)),
                doubleArrayOf(0.0, 1.0, 0.0, y1), doubleArrayOf(0.0, -1.0, 0.0, -y0),
            ),
            material, 0.35,
        )
    }

    private fun lisa(r: Int, g: Int, b: Int): Material = { _, _, _, _, _, _ -> cor(r, g, b) }

    private val LUZ = doubleArrayOf(-0.45, -0.55, 0.70).let { l -> l.map { it / sqrt(l.sumOf { v -> v * v }) } }
    private val MEIO = doubleArrayOf(LUZ[0], LUZ[1] - 1.0, LUZ[2]).let { l -> l.map { it / sqrt(l.sumOf { v -> v * v }) } }

    /** Cor com este alfa é emissiva (faróis): não escurece com a luz. */
    private const val EMISSIVA = 0xFE

    /** [ambiente] é a luz mínima (0..1) do lado que não pega o sol: mais alta, a sombra não vira massa preta. */
    private fun fotografar(formas: List<Forma>, larg: Double, alt: Double, separar: Boolean = false, ambiente: Double = 0.40): List<Sprite> = (0 until 8).map { k ->
        val psi = PI / 2 - k * PI / 4
        val c = cos(psi)
        val s = sin(psi)
        val o = DoubleArray(3)
        val d = doubleArrayOf(s, c, 0.0)
        val n = DoubleArray(3)
        val ids = IntArray(L * L) { -1 }
        val fundo = DoubleArray(L * L)
        val pixels = gerar(L, L) { u, v ->
            var r = 0
            var g = 0
            var b = 0
            var cobertura = 0
            for (sub in 0 until 4) {
                val x = ((u + 0.25 + 0.5 * (sub % 2)) / L - 0.5) * larg
                val z = (1 - (v + 0.25 + 0.5 * (sub / 2)) / L) * alt
                o[0] = x * c - 10 * s; o[1] = -x * s - 10 * c; o[2] = z
                var melhor = Double.MAX_VALUE
                var forma: Forma? = null
                var id = -1
                val nMelhor = DoubleArray(3)
                for ((i, f) in formas.withIndex()) {
                    val t = f.bater(o, d, n)
                    if (!t.isNaN() && t < melhor) { melhor = t; forma = f; id = i; n.copyInto(nMelhor) }
                }
                if (forma == null) continue
                if (ids[v * L + u] < 0) { ids[v * L + u] = id; fundo[v * L + u] = melhor }
                val px = o[0] + melhor * d[0]
                val py = o[1] + melhor * d[1]
                val base = forma.material(px, py, z, nMelhor[0], nMelhor[1], nMelhor[2])
                // A normal no mundo: gira de volta pelo ângulo do modelo
                val nx = nMelhor[0] * c - nMelhor[1] * s
                val ny = nMelhor[0] * s + nMelhor[1] * c
                val nz = nMelhor[2]
                var luz = if (base ushr 24 == EMISSIVA) 1.2 else (ambiente + (1 - ambiente) * max(0.0, nx * LUZ[0] + ny * LUZ[1] + nz * LUZ[2])) * (0.78 + 0.22 * (z / alt).coerceAtMost(1.0))
                val brilho = forma.brilho * max(0.0, nx * MEIO[0] + ny * MEIO[1] + nz * MEIO[2]).pow(18) * 160
                luz += ruido(u, v, 4, sub) / 255.0
                r += (((base shr 16) and 255) * luz + brilho).toInt().coerceIn(0, 255)
                g += (((base shr 8) and 255) * luz + brilho).toInt().coerceIn(0, 255)
                b += ((base and 255) * luz + brilho).toInt().coerceIn(0, 255)
                cobertura++
            }
            if (cobertura >= 2) cor(r / cobertura, g / cobertura, b / cobertura) else 0
        }
        contorno(pixels)
        if (separar) separarPartes(pixels, ids, fundo)
        Sprite(pixels, larg, alt)
    }

    /** Entre duas partes vizinhas (roda e chassi, carroceria e gaiola), escurece o pixel da que está atrás: um fio de 1 px separa as peças. */
    private fun separarPartes(pixels: IntArray, ids: IntArray, fundo: DoubleArray) {
        val atras = HashSet<Int>()
        for (y in 0 until L) for (x in 0 until L) for ((dx, dy) in listOf(1 to 0, 0 to 1)) {
            val a = y * L + x
            val b = (y + dy) * L + x + dx
            if (x + dx >= L || y + dy >= L || ids[a] < 0 || ids[b] < 0 || ids[a] == ids[b]) continue
            atras += if (fundo[a] > fundo[b]) a else b
        }
        for (i in atras) pixels[i] = cor(((pixels[i] shr 16) and 255) * 3 / 5, ((pixels[i] shr 8) and 255) * 3 / 5, (pixels[i] and 255) * 3 / 5)
    }

    /** Escurece o pixel que faz borda com o vazio: a silhueta fica legível em qualquer fundo. */
    private fun contorno(pixels: IntArray) {
        val copia = pixels.copyOf()
        for (y in 0 until L) for (x in 0 until L) {
            if (copia[y * L + x] ushr 24 == 0) continue
            val borda = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).any { (dx, dy) -> x + dx !in 0 until L || y + dy !in 0 until L || copia[(y + dy) * L + x + dx] ushr 24 == 0 }
            if (borda) pixels[y * L + x] = cor(((copia[y * L + x] shr 16) and 255) * 2 / 5, ((copia[y * L + x] shr 8) and 255) * 2 / 5, (copia[y * L + x] and 255) * 2 / 5)
        }
    }

    // ---- o carro: um sedã vermelho (nariz em +x, 2 células de comprimento)

    private val VIDRO: (Double) -> Int = { alto -> cor((28 + 70 * alto).toInt(), (44 + 80 * alto).toInt(), (62 + 80 * alto).toInt()) }

    private fun modeloDoCarro(): List<Forma> {
        fun arco(x: Double, z: Double) = { px: Double, pz: Double -> hypot(px - x, pz - z) < 0.25 }
        val pneu: Material = { x, _, z, _, ny, _ -> if (abs(ny) > 0.5) cor(26, 26, 30) else cor(34, 34, 38) }
        val vermelho = { alto: Double -> cor((205 - 40 * (1 - alto)).toInt(), (40 - 10 * (1 - alto)).toInt(), (50 - 10 * (1 - alto)).toInt()) }
        val corpo: Material = { x, y, z, nx, ny, _ ->
            when {
                nx > 0.9 -> when { // a frente
                    abs(y) in 0.24..0.42 && z in 0.29..0.40 -> cor(255, 246, 205, EMISSIVA)
                    abs(y) < 0.2 && z in 0.18..0.36 -> if ((z * 100).toInt() % 4 < 2) cor(18, 18, 22) else cor(48, 50, 56)
                    z < 0.20 -> cor(52, 54, 60)
                    else -> vermelho(z)
                }
                nx < -0.9 -> when { // a traseira
                    abs(y) in 0.24..0.42 && z in 0.29..0.40 -> cor(255, 40, 34, EMISSIVA)
                    abs(y) < 0.14 && z in 0.17..0.27 -> cor(235, 235, 225)
                    z < 0.20 -> cor(52, 54, 60)
                    else -> vermelho(z)
                }
                abs(ny) > 0.9 -> when { // as laterais
                    arco(0.62, 0.19)(x, z) || arco(-0.62, 0.19)(x, z) -> cor(14, 14, 18)
                    z < 0.17 -> cor(46, 48, 54)
                    abs(x - 0.20) < 0.012 || abs(x + 0.42) < 0.012 -> cor(120, 20, 28)
                    abs(x + 0.06) < 0.05 && abs(z - 0.38) < 0.012 -> cor(225, 225, 230)
                    abs(z - 0.31) < 0.008 -> cor(236, 150, 150)
                    else -> vermelho(z)
                }
                else -> vermelho(z)
            }
        }
        val teto: Material = { x, y, z, nx, ny, nz ->
            val alto = ((z - 0.46) / 0.34).coerceIn(0.0, 1.0)
            when {
                abs(ny) > 0.9 -> if (z in 0.53..0.745 && x in -0.52..0.32 && abs(x + 0.10) > 0.035) VIDRO(alto) else vermelho(z)
                abs(nx) > 0.4 && nz > 0.3 -> if (abs(y) < 0.34 && z in 0.5..0.77) VIDRO(alto) else vermelho(z)
                else -> vermelho(1.0)
            }
        }
        val cromo = lisa(70, 74, 82)
        return listOf(
            caixa(-1.0, 1.0, -0.45, 0.45, 0.10, 0.46, corpo, 0.5, listOf(corte(1.0, 0.31, 0.88, 0.46, 0.0, 0.2), corte(-0.9, 0.46, -1.0, 0.36, 0.0, 0.2), corte(1.0, 0.22, 0.94, 0.10, 0.0, 0.3))),
            caixa(-0.62, 0.40, -0.40, 0.40, 0.44, 0.80, teto, 0.6, listOf(corte(0.40, 0.46, 0.12, 0.80, -0.1, 0.6), corte(-0.62, 0.46, -0.38, 0.80, -0.1, 0.6))),
            caixa(-0.95, 0.95, -0.38, 0.38, 0.04, 0.12, lisa(40, 40, 46), 0.0),
            caixa(0.98, 1.05, -0.43, 0.43, 0.12, 0.22, cromo, 0.7),
            caixa(-1.05, -0.98, -0.43, 0.43, 0.12, 0.22, cromo, 0.7),
            caixa(0.16, 0.27, 0.40, 0.53, 0.50, 0.58, lisa(185, 32, 42), 0.5),
            caixa(0.16, 0.27, -0.53, -0.40, 0.50, 0.58, lisa(185, 32, 42), 0.5),
        ) + listOf(0.62 to 0.36, 0.62 to -0.50, -0.62 to 0.36, -0.62 to -0.50).map { (x, y) ->
            Roda(x, 0.19, 0.19, y, y + 0.14, { px, _, pz, _, ny, _ ->
                val r = hypot(px - x, pz - 0.19)
                val raio = atan2(pz - 0.19, px - x)
                if (abs(ny) < 0.5 || r > 0.14) pneu(px, 0.0, pz, 0.0, ny, 0.0)
                else if (r < 0.035) cor(60, 62, 70) else if (r > 0.11 || (((raio + PI) / (2 * PI) * 10).toInt() % 2 == 0 && r > 0.06)) cor(160, 166, 176) else cor(92, 96, 106)
            })
        }
    }

    // ---- o buggy: tubo, motor de fora e rodas de borracha grossa (nariz em +x)

    private fun modeloDoBuggy(): List<Forma> {
        val amarelo = { alto: Double -> cor((255 - 16 * (1 - alto)).toInt(), (230 - 24 * (1 - alto)).toInt(), (56 - 10 * (1 - alto)).toInt()) }
        // o farol acende: miolo quase branco, vidro amarelo e, em volta, uma moldura clara que segura o contorno fora do vidro (uma caixa maior, atrás)
        val farol: Material = { _, y, z, _, _, _ ->
            val d = hypot(abs(y) - 0.17, (z - 0.9) * 1.1) / 0.1
            if (d < 0.5) cor(255, 253, 236, EMISSIVA) else if (d < 0.85) cor(255, 226, 120, EMISSIVA) else cor(255, 192, 64, EMISSIVA)
        }
        val moldura: Material = { _, _, _, _, _, _ -> cor(255, 238, 180, EMISSIVA) }
        val tubo = lisa(232, 84, 44) // a gaiola laranja-vermelha: dá cor e separa do casco amarelo
        val casco: Material = { x, y, z, nx, ny, _ ->
            when {
                abs(ny) > 0.9 && abs(z - 0.285) < 0.012 -> cor(30, 30, 36)
                abs(ny) > 0.9 && hypot(x - 0.12, z - 0.27) < 0.06 -> cor(250, 250, 245)
                nx > 0.3 && abs(y) in 0.12..0.2 && z in 0.28..0.37 -> cor(255, 246, 205, EMISSIVA)
                z < 0.2 -> cor(50, 50, 56)
                else -> amarelo(z)
            }
        }
        val motor: Material = { _, _, z, nx, _, nz -> if (nz > 0.9) cor(176, 180, 192) else if (nx < -0.9) if (z in 0.34..0.44) cor(240, 190, 44) else cor(104, 106, 118) else if ((z * 100).toInt() % 6 < 2) cor(184, 188, 200) else cor(136, 140, 152) }
        fun roda(cx: Double, r: Double, y0: Double) = Roda(cx, r, r, y0, y0 + 0.2, { px, _, pz, _, ny, _ ->
            val d = hypot(px - cx, pz - r)
            val a = atan2(pz - r, px - cx)
            when {
                abs(ny) > 0.5 && d < 0.09 -> if (d < 0.03) cor(90, 90, 100) else cor(255, 214, 60)
                abs(ny) > 0.5 && d < 0.14 -> cor(232, 236, 244)
                abs(ny) > 0.5 && d > 0.18 -> cor(66, 66, 76)
                abs(ny) > 0.5 -> cor(118, 118, 130)
                ((a + PI) / (2 * PI) * 14).toInt() % 2 == 0 -> cor(100, 100, 112)
                else -> cor(140, 140, 154)
            }
        })
        val cabine = listOf(
            barra(0.34, 0.38, 0.30, 0.88, 0.04, 0.26, 0.31, tubo), barra(0.34, 0.38, 0.30, 0.88, 0.04, -0.31, -0.26, tubo),
            barra(-0.46, 0.38, -0.46, 0.88, 0.04, 0.26, 0.31, tubo), barra(-0.46, 0.38, -0.46, 0.88, 0.04, -0.31, -0.26, tubo),
            barra(-0.46, 0.88, 0.30, 0.88, 0.04, 0.26, 0.31, tubo), barra(-0.46, 0.88, 0.30, 0.88, 0.04, -0.31, -0.26, tubo),
            caixa(0.27, 0.33, -0.31, 0.31, 0.85, 0.91, tubo, 0.35), caixa(-0.49, -0.43, -0.31, 0.31, 0.85, 0.91, tubo, 0.35),
            caixa(0.31, 0.37, -0.31, -0.03, 0.78, 1.02, moldura, 0.0), caixa(0.31, 0.37, 0.03, 0.31, 0.78, 1.02, moldura, 0.0),
            caixa(0.33, 0.42, -0.27, -0.07, 0.82, 0.98, farol, 0.0), caixa(0.33, 0.42, 0.07, 0.27, 0.82, 0.98, farol, 0.0), // dois faróis acesos no alto da gaiola
            barra(0.30, 0.88, 0.62, 0.42, 0.036, 0.26, 0.31, tubo), barra(0.30, 0.88, 0.62, 0.42, 0.036, -0.31, -0.26, tubo),
            barra(-0.46, 0.88, -0.10, 0.40, 0.032, 0.26, 0.31, tubo), barra(-0.46, 0.88, -0.10, 0.40, 0.032, -0.31, -0.26, tubo),
            barra(-0.08, 0.62, 0.30, 0.88, 0.03, 0.26, 0.31, tubo), barra(-0.08, 0.62, 0.30, 0.88, 0.03, -0.31, -0.26, tubo), // laterais: de frente a gaiola fica vazada
        )
        return listOf(
            caixa(-0.55, 0.55, -0.30, 0.30, 0.16, 0.38, casco, 0.5),
            caixa(0.10, 0.95, -0.30, 0.30, 0.18, 0.43, casco, 0.5, listOf(corte(0.95, 0.30, 0.46, 0.43, 0.3, 0.2))),
            caixa(-0.98, -0.45, -0.26, 0.26, 0.22, 0.54, motor, 0.4),
            caixa(-1.04, -0.72, 0.10, 0.20, 0.30, 0.37, lisa(176, 180, 190), 0.8),
            caixa(-0.34, -0.12, -0.26, -0.04, 0.38, 0.72, lisa(140, 92, 66), 0.1),
            caixa(-0.34, -0.12, 0.04, 0.26, 0.38, 0.72, lisa(140, 92, 66), 0.1),
            caixa(-0.12, 0.22, -0.26, 0.26, 0.38, 0.46, lisa(118, 84, 66), 0.1),
            caixa(0.52, 0.72, -0.5, 0.5, 0.20, 0.25, lisa(86, 86, 96), 0.4),
            caixa(-0.72, -0.5, -0.5, 0.5, 0.20, 0.25, lisa(86, 86, 96), 0.4),
        ) + cabine + listOf(0.30, -0.50).flatMap { y -> listOf(roda(0.62, 0.21, y), roda(-0.6, 0.27, y)) }
    }
}
