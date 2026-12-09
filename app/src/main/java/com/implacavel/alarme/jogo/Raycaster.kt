package com.implacavel.alarme.jogo

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Desenho em primeira pessoa por DDA: uma coluna de parede por coluna de tela, chão e teto lisos escurecendo com a
 * distância, e os sprites dos inimigos recortados pelo z-buffer. Escreve ARGB direto num IntArray; sem alocar por quadro.
 * Não é seguro para duas threads ao mesmo tempo (guarda o z-buffer e o lado do último raio).
 */
class Raycaster(private val mapa: Mapa) {
    private var zbuffer = DoubleArray(0)
    private var lado = 0
    private var tipo = 1

    /** Distância de (x, y) até a primeira parede no ângulo [ang] (radianos). Guarda lado e tipo da parede atingida. */
    fun distanciaParede(x: Double, y: Double, ang: Double) = lancar(x, y, cos(ang), sin(ang))

    private fun lancar(px: Double, py: Double, rdx: Double, rdy: Double): Double {
        var mx = floor(px).toInt()
        var my = floor(py).toInt()
        val dx = if (rdx == 0.0) 1e30 else abs(1 / rdx)
        val dy = if (rdy == 0.0) 1e30 else abs(1 / rdy)
        val passoX = if (rdx < 0) -1 else 1
        val passoY = if (rdy < 0) -1 else 1
        var lateralX = if (rdx < 0) (px - mx) * dx else (mx + 1 - px) * dx
        var lateralY = if (rdy < 0) (py - my) * dy else (my + 1 - py) * dy
        while (true) {
            if (lateralX < lateralY) { lateralX += dx; mx += passoX; lado = 0 } else { lateralY += dy; my += passoY; lado = 1 }
            val t = mapa.parede(mx, my)
            if (t > 0) { tipo = t; break }
        }
        return (if (lado == 0) lateralX - dx else lateralY - dy).coerceAtLeast(0.01)
    }

    fun renderizar(buffer: IntArray, largura: Int, altura: Int, px: Double, py: Double, ang: Double, inimigos: List<Inimigo>) {
        if (zbuffer.size != largura) zbuffer = DoubleArray(largura)
        val meio = altura / 2
        val dirX = cos(ang)
        val dirY = sin(ang)
        val planoX = -dirY * PLANO
        val planoY = dirX * PLANO

        for (y in 0 until altura) {
            val distancia = meio / (abs(y - meio) + 0.5)
            val base = if (y < meio) TETO else CHAO
            buffer.fill(escurecer(base, fator(distancia)), y * largura, (y + 1) * largura)
        }

        for (x in 0 until largura) {
            val camera = 2.0 * x / largura - 1
            val rdx = dirX + planoX * camera
            val rdy = dirY + planoY * camera
            val dist = lancar(px, py, rdx, rdy)
            zbuffer[x] = dist
            val textura = Texturas.paredes[tipo - 1]
            var u = ((if (lado == 0) py + dist * rdy else px + dist * rdx).let { it - floor(it) } * Texturas.LADO).toInt()
            if ((lado == 0 && rdx > 0) || (lado == 1 && rdy < 0)) u = Texturas.LADO - 1 - u
            val alta = (altura / dist).toInt()
            val passo = Texturas.LADO.toDouble() / alta
            val topo = (meio - alta / 2).coerceAtLeast(0)
            val fundo = (meio + alta / 2).coerceAtMost(altura - 1)
            var v = (topo - meio + alta / 2) * passo
            val f = fator(dist) * (if (lado == 1) 7 else 10) / 10
            for (y in topo..fundo) {
                buffer[y * largura + x] = escurecer(textura[(v.toInt() and 63) * Texturas.LADO + u], f)
                v += passo
            }
        }

        val inversa = 1.0 / (planoX * dirY - dirX * planoY)
        for (e in inimigos.sortedByDescending { (it.x - px) * (it.x - px) + (it.y - py) * (it.y - py) }) {
            val sx = e.x - px
            val sy = e.y - py
            val lateral = inversa * (dirY * sx - dirX * sy)
            val fundoZ = inversa * (-planoY * sx + planoX * sy)
            if (fundoZ <= 0.1) continue
            val centro = (largura / 2.0 * (1 + lateral / fundoZ)).toInt()
            val tam = (altura / fundoZ).toInt()
            val x0 = centro - tam / 2
            val y0 = meio - tam / 2
            val f = maxOf(fator(fundoZ), BRILHO_MINIMO_DO_INIMIGO)
            for (x in x0.coerceAtLeast(0)..(x0 + tam - 1).coerceAtMost(largura - 1)) {
                if (fundoZ >= zbuffer[x]) continue
                val u = (x - x0) * Texturas.LADO / tam
                for (y in y0.coerceAtLeast(0)..(y0 + tam - 1).coerceAtMost(altura - 1)) {
                    val c = Texturas.inimigo[((y - y0) * Texturas.LADO / tam) * Texturas.LADO + u]
                    if (c ushr 24 != 0) buffer[y * largura + x] = escurecer(c, f)
                }
            }
        }
    }

    companion object {
        /** Meia largura do plano da câmera em relação à direção: ~66 graus de campo de visão. */
        const val PLANO = 0.66
        private const val TETO = 0xFF3A3354.toInt()
        private const val CHAO = 0xFF5C554A.toInt()

        /** Brilho 0..256 pela distância; nunca escuro demais, para o fundo do corredor e as paredes ainda se verem. */
        private fun fator(distancia: Double) = maxOf(100, (256 / (1 + distancia * distancia * 0.012)).toInt())

        /** Os inimigos quase não escurecem com a distância: têm que se ver de longe. */
        private const val BRILHO_MINIMO_DO_INIMIGO = 215

        private fun escurecer(c: Int, f: Int) =
            (0xFF shl 24) or ((((c shr 16) and 255) * f shr 8) shl 16) or ((((c shr 8) and 255) * f shr 8) shl 8) or ((c and 255) * f shr 8)
    }
}
