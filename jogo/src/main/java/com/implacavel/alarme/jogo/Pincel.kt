package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Uma forma 2D que sabe a luz em cada ponto: -1 (escuro) a 1 (claro), com a luz vindo de cima à esquerda, ou NaN fora dela.
 * O [Pincel] transforma essa luz em 4 tons (pixel art com sombreado em degraus) e dá à forma um contorno escuro por dentro.
 */
class Forma(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val luz: (Double, Double) -> Double) {
    /** A mesma forma [dx], [dy] adiante. */
    fun deslocada(dx: Double, dy: Double) = Forma(x0 + dx.toInt() - 1, y0 + dy.toInt() - 1, x1 + dx.toInt() + 1, y1 + dy.toInt() + 1) { x, y -> luz(x - dx, y - dy) }

    /** Só o lado esquerdo (ou o direito) do corte em x = [corte]: a metade de um casco que abre. */
    fun metade(corte: Double, esquerda: Boolean) = Forma(x0, y0, x1, y1) { x, y -> if ((x < corte) == esquerda) luz(x, y) else Double.NaN }

    companion object {
        private const val LX = -0.45
        private const val LY = -0.6
        private const val LZ = 0.66

        /** A luz de uma superfície curva com a normal (nx, ny), nz para o espectador. */
        private fun brilho(nx: Double, ny: Double) = nx * LX + ny * LY + sqrt((1 - nx * nx - ny * ny).coerceAtLeast(0.0)) * LZ

        fun elipse(cx: Double, cy: Double, rx: Double, ry: Double, giro: Double = 0.0): Forma {
            val c = cos(giro)
            val s = sin(giro)
            val raio = max(rx, ry)
            return Forma((cx - raio).toInt() - 1, (cy - raio).toInt() - 1, (cx + raio).toInt() + 1, (cy + raio).toInt() + 1) { x, y ->
                val u = ((x - cx) * c + (y - cy) * s) / rx
                val v = (-(x - cx) * s + (y - cy) * c) / ry
                if (u * u + v * v > 1) Double.NaN else brilho(u * c - v * s, u * s + v * c)
            }
        }

        fun disco(cx: Double, cy: Double, r: Double) = elipse(cx, cy, r, r)

        /** Um segmento grosso de [r1] em (ax, ay) a [r2] em (bx, by): perna, braço, chifre. */
        fun capsula(ax: Double, ay: Double, bx: Double, by: Double, r1: Double, r2: Double): Forma {
            val dx = bx - ax
            val dy = by - ay
            val tam2 = (dx * dx + dy * dy).coerceAtLeast(1e-9)
            val folga = max(r1, r2)
            return Forma((min(ax, bx) - folga).toInt() - 1, (min(ay, by) - folga).toInt() - 1, (max(ax, bx) + folga).toInt() + 1, (max(ay, by) + folga).toInt() + 1) { x, y ->
                val t = (((x - ax) * dx + (y - ay) * dy) / tam2).coerceIn(0.0, 1.0)
                val r = r1 + (r2 - r1) * t
                val ox = (x - ax - dx * t) / r
                val oy = (y - ay - dy * t) / r
                if (ox * ox + oy * oy > 1) Double.NaN else brilho(ox, oy)
            }
        }

        /** Um polígono qualquer (x0, y0, x1, y1, ...): luz em rampa, mais clara no canto de cima à esquerda. */
        fun poligono(vararg v: Double): Forma {
            val n = v.size / 2
            val xs = DoubleArray(n) { v[2 * it] }
            val ys = DoubleArray(n) { v[2 * it + 1] }
            val cx = xs.average()
            val cy = ys.average()
            val meio = max(xs.max() - xs.min(), ys.max() - ys.min()) / 2 + 0.01
            return Forma(xs.min().toInt() - 1, ys.min().toInt() - 1, xs.max().toInt() + 1, ys.max().toInt() + 1) { x, y ->
                var dentro = false
                var j = n - 1
                for (i in 0 until n) {
                    if ((ys[i] > y) != (ys[j] > y) && x < (xs[j] - xs[i]) * (y - ys[i]) / (ys[j] - ys[i]) + xs[i]) dentro = !dentro
                    j = i
                }
                if (dentro) (((cx - x) * -LX + (cy - y) * -LY) / meio * -0.9).coerceIn(-0.9, 0.9) else Double.NaN
            }
        }
    }
}

/** A cor em degraus: 0 = destaque, 1 = claro, 2 = base, 3 = sombra, 4 = contorno. */
private class Tom(base: Int) {
    private fun canal(c: Int, s: Int) = (c shr s) and 255
    private fun mistura(a: Int, b: Int, t: Double) = cor(
        (canal(a, 16) + (canal(b, 16) - canal(a, 16)) * t).toInt(), (canal(a, 8) + (canal(b, 8) - canal(a, 8)) * t).toInt(), (canal(a, 0) + (canal(b, 0) - canal(a, 0)) * t).toInt(),
    )

    val graus = intArrayOf(
        mistura(base, 0xFFFFFF, 0.36), mistura(base, 0xFFFFFF, 0.1), mistura(base, 0, 0.0),
        mistura(base, 0x201030, 0.42), mistura(base, 0x10080C, 0.8),
    )

    fun por(luz: Double) = graus[if (luz > 0.92) 0 else if (luz > 0.62) 1 else if (luz > 0.0) 2 else 3]
}

/** Uma tela de [L] x [L] onde se pinta bicho: forma por forma, de trás para a frente. */
class Pincel {
    val pixels = IntArray(L * L)

    /** Pinta [f] com sombreado em degraus a partir de [base]; [liso] usa uma cor só e [borda] desenha o contorno escuro por dentro. */
    fun pintar(f: Forma, base: Int, liso: Boolean = false, borda: Boolean = !liso): Pincel {
        val cor = base or (0xFF shl 24)
        val tom = Tom(cor)
        for (y in max(0, f.y0)..min(L - 1, f.y1)) for (x in max(0, f.x0)..min(L - 1, f.x1)) {
            val luz = f.luz(x + 0.5, y + 0.5)
            if (luz.isNaN()) continue
            val aresta = borda && (f.luz(x - 0.5, y + 0.5).isNaN() || f.luz(x + 1.5, y + 0.5).isNaN() || f.luz(x + 0.5, y - 0.5).isNaN() || f.luz(x + 0.5, y + 1.5).isNaN())
            pixels[y * L + x] = if (aresta) tom.graus[4] else if (liso) cor else tom.por(luz + if ((x + y) and 1 == 0) 0.07 else -0.07)
        }
        return this
    }

    /** A sombra no chão: elipse pontilhada (o render não mistura alfa) só onde ainda não há nada. */
    fun sombra(cx: Double, cy: Double, rx: Double, ry: Double): Pincel {
        val f = Forma.elipse(cx, cy, rx, ry)
        for (y in max(0, f.y0)..min(L - 1, f.y1)) for (x in max(0, f.x0)..min(L - 1, f.x1)) {
            if (!f.luz(x + 0.5, y + 0.5).isNaN() && pixels[y * L + x] == 0 && (x + y) and 1 == 0) pixels[y * L + x] = cor(10, 16, 10)
        }
        return this
    }

    /** Um risco liso de espessura [e] (dentes, rachaduras, brilhos). */
    fun risco(ax: Double, ay: Double, bx: Double, by: Double, e: Double, base: Int) = pintar(Forma.capsula(ax, ay, bx, by, e / 2, e / 2), base, liso = true)

    /** Um olho: disco claro com pupila e um ponto de brilho. [olhar] desloca a pupila. */
    fun olho(cx: Double, cy: Double, r: Double, iris: Int, pupila: Int = 0x14101A, olharX: Double = 0.0): Pincel {
        pintar(Forma.disco(cx, cy, r), 0xFFF4E0, liso = true)
        pintar(Forma.disco(cx + olharX, cy + r * 0.15, r * 0.7), iris, liso = true)
        pintar(Forma.disco(cx + olharX, cy + r * 0.15, r * 0.35), pupila, liso = true)
        return pintar(Forma.disco(cx + olharX - r * 0.3, cy - r * 0.3, max(0.7, r * 0.2)), 0xFFFFFF, liso = true)
    }

    fun sprite(larg: Double, alt: Double) = Sprite(pixels, larg, alt)
}
