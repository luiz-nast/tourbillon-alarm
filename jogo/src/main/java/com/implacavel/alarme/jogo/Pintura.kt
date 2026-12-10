package com.implacavel.alarme.jogo

/** Figura em pé no mundo: [larg] e [alt] em células, com o pé no chão. Alfa 0 = transparente. */
class Sprite(val pixels: IntArray, val larg: Double, val alt: Double)

/** Ferramentas das texturas e sprites gerados por código (tudo original). Texturas são L x L, em ARGB. */
object Pintura {
    const val L = 64

    fun cor(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Ruído fixo por pixel, -amp..amp. */
    fun ruido(x: Int, y: Int, amp: Int, sal: Int = 0): Int {
        var h = x * 374761393 + y * 668265263 + sal * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFF) * (2 * amp + 1) / 256 - amp
    }

    fun gerar(largura: Int, altura: Int, f: (Int, Int) -> Int) = IntArray(largura * altura) { f(it % largura, it / largura) }

    fun disco(x: Int, y: Int, cx: Int, cy: Int, r: Int) = (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r

    fun elipse(x: Int, y: Int, cx: Int, cy: Int, rx: Int, ry: Int) = (x - cx) * (x - cx) * ry * ry + (y - cy) * (y - cy) * rx * rx <= rx * rx * ry * ry
}
