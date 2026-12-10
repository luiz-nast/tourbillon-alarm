package com.implacavel.alarme.jogo

import kotlin.math.sqrt

/** Figura em pé no mundo: [larg] e [alt] em células, com o pé no chão. Alfa 0 = transparente. O lado da imagem (quadrada) sai do tamanho: 64, 128... */
class Sprite(val pixels: IntArray, val larg: Double, val alt: Double) {
    val lado = sqrt(pixels.size.toDouble()).toInt()
}

/**
 * Ferramentas das texturas e sprites gerados por código (tudo original). Sprites são [L] x [L], em ARGB; texturas de parede e
 * piso são [T] x [T] e têm de ladrilhar (o ruído suave dá a volta).
 */
object Pintura {
    const val L = 64
    const val T = 128

    fun cor(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Ruído fixo por pixel, -amp..amp. */
    fun ruido(x: Int, y: Int, amp: Int, sal: Int = 0): Int {
        var h = x * 374761393 + y * 668265263 + sal * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFF) * (2 * amp + 1) / 256 - amp
    }

    /** Ruído suave que ladrilha em [T]: manchas de [passo] pixels (potência de 2 até 128), -amp..amp. */
    fun suave(x: Int, y: Int, passo: Int, amp: Int, sal: Int = 0): Int {
        val n = T / passo
        val gx = x / passo
        val gy = y / passo
        val fx = (x % passo) * 256 / passo
        val fy = (y % passo) * 256 / passo
        fun ponto(i: Int, j: Int) = ruido(i % n, j % n, 128, sal + passo)
        val sx = fx * fx * (768 - 2 * fx) shr 16 // 3t² - 2t³, em 0..256
        val sy = fy * fy * (768 - 2 * fy) shr 16
        val topo = ponto(gx, gy) * (256 - sx) + ponto(gx + 1, gy) * sx
        val base = ponto(gx, gy + 1) * (256 - sx) + ponto(gx + 1, gy + 1) * sx
        return (topo * (256 - sy) + base * sy) * amp / (128 * 65536)
    }

    /** Uma mancha redonda por quadrado de [celula] pixels (seixo, mofo, pastilha): 0 fora dela, até 255 no centro. Ladrilha em [T]. */
    fun mancha(x: Int, y: Int, celula: Int, sal: Int = 0): Int {
        val n = T / celula
        val gx = (x / celula) % n
        val gy = (y / celula) % n
        val r = celula / 5 + (ruido(gx, gy, 127, sal + 2) + 128) * (celula / 4) / 256
        val cx = r + 1 + (ruido(gx, gy, 127, sal) + 128) * (celula - 2 * r - 2) / 256
        val cy = r + 1 + (ruido(gx, gy, 127, sal + 1) + 128) * (celula - 2 * r - 2) / 256
        val d2 = (x % celula - cx) * (x % celula - cx) + (y % celula - cy) * (y % celula - cy)
        return if (d2 >= r * r) 0 else 255 - d2 * 255 / (r * r)
    }

    fun gerar(largura: Int, altura: Int, f: (Int, Int) -> Int) = IntArray(largura * altura) { f(it % largura, it / largura) }

    /** Textura de [T] x [T]. */
    fun textura(f: (Int, Int) -> Int) = gerar(T, T, f)

    fun disco(x: Int, y: Int, cx: Int, cy: Int, r: Int) = (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r

    fun elipse(x: Int, y: Int, cx: Int, cy: Int, rx: Int, ry: Int) = (x - cx) * (x - cx) * ry * ry + (y - cy) * (y - cy) * rx * rx <= rx * rx * ry * ry

    /** A cor [c] clareada (n > 0) ou escurecida (n < 0) por [n] em cada canal. */
    fun tom(c: Int, n: Int) = cor(((c shr 16) and 255) + n, ((c shr 8) and 255) + n, (c and 255) + n)

    /** A média dos pixels opacos (a cor que as partículas de um bicho, de um vidro ou de uma parede levam). */
    fun media(pixels: IntArray): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (c in pixels) if (c ushr 24 != 0) { r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++ }
        return if (n == 0) cor(160, 160, 160) else cor((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }
}
